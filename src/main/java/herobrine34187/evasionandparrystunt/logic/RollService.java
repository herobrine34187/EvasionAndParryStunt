package herobrine34187.evasionandparrystunt.logic;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import herobrine34187.evasionandparrystunt.api.PoseAnimHooks;
import herobrine34187.evasionandparrystunt.api.client.PoseVariant;
import herobrine34187.evasionandparrystunt.config.EpsConfig;
import herobrine34187.evasionandparrystunt.network.ModPayloads;
import herobrine34187.evasionandparrystunt.network.StuntMotionPayload;
import herobrine34187.evasionandparrystunt.network.StuntPosePayload;
import herobrine34187.evasionandparrystunt.registry.ModSounds;
import herobrine34187.evasionandparrystunt.state.CombatState;
import herobrine34187.evasionandparrystunt.state.ModAttachments;
import herobrine34187.evasionstuntcore.api.InvulnerabilityApi;
import herobrine34187.evasionstuntcore.api.StuntApi;
import herobrine34187.evasionstuntcore.api.StuntKind;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Server-authoritative roll and its hit-converted dodge form.
 * 服务端权威的翻滚，以及它受击转化出的闪避形态。
 *
 * <p>Roll timeline (user rework 2026-12-14): 10 judgment frames where the velocity is left alone
 * (no animation, no i-frames), then 12 invulnerable frames that carry the roll animation and the speed
 * curve. Damage from another living entity during the judgment frames converts the roll into a 16-tick
 * invulnerable dodge (damage is cancelled by the caller).
 * <p>翻滚时间轴（2026-12-14 用户重做）：10 tick 判定帧不干预速度（无动画、无无敌），
 * 然后 12 tick 无敌帧带翻滚动画和速度曲线。判定帧内受到其他活体伤害会转为 16 tick 全程无敌的闪避
 * （伤害由调用方取消）。
 *
 * <p>Changed 2026-12-14 (round 10): non-player rolls no longer suppress AI movement; the roll direction
 * comes from the caller (commands/API pass the view vector; the body yaw is not used for mobs).
 * <p>2026-12-14 变更（第 10 轮）：非玩家翻滚不再压制 AI 移动；翻滚方向由调用方给出
 * （命令/API 传视线向量；生物不再用躯干 yaw）。
 *
 * <p>Works for any {@link LivingEntity} since 2026-12-14 (round 9): players are predicted on their own
 * client ({@code StuntMotionPayload} → {@code ClientMotionHandler}); non-player entities are driven on the
 * server with the same {@link herobrine34187.evasionandparrystunt.state.StuntMotion} state machine.
 * <p>自 2026-12-14（第 9 轮）起适用于任意 {@link LivingEntity}：玩家由自己的客户端预测
 * （{@code StuntMotionPayload} → {@code ClientMotionHandler}）；非玩家实体由服务端用同一个
 * {@link herobrine34187.evasionandparrystunt.state.StuntMotion} 状态机驱动。
 *
 * <p>Player-only parts are guarded by {@code instanceof Player}: forced crouch pose, sprint restore and
 * the client motion payload.
 * <p>仅限玩家的部分用 {@code instanceof Player} 包住：强制潜行姿态、疾跑恢复与客户端位移包。
 *
 * <p>P2 never writes {@code invulnerableTime}: i-frames come from P1's mechanism only.
 * <p>P2 绝不写 {@code invulnerableTime}：无敌只来自 P1 的机制。
 *
 * <p>Created 2026-12-10; reworked 2026-12-14 (round 6); generalized to LivingEntity (round 9).
 * <p>2026-12-10 创建；2026-12-14 重做（第 6 轮）；泛化到 LivingEntity（第 9 轮）。
 */
public final class RollService {
    /** Signal source id used for every P1 signal emitted by P2. / P2 发出的所有 P1 信号使用该来源 id。 */
    public static final ResourceLocation SOURCE = EvasionAndParryStunt.rl("roll");
    /** Config deltaK is stored in blocks/second^2; one tick is 1/20 s, so 1 block/s^2 = 1/400 block/tick^2. */
    /** 配置里的 deltaK 以 格/秒² 存储；一 tick 为 1/20 秒，因此 1 格/秒² = 1/400 格/tick²。 */
    private static final double RAMP_K_SCALE = 1.0D / 400.0D;

    private RollService() {
    }

    /** True when a roll/dodge action is running. / 翻滚/闪避动作进行中。 */
    public static boolean isActionActive(CombatState st, long now) {
        return st.rolling && now < st.actionEndTick;
    }

    /**
     * Handle a roll request (player key press or an API/AI call). Server side only.
     * 处理翻滚请求（玩家按键或 API/AI 调用）。只在服务端调用。
     */
    public static boolean requestRoll(LivingEntity actor, Vec3 requestedDir, float firstPressYaw) {
        if (actor == null || !(actor.level() instanceof ServerLevel)) {
            return false;
        }
        EpsConfig cfg = EpsConfig.INSTANCE;
        if (!cfg.rollEnabled.get()) {
            return false;
        }
        CombatState st = actor.getData(ModAttachments.COMBAT_STATE.get());
        long now = actor.level().getGameTime();
        if (st.rolling || now < st.rollReadyTick) {
            return false;
        }
        if (!actor.isAlive() || actor.isPassenger() || actor.isSpectator() || actor.isSleeping()) {
            return false;
        }

        Vec3 dir = normalizeHorizontal(requestedDir);
        int judgment = cfg.rollJudgmentTicks.get();
        int invuln = cfg.rollInvulnTicks.get();
        float extra = (float) (double) cfg.rollExtraSpeed.get();
        int deltaT = cfg.rampDeltaT.get();
        double deltaK = rampDeltaKPerTick(cfg);

        st.rolling = true;
        st.dodging = false;
        st.invulnPhase = false;
        st.actionStartTick = now;
        st.judgmentEndTick = now + judgment;
        st.actionEndTick = now + judgment + invuln;
        st.actionDir = dir;
        // Facing at the first press + whether the action starts airborne: both feed the pose variant
        // (user 2026-12-14: first-press facing; airborne always side).
        // 第一次按下时的朝向 + 动作是否从空中开始：两者都用于姿态变体
        // （用户 2026-12-14：首按朝向；空中一律侧身）。
        st.rollKeyPressedYaw = Float.isFinite(firstPressYaw) ? firstPressYaw : actor.getYRot();
        st.rollAirborne = !actor.onGround();
        // Ramp reference Y (collision-box bottom) at the judgment-frame start (user 2026-12-14 round 6).
        // 判定帧开始时的坡道参考 Y（碰撞箱底，用户 2026-12-14 第 6 轮）。
        st.startY = actor.getY();
        // Server-side copy of the motion state (used for non-player entities only).
        // 服务端副本（只用于非玩家实体）。
        st.motion.begin(judgment, invuln, (float) dir.x, (float) dir.z, extra, deltaT, deltaK, false, actor.getY());
        raiseStepHeight(actor, st);
        // Tucked pose (vanilla crouch dimensions: 0.6x1.5, eye 1.27 = -0.35) for the whole action (kept per user 2026-12-14).
        // 团身姿态（原版潜行尺寸 0.6x1.5，眼高 1.27 = -0.35）覆盖整个动作（用户 2026-12-14 要求保留）。
        enterTuckPose(actor, st);

        // No i-frames and no pose/animation yet: the judgment frames leave velocity and animation alone.
        // 此时不授无敌、不发姿态/动画：判定帧不干预速度也不播动画。
        if (actor instanceof ServerPlayer player) {
            ModPayloads.sendTo(player, StuntMotionPayload.start(judgment, invuln, (float) dir.x, (float) dir.z,
                    extra, deltaT, deltaK));
        }
        PoseAnimHooks.fireRollStart(actor, dir, judgment + invuln);
        EvasionAndParryStunt.LOG.debug(
                "[EvasionAndParryStunt] roll requested id={} judgment={} invuln={} dir={} airborne={} startY={}",
                actor.getName().getString(), judgment, invuln, dir, st.rollAirborne, st.startY);
        return true;
    }

    /** Drive one server tick of the action: judgment end (i-frames start) and natural end. / 推进一个服务端 tick：判定帧结束（授无敌）与自然结束。 */
    public static void tick(LivingEntity actor) {
        CombatState st = actor.getData(ModAttachments.COMBAT_STATE.get());
        if (!st.rolling) {
            return;
        }
        long now = actor.level().getGameTime();
        // Non-player entities have no client prediction: the server drives the curve itself. Ticked before the
        // phase checks so the last judgment tick is evaluated before the variant is chosen and the last moving
        // tick is applied on the tick the action ends (same tick count as players).
        // 非玩家实体没有客户端预测：由服务端自己驱动曲线。放在阶段检查之前，使最后一个判定 tick 在选择变体前完成评估，
        // 最后一个移动 tick 与动作结束同刻生效（与玩家的 tick 数一致）。
        // Changed 2026-12-14 (round 11) / 2026-12-14 变更（第 11 轮）。
        if (!(actor instanceof Player)) {
            tickServerMotion(actor, st);
        }
        if (!st.invulnPhase && !st.dodging && now >= st.judgmentEndTick) {
            startInvulnPhase(actor, st, now);
        }
        if (now >= st.actionEndTick) {
            endAction(actor, st, now);
        }
    }

    /**
     * Server-side motion driver for non-player entities (same curve as the player's client prediction).
     * 非玩家实体的服务端位移驱动（与玩家客户端预测同一条曲线）。
     * Added 2026-12-14 (round 9) / 2026-12-14 新增（第 9 轮）。
     */
    private static void tickServerMotion(LivingEntity actor, CombatState st) {
        if (!st.motion.isActive()) {
            return;
        }
        // AI entities have no direction keys: "direction key pressed" maps to "the AI wants to move"
        // (navigation path in progress). With intent false and speed 0 the judgment verdict becomes false,
        // so a stationary entity does a side-turn roll/dodge with no displacement (user 2026-12-14 round 11).
        // AI 实体没有方向键："按着方向键"等价为"AI 想移动"（寻路进行中）。没有意图且速度为 0 时判定帧结论为否，
        // 因此静止实体只做侧身翻滚/闪避、不位移（用户 2026-12-14 第 11 轮）。
        // Changed 2026-12-14 (round 11) / 2026-12-14 变更（第 11 轮）。
        float speed = st.motion.tick(actor.getY(), actor.onGround(), hasMovementIntent(actor), horizontalSpeed(actor));
        if (Float.isNaN(speed)) {
            return;
        }
        double vy = actor.getDeltaMovement().y;
        actor.setDeltaMovement(st.motion.dirX() * (double) speed, vy, st.motion.dirZ() * (double) speed);
    }

    /**
     * Movement intent of an AI actor, the counterpart of "a direction key is held" for players: the entity has a
     * path it is currently walking along. Non-mobs have no AI intent (only their speed counts).
     * AI 行动者的"移动意图"，对应玩家的"按着方向键"：实体当前有正在走的寻路路径。非 Mob 没有 AI 意图（只看速度）。
     * Added 2026-12-14 (round 11) / 2026-12-14 新增（第 11 轮）。
     */
    private static boolean hasMovementIntent(LivingEntity actor) {
        if (actor instanceof net.minecraft.world.entity.Mob mob) {
            net.minecraft.world.entity.ai.navigation.PathNavigation navigation = mob.getNavigation();
            return navigation != null && navigation.isInProgress();
        }
        return false;
    }

    /** Enter the invulnerable frames of a roll that was not converted into a dodge. / 未被转成闪避的翻滚进入无敌帧阶段。 */
    private static void startInvulnPhase(LivingEntity actor, CombatState st, long now) {
        int remaining = (int) Math.max(1L, st.actionEndTick - now);
        st.invulnPhase = true;
        InvulnerabilityApi.grant(actor, remaining, SOURCE);
        StuntApi.emitStart((ServerLevel) actor.level(), actor, StuntKind.ROLL, remaining, st.actionDir, SOURCE);
        // Roll animation aligns with the invulnerable frames only; the judgment frames have no animation.
        // 翻滚动画只对齐无敌帧；判定帧没有动画。
        // A stationary (no-displacement) roll uses the side-turn variant too (user 2026-12-14 round 11).
        // 无位移（原地）翻滚同样使用侧身变体（用户 2026-12-14 第 11 轮）。
        PoseVariant variant = (st.rollAirborne || st.actionDir.lengthSqr() < 1.0E-6D || !st.motion.canDisplace())
                ? PoseVariant.SIDE : PoseVariant.FORWARD;
        ModPayloads.sendPose(actor, StuntPosePayload.start(actor.getId(), StuntPosePayload.ACTION_ROLL,
                variant.ordinal(), remaining, (float) st.actionDir.x, (float) st.actionDir.z, false));
        EvasionAndParryStunt.LOG.debug(
                "[EvasionAndParryStunt] roll invuln start id={} remaining={} dir={} variant={}",
                actor.getName().getString(), remaining, st.actionDir, variant);
    }

    /**
     * Judgment-frame hit check: only damage from another living entity counts (user 2026-12-14).
     * 判定帧受击判定：只算来自其他活体的伤害（用户 2026-12-14）。
     */
    public static boolean tryConvertOnJudgmentDamage(LivingEntity actor, DamageSource source) {
        CombatState st = actor.getData(ModAttachments.COMBAT_STATE.get());
        if (!st.rolling || st.dodging || st.invulnPhase) {
            return false;
        }
        if (source == null) {
            return false;
        }
        Entity attacker = source.getEntity();
        if (!(attacker instanceof LivingEntity living) || living == actor) {
            return false;
        }
        return convertToDodge(actor);
    }

    /**
     * The roll was hit during its judgment frames: turn it into a dodge (caller cancels the triggering damage).
     * 翻滚在判定帧内受击：转为闪避（触发的那次伤害由调用方取消）。
     */
    public static boolean convertToDodge(LivingEntity actor) {
        EpsConfig cfg = EpsConfig.INSTANCE;
        if (!cfg.dodgeEnabled.get()) {
            return false;
        }
        CombatState st = actor.getData(ModAttachments.COMBAT_STATE.get());
        long now = actor.level().getGameTime();
        if (!st.rolling || st.dodging || st.invulnPhase) {
            return false;
        }
        if (now >= st.judgmentEndTick) {
            return false;
        }

        int duration = cfg.dodgeDurationTicks.get();
        float extra = (float) (double) cfg.dodgeExtraSpeed.get();
        int deltaT = cfg.rampDeltaT.get();
        double deltaK = rampDeltaKPerTick(cfg);
        st.dodging = true;
        st.invulnPhase = true;
        st.actionStartTick = now;
        st.actionEndTick = now + duration;

        // i-frames cover the whole dodge (16 ticks by default); the triggering damage is cancelled by the caller.
        // 无敌覆盖整个闪避（默认 16 tick）；触发的那次伤害由调用方取消。
        InvulnerabilityApi.grant(actor, duration, SOURCE);
        StuntApi.emitStart((ServerLevel) actor.level(), actor, StuntKind.DODGE, duration, st.actionDir, SOURCE);
        // Dodge success => a single frozen afterimage (sampling window 0) that fades over 4 ticks (P1 spec).
        // 闪避成功 => 单个定格残影（采样窗口 0），4 tick 淡出（P1 规格）。
        StuntApi.emitSuccess((ServerLevel) actor.level(), actor, StuntKind.DODGE, 0, SOURCE);
        // Re-evaluate the displacement verdict on the conversion tick for non-players (the immediate `roll dodge`
        // command converts before any judgment tick was counted), then upgrade the motion state.
        // 非玩家在转换这一 tick 再评估一次位移判定（`roll dodge` 命令在判定帧计数前就转换），然后升级位移状态。
        // Added 2026-12-14 (round 11) / 2026-12-14 新增（第 11 轮）。
        if (!(actor instanceof Player)) {
            st.motion.evaluateDisplace(actor.onGround(), hasMovementIntent(actor), horizontalSpeed(actor));
        }
        st.motion.begin(0, duration, (float) st.actionDir.x, (float) st.actionDir.z, extra, deltaT, deltaK, true,
                actor.getY());
        if (actor instanceof ServerPlayer player) {
            ModPayloads.sendTo(player, StuntMotionPayload.converted(duration, (float) st.actionDir.x,
                    (float) st.actionDir.z, extra, deltaT, deltaK));
        }
        PoseAnimHooks.fireDodgeConverted(actor, st.actionDir, duration);
        PoseVariant variant = dodgeVariant(st, st.actionDir);
        ModPayloads.sendPose(actor, StuntPosePayload.start(actor.getId(), StuntPosePayload.ACTION_DODGE,
                variant.ordinal(), duration, (float) st.actionDir.x, (float) st.actionDir.z, true));
        EvasionAndParryStunt.LOG.debug(
                "[EvasionAndParryStunt] roll converted to dodge id={} at tick={} duration={} variant={}",
                actor.getName().getString(), now, duration, variant);
        return true;
    }

    /**
     * Pick the dodge variant from the angle between the facing at the first key press and the movement.
     * 由"第一次按下翻滚键时的面向"与移动方向的夹角挑闪避变体。
     *
     * <p>User rules (2026-12-14, round 3): only the horizontal angle; +45° and +135° belong to RIGHT,
     * -45° and -135° belong to LEFT; airborne always SIDE regardless of direction.
     * <p>用户规则（2026-12-14 第 3 轮）：只看水平夹角；+45°、+135° 归右，-45°、-135° 归左；
     * 空中无论有无方向一律 SIDE。
     */
    public static PoseVariant dodgeVariant(CombatState st, Vec3 dir) {
        // No displacement verdict => side-turn variant (user 2026-12-14 round 11).
        // 位移判定为否 => 侧身变体（用户 2026-12-14 第 11 轮）。
        if (st.rollAirborne || dir.lengthSqr() < 1.0E-6D || !st.motion.canDisplace()) {
            return PoseVariant.SIDE;
        }
        double moveYaw = Math.toDegrees(Math.atan2(-dir.x, dir.z));
        double delta = moveYaw - st.rollKeyPressedYaw;
        // Normalize to (-180, 180]: clockwise positive, matching the user's rule.
        // 归一到 (-180, 180]：顺时针为正，与用户规则一致。
        delta = ((delta + 180.0D) % 360.0D + 360.0D) % 360.0D - 180.0D;
        if (delta > -45.0D && delta < 45.0D) {
            return PoseVariant.FRONT;
        }
        if (delta >= 45.0D && delta <= 135.0D) {
            return PoseVariant.RIGHT;
        }
        if (delta > 135.0D || delta < -135.0D) {
            return PoseVariant.BACK;
        }
        return PoseVariant.LEFT;
    }

    /**
     * Force the sneak (crouch) collision box for the whole action (judgment frames through the end of the
     * invulnerable frames) and remember the previous forced pose. Players only: other entities have no
     * sneak box and their {@code getDimensions(Pose)} ignores the pose.
     * 动作全程（判定帧开始到无敌帧结束）强制使用潜行碰撞箱，并记住之前的强制姿态。仅玩家：
     * 其他实体没有潜行碰撞箱，它们的 {@code getDimensions(Pose)} 不随姿态变化。
     */
    private static void enterTuckPose(LivingEntity actor, CombatState st) {
        if (!(actor instanceof Player player)) {
            return;
        }
        if (!st.poseOverridden) {
            st.savedPose = player.getPose();
            st.savedForcedPose = player.getForcedPose();
            // Sprint state must survive the forced crouch pose (2026-12-14 user report).
            // 疾跑状态必须扛过强制潜行姿态（2026-12-14 用户反馈）。
            st.savedSprinting = player.isSprinting();
            st.poseOverridden = true;
        }
        if (player.getForcedPose() != net.minecraft.world.entity.Pose.CROUCHING
                || player.getPose() != net.minecraft.world.entity.Pose.CROUCHING) {
            player.setForcedPose(net.minecraft.world.entity.Pose.CROUCHING);
            player.setPose(net.minecraft.world.entity.Pose.CROUCHING);
            player.refreshDimensions();
        }
    }

    /** Restore the forced pose / pose from before the action (no-op when we never changed them). / 恢复动作前的强制姿态与姿态（没改过则什么都不做）。 */
    private static void exitTuckPose(LivingEntity actor, CombatState st) {
        if (!(actor instanceof Player player) || !st.poseOverridden) {
            return;
        }
        st.poseOverridden = false;
        player.setForcedPose(st.savedForcedPose);
        player.setPose(st.savedPose);
        player.refreshDimensions();
        // Restore sprinting only if the player was sprinting before and can sprint again now.
        // 只有当动作前在疾跑、且现在条件允许时才恢复疾跑。
        if (st.savedSprinting && !player.isSprinting()
                && !player.isShiftKeyDown()
                && player.getFoodData().getFoodLevel() > 6) {
            player.setSprinting(true);
            EvasionAndParryStunt.LOG.debug("[EvasionAndParryStunt] restored sprint after action");
        }
        st.savedSprinting = false;
    }

    /**
     * Raise the walkable step height by 1 block for the whole action (judgment frames included), so the
     * entity can roll over fences; uses the vanilla STEP_HEIGHT attribute (no mixin, any LivingEntity).
     * 动作全程（含判定帧）可行走台阶高度 +1 格，以便翻过栅栏；使用原版 STEP_HEIGHT 属性（不用 mixin，任何 LivingEntity 通用）。
     * Added 2026-12-14 (round 6) / 2026-12-14 新增（第 6 轮）。
     */
    private static void raiseStepHeight(LivingEntity actor, CombatState st) {
        if (st.stepHeightRaised) {
            return;
        }
        AttributeInstance attribute = actor.getAttribute(Attributes.STEP_HEIGHT);
        if (attribute == null) {
            return;
        }
        st.savedStepHeightBase = attribute.getBaseValue();
        st.stepHeightRaised = true;
        attribute.setBaseValue(st.savedStepHeightBase + 1.0D);
    }

    /** Restore the step height saved by {@link #raiseStepHeight}. / 恢复 {@link #raiseStepHeight} 保存的步高。 */
    public static void restoreStepHeight(LivingEntity actor, CombatState st) {
        if (!st.stepHeightRaised) {
            return;
        }
        st.stepHeightRaised = false;
        AttributeInstance attribute = actor.getAttribute(Attributes.STEP_HEIGHT);
        if (attribute != null) {
            attribute.setBaseValue(st.savedStepHeightBase);
        }
    }

    /** End the action and start the (shortened, for a dodge) cooldown. / 结束动作并开始冷却（闪避用缩短的冷却）。 */
    public static void endAction(LivingEntity actor, CombatState st, long now) {
        EpsConfig cfg = EpsConfig.INSTANCE;
        boolean wasDodge = st.dodging;
        restoreStepHeight(actor, st);
        exitTuckPose(actor, st);
        st.clearAction();
        st.rollReadyTick = now + (wasDodge ? cfg.dodgeCooldownTicks.get() : cfg.rollCooldownTicks.get());
        if (actor instanceof ServerPlayer player) {
            ModPayloads.sendTo(player, StuntMotionPayload.stop());
        }
        // End sound: roll end = high fall, dodge end = low fall (user 2026-12-14 round 6).
        // 结束音效：翻滚结束=高处摔落，闪避结束=低处摔落（用户 2026-12-14 第 6 轮）。
        actor.level().playSound(null, actor.getX(), actor.getY(), actor.getZ(),
                (wasDodge ? ModSounds.DODGE_END : ModSounds.ROLL_END).get(),
                net.minecraft.sounds.SoundSource.PLAYERS, 0.6F, 1.0F);
        ModPayloads.sendPose(actor, StuntPosePayload.end(actor.getId(),
                wasDodge ? StuntPosePayload.ACTION_DODGE : StuntPosePayload.ACTION_ROLL));
        StuntApi.emitEnd((ServerLevel) actor.level(), actor, wasDodge ? StuntKind.DODGE : StuntKind.ROLL, SOURCE);
        PoseAnimHooks.fireActionEnd(actor);
        EvasionAndParryStunt.LOG.debug("[EvasionAndParryStunt] action end id={} dodge={} readyAt={}",
                actor.getName().getString(), wasDodge, st.rollReadyTick);
    }

    /** Cancel a running action immediately (death, logout, dimension change, removal). / 立即取消动作（死亡、离线、换维度、移除）。 */
    public static void cancel(LivingEntity actor, CombatState st) {
        if (st.rolling) {
            boolean wasDodge = st.dodging;
            restoreStepHeight(actor, st);
            exitTuckPose(actor, st);
            st.clearAction();
            if (actor instanceof ServerPlayer player) {
                ModPayloads.sendTo(player, StuntMotionPayload.stop());
            }
            ModPayloads.sendPose(actor, StuntPosePayload.end(actor.getId(),
                    wasDodge ? StuntPosePayload.ACTION_DODGE : StuntPosePayload.ACTION_ROLL));
            StuntApi.emitEnd((ServerLevel) actor.level(), actor, wasDodge ? StuntKind.DODGE : StuntKind.ROLL, SOURCE);
            PoseAnimHooks.fireActionEnd(actor);
        }
    }

    /**
     * Clean up when the entity leaves the world or is cloned: put back the step height and pose without
     * sending any packets. The saved entity data keeps the STEP_HEIGHT base value, so it must be restored.
     * 实体离开世界或被复制时清理：恢复步高与姿态，不发任何包。实体存档会保存 STEP_HEIGHT 基础值，必须还原。
     * Added 2026-12-14 (round 6); generalized in round 9.
     * 2026-12-14 新增（第 6 轮）；第 9 轮泛化。
     */
    public static void detach(LivingEntity actor, CombatState st) {
        restoreStepHeight(actor, st);
        exitTuckPose(actor, st);
        st.clearAction();
    }

    /** Horizontal normalize; anything non-finite becomes zero. / 水平归一化；非有限值一律归零。 */
    public static Vec3 normalizeHorizontal(Vec3 dir) {
        if (dir == null || !Double.isFinite(dir.x) || !Double.isFinite(dir.z)) {
            return Vec3.ZERO;
        }
        Vec3 flat = new Vec3(dir.x, 0.0D, dir.z);
        double len = flat.length();
        if (len < 1.0E-6D) {
            return Vec3.ZERO;
        }
        return flat.scale(1.0D / len);
    }

    private static double horizontalSpeed(LivingEntity actor) {
        double dx = actor.getDeltaMovement().x;
        double dz = actor.getDeltaMovement().z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Config deltaK converted from blocks/second^2 to blocks/tick^2. / 配置 deltaK 从 格/秒² 换算为 格/tick²。 */
    private static double rampDeltaKPerTick(EpsConfig cfg) {
        return Math.max(0.0D, cfg.rampDeltaK.get()) * RAMP_K_SCALE;
    }
}

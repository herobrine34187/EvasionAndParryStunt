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
import net.minecraft.world.phys.Vec3;

/**
 * Server-authoritative roll and its hit-converted dodge form.
 * 服务端权威的翻滚，以及它受击转化出的闪避形态。
 *
 * <p>Roll: 10 ticks, i-frames for the first 8, uniform 3.5 blocks, cooldown 10 ticks from the END.
 * Converting dodge (hit within the first 4 ticks of the roll): 16 ticks, i-frames for all of them,
 * 4 blocks on an inverse-proportional curve, cooldown 4 ticks, P1's dodge FX.
 * <p>翻滚：10 tick、前 8 tick 无敌、匀速 3.5 格、冷却从动作结束起算 10 tick。
 * 转化闪避（翻滚前 4 tick 内被击中）：16 tick、全程无敌、反比例曲线 4 格、冷却 4 tick，使用 P1 的闪避特效。
 *
 * <p>P2 never writes {@code invulnerableTime}: i-frames come from P1's mechanism only.
 * <p>P2 绝不写 {@code invulnerableTime}：无敌只来自 P1 的机制。
 *
 * <p>Created 2026-12-10.
 * <p>2026-12-10 创建。
 */
public final class RollService {
    /** Signal source id used for every P1 signal emitted by P2. / P2 发出的所有 P1 信号使用该来源 id。 */
    public static final ResourceLocation SOURCE = EvasionAndParryStunt.rl("roll");

    private RollService() {
    }

    /** True when a roll/dodge action is running. / 翻滚/闪避动作进行中。 */
    public static boolean isActionActive(CombatState st, long now) {
        return st.rolling && now < st.actionEndTick;
    }

    /**
     * Handle a roll request coming from the client.
     * {@code firstPressAge} is how many ticks ago the FIRST roll press happened; the dodge conversion
     * window is measured from that press, not from the tick the roll actually started (a double tap
     * needs a second press, so the action starts 1..N ticks later).
     * 处理来自客户端的翻滚请求。
     * {@code firstPressAge} 表示"第一次按下翻滚键"距今多少 tick；闪避转化窗口从**那次按下**算起，
     * 而不是从翻滚真正开始的 tick 算起（双击需要第二次按下，动作会晚 1..N tick 才开始）。
     */
    public static boolean requestRoll(ServerPlayer player, Vec3 requestedDir, int firstPressAge) {
        EpsConfig cfg = EpsConfig.INSTANCE;
        if (!cfg.rollEnabled.get()) {
            return false;
        }
        CombatState st = player.getData(ModAttachments.COMBAT_STATE.get());
        long now = player.level().getGameTime();
        if (st.rolling || now < st.rollReadyTick) {
            return false;
        }
        if (!player.isAlive() || player.isPassenger() || player.isSpectator() || player.isSleeping()) {
            return false;
        }

        Vec3 dir = normalizeHorizontal(requestedDir);
        int duration = cfg.rollDurationTicks.get();
        // Air roll is allowed but gives no displacement; a direction is required for displacement.
        // 空中翻滚允许但无位移；有位移需要方向。
        boolean canDisplace = (player.onGround() || cfg.rollDisplaceInAir.get()) && dir.lengthSqr() > 1.0E-6D;
        float[] steps = canDisplace
                ? RollCurve.uniformSteps(cfg.rollTotalDistance.get(), duration)
                : RollCurve.stationarySteps(duration);

        st.rolling = true;
        st.dodging = false;
        st.actionStartTick = now;
        st.actionEndTick = now + duration;
        st.actionDir = dir;
        // Anchor of the conversion window: the first key press, never later than "now".
        // 转化窗口的锚点：第一次按键时刻，永远不会晚于"当前刻"。
        st.rollKeyPressedTick = now - Math.max(0, firstPressAge);

        // P1 owns the i-frame mechanism; P2 only decides how many ticks are granted.
        // 无敌帧机制属于 P1，P2 只决定授予多少刻。
        InvulnerabilityApi.grant(player, cfg.rollInvulnTicks.get(), SOURCE);
        StuntApi.emitStart((ServerLevel) player.level(), player, StuntKind.ROLL, duration, dir, SOURCE);
        // Grounded rolls lock steering (also when rolling in place); airborne rolls keep vanilla control.
        // 地面翻滚锁转向（原地翻滚也锁）；空中翻滚保留原版操控。
        ModPayloads.sendMotion(player, StuntMotionPayload.MODE_START, dir, steps,
                canDisplace || player.onGround());
        PoseAnimHooks.fireRollStart(player, dir, duration);
        // Tuck the body (vanilla crouch dimensions: 0.6x1.5, eye 1.27 = -0.35) and broadcast the pose with
        // the variant the clients should animate (somersault when a direction exists, side-turn otherwise).
        // 团身（原版潜行尺寸 0.6x1.5，眼高 1.27 = -0.35），并广播客户端该播的变体
        // （有方向=前空翻，否则=侧身）。
        // Added 2026-12-14 / 2026-12-14 新增。
        enterTuckPose(player, st);
        PoseVariant variant = dir.lengthSqr() < 1.0E-6D ? PoseVariant.SIDE : PoseVariant.FORWARD;
        ModPayloads.sendPose(player, StuntPosePayload.start(player.getId(), StuntPosePayload.ACTION_ROLL,
                variant.ordinal(), duration, (float) dir.x, (float) dir.z, false));
        EvasionAndParryStunt.LOG.debug("[EvasionAndParryStunt] roll start duration={} dir={} displace={} variant={}",
                duration, dir, canDisplace, variant);
        return true;
    }

    /** Pick the dodge variant from the angle between facing and movement. / 由"面向与移动方向"夹角挑闪避变体。 */
    public static PoseVariant dodgeVariant(ServerPlayer player, Vec3 dir) {
        if (dir.lengthSqr() < 1.0E-6D) {
            return PoseVariant.SIDE;
        }
        double moveYaw = Math.toDegrees(Math.atan2(-dir.x, dir.z));
        double delta = moveYaw - player.getYRot();
        // Normalize to (-180, 180]: clockwise positive, matching the user's rule.
        // 归一到 (-180, 180]：顺时针为正，与用户规则一致。
        delta = ((delta + 180.0D) % 360.0D + 360.0D) % 360.0D - 180.0D;
        if (delta > -45.0D && delta <= 45.0D) {
            return PoseVariant.FRONT;
        }
        if (delta > 45.0D && delta <= 135.0D) {
            return PoseVariant.RIGHT;
        }
        if (delta > 135.0D || delta <= -135.0D) {
            return PoseVariant.BACK;
        }
        return PoseVariant.LEFT;
    }

    /** Force the tucked pose (crouch dimensions) and remember the previous one. / 强制团身姿态（潜行尺寸）并记住原姿态。 */
    private static void enterTuckPose(ServerPlayer player, CombatState st) {
        if (!st.poseOverridden) {
            st.savedPose = player.getPose();
            st.poseOverridden = true;
        }
        if (player.getPose() != net.minecraft.world.entity.Pose.CROUCHING) {
            player.setPose(net.minecraft.world.entity.Pose.CROUCHING);
            player.refreshDimensions();
        }
    }

    /** Restore the pose from before the action (no-op when we never changed it). / 恢复动作前的姿态（没改过则什么都不做）。 */
    private static void exitTuckPose(ServerPlayer player, CombatState st) {
        if (!st.poseOverridden) {
            return;
        }
        st.poseOverridden = false;
        player.setPose(st.savedPose);
        player.refreshDimensions();
    }

    /**
     * The roll was blocked by i-frames inside the conversion window: turn it into a dodge.
     * 翻滚在转化窗口内被无敌帧挡下：把它变成闪避。
     */
    public static boolean convertToDodge(ServerPlayer player) {
        EpsConfig cfg = EpsConfig.INSTANCE;
        if (!cfg.dodgeEnabled.get()) {
            return false;
        }
        CombatState st = player.getData(ModAttachments.COMBAT_STATE.get());
        long now = player.level().getGameTime();
        if (!st.rolling || st.dodging) {
            return false;
        }
        // Window anchored at the first key press (not at the roll start). / 窗口锚定在第一次按下，而不是翻滚开始。
        // Changed 2026-12-10 / 2026-12-10 变更。
        if (now - st.rollKeyPressedTick >= cfg.dodgeConvertWindowTicks.get()) {
            return false;
        }

        int duration = cfg.dodgeDurationTicks.get();
        boolean canDisplace = st.actionDir.lengthSqr() > 1.0E-6D;
        // Changed 2026-12-10 (2nd time): a constant-negative-slope VELOCITY curve replaces the
        // displacement curve. The distance is no longer configured; the curve and the duration decide it
        // and only the safety cap (max_total_distance, 10 blocks by default) can scale it down.
        // 2026-12-10 第二次变更：用斜率恒为负的**速度曲线**取代位移曲线。
        // 总位移不再配置，由曲线与时长决定，只有安全阀（max_total_distance，默认 10 格）会按比例缩小。
        float[] steps = canDisplace
                ? RollCurve.linearDecaySpeeds(cfg.dodgeInitialSpeed.get(), cfg.dodgeEndSpeed.get(), duration,
                        cfg.dodgeMaxTotalDistance.get())
                : RollCurve.stationarySteps(duration);

        st.dodging = true;
        st.actionStartTick = now;
        st.actionEndTick = now + duration;

        // i-frames cover the whole dodge (16 ticks by default), not just the roll's first 8.
        // 无敌覆盖整个闪避（默认 16 tick），而不只是翻滚的前 8 tick。
        InvulnerabilityApi.grant(player, duration, SOURCE);
        StuntApi.emitStart((ServerLevel) player.level(), player, StuntKind.DODGE, duration, st.actionDir, SOURCE);
        ModPayloads.sendMotion(player, StuntMotionPayload.MODE_START, st.actionDir, steps,
                canDisplace || player.onGround());
        PoseAnimHooks.fireDodgeConverted(player, st.actionDir, duration);
        // Same broadcast for the upgraded action, now with the direction-dependent dodge variant.
        // 升级后的动作同样广播，这次带上按方向决定的闪避变体。
        // Changed 2026-12-14 / 2026-12-14 变更。
        PoseVariant variant = dodgeVariant(player, st.actionDir);
        ModPayloads.sendPose(player, StuntPosePayload.start(player.getId(), StuntPosePayload.ACTION_DODGE,
                variant.ordinal(), duration, (float) st.actionDir.x, (float) st.actionDir.z, true));
        double total = 0.0D;
        for (float step : steps) {
            total += step;
        }
        EvasionAndParryStunt.LOG.debug(
                "[EvasionAndParryStunt] roll converted to dodge at tick={} duration={} v0={} vEnd={} total={} variant={}",
                now, duration, cfg.dodgeInitialSpeed.get(), cfg.dodgeEndSpeed.get(), total, variant);
        return true;
    }

    /** Drive one server tick of the action: ticking and natural end. / 推进一个服务端 tick：tick 回调与自然结束。 */
    public static void tick(ServerPlayer player) {
        CombatState st = player.getData(ModAttachments.COMBAT_STATE.get());
        if (!st.rolling) {
            return;
        }
        long now = player.level().getGameTime();
        int elapsed = (int) (now - st.actionStartTick);
        int duration = (int) (st.actionEndTick - st.actionStartTick);
        if (elapsed >= 0 && elapsed < duration) {
            PoseAnimHooks.fireRollTick(player, elapsed, duration);
        }
        if (now >= st.actionEndTick) {
            endAction(player, st, now);
        }
    }

    /** End the action and start the (shortened, for a dodge) cooldown. / 结束动作并开始冷却（闪避用缩短的冷却）。 */
    public static void endAction(ServerPlayer player, CombatState st, long now) {
        EpsConfig cfg = EpsConfig.INSTANCE;
        boolean wasDodge = st.dodging;
        exitTuckPose(player, st);
        st.clearAction();
        st.rollReadyTick = now + (wasDodge ? cfg.dodgeCooldownTicks.get() : cfg.rollCooldownTicks.get());
        ModPayloads.sendMotion(player, StuntMotionPayload.MODE_STOP, Vec3.ZERO, new float[0], false);
        // 2026-12-14: landing sound when the action (or the dodge's i-frames) ends.
        // 2026-12-14：动作结束（也就是闪避无敌帧结束）时播放落地音。
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.ROLL_END.get(), net.minecraft.sounds.SoundSource.PLAYERS, 0.6F, 1.0F);
        ModPayloads.sendPose(player, StuntPosePayload.end(player.getId(),
                wasDodge ? StuntPosePayload.ACTION_DODGE : StuntPosePayload.ACTION_ROLL));
        PoseAnimHooks.fireActionEnd(player);
        EvasionAndParryStunt.LOG.debug("[EvasionAndParryStunt] action end dodge={} readyAt={}", wasDodge, st.rollReadyTick);
    }

    /** Cancel a running action immediately (death, logout, dimension change). / 立即取消动作（死亡、离线、换维度）。 */
    public static void cancel(ServerPlayer player, CombatState st) {
        if (st.rolling) {
            boolean wasDodge = st.dodging;
            exitTuckPose(player, st);
            st.clearAction();
            ModPayloads.sendMotion(player, StuntMotionPayload.MODE_STOP, Vec3.ZERO, new float[0], false);
            ModPayloads.sendPose(player, StuntPosePayload.end(player.getId(),
                    wasDodge ? StuntPosePayload.ACTION_DODGE : StuntPosePayload.ACTION_ROLL));
            PoseAnimHooks.fireActionEnd(player);
        }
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
}

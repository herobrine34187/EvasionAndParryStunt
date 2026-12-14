package herobrine34187.evasionandparrystunt.state;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;

/**
 * Mutable per-entity combat state, stored in an {@code AttachmentType} that is NOT serialized.
 * 每实体的可变战斗状态，存放在**不序列化**的 {@code AttachmentType} 中。
 *
 * <p>Derived state must never be represented by a {@code MobEffect}: milk or {@code /effect clear}
 * would delete it. Only the stun counter-effect is a real effect.
 * <p>派生状态绝不能用 {@code MobEffect} 表示：牛奶或 {@code /effect clear} 会把它清掉。
 * 只有眩晕反制是真正的效果。
 *
 * <p>Created 2026-12-10.
 * <p>2026-12-10 创建。
 */
public final class CombatState {
    // ---- roll / dodge ----
    /** A roll or a converted dodge is in progress. / 翻滚或转化闪避进行中。 */
    public boolean rolling;
    /** The current action was converted into a dodge. / 当前动作已转化为闪避。 */
    public boolean dodging;
    /** Tick the current action started. / 当前动作起始刻。 */
    public long actionStartTick;
    /**
     * Tick the roll's judgment frames end (invulnerable frames and the roll animation start).
     * 翻滚判定帧结束刻（无敌帧与翻滚动画开始）。
     * Added 2026-12-14 (round 6) / 2026-12-14 新增（第 6 轮）。
     */
    public long judgmentEndTick;
    /** True once the invulnerable phase of the current roll has started. / 当前翻滚是否已进入无敌帧阶段。 */
    public boolean invulnPhase;
    /**
     * Collision-box bottom Y recorded at the judgment-frame start, used by the ramp rule.
     * 判定帧开始时记录的碰撞箱底 Y，供坡道规则使用。
     * Added 2026-12-14 (round 6) / 2026-12-14 新增（第 6 轮）。
     */
    public double startY;
    /** Base value of {@code Attributes.STEP_HEIGHT} before the action raised it by 1. / 动作提升 1 格前的 STEP_HEIGHT 基础值。 */
    public double savedStepHeightBase;
    /** True while we raised the step height. / 当前是否由我们提升了步高。 */
    public boolean stepHeightRaised;
    /** Tick the current action ends. / 当前动作结束刻。 */
    public long actionEndTick;
    /** Tick before which a new roll is refused. / 在此之前拒绝新的翻滚。 */
    public long rollReadyTick;
    /** Fixed horizontal direction of the action (normalized, zero when stationary). / 动作的水平方向（已归一化，原地时为零）。 */
    public Vec3 actionDir = Vec3.ZERO;
    /**
     * Server-side motion state for non-player entities (players are predicted on their own client).
     * 非玩家实体的服务端位移状态（玩家由自己的客户端预测）。
     * Added 2026-12-14 (round 9) / 2026-12-14 新增（第 9 轮）。
     */
    public final StuntMotion motion = new StuntMotion();
    /**
     * Player yaw at the FIRST roll-key press (the dodge variant is classified against it, user 2026-12-14).
     * 第一次按下翻滚键时玩家的 yaw（闪避变体据此分类，用户 2026-12-14）。
     * Added 2026-12-14 (round 3) / 2026-12-14 新增（第 3 轮）。
     */
    public float rollKeyPressedYaw;
    /** True when the action started while the player was airborne (airborne = always the side variant). / 动作是否从空中开始（空中一律侧身变体）。 */
    public boolean rollAirborne;

    /**
     * Pose the player had before we forced the "tucked" pose (vanilla {@code Pose.CROUCHING} dimensions).
     * Restored when the action ends, so a genuinely sneaking player goes back to sneaking.
     * 我们强制"团身"姿态（原版 {@code Pose.CROUCHING} 尺寸）之前玩家原本的姿态，动作结束后恢复，
     * 这样真的在潜行的玩家会回到潜行姿态。
     * Added 2026-12-14 / 2026-12-14 新增。
     */
    public net.minecraft.world.entity.Pose savedPose = net.minecraft.world.entity.Pose.STANDING;
    /**
     * The forced pose ({@code Player#getForcedPose}) before the action forced the sneak box; usually null.
     * 动作强制潜行碰撞箱之前的强制姿态（{@code Player#getForcedPose}），通常为 null。
     * Added 2026-12-14 (round 8) / 2026-12-14 新增（第 8 轮）。
     */
    public net.minecraft.world.entity.Pose savedForcedPose;
    /** True while we are the ones who changed the pose. / 当前姿态是否由我们改动。 */
    public boolean poseOverridden;
    /**
     * Whether the player was sprinting when the action started. The forced crouch pose and the zeroed
     * movement input both make vanilla cancel sprinting; this is restored when the action ends so the
     * sprint state before and after a roll/dodge match (user report 2026-12-14).
     * 动作开始时玩家是否在疾跑。强制潜行姿态与清零移动输入都会让原版取消疾跑；动作结束时据此恢复，
     * 使翻滚/闪避前后疾跑状态一致（2026-12-14 用户反馈）。
     * Added 2026-12-14 (round 2) / 2026-12-14 新增（第 2 轮）。
     */
    public boolean savedSprinting;

    // ---- parry ----
    public boolean parryWindowOpen;
    public long parryWindowEndTick;
    /** Tick from which a new window may open (success sets it to "now", i.e. no cooldown). */
    /** 允许再次开窗的刻（弹反成功时设为"当前刻"，即不进入冷却）。 */
    public long parryReadyTick;
    /** Tick the last window closed, used by the spam penalty. / 上次窗口关闭刻，供乱按惩罚使用。 */
    public long parryWindowClosedTick = Long.MIN_VALUE;
    public boolean spamPenalty;

    // ---- attacker side ----
    /** Tick until which this player's weapon is disabled by a parry counter. / 该玩家武器被弹反禁用到的刻。 */
    public long weaponDisabledUntil;

    /**
     * Counters queued by a parry and executed at the END of the server tick.
     * Vanilla keeps running its own post-hit code after our damage event returns (arrow deflection,
     * knockback, sounds), so applying the counter immediately would be overwritten; diluting it to the
     * end of the tick makes our deflection the final word.
     * 弹反产生、延后到**服务端 tick 末**执行的反制。
     * 我们的伤害事件返回后，原版还会继续跑它自己的受击后续（箭的偏转、击退、音效），
     * 立刻执行反制会被覆盖；推迟到 tick 末才能让我们的偏转成为最终结果。
     * Added 2026-12-10 / 2026-12-10 新增。
     */
    public final List<DamageSource> pendingCounters = new ArrayList<>(2);

    /**
     * Projectile entity id -&gt; tick until which it may not hurt this player (set when the parry deflects it).
     * 投射物实体 id -&gt; 该刻之前不得伤害本玩家（弹反偏转时写入）。
     * Added 2026-12-10 / 2026-12-10 新增。
     */
    public final Map<Integer, Long> parriedProjectiles = new HashMap<>(4);

    /**
     * Projectile entity id -&gt; velocity we want after the parry. Re-applied at the end of the server tick
     * because vanilla overwrites the projectile velocity right after the damage event returns
     * ({@code AbstractArrow#onHitEntity} deflects a not-yet-hurt target again).
     * 投射物实体 id -&gt; 弹反后我们期望的速度。会在服务端 tick 末重新写回，
     * 因为原版在伤害事件返回后会再改一次投射物速度（{@code AbstractArrow#onHitEntity} 会对没受伤的目标再偏转）。
     * Added 2026-12-10 / 2026-12-10 新增。
     */
    public final Map<Integer, Vec3> pendingDeflections = new HashMap<>(4);

    /** Clear action state (keeps cooldown bookkeeping). / 清理动作状态（保留冷却记录）。 */
    public void clearAction() {
        rolling = false;
        dodging = false;
        actionStartTick = 0L;
        judgmentEndTick = 0L;
        actionEndTick = 0L;
        actionDir = Vec3.ZERO;
        invulnPhase = false;
        startY = 0.0D;
        motion.reset();
        poseOverridden = false;
        savedSprinting = false;
    }

    /** Clear parry state. / 清理弹反状态。 */
    public void clearParry() {
        parryWindowOpen = false;
        parryWindowEndTick = 0L;
    }
}

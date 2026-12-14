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
     * Tick the player FIRST pressed the roll key. The dodge conversion window is measured here, because a
     * double tap starts the action one or more ticks after the first press.
     * 玩家**第一次**按下翻滚键的刻。闪避转化窗口从这里计时，因为双击会让动作比第一次按下晚若干 tick。
     * Added 2026-12-10 / 2026-12-10 新增。
     */
    public long rollKeyPressedTick;
    /** Tick the current action ends. / 当前动作结束刻。 */
    public long actionEndTick;
    /** Tick before which a new roll is refused. / 在此之前拒绝新的翻滚。 */
    public long rollReadyTick;
    /** Fixed horizontal direction of the action (normalized, zero when stationary). / 动作的水平方向（已归一化，原地时为零）。 */
    public Vec3 actionDir = Vec3.ZERO;

    /**
     * Pose the player had before we forced the "tucked" pose (vanilla {@code Pose.CROUCHING} dimensions).
     * Restored when the action ends, so a genuinely sneaking player goes back to sneaking.
     * 我们强制"团身"姿态（原版 {@code Pose.CROUCHING} 尺寸）之前玩家原本的姿态，动作结束后恢复，
     * 这样真的在潜行的玩家会回到潜行姿态。
     * Added 2026-12-14 / 2026-12-14 新增。
     */
    public net.minecraft.world.entity.Pose savedPose = net.minecraft.world.entity.Pose.STANDING;
    /** True while we are the ones who changed the pose. / 当前姿态是否由我们改动。 */
    public boolean poseOverridden;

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
        actionEndTick = 0L;
        actionDir = Vec3.ZERO;
        poseOverridden = false;
    }

    /** Clear parry state. / 清理弹反状态。 */
    public void clearParry() {
        parryWindowOpen = false;
        parryWindowEndTick = 0L;
    }
}

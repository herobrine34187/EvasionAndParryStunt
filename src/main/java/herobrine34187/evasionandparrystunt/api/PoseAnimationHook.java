package herobrine34187.evasionandparrystunt.api;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Extension point for player model pose animation (roll / dodge silhouettes).
 * 玩家模型姿态动画（翻滚/闪避身形）的扩展点。
 *
 * <p>P2 does NOT animate the player model: the roll currently only locks input and moves the body.
 * An implementation backed by GeckoLib (see {@code docs/otherModsToCompat/geckolib-1.21.1}) can be
 * registered with {@link PoseAnimHooks#register(PoseAnimationHook)} later without touching the
 * gameplay code. Hooks fire on the server, so a client-side renderer must be told through its own
 * packet (or by listening to P1's S2C stunt FX, which already carries kind/duration/direction).
 * <p>P2 暂不做玩家模型动画：当前翻滚只锁输入并移动身体。以后可以用 GeckoLib
 * （见 {@code docs/otherModsToCompat/geckolib-1.21.1}）实现本接口并通过
 * {@link PoseAnimHooks#register(PoseAnimationHook)} 注册，无需改动玩法代码。
 * 钩子在服务端触发，因此客户端渲染器需要自己的数据包（或监听 P1 的 S2C 特效包，
 * 其中已带 kind/duration/方向）。
 *
 * <p>Created 2026-12-10.
 * <p>2026-12-10 创建。
 */
public interface PoseAnimationHook {
    /** A roll started. / 翻滚开始。 */
    default void onRollStart(LivingEntity actor, Vec3 dir, int durationTicks) {
    }

    /** Called every server tick while a roll/dodge is running. / 翻滚/闪避期间的每个服务端 tick。 */
    default void onRollTick(LivingEntity actor, int elapsedTicks, int durationTicks) {
    }

    /** The roll was converted into a dodge by a hit. / 翻滚因受击转化为闪避。 */
    default void onDodgeConverted(LivingEntity actor, Vec3 dir, int durationTicks) {
    }

    /** The action ended (naturally or by cancellation). / 动作结束（自然结束或被中断）。 */
    default void onActionEnd(LivingEntity actor) {
    }
}

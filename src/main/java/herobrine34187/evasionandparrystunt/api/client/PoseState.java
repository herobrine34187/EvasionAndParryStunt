package herobrine34187.evasionandparrystunt.api.client;

/**
 * Immutable snapshot of one running pose action, handed to client animation integrations.
 * 一次进行中的姿态动作的不可变快照，交给客户端动画接入方使用。
 *
 * <p>Times are CLIENT ticks: {@code startTick} is the client {@code level.getGameTime()} when the packet
 * arrived, so an animation never has to trust the server clock. It is therefore off by the network delay
 * (about 1 tick locally, a few ticks on a server) - acceptable for animation, not for damage logic.
 * 时间都是**客户端**刻：{@code startTick} 是收到包时的客户端 {@code level.getGameTime()}，
 * 动画不必相信服务端时钟，因此会有约 1 tick（本地）到数 tick（服务器）的延迟——动画可以接受，判定不行。
 *
 * <p>Created 2026-12-14; {@code variant} added the same day.
 * <p>2026-12-14 创建；同日新增 {@code variant}。
 */
public record PoseState(
        int entityId,
        PoseAction action,
        PoseVariant variant,
        long startTick,
        int durationTicks,
        float dirX,
        float dirZ,
        boolean converted
) {
    /** Normalized animation progress in [0, 1] for the given partial tick. / 给定部分刻下的动画进度（0..1）。 */
    public float progress(long currentTick, float partialTick) {
        if (durationTicks <= 0) {
            return 1.0F;
        }
        float elapsed = (float) (currentTick - startTick) + partialTick;
        float p = elapsed / (float) durationTicks;
        return p < 0.0F ? 0.0F : (p > 1.0F ? 1.0F : p);
    }

    /** True when the action has run out (the server end packet may still be in flight). / 动作是否已跑完。 */
    public boolean expired(long currentTick) {
        return currentTick - startTick >= durationTicks;
    }

    /** Horizontal facing of the action (normalized; zero for a stationary roll). / 动作的水平朝向（已归一化，原地翻滚为零）。 */
    public net.minecraft.world.phys.Vec3 direction() {
        return new net.minecraft.world.phys.Vec3(dirX, 0.0D, dirZ);
    }

    /** True when the action had a direction (the model should use {@link #direction()}). / 动作是否带方向。 */
    public boolean hasDirection() {
        return dirX != 0.0F || dirZ != 0.0F;
    }
}

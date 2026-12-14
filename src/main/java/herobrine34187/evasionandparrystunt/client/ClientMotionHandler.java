package herobrine34187.evasionandparrystunt.client;

import herobrine34187.evasionandparrystunt.network.StuntMotionPayload;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Applies the server-authored movement plan on the client (prediction) and locks steering.
 * 在客户端应用服务端下发的位移方案（预测），并锁定转向输入。
 *
 * <p>Ordering that makes this work without any mixin:
 * {@code PlayerTickEvent.Pre} sets the velocity, then {@code LocalPlayer#aiStep} fires
 * {@code MovementInputUpdateEvent} (where the input is zeroed), then the vanilla travel moves the body
 * by exactly one step. The server receives the resulting positions through the normal movement packets,
 * and 0.35 blocks/tick is far below the vanilla "moved too quickly" tolerance, so no exemption is needed.
 * <p>无需 mixin 的时序：{@code PlayerTickEvent.Pre} 设置速度 → {@code LocalPlayer#aiStep} 触发
 * {@code MovementInputUpdateEvent}（在此清零输入）→ 原版 travel 按恰好一个步长移动。
 * 服务端通过普通移动包收到结果位置，0.35 格/tick 远低于原版"移动过快"容差，不需要豁免。
 *
 * <p>Created 2026-12-10.
 * <p>2026-12-10 创建。
 */
public final class ClientMotionHandler {
    private static float[] steps = new float[0];
    private static float dirX;
    private static float dirZ;
    private static int index;
    private static boolean active;
    /** True when the plan actually moves the player (non-zero steps and direction). / 方案是否真的会位移（步长与方向非零）。 */
    private static boolean moving;
    /** True when steering must be zeroed for the whole action. / 整个动作期间是否需要清零转向。 */
    private static boolean lockInput;

    private ClientMotionHandler() {
    }

    /** Receive a start/stop payload from the server. / 接收服务端的开始/停止包。 */
    public static void accept(StuntMotionPayload payload) {
        if (payload.mode() == StuntMotionPayload.MODE_STOP) {
            reset();
            return;
        }
        steps = payload.steps() == null ? new float[0] : payload.steps();
        dirX = payload.dirX();
        dirZ = payload.dirZ();
        lockInput = payload.lockInput();
        index = 0;
        float sum = 0.0F;
        for (float step : steps) {
            sum += Math.abs(step);
        }
        moving = sum > 1.0E-6F && (dirX != 0.0F || dirZ != 0.0F);
        active = lockInput || moving;
    }

    /** Clear any plan (logout, death, dimension change). / 清理方案（离线、死亡、换维度）。 */
    public static void reset() {
        active = false;
        moving = false;
        lockInput = false;
        index = 0;
        steps = new float[0];
        dirX = 0.0F;
        dirZ = 0.0F;
    }

    /** True while a forced motion is being replayed. / 正在重放强制位移时返回 true。 */
    public static boolean isActive() {
        return active;
    }

    public static void onPlayerTickPre(PlayerTickEvent.Pre event) {
        if (!(event.getEntity() instanceof LocalPlayer player)) {
            return;
        }
        if (!active) {
            return;
        }
        if (index >= steps.length) {
            active = false;
            return;
        }
        float step = steps[index++];
        if (!moving) {
            return;
        }
        // Keep the vertical component untouched so gravity/falling stays vanilla.
        // 保留竖直分量不动，让重力/下落保持原版。
        double vy = player.getDeltaMovement().y;
        player.setDeltaMovement(dirX * (double) step, vy, dirZ * (double) step);
    }

    /** Zero steering while the action runs, so the total displacement stays exact. / 动作期间清零转向，保证总位移精确。 */
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (!active || !lockInput) {
            return;
        }
        Input input = event.getInput();
        input.leftImpulse = 0.0F;
        input.forwardImpulse = 0.0F;
        input.jumping = false;
    }
}

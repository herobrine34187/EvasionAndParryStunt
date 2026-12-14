package herobrine34187.evasionandparrystunt.client;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import herobrine34187.evasionandparrystunt.network.StuntMotionPayload;
import herobrine34187.evasionandparrystunt.state.StuntMotion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Applies the roll/dodge motion for the local player (client-side prediction) with the shared
 * {@link StuntMotion} state machine.
 * 用共享的 {@link StuntMotion} 状态机为本地玩家应用翻滚/闪避位移（客户端预测）。
 *
 * <p>The math (judgment frames, speed curve, ramp rule) lives in {@link StuntMotion} since 2026-12-14
 * (round 9); the server uses the same class for non-player entities.
 * <p>数学部分（判定帧、速度曲线、坡道规则）自 2026-12-14（第 9 轮）起在 {@link StuntMotion} 中；
 * 服务端对非玩家实体使用同一个类。
 *
 * <p>Created 2026-12-10; reworked 2026-12-14 (round 6, parameters instead of steps; round 9, shared state).
 * <p>2026-12-10 创建；2026-12-14 重做（第 6 轮改为参数下发；第 9 轮抽出共享状态）。
 */
public final class ClientMotionHandler {
    private static final StuntMotion MOTION = new StuntMotion();
    /** Direction of the last logged "motion start" so the debug line is printed once per move. / 上次记录"移动开始"的方向，便于每个动作只打一条调试日志。 */
    private static boolean loggedStart;
    /**
     * Forced pose the local player had before we forced the sneak box (client-side mirror of the server's
     * {@code RollService.enterTuckPose}). The client recomputes {@code Player#updatePlayerPose()} every tick from
     * the sneak key, so without forcing it here the box would revert to standing height one tick after the
     * server's pose sync (user report 2026-12-14 round 12).
     * 我们强制潜行碰撞箱之前本地玩家的强制姿态（服务端 {@code RollService.enterTuckPose} 的客户端镜像）。
     * 客户端每 tick 会用潜行键重算 {@code Player#updatePlayerPose()}，所以不在客户端也强制的话，
     * 碰撞箱会在服务端姿态同步后下一 tick 就恢复站立高度（用户 2026-12-14 第 12 轮反馈）。
     * Added 2026-12-14 (round 12) / 2026-12-14 新增（第 12 轮）。
     */
    private static net.minecraft.world.entity.Pose savedForcedPose;
    private static boolean poseOverridden;

    private ClientMotionHandler() {
    }

    /** Receive a start/stop/upgrade payload from the server. / 接收服务端下发的开始/停止/升级包。 */
    public static void accept(StuntMotionPayload payload) {
        if (payload.mode() == StuntMotionPayload.MODE_STOP) {
            reset();
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null) {
            reset();
            return;
        }
        MOTION.begin(payload.judgmentTicks(), payload.movingTicks(), payload.dirX(), payload.dirZ(),
                payload.extraSpeed(), payload.deltaT(), payload.deltaKPerTick(), payload.keepState(), player.getY());
        forceLocalPose(player);
        loggedStart = false;
        EvasionAndParryStunt.LOG.debug(
                "[EvasionAndParryStunt] client motion accepted judgment={} moving={} dir=({}, {}) extra={} keep={}",
                payload.judgmentTicks(), payload.movingTicks(), payload.dirX(), payload.dirZ(),
                payload.extraSpeed(), payload.keepState());
    }

    /** Force the sneak box (Pose.CROUCHING) on the local client for the whole action. / 本地客户端在动作全程强制潜行碰撞箱（Pose.CROUCHING）。 */
    private static void forceLocalPose(LocalPlayer player) {
        if (poseOverridden) {
            return;
        }
        savedForcedPose = player.getForcedPose();
        poseOverridden = true;
        if (player.getForcedPose() != net.minecraft.world.entity.Pose.CROUCHING
                || player.getPose() != net.minecraft.world.entity.Pose.CROUCHING) {
            player.setForcedPose(net.minecraft.world.entity.Pose.CROUCHING);
            player.refreshDimensions();
        }
    }

    /** Put the local player's forced pose back after the action (client-side). / 动作结束后恢复本地客户端的强制姿态。 */
    private static void restoreLocalPose() {
        if (!poseOverridden) {
            return;
        }
        poseOverridden = false;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        player.setForcedPose(savedForcedPose);
        player.refreshDimensions();
    }

    /** Clear any plan (logout, death, dimension change, stop packet). / 清理方案（离线、死亡、换维度、停止包）。 */
    public static void reset() {
        MOTION.reset();
        loggedStart = false;
        restoreLocalPose();
    }

    /** True while a motion state is active. / 位移状态是否进行中。 */
    public static boolean isActive() {
        return MOTION.isActive();
    }

    public static void onPlayerTickPre(PlayerTickEvent.Pre event) {
        if (!(event.getEntity() instanceof LocalPlayer player)) {
            return;
        }
        if (!MOTION.isActive()) {
            return;
        }
        Input input = player.input;
        boolean directionInput = input != null && (input.forwardImpulse != 0.0F || input.leftImpulse != 0.0F);
        float speed = MOTION.tick(player.getY(), player.onGround(), directionInput, horizontalSpeed(player));
        if (!MOTION.isActive()) {
            // Motion finished on this tick: restore the local forced pose (the server also sends STOP).
            // 本 tick 位移结束：恢复本地强制姿态（服务端也会发 STOP）。
            restoreLocalPose();
        }
        if (Float.isNaN(speed)) {
            return;
        }
        if (!loggedStart) {
            loggedStart = true;
            EvasionAndParryStunt.LOG.debug(
                    "[EvasionAndParryStunt] client motion start speed={} dir=({}, {})",
                    speed, MOTION.dirX(), MOTION.dirZ());
        }
        double vy = player.getDeltaMovement().y;
        player.setDeltaMovement(MOTION.dirX() * (double) speed, vy, MOTION.dirZ() * (double) speed);
    }

    private static double horizontalSpeed(LocalPlayer player) {
        double dx = player.getDeltaMovement().x;
        double dz = player.getDeltaMovement().z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /**
     * Only the jump is locked, and only during the moving frames (roll invulnerable frames / dodge).
     * 只锁跳跃，且只在移动帧（翻滚无敌帧 / 闪避）期间。
     * Changed 2026-12-14 (round 6): other inputs are never locked any more (user).
     * 2026-12-14 变更（第 6 轮）：不再锁定跳跃以外的任何输入（用户要求）。
     */
    public static void onMovementInput(MovementInputUpdateEvent event) {
        if (MOTION.isJumpLocked()) {
            event.getInput().jumping = false;
        }
    }
}

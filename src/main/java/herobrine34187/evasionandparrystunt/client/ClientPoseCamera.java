package herobrine34187.evasionandparrystunt.client;

import herobrine34187.evasionandparrystunt.api.client.PoseAnimationApi;
import herobrine34187.evasionandparrystunt.api.client.PoseState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * First-person camera part of the pose actions: the slide tilt (the side-turn yaw follow was removed on
 * 2026-12-14, round 7).
 * 姿态动作的第一人称相机部分：滑铲倾斜（侧身偏航跟随已于 2026-12-14 第 7 轮移除）。
 *
 * <p>What is NOT here: the 0.35 block eye drop. That comes from the vanilla {@code Pose.CROUCHING}
 * dimensions (0.6 x 1.5, eye 1.27 = 1.62 - 0.35) which P2 applies for roll and dodge alike, so both the
 * first-person camera and every observer see the same thing without any extra rendering code.
 * 这里**不包含** 0.35 格的眼睛下沉：那来自原版 {@code Pose.CROUCHING} 的尺寸
 * （0.6 x 1.5，眼高 1.27 = 1.62 - 0.35），翻滚与闪避都套用，因此第一人称与旁观者看到的是同一套，
 * 不需要额外的渲染代码。
 *
 * <p>Angles: left/right slides tilt the camera by {@link #SLIDE_TILT_DEGREES} with a {@code sin(pi * p)}
 * envelope so the camera returns to zero when the action ends. Other variants apply no camera offset.
 * 角度：左右滑铲按 {@link #SLIDE_TILT_DEGREES} 倾斜相机，用 {@code sin(pi*p)} 包络保证动作结束时回到 0。
 * 其它变体不做相机偏移。
 *
 * <p>Added 2026-12-14; SIDE yaw follow removed the same day (round 7).
 * <p>2026-12-14 新增；同日移除 SIDE 偏航跟随（第 7 轮）。
 */
public final class ClientPoseCamera {
    // Removed 2026-12-14 (round 7): the SIDE variant no longer turns the camera (+45° yaw). Pressing the roll key
    // while standing still (in-place roll = SIDE) caused a visible rightward camera swing with no animation to match.
    // 2026-12-14 移除（第 7 轮）：SIDE 变体不再转动相机（+45° 偏航）。原地翻滚（=SIDE）时按翻滚键会让画面向右甩一下，
    // 而没有对应动画，因此去掉。
    /** Camera roll tilt of the left/right slide dodges. / 左右滑铲闪避的相机翻滚角。 */
    private static final float SLIDE_TILT_DEGREES = 8.0F;
    /**
     * User convention (2026-12-14): look along the view axis, clockwise is positive on screen.
     * Left dodge = +8° (clockwise), right dodge = -8°.
     * {@code Camera#setRotation} applies {@code -roll} and the view matrix is its conjugate, so a positive
     * {@code setRoll} value rotates the rendered world counter-clockwise: negate to match the convention.
     * 用户口径：沿视线轴看，屏幕上顺时针为正；左闪避 +8°、右闪避 -8°。
     * {@code Camera#setRotation} 用的是 {@code -roll}，而视图矩阵取其共轭，因此正的 {@code setRoll}
     * 会让画面逆时针转；取负号以符合"顺时针为正"。
     * Added 2026-12-14 (round 2) / 2026-12-14 新增（第 2 轮）。
     */
    private static final float CLOCKWISE_SIGN = -1.0F;

    private ClientPoseCamera() {
    }

    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            return;
        }
        PoseState state = PoseAnimationApi.activeState(player);
        if (state == null) {
            return;
        }
        float progress = state.progress(minecraft.level.getGameTime(), (float) event.getPartialTick());
        // 0 at both ends, 1 in the middle: the camera follows and comes back, never leaving a permanent offset.
        // 两端为 0、中间为 1：相机跟随再回位，不会留下永久偏移。
        float envelope = (float) Math.sin(Math.PI * progress);
        switch (state.variant()) {
            // SIDE: no camera offset any more (removed 2026-12-14 round 7, see the class javadoc).
            // SIDE：不再有相机偏移（2026-12-14 第 7 轮移除，见类注释）。
            // Left dodge tilts the view clockwise (+8°), right dodge counter-clockwise (-8°) per the user's convention.
            // 左闪避画面顺时针倾斜（+8°），右闪避逆时针（-8°），按用户口径。
            // Changed 2026-12-14 (round 2) / 2026-12-14 变更（第 2 轮）。
            case LEFT -> event.setRoll(event.getRoll() + CLOCKWISE_SIGN * SLIDE_TILT_DEGREES * envelope);
            case RIGHT -> event.setRoll(event.getRoll() - CLOCKWISE_SIGN * SLIDE_TILT_DEGREES * envelope);
            default -> {
                // SIDE / FORWARD / FRONT / BACK: no camera offset (the model does the work).
                // SIDE / FORWARD / FRONT / BACK：不做相机偏移（交给模型）。
            }
        }
    }
}

package herobrine34187.evasionandparrystunt.client;

import herobrine34187.evasionandparrystunt.api.client.PoseAnimationApi;
import herobrine34187.evasionandparrystunt.api.client.PoseState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * First-person camera part of the pose actions: the side-turn follow and the slide tilt.
 * 姿态动作的第一人称相机部分：侧身跟随与滑铲倾斜。
 *
 * <p>What is NOT here: the 0.35 block eye drop. That comes from the vanilla {@code Pose.CROUCHING}
 * dimensions (0.6 x 1.5, eye 1.27 = 1.62 - 0.35) which P2 applies for roll and dodge alike, so both the
 * first-person camera and every observer see the same thing without any extra rendering code.
 * 这里**不包含** 0.35 格的眼睛下沉：那来自原版 {@code Pose.CROUCHING} 的尺寸
 * （0.6 x 1.5，眼高 1.27 = 1.62 - 0.35），翻滚与闪避都套用，因此第一人称与旁观者看到的是同一套，
 * 不需要额外的渲染代码。
 *
 * <p>Angles: side variants turn the camera by {@link #SIDE_YAW_DEGREES} (the torso turns 90°, the camera
 * follows half of it), left/right slides tilt the camera by {@link #SLIDE_TILT_DEGREES}. Both use a
 * {@code sin(pi * p)} envelope so the camera returns to zero when the action ends.
 * 角度：侧身变体让相机转 {@link #SIDE_YAW_DEGREES}（躯干转 90°，相机跟一半），左右滑铲倾斜
 * {@link #SLIDE_TILT_DEGREES}。两者都用 {@code sin(pi*p)} 包络，动作结束时回到 0。
 *
 * <p>Added 2026-12-14.
 * <p>2026-12-14 新增。
 */
public final class ClientPoseCamera {
    /** Camera yaw follow of the side variant (torso turns 90°, camera follows half). / 侧身变体的相机偏航（躯干 90°，相机跟一半）。 */
    private static final float SIDE_YAW_DEGREES = 45.0F;
    /** Camera roll tilt of the left/right slide dodges. / 左右滑铲闪避的相机翻滚角。 */
    private static final float SLIDE_TILT_DEGREES = 8.0F;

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
            case SIDE -> event.setYaw(event.getYaw() + SIDE_YAW_DEGREES * envelope);
            case LEFT -> event.setRoll(event.getRoll() - SLIDE_TILT_DEGREES * envelope);
            case RIGHT -> event.setRoll(event.getRoll() + SLIDE_TILT_DEGREES * envelope);
            default -> {
                // FORWARD / FRONT / BACK: no camera offset (the model does the work).
                // FORWARD / FRONT / BACK：不做相机偏移（交给模型）。
            }
        }
    }
}

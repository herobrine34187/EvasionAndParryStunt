package herobrine34187.evasionandparrystunt.client;

import herobrine34187.evasionandparrystunt.input.ClientInputHandler;
import herobrine34187.evasionandparrystunt.input.KeyBinds;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Client-only wiring. Loaded only on a physical client (guarded by a Dist check in the mod class).
 * 仅客户端的接线。只在物理客户端加载（模组主类里用 Dist 判断保护）。
 *
 * <p>Created 2026-12-10.
 * <p>2026-12-10 创建。
 */
public final class ClientSetup {
    private ClientSetup() {
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(KeyBinds::register);

        // Publish the client bridge for pose animations, so integrations can register listeners and query
        // the running action without touching client classes themselves.
        // 发布姿态动画的客户端桥：接入方可以注册监听、查询进行中的动作，而不必自己引用客户端类。
        // Added 2026-12-14 / 2026-12-14 新增。
        herobrine34187.evasionandparrystunt.api.client.PoseAnimationApi.install(ClientPoseAnimations.INSTANCE);
        NeoForge.EVENT_BUS.addListener(ClientPoseAnimations::onClientTick);
        // Camera follow/tilt for the side-turn and slide variants (the 0.35 eye drop comes from the pose dims).
        // 侧身与滑铲变体的相机跟随/倾斜（0.35 格眼睛下沉来自姿态尺寸）。
        // Added 2026-12-14 / 2026-12-14 新增。
        NeoForge.EVENT_BUS.addListener(ClientPoseCamera::onComputeCameraAngles);

        NeoForge.EVENT_BUS.addListener(ClientInputHandler::onClientTick);
        NeoForge.EVENT_BUS.addListener(ClientMotionHandler::onPlayerTickPre);
        NeoForge.EVENT_BUS.addListener(ClientMotionHandler::onMovementInput);
        // Removed 2026-12-10: the weapon-parry FOV punch (user found it dizzying).
        // 2026-12-10 移除：武器弹反的 FOV 冲击（用户实测容易晕）。

        // Clear the prediction as soon as the local player goes away (logout/respawn).
        // 本地玩家消失（离线/重生）时立即清理预测状态。
        NeoForge.EVENT_BUS.addListener(ClientSetup::onClientTickWatchdog);
    }

    private static void onClientTickWatchdog(ClientTickEvent.Post event) {
        if (Minecraft.getInstance().player == null && ClientMotionHandler.isActive()) {
            ClientMotionHandler.reset();
        }
    }
}

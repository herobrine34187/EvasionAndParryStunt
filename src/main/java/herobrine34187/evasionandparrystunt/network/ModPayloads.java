package herobrine34187.evasionandparrystunt.network;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import herobrine34187.evasionandparrystunt.logic.ParryService;
import herobrine34187.evasionandparrystunt.logic.RollService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Network registration of P2.
 * P2 的网络注册。
 *
 * <p>Created 2026-12-10: C2S roll/parry requests + S2C forced-motion plan.
 * <p>2026-12-10 创建：C2S 翻滚/弹反请求 + S2C 强制位移方案。
 */
public final class ModPayloads {
    private ModPayloads() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        // Protocol history: 1 = roll/parry requests + motion, 2 = +firstPressAge,
        // 3 = +parry_fx (FOV punch), 4 = parry_fx removed again (the extra FOV scaling was dizzying;
        // P1's own parry FOV punch in data/evasionstuntcore/effects/parry_default.json is untouched),
        // 5 = +stunt_pose (client-side pose animation broadcast, 2026-12-14), 6 = +pose variant,
        // 7 = +firstPressYaw, 8 = motion parameters replace precomputed steps; firstPressAge removed.
        // 协议历史：1=翻滚/弹反请求+位移，2=+首按年龄，3=+parry_fx（FOV 冲击），
        // 4=再次移除 parry_fx（额外视场角缩放容易晕；P1 的 parry_default 里的 FOV 冲击原样保留），
        // 5=+stunt_pose（客户端姿态动画广播，2026-12-14），6=+姿态变体，
        // 7=+首按 yaw，8=位移改为参数下发（取代预计算步长）并移除首按年龄。
        PayloadRegistrar registrar = event.registrar("8");

        registrar.playToServer(
                RollRequestPayload.TYPE,
                RollRequestPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer serverPlayer) {
                        RollService.requestRoll(serverPlayer, new Vec3(payload.dirX(), 0.0D, payload.dirZ()),
                                payload.firstPressYaw());
                    }
                })
        );

        registrar.playToServer(
                ParryRequestPayload.TYPE,
                ParryRequestPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer serverPlayer) {
                        ParryService.openWindow(serverPlayer);
                    }
                })
        );

        registrar.playToClient(
                StuntMotionPayload.TYPE,
                StuntMotionPayload.STREAM_CODEC,
                (payload, context) -> {
                    if (FMLEnvironment.dist == Dist.CLIENT) {
                        context.enqueueWork(() -> herobrine34187.evasionandparrystunt.client.ClientMotionHandler.accept(payload));
                    }
                }
        );

        registrar.playToClient(
                StuntPosePayload.TYPE,
                StuntPosePayload.STREAM_CODEC,
                (payload, context) -> {
                    if (FMLEnvironment.dist == Dist.CLIENT) {
                        context.enqueueWork(() -> herobrine34187.evasionandparrystunt.client.ClientPoseAnimations.accept(payload));
                    }
                }
        );

        // Removed 2026-12-10: ParryFxPayload / sendParryFx (weapon-parry FOV punch was dizzying).
        // 2026-12-10 移除：ParryFxPayload / sendParryFx（武器弹反的 FOV 冲击实测容易晕）。
    }

    /**
     * Broadcast a pose action to everyone who can see the entity (including themselves), so animation
     * integrations can animate other players as well.
     * 把姿态动作广播给所有能看到该实体的客户端（含本人），以便动画接入方也能驱动其他玩家的模型。
     *
     * <p>Added 2026-12-14.
     * <p>2026-12-14 新增。
     */
    public static void sendPose(net.minecraft.world.entity.Entity entity, StuntPosePayload payload) {
        // Entity overload since 2026-12-14 (round 9): non-player entities (AI maids etc.) broadcast their pose too.
        // 2026-12-14（第 9 轮）改为 Entity 重载：非玩家实体（AI 女仆等）的 pose 也要广播。
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, payload);
    }

    /** Send a motion payload to one player. / 向单个玩家下发位移包。 */
    public static void sendTo(ServerPlayer player, StuntMotionPayload payload) {
        PacketDistributor.sendToPlayer(player, payload);
    }
}

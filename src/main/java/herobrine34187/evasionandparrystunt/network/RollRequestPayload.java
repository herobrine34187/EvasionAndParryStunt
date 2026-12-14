package herobrine34187.evasionandparrystunt.network;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client -&gt; server: the player asked for a roll (single press or double tap detected locally).
 * 客户端 -&gt; 服务端：玩家请求翻滚（本机检测到单按或双击）。
 *
 * <p>Only the intent travels; whether a roll actually starts is decided by the server.
 * <p>只发送意图；是否真正翻滚由服务端决定。
 *
 * <p>{@code firstPressYaw} = the player's yaw at the FIRST press. The pose variant (front/right/back/left)
 * is classified against this facing, not against whatever the player is looking at when the hit lands
 * (user 2026-12-14).
 * <p>{@code firstPressYaw} = 第一次按下那一刻玩家的 yaw。姿态变体（前/右/后/左）按这个朝向分类，
 * 而不是按被打中瞬间玩家看向哪里（用户 2026-12-14）。
 *
 * <p>Protocol 8 (2026-12-14): {@code firstPressAge} removed — the dodge conversion window is now the
 * 10-tick judgment phase counted from the action start, not from the first key press.
 * <p>协议 8（2026-12-14）：移除 {@code firstPressAge}——闪避转化窗口现在是动作开始起的
 * 10 tick 判定帧，不再从第一次按键算起。
 */
public record RollRequestPayload(float dirX, float dirZ, float firstPressYaw) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<RollRequestPayload> TYPE =
            new CustomPacketPayload.Type<>(EvasionAndParryStunt.rl("roll_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RollRequestPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeFloat(payload.dirX);
                buf.writeFloat(payload.dirZ);
                buf.writeFloat(payload.firstPressYaw);
            },
            buf -> new RollRequestPayload(buf.readFloat(), buf.readFloat(), buf.readFloat())
    );

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

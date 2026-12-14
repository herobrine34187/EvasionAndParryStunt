package herobrine34187.evasionandparrystunt.network;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client -&gt; server: the player asked for a roll (double tap detected locally).
 * 客户端 -&gt; 服务端：玩家请求翻滚（本机检测到双击）。
 *
 * <p>Only the intent travels; whether a roll actually starts is decided by the server.
 * <p>只发送意图；是否真正翻滚由服务端决定。
 *
 * <p>{@code firstPressAge} = ticks elapsed since the FIRST press of the double tap, so the server can
 * measure the dodge conversion window from that press instead of from the (later) action start.
 * <p>{@code firstPressAge} = 双击中**第一次按下**距今的 tick 数，服务端据此把闪避转化窗口
 * 锚定在那次按下，而不是更晚的动作开始刻。
 *
 * <p>Created 2026-12-10; {@code firstPressAge} added 2026-12-10 (protocol 1 -&gt; 2).
 * <p>2026-12-10 创建；同日新增 {@code firstPressAge}（协议 1 -&gt; 2）。
 */
public record RollRequestPayload(float dirX, float dirZ, int firstPressAge) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<RollRequestPayload> TYPE =
            new CustomPacketPayload.Type<>(EvasionAndParryStunt.rl("roll_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RollRequestPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeFloat(payload.dirX);
                buf.writeFloat(payload.dirZ);
                buf.writeVarInt(Math.max(0, payload.firstPressAge));
            },
            buf -> new RollRequestPayload(buf.readFloat(), buf.readFloat(), buf.readVarInt())
    );

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

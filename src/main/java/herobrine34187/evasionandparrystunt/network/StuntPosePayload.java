package herobrine34187.evasionandparrystunt.network;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -&gt; client: a player started / ended a pose action, broadcast to every tracking client.
 * 服务端 -&gt; 客户端：某玩家开始/结束一个姿态动作，广播给所有追踪该玩家的客户端。
 *
 * <p>Separate from {@link StuntMotionPayload} on purpose: the motion plan (per-tick steps) is only for the
 * acting player, while the pose is for everyone who can see them (animations must be visible to others).
 * 与 {@link StuntMotionPayload} 分开是刻意的：位移方案（逐 tick 步长）只给动作本人，
 * 而姿态要给所有看得见他的人（动画必须对旁观者可见）。
 *
 * <p>Created 2026-12-14 (protocol 4 -&gt; 5); {@code variantOrdinal} added the same day (5 -&gt; 6).
 * <p>2026-12-14 创建（协议 4 -&gt; 5）；同日新增 {@code variantOrdinal}（5 -&gt; 6）。
 */
public record StuntPosePayload(int entityId, int actionOrdinal, int variantOrdinal, int durationTicks,
                               float dirX, float dirZ, boolean converted) implements CustomPacketPayload {
    public static final int ACTION_ROLL = 0;
    public static final int ACTION_DODGE = 1;
    public static final int ACTION_END = 2;

    public static final CustomPacketPayload.Type<StuntPosePayload> TYPE =
            new CustomPacketPayload.Type<>(EvasionAndParryStunt.rl("stunt_pose"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StuntPosePayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.entityId);
                buf.writeVarInt(payload.actionOrdinal);
                buf.writeVarInt(Math.max(0, payload.variantOrdinal));
                buf.writeVarInt(Math.max(1, payload.durationTicks));
                buf.writeFloat(payload.dirX);
                buf.writeFloat(payload.dirZ);
                buf.writeBoolean(payload.converted);
            },
            buf -> new StuntPosePayload(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                    buf.readFloat(), buf.readFloat(), buf.readBoolean())
    );

    public static StuntPosePayload start(int entityId, int actionOrdinal, int variantOrdinal, int durationTicks,
                                         float dirX, float dirZ, boolean converted) {
        return new StuntPosePayload(entityId, actionOrdinal, variantOrdinal, durationTicks, dirX, dirZ, converted);
    }

    public static StuntPosePayload end(int entityId, int actionOrdinal) {
        return new StuntPosePayload(entityId, ACTION_END, 0, 1, 0.0F, 0.0F, false);
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

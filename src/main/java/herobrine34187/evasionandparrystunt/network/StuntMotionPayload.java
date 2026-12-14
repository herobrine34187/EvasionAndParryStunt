package herobrine34187.evasionandparrystunt.network;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -&gt; client: parameters of a roll/dodge motion (the client builds the per-tick speed itself).
 * 服务端 -&gt; 客户端：翻滚/闪避位移的参数（逐 tick 速度由客户端计算）。
 *
 * <p>Why parameters instead of precomputed steps: the speed curve starts from the player's own horizontal
 * speed at the end of the judgment frames, and the ramp rule needs the per-tick collision-box Y, so neither
 * is known when the action starts. The client is the authority for its own movement anyway (vanilla
 * movement is client-driven); the server only sends the numbers and keeps the action state.
 * 用参数而不是预计算步长：速度曲线的起点是玩家自己的水平速度（判定帧结束/闪避触发时），坡道规则还要
 * 逐 tick 的碰撞箱 Y，动作开始时都不知道。移动本来就是客户端驱动的，服务端只下发数值并维护动作状态。
 *
 * <p>Protocol 8 (2026-12-14, replaces the steps/lockInput form of protocol 1..7).
 * <p>协议 8（2026-12-14，取代协议 1..7 的 steps/lockInput 形式）。
 */
public record StuntMotionPayload(int mode, int judgmentTicks, int movingTicks, float dirX, float dirZ,
                                 float extraSpeed, int deltaT, double deltaKPerTick, boolean keepState)
        implements CustomPacketPayload {
    /** Start (or replace, or upgrade) the motion. / 开始（或替换、或升级）位移。 */
    public static final int MODE_START = 0;
    /** Stop immediately. / 立即停止。 */
    public static final int MODE_STOP = 1;

    public static final CustomPacketPayload.Type<StuntMotionPayload> TYPE =
            new CustomPacketPayload.Type<>(EvasionAndParryStunt.rl("stunt_motion"));

    public static final StreamCodec<RegistryFriendlyByteBuf, StuntMotionPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.mode);
                buf.writeVarInt(Math.max(0, payload.judgmentTicks));
                buf.writeVarInt(Math.max(1, payload.movingTicks));
                buf.writeFloat(payload.dirX);
                buf.writeFloat(payload.dirZ);
                buf.writeFloat(payload.extraSpeed);
                buf.writeVarInt(Math.max(1, payload.deltaT));
                buf.writeDouble(payload.deltaKPerTick);
                buf.writeBoolean(payload.keepState);
            },
            buf -> new StuntMotionPayload(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                    buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readDouble(),
                    buf.readBoolean())
    );

    /**
     * A fresh action. {@code judgmentTicks} frames pass with no velocity change; then {@code movingTicks}
     * frames of the speed curve. {@code deltaKPerTick} is already in blocks/tick^2.
     * 全新的动作：{@code judgmentTicks} 个判定帧内不干预速度，然后 {@code movingTicks} 个 tick 的速度曲线。
     * {@code deltaKPerTick} 已换算成 格/tick²。
     */
    public static StuntMotionPayload start(int judgmentTicks, int movingTicks, float dirX, float dirZ,
                                           float extraSpeed, int deltaT, double deltaKPerTick) {
        return new StuntMotionPayload(MODE_START, judgmentTicks, movingTicks, dirX, dirZ, extraSpeed,
                deltaT, deltaKPerTick, false);
    }

    /**
     * Upgrade a running roll's judgment phase into a dodge: no judgment frames, keep the client's
     * startY / displacement verdict / ramp state from the interrupted judgment phase.
     * 把进行中的翻滚判定帧升级为闪避：不再有判定帧，保留客户端在被打断的判定帧里记下的
     * startY / 位移判定 / 坡道状态。
     */
    public static StuntMotionPayload converted(int movingTicks, float dirX, float dirZ, float extraSpeed,
                                               int deltaT, double deltaKPerTick) {
        return new StuntMotionPayload(MODE_START, 0, movingTicks, dirX, dirZ, extraSpeed, deltaT,
                deltaKPerTick, true);
    }

    public static StuntMotionPayload stop() {
        return new StuntMotionPayload(MODE_STOP, 0, 1, 0.0F, 0.0F, 0.0F, 1, 0.0D, false);
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

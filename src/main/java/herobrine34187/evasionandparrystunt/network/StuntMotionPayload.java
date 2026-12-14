package herobrine34187.evasionandparrystunt.network;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -&gt; client: start (or replace, or stop) the forced movement of a roll/dodge.
 * 服务端 -&gt; 客户端：开始（或替换、或停止）翻滚/闪避的强制位移。
 *
 * <p>The server computes the steps, so the client cannot invent displacement. The steps are sent
 * explicitly instead of as a formula to keep both sides byte-for-byte identical and to make the
 * curve tunable by config without a protocol change.
 * <p>步长由服务端计算，客户端不能自行生成位移。直接下发步长而不是公式，保证两端完全一致，
 * 且调曲线参数不需要改协议。
 *
 * <p>{@code lockInput} distinguishes "no displacement because airborne" (steering stays vanilla)
 * from "roll in place" (steering is locked).
 * <p>{@code lockInput} 区分"空中无位移"（保留原版转向）与"原地翻滚"（锁转向）。
 *
 * <p>Created 2026-12-10; {@code lockInput} added 2026-12-10.
 * <p>2026-12-10 创建；2026-12-10 新增 {@code lockInput}。
 */
public record StuntMotionPayload(int mode, float dirX, float dirZ, boolean lockInput, float[] steps)
        implements CustomPacketPayload {
    /** Start/replace a movement. / 开始或替换位移。 */
    public static final int MODE_START = 0;
    /** Stop immediately. / 立即停止。 */
    public static final int MODE_STOP = 1;

    public static final CustomPacketPayload.Type<StuntMotionPayload> TYPE =
            new CustomPacketPayload.Type<>(EvasionAndParryStunt.rl("stunt_motion"));

    private static final float[] EMPTY = new float[0];

    public static final StreamCodec<RegistryFriendlyByteBuf, StuntMotionPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.mode);
                buf.writeFloat(payload.dirX);
                buf.writeFloat(payload.dirZ);
                buf.writeBoolean(payload.lockInput);
                float[] steps = payload.steps == null ? EMPTY : payload.steps;
                buf.writeVarInt(steps.length);
                for (float step : steps) {
                    buf.writeFloat(step);
                }
            },
            buf -> {
                int mode = buf.readVarInt();
                float dirX = buf.readFloat();
                float dirZ = buf.readFloat();
                boolean lockInput = buf.readBoolean();
                int count = buf.readVarInt();
                float[] steps = new float[Math.max(0, count)];
                for (int i = 0; i < steps.length; i++) {
                    steps[i] = buf.readFloat();
                }
                return new StuntMotionPayload(mode, dirX, dirZ, lockInput, steps);
            }
    );

    /** Direction must already be normalized; zero-length means stationary. / 方向需已归一化；长度为零表示原地。 */
    public static StuntMotionPayload start(float dirX, float dirZ, boolean lockInput, float[] steps) {
        return new StuntMotionPayload(MODE_START, dirX, dirZ, lockInput, steps == null ? EMPTY : steps.clone());
    }

    public static StuntMotionPayload stop() {
        return new StuntMotionPayload(MODE_STOP, 0.0F, 0.0F, false, EMPTY);
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

package herobrine34187.evasionandparrystunt.network;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client -&gt; server: the player pressed the parry button (right click).
 * 客户端 -&gt; 服务端：玩家按下了弹反键（鼠标右键）。
 *
 * <p>Why a client packet instead of a pure server hook: vanilla repeats "use item" every 4 ticks while
 * the button is held, so a server-side right-click hook would re-open the window forever. The client
 * only sends the press edge; the server still owns every rule (equipment, window, cooldown, penalty).
 * <p>为什么用客户端包而不是纯服务端钩子：原版在按住右键时每 4 tick 重复一次"使用物品"，
 * 服务端右键钩子会不停地重开窗口。客户端只上报"按下沿"，规则（装备、窗口、冷却、惩罚）仍全在服务端。
 *
 * <p>Created 2026-12-10.
 * <p>2026-12-10 创建。
 */
public record ParryRequestPayload() implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<ParryRequestPayload> TYPE =
            new CustomPacketPayload.Type<>(EvasionAndParryStunt.rl("parry_request"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ParryRequestPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
            },
            buf -> new ParryRequestPayload()
    );

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

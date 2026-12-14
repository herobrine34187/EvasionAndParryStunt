package herobrine34187.evasionandparrystunt.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import herobrine34187.evasionandparrystunt.api.client.PoseAction;
import herobrine34187.evasionandparrystunt.api.client.PoseAnimationApi;
import herobrine34187.evasionandparrystunt.api.client.PoseState;
import herobrine34187.evasionandparrystunt.api.client.PoseVariant;
import herobrine34187.evasionandparrystunt.network.StuntPosePayload;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Client-side store of running pose actions plus the fan-out to {@link PoseAnimationApi.Listener}s.
 * 客户端姿态动作存储，以及向 {@link PoseAnimationApi.Listener} 的分发。
 *
 * <p>Keyed by entity id so it works for the local player and for every tracked player; states are dropped
 * when the server says the action ended, and also when they run past their duration (lost end packet).
 * 以实体 id 为键，因此对本地玩家和所有被追踪的玩家都成立；服务端说结束就删，超过时长也删（丢包兜底）。
 *
 * <p>Created 2026-12-14.
 * <p>2026-12-14 创建。
 */
public final class ClientPoseAnimations implements PoseAnimationApi.Bridge {
    public static final ClientPoseAnimations INSTANCE = new ClientPoseAnimations();

    private final Map<Integer, PoseState> states = new HashMap<>();
    private final List<PoseAnimationApi.Listener> listeners = new CopyOnWriteArrayList<>();

    private ClientPoseAnimations() {
    }

    /** Receive a start/end pose packet. / 接收姿态开始/结束包。 */
    public static void accept(StuntPosePayload payload) {
        INSTANCE.handle(payload);
    }

    private void handle(StuntPosePayload payload) {
        int entityId = payload.entityId();
        if (payload.actionOrdinal() == StuntPosePayload.ACTION_END) {
            PoseState ended = states.remove(entityId);
            if (ended != null) {
                fireEnd(ended);
            }
            return;
        }
        PoseAction action = payload.actionOrdinal() == StuntPosePayload.ACTION_DODGE ? PoseAction.DODGE : PoseAction.ROLL;
        PoseVariant variant = PoseVariant.byOrdinal(payload.variantOrdinal());
        PoseState replaced = states.put(entityId, new PoseState(entityId, action, variant, clientGameTime(),
                Math.max(1, payload.durationTicks()), payload.dirX(), payload.dirZ(), payload.converted()));
        if (replaced != null) {
            // A dodge upgrade replaces the roll: tell listeners the old one ended first.
            // 闪避会在翻滚途中替换它：先告诉监听器旧动作结束。
            fireEnd(replaced);
        }
        fireStart(states.get(entityId));
    }

    /** Client tick: drop states whose end packet was lost. / 客户端刻：清理丢失结束包的状态。 */    public static void onClientTick(ClientTickEvent.Post event) {
        long now = INSTANCE.clientGameTime();
        for (Map.Entry<Integer, PoseState> entry : List.copyOf(INSTANCE.states.entrySet())) {
            if (entry.getValue().expired(now)) {
                INSTANCE.states.remove(entry.getKey());
                INSTANCE.fireEnd(entry.getValue());
            }
        }
    }

    private void fireStart(PoseState state) {
        if (state == null) {
            return;
        }
        for (PoseAnimationApi.Listener listener : listeners) {
            try {
                listener.onStart(state);
            } catch (Throwable t) {
                EvasionAndParryStunt.LOG.error("[EvasionAndParryStunt] pose listener onStart threw", t);
            }
        }
    }

    private void fireEnd(PoseState state) {
        for (PoseAnimationApi.Listener listener : listeners) {
            try {
                listener.onEnd(state);
            } catch (Throwable t) {
                EvasionAndParryStunt.LOG.error("[EvasionAndParryStunt] pose listener onEnd threw", t);
            }
        }
    }

    // ---- PoseAnimationApi.Bridge ----

    @Override
    public void addListener(PoseAnimationApi.Listener listener) {
        listeners.add(listener);
    }

    @Override
    public PoseState activeState(int entityId) {
        return states.get(entityId);
    }

    @Override
    public long clientGameTime() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level == null ? 0L : minecraft.level.getGameTime();
    }
}

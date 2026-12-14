package herobrine34187.evasionandparrystunt.api.client;

import java.util.function.Function;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.world.entity.Entity;

/**
 * Client-side entry point for player-model animation integrations (GeckoLib-based model replacements etc.).
 * 玩家模型动画接入方的客户端入口（基于 GeckoLib 的模型替换等）。
 *
 * <p><b>This is the compatibility contract for the "replace the vanilla player model" project.</b>
 * Register a {@link Listener} once on the client; P2 already broadcasts every roll/dodge (for the acting
 * player and for everyone tracking them), so a renderer can animate other players too.
 * <b>这是"替换原版玩家模型"项目的兼容契约。</b>在客户端注册一次 {@link Listener} 即可；
 * P2 会把每次翻滚/闪避广播给动作本人以及所有追踪该玩家的客户端，因此渲染器也能给别的玩家播动画。
 *
 * <p>Server side: this class does not touch any client class, so it is safe to load on a dedicated server;
 * {@link #register(Listener)} there is a no-op that logs once.
 * 服务端：本类不引用任何客户端类，因此在专用服务端加载是安全的；在服务端 {@link #register(Listener)}
 * 只是记一条日志后忽略。
 *
 * <p>Created 2026-12-14.
 * <p>2026-12-14 创建。
 */
public final class PoseAnimationApi {
    private static final Logger LOG = LogUtils.getLogger();
    private static boolean warnedOnServer;

    /** A client animation listener. Every method must be fast and must not throw. / 客户端动画监听器：要快、不要抛异常。 */
    public interface Listener {
        /** An action started (or replaced the previous one) for the entity. / 该实体开始（或替换为）一个动作。 */
        default void onStart(PoseState state) {
        }

        /** The action ended. / 动作结束。 */
        default void onEnd(PoseState state) {
        }
    }

    /** Internal bridge implemented by the client side. / 客户端实现的内部桥。 */
    public interface Bridge {
        void addListener(Listener listener);

        PoseState activeState(int entityId);

        long clientGameTime();
    }

    private static Bridge bridge;

    private PoseAnimationApi() {
    }

    /**
     * Install the client bridge. Only P2's own client setup calls this.
     * 安装客户端桥。只有 P2 自己的客户端初始化会调用。
     */
    public static void install(Bridge clientBridge) {
        bridge = clientBridge;
    }

    /** Register an animation listener (client only; no-op with one log line on a server). / 注册动画监听器（仅客户端；服务端只记一条日志）。 */
    public static void register(Listener listener) {
        if (listener == null) {
            return;
        }
        if (bridge == null) {
            if (!warnedOnServer) {
                warnedOnServer = true;
                LOG.warn("[EvasionAndParryStunt] PoseAnimationApi.register() called without a client bridge;"
                        + " animation listeners only work on a physical client");
            }
            return;
        }
        bridge.addListener(listener);
    }

    /** The action currently running for the entity, or null. / 该实体当前进行中的动作，没有则为 null。 */
    public static PoseState activeState(Entity entity) {
        if (bridge == null || entity == null) {
            return null;
        }
        return bridge.activeState(entity.getId());
    }

    /** Convenience: animation progress in [0, 1], or -1 when the entity has no active action. / 便捷：动画进度 0..1，无动作时 -1。 */
    public static float progress(Entity entity, float partialTick) {
        PoseState state = activeState(entity);
        if (state == null || bridge == null) {
            return -1.0F;
        }
        return state.progress(bridge.clientGameTime(), partialTick);
    }

    /** Internal helper used by the client store. / 客户端存储使用的内部辅助。 */
    public static Function<Entity, PoseState> asFunction() {
        return PoseAnimationApi::activeState;
    }
}

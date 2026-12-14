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
    /**
     * Sprint state captured when the action started, per entity. The server restores it too, but the local
     * player's input handling can drop it again right after; this keeps a held/toggled sprint alive (2026-12-14).
     * 动作开始时各实体的疾跑状态。服务端也会恢复，但本地玩家的输入处理可能紧接着又把它清掉；
     * 这里保证按住/切换式疾跑能扛过翻滚或闪避（2026-12-14）。
     * Added 2026-12-14 (round 2) / 2026-12-14 新增（第 2 轮）。
     */
    private final Map<Integer, Boolean> sprintBefore = new HashMap<>();
    /**
     * Forced pose of OTHER tracked players before we forced the sneak box (client-side mirror of the server's
     * sneak-box pose for roll/dodge; the local player is handled by ClientMotionHandler).
     * 对"其他被追踪玩家"强制潜行碰撞箱之前的强制姿态（服务端翻滚/闪避潜行碰撞箱的客户端镜像；本地玩家由
     * ClientMotionHandler 处理）。
     * Added 2026-12-14 (round 12) / 2026-12-14 新增（第 12 轮）。
     */
    private final Map<Integer, net.minecraft.world.entity.Pose> forcedPoseBefore = new HashMap<>();

    private ClientPoseAnimations() {
    }

    /** Force the sneak box on another tracked player (client side) while the pose state is active. / 姿态状态期间给其他被追踪玩家强制潜行碰撞箱。 */
    private void forcePose(int entityId) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        net.minecraft.world.entity.Entity entity = minecraft.level.getEntity(entityId);
        if (!(entity instanceof net.minecraft.world.entity.player.Player player) || player == minecraft.player) {
            return;
        }
        if (!forcedPoseBefore.containsKey(entityId)) {
            forcedPoseBefore.put(entityId, player.getForcedPose());
        }
        if (player.getForcedPose() != net.minecraft.world.entity.Pose.CROUCHING
                || player.getPose() != net.minecraft.world.entity.Pose.CROUCHING) {
            player.setForcedPose(net.minecraft.world.entity.Pose.CROUCHING);
            player.refreshDimensions();
        }
    }

    /** Restore the forced pose of another tracked player. / 恢复其他被追踪玩家的强制姿态。 */
    private void restorePose(int entityId) {
        if (!forcedPoseBefore.containsKey(entityId)) {
            return;
        }
        net.minecraft.world.entity.Pose saved = forcedPoseBefore.remove(entityId);
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        net.minecraft.world.entity.Entity entity = minecraft.level.getEntity(entityId);
        if (entity instanceof net.minecraft.world.entity.player.Player player) {
            player.setForcedPose(saved);
            player.refreshDimensions();
        }
    }

    /** Receive a start/end pose packet. / 接收姿态开始/结束包。 */
    public static void accept(StuntPosePayload payload) {
        INSTANCE.handle(payload);
    }

    /** Put the local player back into sprinting if they were sprinting when the action started. / 动作前在疾跑则恢复本地玩家的疾跑。 */
    private void restoreSprint(int entityId) {
        Boolean was = sprintBefore.remove(entityId);
        if (was == null || !was) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.player.getId() != entityId) {
            return;
        }
        if (!minecraft.player.isSprinting() && minecraft.player.isAlive() && !minecraft.player.isShiftKeyDown()) {
            minecraft.player.setSprinting(true);
            EvasionAndParryStunt.LOG.debug("[EvasionAndParryStunt] client restored sprint after pose action");
        }
    }

    private void handle(StuntPosePayload payload) {
        int entityId = payload.entityId();
        if (payload.actionOrdinal() == StuntPosePayload.ACTION_END) {
            PoseState ended = states.remove(entityId);
            if (ended != null) {
                fireEnd(ended);
                restoreSprint(entityId);
            }
            restorePose(entityId);
            return;
        }
        PoseAction action = payload.actionOrdinal() == StuntPosePayload.ACTION_DODGE ? PoseAction.DODGE : PoseAction.ROLL;
        PoseVariant variant = PoseVariant.byOrdinal(payload.variantOrdinal());
        PoseState replaced = states.put(entityId, new PoseState(entityId, action, variant, clientGameTime(),
                Math.max(1, payload.durationTicks()), payload.dirX(), payload.dirZ(), payload.converted()));
        // Remember the sprint state before the action (only the local player is restored later).
        // 记住动作前的疾跑状态（稍后只恢复本地玩家）。
        // Added 2026-12-14 (round 2) / 2026-12-14 新增（第 2 轮）。
        Minecraft minecraft = Minecraft.getInstance();
        boolean wasSprinting = minecraft.player != null && minecraft.player.getId() == entityId
                && minecraft.player.isSprinting();
        sprintBefore.put(entityId, wasSprinting);
        if (replaced != null) {
            // A dodge upgrade replaces the roll: tell listeners the old one ended first.
            // 闪避会在翻滚途中替换它：先告诉监听器旧动作结束。
            fireEnd(replaced);
        }
        // Client-side sneak box for other tracked players (local player: ClientMotionHandler).
        // 给其他被追踪玩家客户端强制潜行碰撞箱（本地玩家由 ClientMotionHandler 处理）。
        // Added 2026-12-14 (round 12) / 2026-12-14 新增（第 12 轮）。
        forcePose(entityId);
        fireStart(states.get(entityId));
    }

    /** Client tick: drop states whose end packet was lost. / 客户端刻：清理丢失结束包的状态。 */    public static void onClientTick(ClientTickEvent.Post event) {
        long now = INSTANCE.clientGameTime();
        for (Map.Entry<Integer, PoseState> entry : List.copyOf(INSTANCE.states.entrySet())) {
            if (entry.getValue().expired(now)) {
                INSTANCE.states.remove(entry.getKey());
                INSTANCE.fireEnd(entry.getValue());
                INSTANCE.restorePose(entry.getKey());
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

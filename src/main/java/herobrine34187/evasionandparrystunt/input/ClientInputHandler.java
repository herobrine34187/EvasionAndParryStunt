package herobrine34187.evasionandparrystunt.input;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import herobrine34187.evasionandparrystunt.config.EpsConfig;
import herobrine34187.evasionandparrystunt.logic.EquipUtil;
import herobrine34187.evasionandparrystunt.network.ParryRequestPayload;
import herobrine34187.evasionandparrystunt.network.RollRequestPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Client-side roll input: edge detection plus the double-tap window.
 * 客户端翻滚输入：边沿检测加双击窗口。
 *
 * <p>The roll key shares Left Ctrl with vanilla sprint, so the default is a double tap; a single tap
 * is left entirely to vanilla sprint. The client only sends intent, the server decides.
 * <p>翻滚键与原版疾跑共用左 Ctrl，因此默认双击触发；单击完全交还原版疾跑。客户端只发意图，判定在服务端。
 *
 * <p>Created 2026-12-10.
 * <p>2026-12-10 创建。
 */
public final class ClientInputHandler {
    /** Tick counter of the last accepted first press; -1000 means "no pending press". / 上一次被接受的首按刻；-1000 表示没有待定的首按。 */
    private static int lastPressTick = -1000;
    private static boolean wasDown = false;
    private static boolean wasUseDown = false;
    private static int clientTick = 0;
    /** Cached, upper-cased conflict mode; re-read only when the config string changes. / 缓存的大写冲突模式，仅在配置变化时重读。 */
    private static String cachedModeRaw = null;
    private static String cachedMode = "DOUBLE_TAP";
    /** Player yaw captured at the first press of a pending double tap (see roll request). / 待定双击的首按时刻玩家 yaw。 */
    private static float firstPressYaw = 0.0F;

    private ClientInputHandler() {
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        clientTick++;
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.screen != null) {
            wasDown = false;
            wasUseDown = false;
            return;
        }

        // Parry: the RIGHT-mouse press edge. Vanilla repeats "use item" every 4 ticks while held, so only
        // the edge is reported; the server decides whether a window may open.
        // 弹反：鼠标右键的按下沿。原版按住时每 4 tick 重复"使用物品"，因此只上报按下沿；是否开窗由服务端决定。
        // Added 2026-12-10 / 2026-12-10 新增.
        boolean useDown = minecraft.options.keyUse.isDown();
        if (useDown && !wasUseDown && shouldReportParry(minecraft, player)) {
            PacketDistributor.sendToServer(new ParryRequestPayload());
        }
        wasUseDown = useDown;

        String mode = conflictMode();
        boolean down = KeyBinds.ROLL.isDown();
        boolean risingEdge = down && !wasDown;
        wasDown = down;
        if (!risingEdge) {
            return;
        }

        if ("DISABLED".equals(mode)) {
            return;
        }
        if ("NONE".equals(mode)) {
            requestRoll(player, player.getYRot());
            return;
        }

        // DOUBLE_TAP (optional since 2026-12-14): two presses inside the window, then the pending press is consumed.
        // DOUBLE_TAP（2026-12-14 起为可选项）：窗口内两次按下，然后消耗掉待定的首按。
        int window = EpsConfig.INSTANCE.doubleTapWindowTicks.get();
        if (clientTick - lastPressTick <= window) {
            float yawAtFirstPress = firstPressYaw;
            lastPressTick = -1000;
            requestRoll(player, yawAtFirstPress);
        } else {
            lastPressTick = clientTick;
            // Facing at the FIRST press: the dodge variant is classified against this yaw (user 2026-12-14).
            // 第一次按下时的朝向：闪避变体按这个 yaw 分类（用户 2026-12-14）。
            // Added 2026-12-14 (round 3) / 2026-12-14 新增（第 3 轮）。
            firstPressYaw = player.getYRot();
        }
    }

    /**
     * Cached conflict mode: reading the config value + two String operations every client tick is wasteful
     * (20/s for no reason), so the upper-cased form is only recomputed when the raw value changes.
     * 缓存的冲突模式：每个客户端 tick 都读配置再做两次字符串操作是浪费（每秒 20 次无意义开销），
     * 因此只在原始值变化时才重新计算大写形式。
     *
     * <p>Added 2026-12-14 (audit optimisation).
     * <p>2026-12-14 新增（审计优化）。
     */
    private static String conflictMode() {
        String raw = String.valueOf(EpsConfig.INSTANCE.rollConflictMode.get());
        if (!raw.equals(cachedModeRaw)) {
            cachedModeRaw = raw;
            cachedMode = raw.trim().toUpperCase(java.util.Locale.ROOT);
        }
        return cachedMode;
    }

    /**
     * Filter obvious non-parry right clicks.
     * A parry-capable item (shield or whitelisted weapon) always counts, because a weapon has no vanilla
     * right-click use; anything else only counts when the player is not aiming at a block/entity.
     * 过滤掉明显不是弹反的右击。
     * 手持可弹反物品（盾牌或白名单武器）时始终计为弹反：武器本身没有原版右键用途；
     * 其它物品只在没有瞄准方块/实体时才算。
     *
     * <p>Changed 2026-12-10: whitelisted weapons (swords etc.) now always report.
     * <p>2026-12-10 变更：白名单武器（剑等）现在始终上报。
     */
    private static boolean shouldReportParry(Minecraft minecraft, LocalPlayer player) {
        // Mirror the server priority: main hand (shield or weapon) first, then an off-hand shield.
        // 与服务端优先级一致：先主手（盾或武器），再看副手盾。
        if (EquipUtil.isParryCapable(player.getMainHandItem())) {
            return true;
        }
        if (EquipUtil.isShield(player.getOffhandItem())) {
            return true;
        }
        return minecraft.hitResult == null || minecraft.hitResult.getType() == HitResult.Type.MISS;
    }

    /**
     * Send the roll request with the direction implied by the current movement keys.
     * {@code firstPressYaw} is the player's yaw at the first press; the server uses it to classify the pose variant.
     * 发送翻滚请求，方向取自当前移动键；{@code firstPressYaw} 是第一次按下时的朝向，服务端用它给姿态变体分类。
     */
    private static void requestRoll(LocalPlayer player, float firstPressYaw) {
        float yaw = player.getYRot();
        double strafe = player.input.leftImpulse;
        double forward = player.input.forwardImpulse;
        // Same transform as Entity#getInputVector, so the roll follows what the player is pressing.
        // 与 Entity#getInputVector 相同的变换，使翻滚方向跟随玩家实际按下的方向。
        float sin = (float) Math.sin(Math.toRadians(yaw));
        float cos = (float) Math.cos(Math.toRadians(yaw));
        double dx = strafe * cos - forward * sin;
        double dz = forward * cos + strafe * sin;
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len > 1.0E-6D) {
            dx /= len;
            dz /= len;
        } else {
            dx = 0.0D;
            dz = 0.0D;
        }
        PacketDistributor.sendToServer(new RollRequestPayload((float) dx, (float) dz, firstPressYaw));
        EvasionAndParryStunt.LOG.debug("[EvasionAndParryStunt] roll requested dir=({}, {}) firstPressYaw={}",
                dx, dz, firstPressYaw);
    }
}

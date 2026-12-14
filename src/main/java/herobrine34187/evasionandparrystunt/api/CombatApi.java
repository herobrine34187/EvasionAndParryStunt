package herobrine34187.evasionandparrystunt.api;

import herobrine34187.evasionandparrystunt.logic.ParryService;
import herobrine34187.evasionandparrystunt.logic.RollService;
import herobrine34187.evasionandparrystunt.state.CombatState;
import herobrine34187.evasionandparrystunt.state.ModAttachments;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Public gameplay surface of P2, deliberately LivingEntity-friendly so P3 (maids) can reuse it.
 * P2 的公开玩法接口，刻意面向 LivingEntity，方便 P3（女仆）复用。
 *
 * <p>Every "start" method is server-authoritative; nothing here may be called from the client.
 * <p>所有 "start" 方法都是服务端权威；不得在客户端调用。
 *
 * <p>Created 2026-12-10.
 * <p>2026-12-10 创建。
 */
public final class CombatApi {
    private CombatApi() {
    }

    /** Whether a roll/dodge is running for the entity. / 该实体是否正在翻滚/闪避。 */
    public static boolean isActionActive(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        CombatState st = entity.getData(ModAttachments.COMBAT_STATE.get());
        return st.rolling && entity.level().getGameTime() < st.actionEndTick;
    }

    /** Whether the running action is the hit-converted dodge. / 当前动作是否是受击转化的闪避。 */
    public static boolean isDodging(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        CombatState st = entity.getData(ModAttachments.COMBAT_STATE.get());
        return st.rolling && st.dodging;
    }

    /** Whether an open parry window accepts damage. / 是否处于可接受伤害的弹反窗口。 */
    public static boolean isParryWindowOpen(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        CombatState st = entity.getData(ModAttachments.COMBAT_STATE.get());
        return st.parryWindowOpen && entity.level().getGameTime() <= st.parryWindowEndTick;
    }

    /** Start a roll (server). Returns false when refused. / 开始翻滚（服务端）。被拒绝时返回 false。 */
    public static boolean startRoll(LivingEntity entity, Vec3 dir) {
        // View yaw (head look for mobs, yRot for players) since 2026-12-14 round 10: body yaw is the torso facing.
        // 2026-12-14 第 10 轮起改用视线 yaw（生物为头部朝向，玩家为 yRot）：躯干 yaw 只是躯干朝向。
        return startRoll(entity, dir, entity.getViewYRot(1.0F));
    }

    /**
     * Start a roll with an explicit facing at the trigger (AI callers such as TLM behaviors use this).
     * 以显式朝向开始翻滚（TLM 行为等 AI 调用方使用）。
     * Added 2026-12-14 (round 9) / 2026-12-14 新增（第 9 轮）。
     */
    public static boolean startRoll(LivingEntity entity, Vec3 dir, float yawAtTrigger) {
        return RollService.requestRoll(entity, dir, yawAtTrigger);
    }

    /** Open a parry window (server). Returns false when refused. / 开启弹反窗口（服务端）。被拒绝时返回 false。 */
    public static boolean openParryWindow(LivingEntity entity) {
        return ParryService.openWindow(entity);
    }
}

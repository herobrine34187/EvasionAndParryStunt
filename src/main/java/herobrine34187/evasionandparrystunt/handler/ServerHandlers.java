package herobrine34187.evasionandparrystunt.handler;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import herobrine34187.evasionandparrystunt.logic.CounterService;
import herobrine34187.evasionandparrystunt.logic.EquipUtil;
import herobrine34187.evasionandparrystunt.logic.ParryService;
import herobrine34187.evasionandparrystunt.logic.RollService;
import herobrine34187.evasionandparrystunt.state.CombatState;
import herobrine34187.evasionandparrystunt.state.ModAttachments;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * All server-side event subscriptions of P2.
 * P2 的全部服务端事件订阅。
 *
 * <p>Damage handling runs at {@link EventPriority#LOWEST} and receives cancelled events, because the
 * "hit landed during the roll" decision depends on P1 having already cancelled it (i-frames are P1's job).
 * <p>伤害处理使用 {@link EventPriority#LOWEST} 并接收已取消事件：因为"翻滚期间被打中"的判定
 * 依赖 P1 已经取消了该伤害（无敌是 P1 的职责）。
 *
 * <p>Created 2026-12-10.
 * <p>2026-12-10 创建。
 */
public final class ServerHandlers {
    private ServerHandlers() {
    }

    /**
     * Non-player actors that queued deferred parry work this tick (deflections / counters). Applied at the end
     * of the server tick just like the players' queue.
     * 本 tick 排了延迟弹反工作（偏转/反制）的非玩家行动者。与玩家的队列一样在服务端 tick 末执行。
     * Added 2026-12-14 (round 11) / 2026-12-14 新增（第 11 轮）。
     */
    private static final java.util.Set<net.minecraft.world.entity.LivingEntity> PENDING_NON_PLAYERS =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /** Drive per-player state machines. / 驱动每玩家的状态机。 */
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        try {
            RollService.tick(player);
            ParryService.tick(player);
        } catch (Throwable t) {
            EvasionAndParryStunt.LOG.error("[EvasionAndParryStunt] player tick handler threw", t);
        }
    }

    /** Roll-to-dodge conversion (on an i-frame block) and parry (on physical damage). / 翻滚转闪避（被无敌挡下时）与弹反（物理伤害时）。 */
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        // Generalized 2026-12-14 (round 9): any LivingEntity (players and AI alike).
        // 2026-12-14 泛化（第 9 轮）：任意 LivingEntity（玩家与 AI 一视同仁）。
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity player)) {
            return;
        }
        if (!(player.level() instanceof net.minecraft.server.level.ServerLevel)) {
            return;
        }
        try {
            CombatState st = player.getData(ModAttachments.COMBAT_STATE.get());
            long now = player.level().getGameTime();

            // A projectile that was just parried may not hurt this player again (it can end up inside
            // the player after vanilla's own deflection). Cancel silently, without consuming the window.
            // 刚被弹反的投射物不得再次伤害本玩家（原版偏转后它可能又落在玩家身上）。
            // 这里静默取消，不消耗弹反窗口。
            // Added 2026-12-10 / 2026-12-10 新增。
            if (event.getSource().getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile projectile) {
                Long immuneUntil = st.parriedProjectiles.get(projectile.getId());
                if (immuneUntil != null) {
                    if (now < immuneUntil) {
                        event.setCanceled(true);
                        // Logged so a "deflected arrow still hurt me" report can be verified from the log.
                        // 记日志，便于用日志核对"被弹反的箭还是打到我了"这类反馈。
                        // Added 2026-12-10 / 2026-12-10 新增。
                        EvasionAndParryStunt.LOG.debug(
                                "[EvasionAndParryStunt] parried projectile #{} blocked by immunity ({} ticks left)",
                                projectile.getId(), immuneUntil - now);
                        return;
                    }
                    st.parriedProjectiles.remove(projectile.getId());
                }
            }

            if (event.isCanceled()) {
                // Cancelled before us: nothing left to do here. A roll's judgment frames are NOT invulnerable
                // any more (2026-12-14 round 6), so the conversion is handled below before the parry.
                // 已被取消：这里不用再处理。翻滚判定帧不再是无敌的（2026-12-14 第 6 轮），
                // 转化为闪避的处理在下面、弹反之前完成。
                return;
            }

            // Dodge conversion wins over the parry window (user 2026-12-14): damage from another living entity
            // during the roll's judgment frames turns the roll into a dodge and cancels that damage.
            // 闪避优先于弹反窗口（用户 2026-12-14）：判定帧内来自其他活体的伤害会把翻滚转为闪避并取消该伤害。
            // Added 2026-12-14 (round 6) / 2026-12-14 新增（第 6 轮）。
            if (RollService.tryConvertOnJudgmentDamage(player, event.getSource())) {
                event.setCanceled(true);
                EvasionAndParryStunt.LOG.debug(
                        "[EvasionAndParryStunt] judgment hit -> dodge, damage cancelled src={} amount={}",
                        event.getSource().getMsgId(), event.getAmount());
                return;
            }

            // The parry itself must CANCEL the damage. Until 2026-12-10 the return value was ignored,
            // so "parry success" only played FX / cost durability / deflected the arrow while the damage
            // still landed - that was the root cause of every "parried but still hurt" report.
            // 弹反必须自己取消伤害。2026-12-10 之前这里丢弃了返回值，于是"弹反成功"只播特效、
            // 扣耐久、偏转箭，伤害照常结算——这正是所有"弹反了还是受伤"反馈的根因。
            // Fixed 2026-12-10 / 2026-12-10 修复。
            if (ParryService.tryParry(player, event.getSource(), event.getEntity())) {
                event.setCanceled(true);
                // Non-players are not iterated by onServerTickEnd's player loop: queue them for deferred work.
                // 非玩家不在 onServerTickEnd 的玩家循环里：把它们排进延迟执行集合。
                // Added 2026-12-14 (round 11) / 2026-12-14 新增（第 11 轮）。
                if (!(player instanceof ServerPlayer)) {
                    PENDING_NON_PLAYERS.add(player);
                }
                EvasionAndParryStunt.LOG.debug(
                        "[EvasionAndParryStunt] parry cancelled damage src={} amount={} health={}",
                        event.getSource().getMsgId(), event.getAmount(), player.getHealth());
            }
        } catch (Throwable t) {
            // A P2 bug must never make a player unkillable or crash the damage path.
            // P2 的 bug 绝不能让玩家杀不死或让伤害路径崩溃。
            EvasionAndParryStunt.LOG.error("[EvasionAndParryStunt] damage handler threw", t);
        }
    }

    /**
     * Apply the counters queued by parries at the very end of the server tick.
     * Vanilla runs its own post-hit code (arrow deflection, knockback, sound) after our damage handler
     * returns, so counters are deferred here to make our deflection the final state of the projectile.
     * 在服务端 tick 的最末尾执行弹反排队的反制。
     * 我们的伤害处理器返回后原版还会跑自己的受击后续（偏转、击退、音效），
     * 因此把反制推迟到这里，让我们的偏转成为投射物的最终状态。
     *
     * <p>Added 2026-12-10.
     * <p>2026-12-10 新增。
     */
    public static void onServerTickEnd(ServerTickEvent.Post event) {
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            applyDeferredParry(player);
        }
        // Generalized 2026-12-14 (round 11): non-player actors that parried this tick get the same deferred work.
        // 2026-12-14 泛化（第 11 轮）：本 tick 弹反过的非玩家行动者也执行同样的延迟工作。
        if (!PENDING_NON_PLAYERS.isEmpty()) {
            for (net.minecraft.world.entity.LivingEntity actor : java.util.List.copyOf(PENDING_NON_PLAYERS)) {
                applyDeferredParry(actor);
            }
            PENDING_NON_PLAYERS.clear();
        }
    }

    /** Apply deferred parry work (deflections / counters) for one actor. / 为一个行动者执行延迟的弹反工作（偏转/反制）。 */
    private static void applyDeferredParry(net.minecraft.world.entity.LivingEntity actor) {
        if (actor == null || actor.level() == null) {
            return;
        }
        CombatState st = actor.getData(ModAttachments.COMBAT_STATE.get());
        // Re-apply parried projectile velocities last, so vanilla's own post-hit deflection cannot
        // send the projectile back into the actor.
        // 最后写回被弹反投射物的速度，避免原版自己的受击后偏转把投射物送回行动者身上。
        // Added 2026-12-10 / 2026-12-10 新增。
        if (!st.pendingDeflections.isEmpty()) {
            for (var entry : st.pendingDeflections.entrySet().stream().toList()) {
                net.minecraft.world.entity.Entity entity = actor.level().getEntity(entry.getKey());
                if (entity instanceof net.minecraft.world.entity.projectile.Projectile projectile) {
                    projectile.setDeltaMovement(entry.getValue());
                    projectile.hasImpulse = true;
                }
            }
            st.pendingDeflections.clear();
        }
        if (st.pendingCounters.isEmpty()) {
            return;
        }
        try {
            for (net.minecraft.world.damagesource.DamageSource source : st.pendingCounters) {
                CounterService.counter(actor, source);
            }
        } catch (Throwable t) {
            EvasionAndParryStunt.LOG.error("[EvasionAndParryStunt] deferred counter threw", t);
        } finally {
            st.pendingCounters.clear();
        }
    }

    /**
     * Second parry trigger: starting to use a shield on the server (a real press edge, because vanilla
     * only starts a use while the item is not already in use).
     * 弹反的第二触发点：服务端开始使用盾牌（真正的"按下沿"，因为原版在物品已被使用时不会再开始）。
     */
    public static void onUseItemStart(LivingEntityUseItemEvent.Start event) {
        // Generalized 2026-12-14 (round 9): any LivingEntity raising a shield can open a parry window.
        // 2026-12-14 泛化（第 9 轮）：任何举起盾牌的 LivingEntity 都可以开弹反窗口。
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity entity)
                || event.getEntity().level().isClientSide()) {
            return;
        }
        try {
            if (EquipUtil.isShield(event.getItem())) {
                ParryService.openWindow(entity);
            }
        } catch (Throwable t) {
            EvasionAndParryStunt.LOG.error("[EvasionAndParryStunt] use-item handler threw", t);
        }
    }

    /**
     * Drive state machines of non-player entities. Players are driven by {@link #onPlayerTick}.
     * 驱动非玩家实体的状态机。玩家由 {@link #onPlayerTick} 驱动。
     * Added 2026-12-14 (round 9) / 2026-12-14 新增（第 9 轮）。
     */
    public static void onEntityTickPre(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity entity)) {
            return;
        }
        if (entity instanceof net.minecraft.world.entity.player.Player) {
            return;
        }
        if (entity.level().isClientSide) {
            return;
        }
        if (!entity.hasData(ModAttachments.COMBAT_STATE.get())) {
            return;
        }
        try {
            CombatState st = entity.getData(ModAttachments.COMBAT_STATE.get());
            if (st.rolling) {
                RollService.tick(entity);
            }
            if (entity.hasData(ModAttachments.COMBAT_STATE.get()) && st.parryWindowOpen) {
                ParryService.tick(entity);
            }
        } catch (Throwable t) {
            EvasionAndParryStunt.LOG.error("[EvasionAndParryStunt] entity tick handler threw", t);
        }
    }

    /**
     * Drop transient state when a living entity dies (non-player actors have no logout/clone event).
     * 活体死亡时清理瞬时状态（非玩家没有离线/复制事件）。
     * Added 2026-12-14 (round 9) / 2026-12-14 新增（第 9 轮）。
     */
    public static void onLivingDeath(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity entity)) {
            return;
        }
        if (entity.level().isClientSide || !entity.hasData(ModAttachments.COMBAT_STATE.get())) {
            return;
        }
        try {
            CombatState st = entity.getData(ModAttachments.COMBAT_STATE.get());
            RollService.detach(entity, st);
            ParryService.reset(st);
        } catch (Throwable t) {
            EvasionAndParryStunt.LOG.error("[EvasionAndParryStunt] death cleanup threw", t);
        }
    }

    /** Enforce the "weapon disabled" counter on the attacker side. / 在攻击方一侧落实"武器被禁用"反制。 */
    public static void onAttackEntity(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (CounterService.isWeaponDisabled(serverPlayer)) {
            event.setCanceled(true);
            EvasionAndParryStunt.LOG.debug("[EvasionAndParryStunt] attack blocked (weapon disabled) for {}",
                    serverPlayer.getGameProfile().getName());
        }
    }

    /** Clear transient state on logout. / 离线时清理瞬时状态。 */
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            CombatState st = player.getData(ModAttachments.COMBAT_STATE.get());
            // Restore the raised STEP_HEIGHT base value before the player data is saved (2026-12-14 round 6).
            // 在玩家数据保存前还原被提升的 STEP_HEIGHT 基础值（2026-12-14 第 6 轮）。
            RollService.detach(player, st);
            ParryService.reset(st);
        }
    }

    /** Reset state when the player is cloned (death / dimension change). / 玩家被复制（死亡/换维度）时重置状态。 */
    public static void onPlayerClone(PlayerEvent.Clone event) {
        // The old player's attributes are copied to the new one; put the step height back first.
        // 旧玩家的属性会被复制给新玩家；先把步高还原。
        if (event.getOriginal() instanceof ServerPlayer old) {
            CombatState oldSt = old.getData(ModAttachments.COMBAT_STATE.get());
            RollService.restoreStepHeight(old, oldSt);
        }
        if (event.getEntity() instanceof ServerPlayer player) {
            CombatState st = player.getData(ModAttachments.COMBAT_STATE.get());
            RollService.detach(player, st);
            ParryService.reset(st);
            st.rollReadyTick = 0L;
        }
    }
}

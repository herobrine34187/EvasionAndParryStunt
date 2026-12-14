package herobrine34187.evasionandparrystunt.handler;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import herobrine34187.evasionandparrystunt.logic.CounterService;
import herobrine34187.evasionandparrystunt.logic.EquipUtil;
import herobrine34187.evasionandparrystunt.logic.ParryService;
import herobrine34187.evasionandparrystunt.logic.RollService;
import herobrine34187.evasionandparrystunt.state.CombatState;
import herobrine34187.evasionandparrystunt.state.ModAttachments;
import herobrine34187.evasionstuntcore.api.event.IncomingDamageCancelledEvent;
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
        if (!(event.getEntity() instanceof ServerPlayer player)) {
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
                // Cancelled before us: nothing left to do here. The roll-to-dodge conversion moved to
                // P1's IncomingDamageCancelledEvent (see onDamageCancelled), which also tells us whether
                // P1's own i-frames were the cause.
                // 已被取消：这里不用再处理。翻滚转闪避已迁到 P1 的 IncomingDamageCancelledEvent
                // （见 onDamageCancelled），那里还能知道是否由 P1 自己的无敌帧挡下。
                // Changed 2026-12-14 / 2026-12-14 变更。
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
            CombatState st = player.getData(ModAttachments.COMBAT_STATE.get());
            // Re-apply parried projectile velocities last, so vanilla's own post-hit deflection cannot
            // send the projectile back into the player.
            // 最后写回被弹反投射物的速度，避免原版自己的受击后偏转把投射物送回玩家身上。
            // Added 2026-12-10 / 2026-12-10 新增。
            if (!st.pendingDeflections.isEmpty()) {
                for (var entry : st.pendingDeflections.entrySet().stream().toList()) {
                    net.minecraft.world.entity.Entity entity = player.level().getEntity(entry.getKey());
                    if (entity instanceof net.minecraft.world.entity.projectile.Projectile projectile) {
                        projectile.setDeltaMovement(entry.getValue());
                        projectile.hasImpulse = true;
                    }
                }
                st.pendingDeflections.clear();
            }
            if (st.pendingCounters.isEmpty()) {
                continue;
            }
            try {
                for (net.minecraft.world.damagesource.DamageSource source : st.pendingCounters) {
                    CounterService.counter(player, source);
                }
            } catch (Throwable t) {
                EvasionAndParryStunt.LOG.error("[EvasionAndParryStunt] deferred counter threw", t);
            } finally {
                st.pendingCounters.clear();
            }
        }
    }

    /**
     * P1's public "this incoming damage was cancelled by someone" fact event: the roll-to-dodge trigger.
     * Only cancellations made by P1's own i-frames count, so another mod's shield/creative cancellation
     * cannot accidentally upgrade a roll.
     * 监听 P1 的"这次来袭伤害被某人取消"事实事件，作为翻滚转闪避的触发点。
     * 只认 P1 自己无敌帧造成的取消，避免别的模组的盾牌/创造模式取消误让我们升级成闪避。
     *
     * <p>Added 2026-12-14 (replaces sniffing {@code isCanceled()} at LOWEST).
     * <p>2026-12-14 新增（取代在 LOWEST 里嗅探 {@code isCanceled()}）。
     */
    public static void onDamageCancelled(IncomingDamageCancelledEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!event.isByEvasionStuntCore()) {
            return;
        }
        try {
            RollService.convertToDodge(player);
        } catch (Throwable t) {
            EvasionAndParryStunt.LOG.error("[EvasionAndParryStunt] dodge conversion threw", t);
        }
    }

    /**
     * Second parry trigger: starting to use a shield on the server (a real press edge, because vanilla
     * only starts a use while the item is not already in use).
     * 弹反的第二触发点：服务端开始使用盾牌（真正的"按下沿"，因为原版在物品已被使用时不会再开始）。
     */
    public static void onUseItemStart(LivingEntityUseItemEvent.Start event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        try {
            if (EquipUtil.isShield(event.getItem())) {
                ParryService.openWindow(player);
            }
        } catch (Throwable t) {
            EvasionAndParryStunt.LOG.error("[EvasionAndParryStunt] use-item handler threw", t);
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
            st.clearAction();
            ParryService.reset(st);
        }
    }

    /** Reset state when the player is cloned (death / dimension change). / 玩家被复制（死亡/换维度）时重置状态。 */
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            CombatState st = player.getData(ModAttachments.COMBAT_STATE.get());
            st.clearAction();
            ParryService.reset(st);
            st.rollReadyTick = 0L;
        }
    }
}

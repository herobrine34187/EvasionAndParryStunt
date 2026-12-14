package herobrine34187.evasionandparrystunt.logic;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import herobrine34187.evasionandparrystunt.config.EpsConfig;
import herobrine34187.evasionandparrystunt.registry.ModSounds;
import herobrine34187.evasionandparrystunt.state.CombatState;
import herobrine34187.evasionandparrystunt.state.ModAttachments;
import herobrine34187.evasionstuntcore.api.InvulnerabilityApi;
import herobrine34187.evasionstuntcore.api.StuntApi;
import herobrine34187.evasionstuntcore.api.StuntKind;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Server-authoritative parry window: 8 ticks, physical damage only, -2 durability on the parrying item.
 * 服务端权威的弹反窗口：8 tick、只吃物理伤害、触发装备扣 2 点耐久。
 *
 * <p>2026-12-10 decision: a SUCCESSFUL parry does NOT start a cooldown. Only a window that expires on
 * its own applies {@code parry.cooldown_ticks}; and a window reopened within
 * {@code parry.spam_window_ticks} after a close is shortened to {@code parry.penalized_window_ticks}.
 * <p>2026-12-10 决定：弹反**成功不进冷却**。只有自然到期的窗口才计 {@code parry.cooldown_ticks}；
 * 窗口关闭后 {@code parry.spam_window_ticks} 内再次开窗会被缩短为 {@code parry.penalized_window_ticks}。
 *
 * <p>Changed 2026-12-14 (round 9): generalized from ServerPlayer to LivingEntity.
 * <p>2026-12-14 变更（第 9 轮）：由 ServerPlayer 泛化为 LivingEntity。
 *
 * <p>Created 2026-12-10.
 * <p>2026-12-10 创建。
 */
public final class ParryService {
    public static final net.minecraft.resources.ResourceLocation SOURCE = EvasionAndParryStunt.rl("parry");

    private ParryService() {
    }

    /**
     * Open a parry window (right-click with a parry-capable item). Returns false when nothing happens.
     * 开启弹反窗口（右击带可用弹反装备时）。什么都不做时返回 false。
     */
    public static boolean openWindow(LivingEntity player) {
        EpsConfig cfg = EpsConfig.INSTANCE;
        if (!cfg.parryEnabled.get()) {
            return false;
        }
        CombatState st = player.getData(ModAttachments.COMBAT_STATE.get());
        long now = player.level().getGameTime();
        // One press = one window; the window is not extended by holding the button.
        // 一次一举盾；按住不放不会延长窗口。
        if (st.parryWindowOpen) {
            return false;
        }
        // "Closed once" guard avoids long-subtraction overflow when no window ever closed.
        // "曾经关闭过"判定，避免从未关窗时长整型相减溢出。
        boolean spam = st.parryWindowClosedTick >= 0L
                && now - st.parryWindowClosedTick <= cfg.parrySpamWindowTicks.get();
        // A spam press is punished by a shorter window instead of being refused by the cooldown.
        // 乱按的按键用"更短窗口"惩罚，而不是被冷却直接拒绝。
        if (!spam && now < st.parryReadyTick) {
            return false;
        }
        // No usable equipment means no effect at all. / 无可用装备则完全无效果。
        ItemStack parryStack = EquipUtil.findParryStack(player);
        if (parryStack.isEmpty()) {
            return false;
        }

        int window = spam ? cfg.parryPenalizedWindowTicks.get() : cfg.parryWindowTicks.get();
        st.spamPenalty = spam;
        st.parryWindowOpen = true;
        st.parryWindowEndTick = now + window;

        // Weapon parry feedback belongs to the KEY PRESS (window opening), not to a successful parry:
        // a player who presses and gets nothing still swings the weapon. Non-shield items only.
        // The FOV punch was removed on 2026-12-10 (the user found it dizzying); only the swing remains.
        // 武器弹反的反馈挂在**按下弹反键（开窗）**这一刻，而不是弹反成功：即使这次没挡到东西也会挥一下。
        // 仅限非盾牌物品。FOV 冲击已于 2026-12-10 去掉（用户实测容易晕），只保留空挥。
        // Changed 2026-12-10: moved here from tryParry; FOV punch dropped.
        // 2026-12-10 变更：从 tryParry 移到这里；去掉 FOV 冲击。
        if (!EquipUtil.isShield(parryStack)) {
            player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        }

        // 2026-12-10: raising the shield must NOT play FX; only a successful parry does (SUCCESS signal).
        // 2026-12-10：举盾本身不播特效；只有弹反成功（SUCCESS 信号）才播。
        EvasionAndParryStunt.LOG.debug("[EvasionAndParryStunt] parry window open ticks={} spam={} stack='{}' shield={}",
                window, spam, parryStack.getHoverName().getString(), EquipUtil.isShield(parryStack));
        return true;
    }

    /**
     * Drive one server tick of the parry window (one window per press; the window never outlives
     * {@code parry.window_ticks} after the press). This is the Sekiro-like "deflect on the raise instant".
     * 推进弹反窗口的服务端 tick（一次按键一个窗口，窗口不会超过按键后的 {@code parry.window_ticks}）。
     * 也就是"举盾瞬间的弹反"（类似只狼）。
     *
     * <p>Changed 2026-12-10: HOLD mode removed at the user's request.
     * <p>2026-12-10 变更：按用户要求移除 HOLD 模式。
     */
    public static void tick(LivingEntity player) {
        CombatState st = player.getData(ModAttachments.COMBAT_STATE.get());
        long now = player.level().getGameTime();

        if (!EpsConfig.INSTANCE.parryEnabled.get()) {
            if (st.parryWindowOpen) {
                closeWindow(st, now);
            }
            return;
        }

        if (!st.parryWindowOpen) {
            return;
        }
        if (now >= st.parryWindowEndTick) {
            closeWindow(st, now);
        }
    }

    /** Close the window and apply the natural-expiry cooldown. / 关闭窗口并应用自然到期冷却。 */
    private static void closeWindow(CombatState st, long now) {
        st.parryWindowOpen = false;
        st.parryWindowClosedTick = now;
        st.parryReadyTick = now + EpsConfig.INSTANCE.parryCooldownTicks.get();
        EvasionAndParryStunt.LOG.debug("[EvasionAndParryStunt] parry window closed, ready at {}", st.parryReadyTick);
    }

    /**
     * Try to parry the incoming damage. Returns true when the hit was parried.
     * 尝试弹反来袭伤害。成功弹反返回 true。
     *
     * <p>Caller must already have checked that the event was not cancelled by P1's i-frames.
     * <p>调用方必须已经确认该事件没有被 P1 的无敌帧取消。
     */
    public static boolean tryParry(LivingEntity player, net.minecraft.world.damagesource.DamageSource source,
                                   net.minecraft.world.entity.LivingEntity hurtEntity) {
        EpsConfig cfg = EpsConfig.INSTANCE;
        CombatState st = player.getData(ModAttachments.COMBAT_STATE.get());
        long now = player.level().getGameTime();
        // Master switch check: HOLD mode can leave the window open, so it must be honoured here too.
        // 总开关检查：HOLD 模式会保持窗口打开，因此这里也必须判断。
        // Added 2026-12-10 / 2026-12-10 新增。
        if (!cfg.parryEnabled.get()) {
            return false;
        }
        if (!st.parryWindowOpen || now > st.parryWindowEndTick) {
            return false;
        }
        // Physical damage only; magic/fire/fall/void/explosion etc. pass through untouched.
        // 只吃物理伤害；魔法/火/摔落/虚空/爆炸等一律照常生效。
        if (!source.is(ModTags.PHYSICAL)) {
            return false;
        }
        // Invulnerability wins: never consume durability for a hit that was already free.
        // 无敌优先：已经被免掉的伤害不应该再扣耐久。
        if (InvulnerabilityApi.isInvulnerable(hurtEntity)) {
            return false;
        }

        // Window lifetime after a success: by default the window keeps running for its remaining ticks,
        // so several hits inside the same raise-instant window are all parried (Sekiro-like).
        // 成功后的窗口寿命：默认继续存在到自然到期，因此同一次举盾窗口内的多次命中都会被弹反（类似只狼）。
        // Changed 2026-12-10: configurable instead of always closing.
        // 2026-12-10 变更：改为可配置，不再总是立即关闭。
        if (cfg.parryWindowClosesOnSuccess.get()) {
            st.parryWindowOpen = false;
            st.parryWindowClosedTick = now;
            st.parryReadyTick = now;
        }

        ItemStack parryStack = EquipUtil.findParryStack(player);
        // Durability rules (2026-12-10): unbreakable never loses durability; an item without a damage
        // component cannot parry at all (filtered out before the window opens).
        // 耐久规则（2026-12-10）：unbreakable 不掉耐久；没有 damage 组件的物品根本无法弹反（开窗前就被过滤）。
        EquipUtil.payParryCost(parryStack, player);

        // A parried projectile is deflected NOW (based on its incoming velocity) and its velocity is
        // re-applied at the end of the tick, because vanilla deflecting it again would send it back into
        // the player. It also gets a short immunity so a follow-up hit cannot land.
        // 被弹反的投射物**立即**偏转（按来袭速度计算），并在 tick 末重新写回速度：
        // 否则原版会再偏转一次，把箭送回玩家身上。另外给它一段免疫，后续命中不再生效。
        // Added 2026-12-10 / 2026-12-10 新增。
        if (source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile projectile) {
            Vec3 deflected = CounterService.deflect(projectile,
                    cfg.deflectSpeedFactor.get(), cfg.deflectSpreadDegrees.get());
            st.pendingDeflections.put(projectile.getId(), deflected);
            int immunity = cfg.parryProjectileImmunityTicks.get();
            if (immunity > 0) {
                st.parriedProjectiles.put(projectile.getId(), now + immunity);
            }
        } else {
            // Melee counters are applied at the end of the server tick, after vanilla's post-hit work.
            // 近战反制在服务端 tick 末执行，晚于原版自己的受击后续处理。
            st.pendingCounters.add(source);
        }
        StuntApi.emitSuccess((ServerLevel) player.level(), player, StuntKind.PARRY, SOURCE);

        // Parry sound by item class (2026-12-14): shields and the "wooden-like" items in
        // #evasionandparrystunt:shield_sound_parry_items (wooden sword by default) use P1's parry sound
        // (vanilla shield block); every other weapon uses P2's heavy anvil landing sound.
        // 弹反音按物品类别（2026-12-14）：盾牌与 #evasionandparrystunt:shield_sound_parry_items 里的
        // "木头类"物品（默认木剑）用 P1 的 parry 音（原版盾牌格挡）；其它武器用 P2 的铁砧落地音。
        SoundEvent parrySound = (EquipUtil.isShield(parryStack) || parryStack.is(ModTags.SHIELD_SOUND_PARRY_ITEMS))
                ? herobrine34187.evasionstuntcore.registry.ModSounds.PARRY.get()
                : ModSounds.PARRY_WEAPON.get();
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                parrySound, SoundSource.PLAYERS, 1.0F, 1.0F);

        // The weapon swing happens on the key press (see openWindow), not here.
        // 武器的空挥在按下弹反键时（openWindow）播放，这里不再触发。
        // Changed 2026-12-14 / 2026-12-14 变更。

        EvasionAndParryStunt.LOG.debug("[EvasionAndParryStunt] parry success source={} stack='{}' shield={} sound={}",
                source.getMsgId(), parryStack.isEmpty() ? "<none>" : parryStack.getHoverName().getString(),
                EquipUtil.isShield(parryStack), parrySound.getLocation());
        return true;
    }

    /** Reset parry bookkeeping on logout/death. / 离线/死亡时清理弹反记录。 */
    public static void reset(CombatState st) {
        st.clearParry();
        st.parryReadyTick = 0L;
        st.parryWindowClosedTick = Long.MIN_VALUE;
        st.spamPenalty = false;
        st.pendingCounters.clear();
        st.pendingDeflections.clear();
        st.parriedProjectiles.clear();
    }
}

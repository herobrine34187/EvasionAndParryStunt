package herobrine34187.evasionandparrystunt.logic;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import herobrine34187.evasionandparrystunt.config.EpsConfig;
import herobrine34187.evasionandparrystunt.registry.ModEffects;
import herobrine34187.evasionandparrystunt.state.CombatState;
import herobrine34187.evasionandparrystunt.state.ModAttachments;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Counters applied to whoever got parried.
 * 对"被弹反者"施加的反制。
 *
 * <p>Melee mob -&gt; stun (registered effect, no {@code setNoAi}); projectile -&gt; deflect;
 * player melee -&gt; weapon disabled for a short time.
 * <p>近战怪物 -&gt; 眩晕（自注册效果，不用 {@code setNoAi}）；投射物 -&gt; 偏转；
 * 玩家近战 -&gt; 武器短时间禁用。
 *
 * <p>Created 2026-12-10.
 * <p>2026-12-10 创建。
 */
public final class CounterService {
    private CounterService() {
    }

    public static void counter(LivingEntity defender, DamageSource source) {
        EpsConfig cfg = EpsConfig.INSTANCE;
        Entity direct = source.getDirectEntity();
        Entity attacker = source.getEntity();

        // Projectiles are deflected by ParryService itself (immediately, then re-applied at tick end),
        // so they are deliberately NOT handled here.
        // 投射物由 ParryService 自行偏转（立即一次 + tick 末写回），因此这里刻意不处理。
        // Changed 2026-12-10 / 2026-12-10 变更。
        if (direct instanceof Projectile) {
            return;
        }
        if (attacker instanceof ServerPlayer other) {
            disableWeapon(other, cfg.weaponDisableTicks.get());
            return;
        }
        if (attacker instanceof Mob mob) {
            stun(mob, cfg.stunTicks.get());
        }
    }

    /** Stun: a real effect that freezes horizontal motion and stops navigation/AI targeting. / 眩晕：真实效果，冻结水平移动并停止寻路与索敌。 */
    public static void stun(Mob mob, int ticks) {
        mob.addEffect(new MobEffectInstance(ModEffects.STUN, ticks, 0, false, true, true));
        mob.getNavigation().stop();
        mob.setTarget(null);
        EvasionAndParryStunt.LOG.debug("[EvasionAndParryStunt] stun {} for {} ticks", mob.getName().getString(), ticks);
    }

    /**
     * Deflect: reverse the projectile, keep a fraction of the speed and add a random yaw spread.
     * Returns the velocity that was applied, so it can be restored at the end of the tick.
     * 偏转：反向、保留部分速度并附加随机偏航角。返回已写入的速度，便于在 tick 末重新写回。
     */
    public static Vec3 deflect(Projectile projectile, double speedFactor, double spreadDegrees) {
        Vec3 velocity = projectile.getDeltaMovement();
        Vec3 reversed = velocity.reverse().scale(speedFactor);
        double spread = Math.toRadians(spreadDegrees);
        double yaw = (projectile.getRandom().nextDouble() * 2.0D - 1.0D) * spread;
        Vec3 deflected = reversed.yRot((float) yaw);
        projectile.setOwner(null);
        projectile.setDeltaMovement(deflected);
        // hasImpulse makes the server send a motion packet, so clients see the deflection immediately.
        // hasImpulse 会让服务端下发运动包，客户端立刻看到偏转后的方向。
        // Added 2026-12-10 / 2026-12-10 新增。
        projectile.hasImpulse = true;
        // Nudge the projectile out of the victim's hitbox along the new direction: it was struck while
        // overlapping the player, and vanilla's own deflection could leave it inside for another tick.
        // 沿新方向把投射物从受击者碰撞箱里挪出去：命中时它与玩家重叠，原版自己的偏转会把它留在里面一个 tick。
        // Added 2026-12-10 / 2026-12-10 新增.
        double len = deflected.length();
        if (len > 1.0E-6D) {
            projectile.setPos(projectile.position().add(deflected.scale(0.35D / len)));
        }
        EvasionAndParryStunt.LOG.debug("[EvasionAndParryStunt] deflected projectile old={} new={}", velocity, deflected);
        return deflected;
    }

    /** Disable the attacker's weapon for a short while: item cooldown blocks use, Attachment blocks attacks. / 短时禁用攻击者武器：物品冷却阻止使用，attachment 阻止攻击。 */
    public static void disableWeapon(ServerPlayer attacker, int ticks) {
        CombatState st = attacker.getData(ModAttachments.COMBAT_STATE.get());
        long now = attacker.level().getGameTime();
        st.weaponDisabledUntil = Math.max(st.weaponDisabledUntil, now + ticks);
        ItemStack weapon = attacker.getMainHandItem();
        if (!weapon.isEmpty()) {
            attacker.getCooldowns().addCooldown(weapon.getItem(), ticks);
        }
        EvasionAndParryStunt.LOG.debug("[EvasionAndParryStunt] disabled weapon of {} until {}",
                attacker.getGameProfile().getName(), st.weaponDisabledUntil);
    }

    /** True when the player's weapon is currently disabled by a parry counter. / 该玩家的武器是否正被弹反反制禁用。 */
    public static boolean isWeaponDisabled(ServerPlayer player) {
        CombatState st = player.getData(ModAttachments.COMBAT_STATE.get());
        return player.level().getGameTime() < st.weaponDisabledUntil;
    }

    /** Debug helper for the command: describe what a damage source would trigger. / 调试：描述某伤害来源会触发哪种反制。 */
    public static String describe(DamageSource source) {
        Entity direct = source.getDirectEntity();
        Entity attacker = source.getEntity();
        if (direct instanceof Projectile) {
            return "deflect";
        }
        if (attacker instanceof Player) {
            return "disable_weapon";
        }
        if (attacker instanceof Mob) {
            return "stun";
        }
        return "none";
    }

    /** Kept for P3: counters work on any LivingEntity defender. / 为 P3 保留：反制对任意 LivingEntity 防御者成立。 */
    public static void counterFor(LivingEntity defender, DamageSource source) {
        // Generalized 2026-12-14 (round 9): any LivingEntity defender.
        // 2026-12-14 泛化（第 9 轮）：任意 LivingEntity 防御者。
        counter(defender, source);
    }

    /** Helper for commands: current stun ticks of a mob. / 命令辅助：怪物的眩晕剩余刻数。 */
    public static int remainingStun(Mob mob) {
        var instance = mob.getEffect(ModEffects.STUN);
        return instance == null ? 0 : instance.getDuration();
    }
}

package herobrine34187.evasionandparrystunt.registry;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * Stun counter effect: freezes the mob in place without {@code setNoAi} and without touching
 * velocity from a tick event (both are known pitfalls).
 * 眩晕反制效果：让怪物原地定住，既不用 {@code setNoAi}，也不在 tick 事件里改速度（两者都是有坑的做法）。
 *
 * <p>The freeze happens in the effect tick, which is the documented place for periodic entity logic.
 * <p>定身发生在效果 tick 内，这才是周期性实体逻辑应该待的地方。
 *
 * <p>Created 2026-12-10.
 * <p>2026-12-10 创建。
 */
public final class StunEffect extends MobEffect {
    private static final int COLOR = 0x8A8A8A;

    public StunEffect() {
        super(MobEffectCategory.HARMFUL, COLOR);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return true;
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity.level().isClientSide()) {
            return true;
        }
        // Horizontal lock only: vertical motion stays vanilla so the mob can still fall/stay grounded.
        // 只锁水平：竖直方向保持原版，怪物仍能下落/站地。
        Vec3 velocity = entity.getDeltaMovement();
        entity.setDeltaMovement(0.0D, velocity.y, 0.0D);
        if (entity instanceof Mob mob) {
            mob.getNavigation().stop();
            mob.setTarget(null);
        }
        return true;
    }
}

package herobrine34187.evasionandparrystunt.registry;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Effects registered by P2. Only the stun counter is an effect; all derived combat state lives in
 * an attachment because effects can be removed by milk or {@code /effect clear}.
 * P2 注册的效果。只有眩晕反制是效果；其它战斗状态都放在 attachment 中，
 * 因为效果会被牛奶或 {@code /effect clear} 清掉。
 *
 * <p>Created 2026-12-10.
 * <p>2026-12-10 创建。
 */
public final class ModEffects {
    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, EvasionAndParryStunt.MOD_ID);

    public static final DeferredHolder<MobEffect, StunEffect> STUN =
            EFFECTS.register("stun", StunEffect::new);

    private ModEffects() {
    }

    public static void register(IEventBus modBus) {
        EFFECTS.register(modBus);
    }
}

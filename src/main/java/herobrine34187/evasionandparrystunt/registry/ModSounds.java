package herobrine34187.evasionandparrystunt.registry;

import java.util.function.Supplier;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Sound events owned by P2. The shipped {@code assets/evasionandparrystunt/sounds.json} redirects them
 * to vanilla audio, so a resource pack can replace the audio without touching code or data packs.
 * P2 自带的音效事件。{@code assets/evasionandparrystunt/sounds.json} 把它们重定向到原版音频，
 * 因此资源包可以只替换音频，不必改代码或数据包。
 *
 * <p>Changed 2026-12-14 (round 6): roll i-frame start now uses a LOW fall (P1 roll sound), roll end a HIGH
 * fall, dodge ends with a LOW fall — the dodge end sound got its own event.
 * 2026-12-14 变更（第 6 轮）：翻滚无敌帧开头改用"低处摔落"（P1 的 roll 音），翻滚结束改为"高处摔落"，
 * 闪避结束改为"低处摔落"——闪避结束音有了独立事件。
 *
 * <p>Created 2026-12-14.
 * <p>2026-12-14 创建。
 */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, EvasionAndParryStunt.MOD_ID);

    /** Heavy (non-wood, non-shield) weapon parry: default vanilla anvil landing. / 重武器弹反：默认原版铁砧落地。 */
    public static final Supplier<SoundEvent> PARRY_WEAPON = register("parry_weapon");

    /** Roll end (invulnerable frames end): default vanilla high fall. / 翻滚结束（无敌帧结束）：默认原版高处摔落。 */
    public static final Supplier<SoundEvent> ROLL_END = register("roll_end");

    /** Dodge end: default vanilla low fall. / 闪避结束：默认原版低处摔落。 */
    public static final Supplier<SoundEvent> DODGE_END = register("dodge_end");

    private ModSounds() {
    }

    private static Supplier<SoundEvent> register(String path) {
        return SOUND_EVENTS.register(path, () -> SoundEvent.createVariableRangeEvent(EvasionAndParryStunt.rl(path)));
    }

    public static void register(IEventBus modBus) {
        SOUND_EVENTS.register(modBus);
    }
}

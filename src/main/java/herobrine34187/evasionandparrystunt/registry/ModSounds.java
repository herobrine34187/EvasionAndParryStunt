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
 * <p>Deliberately only the sounds P1 does not provide:
 * roll start uses P1's {@code evasionstuntcore:roll} (big-fall thud), dodge start uses
 * {@code evasionstuntcore:dodge} (sweep), and shield/wood parry uses {@code evasionstuntcore:parry}
 * (vanilla shield block). P2 owns the roll/dodge END sound and the heavy-weapon parry sound.
 * 刻意只注册 P1 没有的：翻滚开始用 P1 的 {@code evasionstuntcore:roll}（高处落地闷响），
 * 闪避开始用 {@code evasionstuntcore:dodge}（横扫），木剑/盾弹反用 {@code evasionstuntcore:parry}
 * （原版盾牌格挡）。P2 自己拥有的是翻滚/闪避**结束**音与重武器弹反音。
 *
 * <p>Created 2026-12-14.
 * <p>2026-12-14 创建。
 */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, EvasionAndParryStunt.MOD_ID);

    /** Heavy (non-wood, non-shield) weapon parry: default vanilla anvil landing. / 重武器弹反：默认原版铁砧落地。 */
    public static final Supplier<SoundEvent> PARRY_WEAPON = register("parry_weapon");

    /** End of a roll or of a dodge's i-frames: default vanilla "landed from mid height". / 翻滚/闪避结束：默认原版中高度落地。 */
    public static final Supplier<SoundEvent> ROLL_END = register("roll_end");

    private ModSounds() {
    }

    private static Supplier<SoundEvent> register(String path) {
        return SOUND_EVENTS.register(path, () -> SoundEvent.createVariableRangeEvent(EvasionAndParryStunt.rl(path)));
    }

    public static void register(IEventBus modBus) {
        SOUND_EVENTS.register(modBus);
    }
}

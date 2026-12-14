package herobrine34187.evasionandparrystunt.state;

import java.util.function.Supplier;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Attachment types of P2 (never serialized: a relog must not restore a stale window).
 * P2 的 attachment 类型（一律不序列化：重登不应恢复过期窗口）。
 *
 * <p>Created 2026-12-10.
 * <p>2026-12-10 创建。
 */
public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, EvasionAndParryStunt.MOD_ID);

    public static final Supplier<AttachmentType<CombatState>> COMBAT_STATE = ATTACHMENT_TYPES.register(
            "combat_state", () -> AttachmentType.builder(CombatState::new).build());

    private ModAttachments() {
    }

    public static void register(IEventBus modBus) {
        ATTACHMENT_TYPES.register(modBus);
    }
}

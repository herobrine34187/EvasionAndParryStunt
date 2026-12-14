package herobrine34187.evasionandparrystunt;

import com.mojang.logging.LogUtils;
import herobrine34187.evasionandparrystunt.command.StuntCommands;
import herobrine34187.evasionandparrystunt.config.EpsConfig;
import herobrine34187.evasionandparrystunt.handler.ServerHandlers;
import herobrine34187.evasionandparrystunt.network.ModPayloads;
import herobrine34187.evasionandparrystunt.registry.ModEffects;
import herobrine34187.evasionandparrystunt.registry.ModSounds;
import herobrine34187.evasionandparrystunt.state.ModAttachments;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

/**
 * EvasionAndParryStunt (P2): the gameplay layer on top of EvasionStuntCore (P1).
 * EvasionAndParryStunt（P2）：建立在 EvasionStuntCore（P1）之上的玩法层。
 *
 * <p>P2 owns triggers, state machine, timings, displacement, durability and counters; all i-frames
 * and all visual feedback are delegated to P1 ({@code InvulnerabilityApi} / {@code StuntApi}).
 * <p>P2 只负责触发、状态机、时长、位移、耐久与反制；所有无敌帧与视觉反馈都交给 P1
 * （{@code InvulnerabilityApi} / {@code StuntApi}）。
 *
 * <p>Created 2026-12-10: skeleton with roll, hit-converted dodge and parry.
 * <p>2026-12-10 创建：含翻滚、受击转化的闪避、弹反的骨架。
 */
@Mod(EvasionAndParryStunt.MOD_ID)
public final class EvasionAndParryStunt {
    public static final String MOD_ID = "evasionandparrystunt";
    public static final Logger LOG = LogUtils.getLogger();

    public EvasionAndParryStunt(IEventBus modBus, ModContainer container) {
        ModAttachments.register(modBus);
        ModEffects.register(modBus);
        // Sound events (P2 owns the roll/dodge end sound + the heavy weapon parry sound).
        // 音效事件（P2 拥有翻滚/闪避结束音与重武器弹反音）。
        // Added 2026-12-14 / 2026-12-14 新增。
        ModSounds.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, EpsConfig.SPEC);

        modBus.addListener(ModPayloads::register);

        // Damage runs last and must see events already cancelled by P1's i-frames.
        // 伤害处理放在最后，且必须能看到已被 P1 无敌帧取消的事件。
        // Changed 2026-12-10: explicit priority + receiveCanceled instead of a plain method reference.
        // 2026-12-10 变更：使用显式优先级与"接收已取消事件"，而不是普通方法引用。
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, true, ServerHandlers::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(ServerHandlers::onServerTickEnd);
        NeoForge.EVENT_BUS.addListener(ServerHandlers::onPlayerTick);
        // Non-player actors (AI entities) are driven through the entity tick event, and cleaned up on death.
        // 非玩家行动者（AI 实体）通过实体 tick 事件驱动，并在死亡时清理。
        // Added 2026-12-14 (round 9) / 2026-12-14 新增（第 9 轮）。
        NeoForge.EVENT_BUS.addListener(ServerHandlers::onEntityTickPre);
        NeoForge.EVENT_BUS.addListener(ServerHandlers::onLivingDeath);
        NeoForge.EVENT_BUS.addListener(ServerHandlers::onUseItemStart);
        // Removed 2026-12-14 (round 6): the roll-to-dodge conversion no longer listens to P1's cancelled-damage
        // fact event; the judgment frames are vulnerable frames where P2 itself handles damage from other living entities.
        // 2026-12-14 移除（第 6 轮）：翻滚转闪避不再监听 P1 的"伤害被取消"事实事件；判定帧是受击帧，
        // 由 P2 自己处理来自其他活体的伤害。
        NeoForge.EVENT_BUS.addListener(ServerHandlers::onAttackEntity);
        NeoForge.EVENT_BUS.addListener(ServerHandlers::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(ServerHandlers::onPlayerClone);
        NeoForge.EVENT_BUS.addListener(StuntCommands::register);

        // Client wiring; the client classes are only resolved when this branch runs on a physical client.
        // 客户端接线；只有物理客户端才会执行该分支并解析客户端类。
        // Added 2026-12-10 / 2026-12-10 新增。
        if (FMLEnvironment.dist == Dist.CLIENT) {
            herobrine34187.evasionandparrystunt.client.ClientSetup.init(modBus);
        }

        LOG.info("[EvasionAndParryStunt] loaded (mod id '{}'), requires evasionstuntcore", MOD_ID);
    }

    /** Namespaced id inside this mod. / 本模组命名空间下的 id。 */
    public static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}

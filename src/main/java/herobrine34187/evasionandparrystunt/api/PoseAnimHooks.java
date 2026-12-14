package herobrine34187.evasionandparrystunt.api;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Registry that fans pose-animation events out to the installed hooks.
 * 把姿态动画事件分发给已注册钩子的注册表。
 *
 * <p>A hook must never be able to break gameplay: every call is guarded by try/catch.
 * <p>钩子绝不能破坏玩法：每次调用都用 try/catch 兜底。
 *
 * <p>Changed 2026-12-14 (round 9): hooks take {@link LivingEntity} instead of {@link net.minecraft.world.entity.player.Player}.
 * <p>2026-12-14 变更（第 9 轮）：钩子参数由 Player 改为 LivingEntity。
 *
 * <p>Created 2026-12-10.
 * <p>2026-12-10 创建。
 */
public final class PoseAnimHooks {
    private static final Logger LOG = LogUtils.getLogger();
    private static final List<PoseAnimationHook> HOOKS = new CopyOnWriteArrayList<>();

    private PoseAnimHooks() {
    }

    public static void register(PoseAnimationHook hook) {
        if (hook != null) {
            HOOKS.add(hook);
            EvasionAndParryStunt.LOG.info("[EvasionAndParryStunt] pose animation hook registered: {}",
                    hook.getClass().getName());
        }
    }

    public static void fireRollStart(LivingEntity actor, Vec3 dir, int durationTicks) {
        for (PoseAnimationHook hook : HOOKS) {
            try {
                hook.onRollStart(actor, dir, durationTicks);
            } catch (Throwable t) {
                LOG.error("[EvasionAndParryStunt] pose hook onRollStart threw", t);
            }
        }
    }

    public static void fireRollTick(LivingEntity actor, int elapsedTicks, int durationTicks) {
        for (PoseAnimationHook hook : HOOKS) {
            try {
                hook.onRollTick(actor, elapsedTicks, durationTicks);
            } catch (Throwable t) {
                LOG.error("[EvasionAndParryStunt] pose hook onRollTick threw", t);
            }
        }
    }

    public static void fireDodgeConverted(LivingEntity actor, Vec3 dir, int durationTicks) {
        for (PoseAnimationHook hook : HOOKS) {
            try {
                hook.onDodgeConverted(actor, dir, durationTicks);
            } catch (Throwable t) {
                LOG.error("[EvasionAndParryStunt] pose hook onDodgeConverted threw", t);
            }
        }
    }

    public static void fireActionEnd(LivingEntity actor) {
        for (PoseAnimationHook hook : HOOKS) {
            try {
                hook.onActionEnd(actor);
            } catch (Throwable t) {
                LOG.error("[EvasionAndParryStunt] pose hook onActionEnd threw", t);
            }
        }
    }
}

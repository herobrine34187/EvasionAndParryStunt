package herobrine34187.evasionandparrystunt.command;

import java.util.Locale;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import herobrine34187.evasionandparrystunt.api.CombatApi;
import herobrine34187.evasionandparrystunt.config.EpsConfig;
import herobrine34187.evasionandparrystunt.logic.EquipUtil;
import herobrine34187.evasionandparrystunt.logic.ParryService;
import herobrine34187.evasionandparrystunt.logic.RollCurve;
import herobrine34187.evasionandparrystunt.logic.RollService;
import herobrine34187.evasionandparrystunt.state.CombatState;
import herobrine34187.evasionandparrystunt.state.ModAttachments;
import herobrine34187.evasionstuntcore.api.InvulnerabilityApi;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Debug/QA commands: {@code /evasionandparrystunt roll|parry|state|config|curve}.
 * 调试/验收命令：{@code /evasionandparrystunt roll|parry|state|config|curve}。
 *
 * <p>The roll command uses the look direction: it exists to exercise the state machine without
 * fighting with the input layer.
 * <p>roll 命令用视线方向：它的用途是绕过输入层直接驱动状态机。
 *
 * <p>Created 2026-12-10; {@code config} added 2026-12-10 so every timing knob can be read back in game.
 * <p>2026-12-10 创建；同日新增 {@code config}，可在游戏内核对所有时间参数。
 * <p>Changed 2026-12-14 (round 6): roll/dodge printed values follow the judgment/invuln + curve layout;
 * {@code curve} takes a pre-action horizontal speed instead of initial/end speeds.
 * <p>2026-12-14 变更（第 6 轮）：roll/dodge 打印改为判定帧/无敌帧 + 曲线的布局；
 * {@code curve} 改为接受动作前水平速度。
 */
public final class StuntCommands {
    private StuntCommands() {
    }

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("evasionandparrystunt")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("roll")
                        .executes(ctx -> roll(ctx.getSource(), null, false))
                        .then(Commands.literal("dodge").executes(ctx -> roll(ctx.getSource(), null, true)))
                        .then(Commands.argument("target", EntityArgument.entity())
                                .executes(ctx -> roll(ctx.getSource(), EntityArgument.getEntity(ctx, "target"), false))
                                .then(Commands.literal("dodge").executes(ctx ->
                                        roll(ctx.getSource(), EntityArgument.getEntity(ctx, "target"), true)))))
                .then(Commands.literal("parry")
                        .executes(ctx -> parry(ctx.getSource(), null))
                        .then(Commands.argument("target", EntityArgument.entity())
                                .executes(ctx -> parry(ctx.getSource(), EntityArgument.getEntity(ctx, "target")))))
                .then(Commands.literal("state")
                        .executes(ctx -> state(ctx.getSource(), null))
                        .then(Commands.argument("target", EntityArgument.entity())
                                .executes(ctx -> state(ctx.getSource(), EntityArgument.getEntity(ctx, "target")))))
                .then(Commands.literal("config")
                        .executes(ctx -> config(ctx.getSource())))
                .then(Commands.literal("curve")
                        .executes(ctx -> curve(ctx.getSource(), 0.2D))
                        .then(Commands.argument("preSpeed", DoubleArgumentType.doubleArg(0.0D, 2.0D))
                                .executes(ctx -> curve(ctx.getSource(), DoubleArgumentType.getDouble(ctx, "preSpeed"))))));
    }

    /** Force a roll, optionally converting it into the dodge form immediately. Target may be any entity. / 强制翻滚，可选择立即转成闪避形态。目标可以是任意实体。 */
    private static int roll(CommandSourceStack source, net.minecraft.world.entity.Entity target, boolean asDodge) {
        net.minecraft.world.entity.LivingEntity player;
        if (target == null) {
            try {
                player = source.getPlayerOrException();
            } catch (CommandSyntaxException ex) {
                source.sendFailure(Component.literal("roll needs a player (or run it with a target)"));
                return 0;
            }
        } else if (target instanceof net.minecraft.world.entity.LivingEntity living) {
            player = living;
        } else {
            source.sendFailure(Component.literal("roll target must be a living entity"));
            return 0;
        }
        // Use the VIEW vector (head look), not getLookAngle(): the latter uses the body yaw for mobs, which is
        // the torso facing rather than where the entity is actually looking (user report 2026-12-14).
        // 用"视线方向"（头部朝向 getViewVector），而不是 getLookAngle()：后者对生物用的是躯干 yaw，
        // 即躯干正面而不是真正看向的方向（用户 2026-12-14 反馈）。
        // Changed 2026-12-14 (round 10) / 2026-12-14 变更（第 10 轮）。
        var dir = player.getViewVector(1.0F);
        boolean started = RollService.requestRoll(player, dir, player.getViewYRot(1.0F));
        if (!started) {
            source.sendFailure(Component.literal("roll refused (cooldown / already rolling / disabled)"));
            return 0;
        }
        boolean converted = false;
        if (asDodge) {
            converted = RollService.convertToDodge(player);
        }
        final boolean done = converted;
        source.sendSuccess(() -> Component.literal("roll started" + (asDodge ? (done ? " + converted to dodge" : " (dodge conversion refused)") : "")
                + " dir=" + dir), false);
        return 1;
    }

    /** Resolve a command target: the executing player when target is null, otherwise a living entity. / 解析命令目标：无目标时取执行玩家，否则要求是活体。 */
    private static net.minecraft.world.entity.LivingEntity resolveActor(CommandSourceStack source,
                                                                       net.minecraft.world.entity.Entity target,
                                                                       String commandName) throws CommandSyntaxException {
        if (target == null) {
            return source.getPlayerOrException();
        }
        if (target instanceof net.minecraft.world.entity.LivingEntity living) {
            return living;
        }
        source.sendFailure(Component.literal(commandName + " target must be a living entity"));
        return null;
    }

    /**
     * Force-open a parry window (still requires a parry-capable item). Target may be any entity (generalized
     * 2026-12-14 round 11 so maids and other mobs can parry without any AI changes).
     * 强制开启弹反窗口（仍需可用弹反装备）。目标可以是任意实体（2026-12-14 第 11 轮泛化，女仆等生物无需 AI 改动即可弹反）。
     * Changed 2026-12-14 (round 11) / 2026-12-14 变更（第 11 轮）。
     */
    private static int parry(CommandSourceStack source, net.minecraft.world.entity.Entity target) {
        try {
            net.minecraft.world.entity.LivingEntity actor = resolveActor(source, target, "parry");
            if (actor == null) {
                return 0;
            }
            EquipUtil.logParryEquipment(actor);
            boolean ok = ParryService.openWindow(actor);
            source.sendSuccess(() -> Component.literal(ok
                    ? "parry window opened"
                    : "parry window refused (equipment / cooldown / already open)"), false);
            return ok ? 1 : 0;
        } catch (CommandSyntaxException ex) {
            source.sendFailure(Component.literal("parry needs a player"));
            return 0;
        }
    }

    /** Print the full combat state of the executing player (or of the target entity). / 打印执行者（或目标实体）的完整战斗状态。 */
    private static int state(CommandSourceStack source, net.minecraft.world.entity.Entity target) {
        try {
            net.minecraft.world.entity.LivingEntity player = resolveActor(source, target, "state");
            if (player == null) {
                return 0;
            }
            CombatState st = player.getData(ModAttachments.COMBAT_STATE.get());
            long now = player.level().getGameTime();
            source.sendSuccess(() -> Component.literal("tick=" + now
                    + " rolling=" + st.rolling + " dodging=" + st.dodging
                    + " invulnPhase=" + st.invulnPhase
                    + " judgmentEnd=" + st.judgmentEndTick
                    + " actionEnd=" + st.actionEndTick + " rollReady=" + st.rollReadyTick), false);
            source.sendSuccess(() -> Component.literal("startY=" + st.startY
                    + " stepHeightRaised=" + st.stepHeightRaised
                    + " parryOpen=" + st.parryWindowOpen
                    + " parryEnd=" + st.parryWindowEndTick + " parryReady=" + st.parryReadyTick
                    + " spam=" + st.spamPenalty), false);
            source.sendSuccess(() -> Component.literal("invuln=" + InvulnerabilityApi.isInvulnerable(player)
                    + " remaining=" + InvulnerabilityApi.remainingTicks(player)
                    + " actionActive=" + CombatApi.isActionActive(player)
                    + " pendingCounters=" + st.pendingCounters.size()
                    + " parriedProjectiles=" + st.parriedProjectiles.size()), false);
            return 1;
        } catch (CommandSyntaxException ex) {
            source.sendFailure(Component.literal("state needs a player"));
            return 0;
        }
    }

    /**
     * Print every effective timing/speed value, so a config edit can be verified in game.
     * 打印所有生效的时间/速度参数，便于在游戏内核对配置修改。
     *
     * <p>Added 2026-12-10; updated 2026-12-14 (round 6).
     * <p>2026-12-10 新增；2026-12-14 更新（第 6 轮）。
     */
    private static int config(CommandSourceStack source) {
        EpsConfig cfg = EpsConfig.INSTANCE;
        source.sendSuccess(() -> Component.literal("roll: judgment=" + cfg.rollJudgmentTicks.get()
                + " invuln=" + cfg.rollInvulnTicks.get()
                + " cooldown=" + cfg.rollCooldownTicks.get()
                + " extraSpeed=" + cfg.rollExtraSpeed.get()), false);
        source.sendSuccess(() -> Component.literal("dodge: duration=" + cfg.dodgeDurationTicks.get()
                + " extraSpeed=" + cfg.dodgeExtraSpeed.get()
                + " cooldown=" + cfg.dodgeCooldownTicks.get()), false);
        source.sendSuccess(() -> Component.literal("ramp: deltaT=" + cfg.rampDeltaT.get()
                + " deltaK=" + cfg.rampDeltaK.get() + " (blocks/s^2, per tick=" + (cfg.rampDeltaK.get() / 400.0D) + ")"),
                false);
        source.sendSuccess(() -> Component.literal("parry: window=" + cfg.parryWindowTicks.get()
                + " cooldown=" + cfg.parryCooldownTicks.get()
                + " spamWindow=" + cfg.parrySpamWindowTicks.get()
                + " penalizedWindow=" + cfg.parryPenalizedWindowTicks.get()
                + " durability=" + cfg.parryDurabilityCost.get()
                + " projectileImmunity=" + cfg.parryProjectileImmunityTicks.get()), false);
        source.sendSuccess(() -> Component.literal("counters: stun=" + cfg.stunTicks.get()
                + " weaponDisable=" + cfg.weaponDisableTicks.get()
                + " deflectFactor=" + cfg.deflectSpeedFactor.get()
                + " deflectSpread=" + cfg.deflectSpreadDegrees.get()), false);
        source.sendSuccess(() -> Component.literal("input: mode=" + cfg.rollConflictMode.get()
                + " doubleTapWindow=" + cfg.doubleTapWindowTicks.get()), false);
        return 1;
    }

    /**
     * Print the roll and dodge speed curves for a given horizontal speed before the action (blocks/tick).
     * 打印给定动作前水平速度（格/tick）下的翻滚与闪避速度曲线。
     */
    private static int curve(CommandSourceStack source, double preSpeed) {
        EpsConfig cfg = EpsConfig.INSTANCE;
        printCurve(source, "roll", cfg.rollInvulnTicks.get(), cfg.rollExtraSpeed.get(), preSpeed);
        printCurve(source, "dodge", cfg.dodgeDurationTicks.get(), cfg.dodgeExtraSpeed.get(), preSpeed);
        return 1;
    }

    private static void printCurve(CommandSourceStack source, String name, int ticks, double extra, double preSpeed) {
        float[] steps = RollCurve.linearDecaySpeeds(preSpeed + extra, preSpeed, ticks);
        double sum = 0.0D;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < steps.length; i++) {
            sum += steps[i];
            if (i < 8 || i >= steps.length - 2) {
                sb.append(String.format(Locale.ROOT, "t%d=%.3f ", i + 1, steps[i]));
            } else if (i == 8) {
                sb.append("... ");
            }
        }
        double total = sum;
        source.sendSuccess(() -> Component.literal(name + " curve ticks=" + ticks
                + " preSpeed=" + preSpeed + " extra=" + extra
                + " total=" + String.format(Locale.ROOT, "%.3f", total)), false);
        source.sendSuccess(() -> Component.literal(sb.toString().trim()), false);
    }
}

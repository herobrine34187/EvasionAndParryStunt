package herobrine34187.evasionandparrystunt.command;

import java.util.Locale;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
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
                        .then(Commands.argument("target", EntityArgument.player())
                                .executes(ctx -> roll(ctx.getSource(), EntityArgument.getPlayer(ctx, "target"), false))
                                .then(Commands.literal("dodge").executes(ctx ->
                                        roll(ctx.getSource(), EntityArgument.getPlayer(ctx, "target"), true)))))
                .then(Commands.literal("parry")
                        .executes(ctx -> parry(ctx.getSource())))
                .then(Commands.literal("state")
                        .executes(ctx -> state(ctx.getSource())))
                .then(Commands.literal("config")
                        .executes(ctx -> config(ctx.getSource())))
                .then(Commands.literal("curve")
                        .executes(ctx -> curve(ctx.getSource(),
                                EpsConfig.INSTANCE.dodgeDurationTicks.get(),
                                EpsConfig.INSTANCE.dodgeInitialSpeed.get(),
                                EpsConfig.INSTANCE.dodgeEndSpeed.get()))
                        .then(Commands.argument("ticks", IntegerArgumentType.integer(1, 100))
                                .executes(ctx -> curve(ctx.getSource(),
                                        IntegerArgumentType.getInteger(ctx, "ticks"),
                                        EpsConfig.INSTANCE.dodgeInitialSpeed.get(),
                                        EpsConfig.INSTANCE.dodgeEndSpeed.get()))
                                .then(Commands.argument("initialSpeed", DoubleArgumentType.doubleArg(0.05D, 2.0D))
                                        .executes(ctx -> curve(ctx.getSource(),
                                                IntegerArgumentType.getInteger(ctx, "ticks"),
                                                DoubleArgumentType.getDouble(ctx, "initialSpeed"),
                                                EpsConfig.INSTANCE.dodgeEndSpeed.get()))
                                        .then(Commands.argument("endSpeed", DoubleArgumentType.doubleArg(0.0D, 2.0D))
                                                .executes(ctx -> curve(ctx.getSource(),
                                                        IntegerArgumentType.getInteger(ctx, "ticks"),
                                                        DoubleArgumentType.getDouble(ctx, "initialSpeed"),
                                                        DoubleArgumentType.getDouble(ctx, "endSpeed"))))))));
    }

    /** Force a roll, optionally converting it into the dodge form immediately. / 强制翻滚，可选择立即转成闪避形态。 */
    private static int roll(CommandSourceStack source, ServerPlayer target, boolean asDodge) {
        ServerPlayer player = target;
        if (player == null) {
            try {
                player = source.getPlayerOrException();
            } catch (CommandSyntaxException ex) {
                source.sendFailure(Component.literal("roll needs a player (or run it with a target)"));
                return 0;
            }
        }
        var dir = player.getLookAngle();
        boolean started = RollService.requestRoll(player, dir, 0);
        if (!started) {
            source.sendFailure(Component.literal("roll refused (cooldown / already rolling / disabled)"));
            return 0;
        }
        if (asDodge) {
            RollService.convertToDodge(player);
        }
        source.sendSuccess(() -> Component.literal("roll started" + (asDodge ? " + converted to dodge" : "")
                + " dir=" + dir), false);
        return 1;
    }

    /** Force-open a parry window (still requires a parry-capable item). / 强制开启弹反窗口（仍需可用弹反装备）。 */
    private static int parry(CommandSourceStack source) {
        try {
            ServerPlayer player = source.getPlayerOrException();
            EquipUtil.logParryEquipment(player);
            boolean ok = ParryService.openWindow(player);
            source.sendSuccess(() -> Component.literal(ok
                    ? "parry window opened"
                    : "parry window refused (equipment / cooldown / already open)"), false);
            return ok ? 1 : 0;
        } catch (CommandSyntaxException ex) {
            source.sendFailure(Component.literal("parry needs a player"));
            return 0;
        }
    }

    /** Print the full combat state of the executing player. / 打印执行者的完整战斗状态。 */
    private static int state(CommandSourceStack source) {
        try {
            ServerPlayer player = source.getPlayerOrException();
            CombatState st = player.getData(ModAttachments.COMBAT_STATE.get());
            long now = player.level().getGameTime();
            source.sendSuccess(() -> Component.literal("tick=" + now
                    + " rolling=" + st.rolling + " dodging=" + st.dodging
                    + " actionEnd=" + st.actionEndTick + " rollReady=" + st.rollReadyTick), false);
            source.sendSuccess(() -> Component.literal("parryOpen=" + st.parryWindowOpen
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
     * <p>Added 2026-12-10.
     * <p>2026-12-10 新增。
     */
    private static int config(CommandSourceStack source) {
        EpsConfig cfg = EpsConfig.INSTANCE;
        source.sendSuccess(() -> Component.literal("roll: duration=" + cfg.rollDurationTicks.get()
                + " invuln=" + cfg.rollInvulnTicks.get()
                + " cooldown=" + cfg.rollCooldownTicks.get()
                + " distance=" + cfg.rollTotalDistance.get()
                + " displaceInAir=" + cfg.rollDisplaceInAir.get()), false);
        source.sendSuccess(() -> Component.literal("dodge: convertWindow=" + cfg.dodgeConvertWindowTicks.get()
                + " duration=" + cfg.dodgeDurationTicks.get()
                + " v0=" + cfg.dodgeInitialSpeed.get()
                + " vEnd=" + cfg.dodgeEndSpeed.get()
                + " maxTotal=" + cfg.dodgeMaxTotalDistance.get()
                + " cooldown=" + cfg.dodgeCooldownTicks.get()), false);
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
     * Print the computed dodge speed curve: v(t) for every tick plus the resulting total distance.
     * 打印计算出的闪避速度曲线：逐 tick 的 v(t) 以及由此得到的总位移。
     */
    private static int curve(CommandSourceStack source, int ticks, double initialSpeed, double endSpeed) {
        double maxTotal = EpsConfig.INSTANCE.dodgeMaxTotalDistance.get();
        float[] steps = RollCurve.linearDecaySpeeds(initialSpeed, endSpeed, ticks, maxTotal);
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
        double uncapped = RollCurve.linearDecayTotal(initialSpeed, endSpeed, ticks);
        source.sendSuccess(() -> Component.literal("dodge speed curve ticks=" + ticks
                + " v0=" + initialSpeed + " vEnd=" + endSpeed
                + " total=" + String.format(Locale.ROOT, "%.3f", total)
                + " (uncapped " + String.format(Locale.ROOT, "%.3f", uncapped)
                + ", cap " + maxTotal + ")"), false);
        source.sendSuccess(() -> Component.literal(sb.toString().trim()), false);
        return 1;
    }
}

package herobrine34187.evasionandparrystunt.config;

import java.util.List;

import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

/**
 * TOML config: every gameplay number of P2 (P1 owns only switches and limits).
 * TOML 配置：P2 的全部玩法数值（P1 只管开关与上限）。
 *
 * <p>Created 2026-12-10; reworked 2026-12-14 (round 6): roll = judgment frames + invulnerable frames with a
 * player-speed-relative curve, dodge = the same curve + 0.8, ramp slowdown parameters added, role of the
 * "first press" window removed.
 * <p>2026-12-10 创建；2026-12-14 重做（第 6 轮）：翻滚=判定帧+无敌帧并使用相对玩家速度的曲线，
 * 闪避=同样的曲线 +0.8，新增坡道减速参数，移除"首按窗口"语义。
 */
public final class EpsConfig {
    public static final ModConfigSpec SPEC;
    public static final EpsConfig INSTANCE;

    static {
        Pair<EpsConfig, ModConfigSpec> pair = new ModConfigSpec.Builder().configure(EpsConfig::new);
        INSTANCE = pair.getLeft();
        SPEC = pair.getRight();
    }

    // ---- roll ----
    public final ModConfigSpec.BooleanValue rollEnabled;
    public final ModConfigSpec.IntValue rollJudgmentTicks;
    public final ModConfigSpec.IntValue rollInvulnTicks;
    public final ModConfigSpec.IntValue rollCooldownTicks;
    public final ModConfigSpec.DoubleValue rollExtraSpeed;

    // ---- hit-converted dodge ----
    public final ModConfigSpec.BooleanValue dodgeEnabled;
    public final ModConfigSpec.IntValue dodgeDurationTicks;
    public final ModConfigSpec.DoubleValue dodgeExtraSpeed;
    public final ModConfigSpec.IntValue dodgeCooldownTicks;

    // ---- ramp slope adjustment ----
    public final ModConfigSpec.IntValue rampDeltaT;
    public final ModConfigSpec.DoubleValue rampDeltaK;

    // ---- parry ----
    public final ModConfigSpec.BooleanValue parryEnabled;
    public final ModConfigSpec.IntValue parryWindowTicks;
    public final ModConfigSpec.BooleanValue parryWindowClosesOnSuccess;
    public final ModConfigSpec.IntValue parryCooldownTicks;
    public final ModConfigSpec.IntValue parrySpamWindowTicks;
    public final ModConfigSpec.IntValue parryPenalizedWindowTicks;
    public final ModConfigSpec.IntValue parryDurabilityCost;
    public final ModConfigSpec.IntValue parryProjectileImmunityTicks;

    // ---- parry weapons (tag whitelist / blacklist) ----
    public final ModConfigSpec.ConfigValue<List<? extends String>> parryWeaponAllowAny;
    public final ModConfigSpec.ConfigValue<List<? extends String>> parryWeaponAllowAll;
    public final ModConfigSpec.ConfigValue<List<? extends String>> parryWeaponDeny;

    // ---- parry counters ----
    public final ModConfigSpec.IntValue stunTicks;
    public final ModConfigSpec.IntValue weaponDisableTicks;
    public final ModConfigSpec.DoubleValue deflectSpeedFactor;
    public final ModConfigSpec.DoubleValue deflectSpreadDegrees;

    // ---- input ----
    public final ModConfigSpec.ConfigValue<String> rollConflictMode;
    public final ModConfigSpec.IntValue doubleTapWindowTicks;

    private EpsConfig(ModConfigSpec.Builder b) {
        b.comment("Roll (dodge roll) numbers.")
                .comment("翻滚（闪避翻滚）数值。")
                .push("roll");
        rollEnabled = b.comment("Enable the roll action.")
                .comment("是否启用翻滚。")
                .define("enabled", true);
        // Reworked 2026-12-14 (round 6): a roll is now 10 judgment frames + 12 invulnerable frames,
        // and the displacement is a speed curve relative to the player's own speed instead of a fixed distance.
        // 2026-12-14 重做（第 6 轮）：翻滚改为 10 判定帧 + 12 无敌帧，位移改为相对玩家自身速度的曲线，不再固定距离。
        rollJudgmentTicks = b.comment("Judgment frames at the start of a roll: the player's velocity is untouched,",
                        "there is no animation; damage from another living entity converts the roll into a dodge.")
                .comment("翻滚开头的判定帧：不干预玩家速度、无动画；受到其他活体伤害会转为闪避。")
                // Changed 2026-12-14 (round 7): default judgment frames 10 -> 4 (user: better feel in play).
                // 2026-12-14 变更（第 7 轮）：判定帧默认 10 -> 4（用户实测手感更好）。
                .defineInRange("judgment_ticks", 4, 1, 100);
        rollInvulnTicks = b.comment("Invulnerable frames after the judgment frames: roll animation, movement curve and i-frames.")
                .comment("判定帧之后的无敌帧：翻滚动画、速度曲线与无敌都在这一段。")
                .defineInRange("invuln_ticks", 12, 1, 100);
        rollCooldownTicks = b.comment("Cooldown counted from the END of the action.")
                .comment("冷却，从动作结束起算。")
                .defineInRange("cooldown_ticks", 10, 0, 400);
        rollExtraSpeed = b.comment("Roll speed curve: first invulnerable tick = (player horizontal speed at judgment end + extra_speed),",
                        "linear decay back to that speed over the invulnerable frames.")
                .comment("翻滚速度曲线：无敌帧第一 tick = 判定帧结束时玩家水平速度 + extra_speed，之后线性衰减回该速度。")
                .defineInRange("extra_speed", 0.25D, 0.0D, 8.0D);
        b.pop();

        b.comment("Dodge converted from a roll when hit during the judgment frames.")
                .comment("翻滚判定帧内受击转化出的闪避。")
                .push("dodge");
        dodgeEnabled = b.comment("Enable the hit-converted dodge.")
                .comment("是否启用受击转化闪避。")
                .define("enabled", true);
        dodgeDurationTicks = b.comment("Dodge action length in ticks (all of it is invulnerable).")
                .comment("闪避动作时长（tick），全程无敌。")
                .defineInRange("duration_ticks", 16, 1, 100);
        dodgeExtraSpeed = b.comment("Dodge speed curve: first tick = (player horizontal speed before trigger + extra_speed),",
                        "linear decay back to that speed over the dodge; no total-distance cap.")
                .comment("闪避速度曲线：第一 tick = 触发前玩家水平速度 + extra_speed，之后线性衰减回该速度；无总位移软上限。")
                .defineInRange("extra_speed", 0.8D, 0.0D, 8.0D);
        dodgeCooldownTicks = b.comment("Shortened cooldown after a converted dodge.")
                .comment("转化闪避后的缩短冷却。")
                .defineInRange("cooldown_ticks", 4, 0, 400);
        b.pop();

        // Added 2026-12-14 (round 6): ramp slowdown. While the action runs (judgment frames included), the
        // collision-box bottom Y is compared with the value at the judgment start; a rise > 0.5 makes the
        // speed slope steeper (slope - deltaK), a drop < -0.5 makes it flatter (slope + deltaK) for deltaT ticks.
        // 2026-12-14 新增（第 6 轮）：坡道减速。动作期间（含判定帧）拿碰撞箱底 Y 与判定帧开始时的值比较；
        // 上升 >0.5 让斜率更陡（斜率 - deltaK），下降 < -0.5 让斜率更缓（斜率 + deltaK），持续 deltaT 个 tick。
        b.comment("Ramp slowdown parameters.")
                .comment("坡道减速参数。")
                .push("ramp");
        rampDeltaT = b.comment("How many ticks the adjusted slope lasts (the trigger tick counts). Default 5.")
                .comment("斜率修正持续的刻数（触发那一 tick 计入）。默认 5。")
                .defineInRange("delta_t", 5, 1, 12);
        rampDeltaK = b.comment("Slope adjustment magnitude, unit blocks/second^2.",
                        "Up: slope - deltaK; down: slope + deltaK. Default 10 = 0.025 blocks/tick^2.",
                        "Stored in blocks/second^2 because 10 blocks/tick^2 would zero the speed in one tick.")
                .comment("斜率修正量，单位 格/秒²。",
                        "上升：斜率 - deltaK；下降：斜率 + deltaK。默认 10 = 0.025 格/tick²。",
                        "用 格/秒² 存储：若按 格/tick² 解释，10 会让速度在一 tick 内归零。")
                .defineInRange("delta_k", 10.0D, 0.0D, 10000.0D);
        b.pop();

        b.comment("Parry numbers.")
                .comment("弹反数值。")
                .push("parry");
        parryEnabled = b.comment("Enable the parry action.")
                .comment("是否启用弹反。")
                .define("enabled", true);
        parryWindowTicks = b.comment("Parry window length in ticks, counted from the instant the shield is raised.")
                .comment("弹反窗口时长（tick），从举盾那一刻开始计。")
                .defineInRange("window_ticks", 8, 1, 100);
        // Removed 2026-12-10: the HOLD window mode was rejected by the user (parry is a raise-instant action).
        // 2026-12-10 移除：用户否掉了 HOLD 窗口模式（弹反是"举盾瞬间"的动作）。
        parryWindowClosesOnSuccess = b.comment("Close the window as soon as one hit is parried.",
                        "false (default) keeps the window open for its remaining ticks, so several hits",
                        "inside the same raise-instant window are all parried (Sekiro-like).")
                .comment("弹反成功一次后是否立即关闭窗口。",
                        "false（默认）让窗口继续存在到自然到期，因此同一次举盾窗口内的多次命中都会被弹反（类似只狼）。")
                .define("window_closes_on_success", false);
        parryCooldownTicks = b.comment("Cooldown after a window expires on its own (a successful parry has no cooldown).")
                .comment("窗口自然到期后的冷却（弹反成功不进冷却）。")
                .defineInRange("cooldown_ticks", 4, 0, 400);
        parrySpamWindowTicks = b.comment("Pressing parry again within this many ticks after the window closed is spam.")
                .comment("窗口关闭后该刻数内再按弹反键视为乱按。")
                .defineInRange("spam_window_ticks", 4, 1, 40);
        parryPenalizedWindowTicks = b.comment("Window length of the punished parry.")
                .comment("受惩罚时下一次窗口的时长。")
                .defineInRange("penalized_window_ticks", 4, 1, 100);
        parryDurabilityCost = b.comment("Durability removed from the item that parried.")
                .comment("实际触发弹反的装备扣除的耐久。")
                .defineInRange("durability_cost", 2, 0, 100);
        // Added 2026-12-10: a parried projectile must not be able to hurt the parrying player again.
        // 2026-12-10 新增：被弹反的投射物不得再次伤害弹反者。
        parryProjectileImmunityTicks = b.comment("A projectile parried by this player cannot hurt them for this many ticks.",
                        "Vanilla still runs its own deflection after the damage event, so the arrow can end up",
                        "inside the player again; this immunity stops the follow-up hit.")
                .comment("被弹反的投射物在该刻数内无法再伤害弹反者。",
                        "原版在伤害事件之后还会自己偏转一次，箭可能又落在玩家身上；本免疫阻止后续命中。")
                .defineInRange("projectile_immunity_ticks", 20, 0, 200);
        b.pop();

        // Added 2026-12-10: tag based whitelist / blacklist for non-shield parry weapons.
        // 2026-12-10 新增：非盾牌弹反武器的标签黑白名单。
        b.comment("Tag rules that decide which non-shield items may parry (main hand only).",
                        "allow_any: the item needs ANY of these item tags (OR).",
                        "allow_all: the item needs ALL of these item tags (AND); empty list disables this route.",
                        "deny: the item is refused when it has ANY of these tags (wins over allow).",
                        "The data tag #evasionandparrystunt:parry_weapons always counts as an allow_any entry.")
                .comment("决定哪些非盾牌物品可以弹反的标签规则（只针对主手）。",
                        "allow_any：物品拥有其中任意一个标签即可（或）。",
                        "allow_all：物品必须拥有全部标签（与）；留空则关闭这条路径。",
                        "deny：物品拥有其中任意一个标签就拒绝（优先于放行）。",
                        "数据包标签 #evasionandparrystunt:parry_weapons 永远算作一条 allow_any。")
                .push("parry_weapons");
        parryWeaponAllowAny = b.comment("Item tags matched as OR, e.g. minecraft:swords")
                .comment("按“或”匹配的物品标签，例如 minecraft:swords")
                .defineListAllowEmpty("allow_any", List.of("minecraft:swords"), () -> "minecraft:swords", o -> o instanceof String s && !s.isBlank());
        parryWeaponAllowAll = b.comment("Item tags that must ALL be present, e.g. minecraft:swords + minecraft:enchantable/sword")
                .comment("必须全部匹配的物品标签，例如 minecraft:swords + minecraft:enchantable/sword")
                .defineListAllowEmpty("allow_all", List.of(), () -> "minecraft:swords", o -> o instanceof String s && !s.isBlank());
        parryWeaponDeny = b.comment("Item tags that disable parrying for the item, e.g. minecraft:pickaxes")
                .comment("使物品无法弹反的物品标签，例如 minecraft:pickaxes")
                .defineListAllowEmpty("deny", List.of(), () -> "minecraft:pickaxes", o -> o instanceof String s && !s.isBlank());
        b.pop();

        b.comment("Parry counter effects.")
                .comment("弹反的反制效果。")
                .push("parry_counters");
        stunTicks = b.comment("Stun duration applied to melee mobs.")
                .comment("近战怪物被施加的眩晕刻数。")
                .defineInRange("stun_ticks", 20, 1, 200);
        weaponDisableTicks = b.comment("How long an attacking player's weapon is disabled.")
                .comment("攻击玩家的武器被禁用的刻数。")
                .defineInRange("weapon_disable_ticks", 10, 1, 200);
        deflectSpeedFactor = b.comment("Deflected projectile keeps this fraction of its speed, reversed.")
                .comment("偏转后的投射物保留的速度比例（方向反向）。")
                .defineInRange("deflect_speed_factor", 0.6D, 0.0D, 5.0D);
        deflectSpreadDegrees = b.comment("Random yaw spread added to a deflected projectile (degrees, +-).")
                .comment("偏转投射物附加的随机偏航角（度，正负）。")
                .defineInRange("deflect_spread_degrees", 20.0D, 0.0D, 180.0D);
        b.pop();
        b.comment("Input behaviour.")
                .comment("按键行为。")
                .push("input");
        rollConflictMode = b.comment("NONE = single press, DOUBLE_TAP = double tap only, DISABLED = off.",
                        "Default NONE since 2026-12-14 (single press; Ctrl compatibility dropped: if the key is",
                        "still bound to Left Ctrl, vanilla sprint and the roll both trigger, which is intended).")
                .comment("NONE=单击触发，DOUBLE_TAP=仅双击触发，DISABLED=关闭。",
                        "2026-12-14 起默认 NONE（单按；舍弃左 Ctrl 兼容性：键位仍是左 Ctrl 时原版疾跑与翻滚会同时触发，这是预期行为）。")
                .define("roll_conflict_mode", "NONE");
        doubleTapWindowTicks = b.comment("Maximum ticks between the two presses of a double tap.",
                        "Raised 4 -> 6 on 2026-12-10 because a 4-tick (200 ms) double tap is hard to hit.")
                .comment("双击两下之间允许的最大刻数。",
                        "2026-12-10 由 4 提到 6：4 tick（200 ms）内双击太难触发。")
                .defineInRange("double_tap_window_ticks", 6, 1, 40);
        b.pop();
    }
}

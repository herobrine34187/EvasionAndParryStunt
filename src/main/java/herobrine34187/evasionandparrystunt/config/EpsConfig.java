package herobrine34187.evasionandparrystunt.config;

import java.util.List;

import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

/**
 * TOML config: every gameplay number of P2 (P1 owns only switches and limits).
 * TOML 配置：P2 的全部玩法数值（P1 只管开关与上限）。
 *
 * <p>Created 2026-12-10 with the numbers agreed for P2: roll 10t/3.5 blocks/uniform,
 * hit-converted dodge 16t/4 blocks/logarithmic x(t), parry 8t window without success cooldown.
 * <p>2026-12-10 创建，数值取自 P2 的定稿：翻滚 10t/3.5 格/匀速、
 * 受击转化的闪避 16t/4 格/对数 x(t)、弹反窗口 8t 且成功后不进冷却。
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
    public final ModConfigSpec.IntValue rollDurationTicks;
    public final ModConfigSpec.IntValue rollInvulnTicks;
    public final ModConfigSpec.IntValue rollCooldownTicks;
    public final ModConfigSpec.DoubleValue rollTotalDistance;
    public final ModConfigSpec.BooleanValue rollDisplaceInAir;

    // ---- hit-converted dodge ----
    public final ModConfigSpec.BooleanValue dodgeEnabled;
    public final ModConfigSpec.IntValue dodgeConvertWindowTicks;
    public final ModConfigSpec.IntValue dodgeDurationTicks;
    public final ModConfigSpec.DoubleValue dodgeInitialSpeed;
    public final ModConfigSpec.DoubleValue dodgeEndSpeed;
    public final ModConfigSpec.DoubleValue dodgeMaxTotalDistance;
    public final ModConfigSpec.IntValue dodgeCooldownTicks;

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
        rollDurationTicks = b.comment("Roll action length in ticks.")
                .comment("翻滚动作时长（tick）。")
                .defineInRange("duration_ticks", 10, 1, 100);
        rollInvulnTicks = b.comment("Invulnerability granted at roll start (P1 mechanism).")
                .comment("翻滚开始时授予的无敌刻数（机制在 P1）。")
                .defineInRange("invuln_ticks", 8, 0, 100);
        rollCooldownTicks = b.comment("Cooldown counted from the END of the action.")
                .comment("冷却，从动作结束起算。")
                .defineInRange("cooldown_ticks", 10, 0, 400);
        rollTotalDistance = b.comment("Total horizontal displacement in blocks; speed is uniform over the action.")
                .comment("水平总位移（格）；动作期间匀速。")
                .defineInRange("total_distance", 3.5D, 0.0D, 32.0D);
        rollDisplaceInAir = b.comment("Allow horizontal displacement when the roll starts mid-air.")
                .comment("空中起滚时是否允许水平位移。")
                .define("displace_in_air", false);
        b.pop();

        b.comment("Dodge that replaces a roll when the player is hit during the first ticks of the roll.")
                .comment("翻滚前几刻被打中时，本次翻滚转化成的闪避。")
                .push("dodge");
        dodgeEnabled = b.comment("Enable the hit-converted dodge.")
                .comment("是否启用受击转化闪避。")
                .define("enabled", true);
        dodgeConvertWindowTicks = b.comment("A hit during this many ticks after the roll key press converts the roll.",
                        "Raised 4 -> 6 on 2026-12-10 because the 4-tick window felt too short in play.")
                .comment("翻滚键按下后该刻数内被击中即转化。",
                        "2026-12-10 由 4 提到 6：实测 4 tick 的窗口太短。")
                .defineInRange("convert_window_ticks", 6, 1, 40);
        dodgeDurationTicks = b.comment("Dodge action length in ticks.")
                .comment("闪避动作时长（tick）。")
                .defineInRange("duration_ticks", 16, 1, 100);
        // Changed 2026-12-10: displacement is no longer configured; the speed curve + duration decide it.
        // 2026-12-10 变更：不再配置总位移，由速度曲线 + 动作时长决定。
        dodgeInitialSpeed = b.comment("Speed of the first dodge tick in blocks per tick (the curve then decays linearly).",
                        "Keep this low enough to stay far below vanilla's 'moved too quickly' limit (~10 blocks/tick).",
                        "Default 0.4 = 8 blocks/s (vanilla sprint is ~5.6 blocks/s).")
                .comment("闪避第一个 tick 的速度（格/tick），之后按直线衰减。",
                        "请保持在原版 'moved too quickly' 上限（约 10 格/tick）之下足够远。",
                        "默认 0.4 = 8 格/秒（原版疾跑约 5.6 格/秒）。")
                .defineInRange("initial_speed", 0.4D, 0.05D, 2.0D);
        dodgeEndSpeed = b.comment("Speed of the last dodge tick in blocks per tick (must be <= initial_speed).",
                        "Total distance = duration_ticks * (initial_speed + end_speed) / 2.")
                .comment("闪避最后一个 tick 的速度（格/tick），应不大于 initial_speed。",
                        "总位移 = duration_ticks * (initial_speed + end_speed) / 2。")
                .defineInRange("end_speed", 0.1D, 0.0D, 2.0D);
        dodgeMaxTotalDistance = b.comment("Safety valve: soft cap of the total dodge distance in blocks.",
                        "The curve is scaled down when duration * average speed exceeds this value.")
                .comment("安全阀：闪避总位移的软上限（格）。",
                        "当 时长*平均速度 超过该值时，整条速度曲线按比例缩小。")
                .defineInRange("max_total_distance", 10.0D, 0.5D, 32.0D);
        dodgeCooldownTicks = b.comment("Shortened cooldown after a converted dodge.")
                .comment("转化闪避后的缩短冷却。")
                .defineInRange("cooldown_ticks", 4, 0, 400);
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
                        "Default DOUBLE_TAP because the roll key shares Left Ctrl with vanilla sprint.")
                .comment("NONE=单击触发，DOUBLE_TAP=仅双击触发，DISABLED=关闭。",
                        "默认 DOUBLE_TAP，因为翻滚键与原版疾跑共用左 Ctrl。")
                .define("roll_conflict_mode", "DOUBLE_TAP");
        doubleTapWindowTicks = b.comment("Maximum ticks between the two presses of a double tap.",
                        "Raised 4 -> 6 on 2026-12-10 because a 4-tick (200 ms) double tap is hard to hit.")
                .comment("双击两下之间允许的最大刻数。",
                        "2026-12-10 由 4 提到 6：4 tick（200 ms）内双击太难触发。")
                .defineInRange("double_tap_window_ticks", 6, 1, 40);
        b.pop();
    }
}

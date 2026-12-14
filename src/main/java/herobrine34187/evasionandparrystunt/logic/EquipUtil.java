package herobrine34187.evasionandparrystunt.logic;

import java.util.ArrayList;
import java.util.List;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import herobrine34187.evasionandparrystunt.config.EpsConfig;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ItemAbilities;

/**
 * Equipment rules of P2: which items may parry, and how they pay for it.
 * P2 的装备规则：哪些物品可以弹反，以及弹反的代价。
 *
 * <p>Eligibility:
 * <ol>
 *   <li>shields ({@code canPerformAction(SHIELD_BLOCK)}) always qualify;</li>
 *   <li>other items qualify through tag rules: the data tag
 *       {@code #evasionandparrystunt:parry_weapons} or config {@code parry_weapons.allow_any} (OR),
 *       or {@code parry_weapons.allow_all} (AND, empty list disables the route);</li>
 *   <li>{@code parry_weapons.deny} (OR) rejects the item and wins over every allow rule;</li>
 *   <li>a non-shield item additionally needs a durability component:
 *       either {@code minecraft:unbreakable}, or {@code minecraft:damage} (so it can pay).</li>
 * </ol>
 * 可弹反判定：
 * <ol>
 *   <li>盾牌（{@code canPerformAction(SHIELD_BLOCK)}）永远可以；</li>
 *   <li>其它物品走标签规则：数据标签 {@code #evasionandparrystunt:parry_weapons} 或配置
 *       {@code parry_weapons.allow_any}（或），或 {@code parry_weapons.allow_all}（与，留空则关闭）；</li>
 *   <li>{@code parry_weapons.deny}（或）优先拒绝；</li>
 *   <li>非盾牌物品还需要耐久组件：{@code minecraft:unbreakable}，或 {@code minecraft:damage}（能付出代价）。</li>
 * </ol>
 *
 * <p>Created 2026-12-10; tag rules and durability rules added 2026-12-10.
 * <p>2026-12-10 创建；同日新增标签规则与耐久规则。
 */
public final class EquipUtil {
    /** Cached parse of the three config tag lists, rebuilt when the raw strings change. / 三份配置标签缓存的原始值。 */
    private static java.util.List<? extends String> cachedRawAny = null;
    private static java.util.List<? extends String> cachedRawAll = null;
    private static java.util.List<? extends String> cachedRawDeny = null;
    private static List<TagKey<net.minecraft.world.item.Item>> cachedAny = List.of();
    private static List<TagKey<net.minecraft.world.item.Item>> cachedAll = List.of();
    private static List<TagKey<net.minecraft.world.item.Item>> cachedDeny = List.of();

    private EquipUtil() {
    }

    /** True for shields, including modded ones that declare the vanilla block action. / 盾牌（含声明了原版格挡动作的模组盾）。 */
    public static boolean isShield(ItemStack stack) {
        return !stack.isEmpty() && stack.canPerformAction(ItemAbilities.SHIELD_BLOCK);
    }

    /**
     * True when the stack may be used to parry at all (shield or a matching weapon that can pay).
     * 该物品是否可以用来弹反（盾牌，或能付出代价的匹配武器）。
     */
    public static boolean isParryCapable(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (isShield(stack)) {
            return true;
        }
        return isParryWeapon(stack);
    }

    /**
     * True for non-shield items that match the tag rules AND have a durability component.
     * 匹配标签规则且带耐久组件的非盾牌物品。
     */
    public static boolean isParryWeapon(ItemStack stack) {
        if (stack.isEmpty() || isShield(stack)) {
            return false;
        }
        if (!canPayDurability(stack)) {
            return false;
        }
        return matchesWeaponTags(stack);
    }

    /**
     * A non-shield parry item must be able to "pay": unbreakable, or carrying a damage component.
     * 非盾牌弹反物品必须"付得起"：不可损坏，或带 damage 组件。
     */
    public static boolean canPayDurability(ItemStack stack) {
        return stack.has(DataComponents.UNBREAKABLE) || stack.has(DataComponents.DAMAGE);
    }

    /** Tag rule evaluation (deny wins). / 标签规则判定（deny 优先）。 */
    public static boolean matchesWeaponTags(ItemStack stack) {
        refreshTagCache();
        for (TagKey<net.minecraft.world.item.Item> tag : cachedDeny) {
            if (stack.is(tag)) {
                return false;
            }
        }
        if (stack.is(ModTags.PARRY_WEAPONS)) {
            return true;
        }
        for (TagKey<net.minecraft.world.item.Item> tag : cachedAny) {
            if (stack.is(tag)) {
                return true;
            }
        }
        if (!cachedAll.isEmpty()) {
            boolean all = true;
            for (TagKey<net.minecraft.world.item.Item> tag : cachedAll) {
                if (!stack.is(tag)) {
                    all = false;
                    break;
                }
            }
            if (all) {
                return true;
            }
        }
        return false;
    }

    /**
     * Parry item by priority: main-hand shield -&gt; off-hand shield -&gt; main-hand weapon -&gt; none.
     * 弹反装备优先级：主手盾 -&gt; 副手盾 -&gt; 主手武器 -&gt; 无。
     *
     * <p>The main-hand weapon route means a weapon works with an empty (or unrelated) off hand.
     * <p>"主手武器"这一路意味着副手为空（或持有无关物品）时武器同样可用。
     */
    public static ItemStack findParryStack(LivingEntity player) {
        ItemStack main = player.getMainHandItem();
        if (isShield(main)) {
            return main;
        }
        ItemStack off = player.getOffhandItem();
        if (isShield(off)) {
            return off;
        }
        if (isParryWeapon(main)) {
            return main;
        }
        return ItemStack.EMPTY;
    }

    /**
     * Pay the parry cost. Unbreakable items never lose durability; items without a damage component
     * cannot parry at all (they are filtered out by {@link #isParryWeapon}).
     * 支付弹反代价。不可损坏物品不扣耐久；没有 damage 组件的物品根本不能弹反（已在 {@link #isParryWeapon} 过滤）。
     *
     * <p>Added 2026-12-10.
     * <p>2026-12-10 新增。
     */
    public static void payParryCost(ItemStack stack, LivingEntity player) {
        if (stack.isEmpty()) {
            return;
        }
        // Explicit guard first: unbreakable must never be damaged, even if a datapack re-adds MAX_DAMAGE.
        // 先显式判断：即使数据包重新添加 MAX_DAMAGE，unbreakable 也不应掉耐久。
        if (stack.has(DataComponents.UNBREAKABLE)) {
            return;
        }
        if (!stack.isDamageableItem()) {
            return;
        }
        int cost = EpsConfig.INSTANCE.parryDurabilityCost.get();
        if (cost <= 0) {
            return;
        }
        stack.hurtAndBreak(cost, (ServerLevel) player.level(), player, item -> {
        });
    }

    /** Parse one config entry into an item tag key, accepting an optional leading '#'. / 把一条配置解析为物品标签（允许前导 #）。 */
    private static TagKey<net.minecraft.world.item.Item> toTag(String raw) {
        String text = raw.trim();
        if (text.startsWith("#")) {
            text = text.substring(1);
        }
        ResourceLocation id = ResourceLocation.tryParse(text);
        if (id == null) {
            EvasionAndParryStunt.LOG.warn("[EvasionAndParryStunt] ignoring invalid item tag '{}'", raw);
            return null;
        }
        return ItemTags.create(id);
    }

    private static List<TagKey<net.minecraft.world.item.Item>> parse(List<? extends String> raw) {
        List<TagKey<net.minecraft.world.item.Item>> tags = new ArrayList<>(raw.size());
        for (String entry : raw) {
            TagKey<net.minecraft.world.item.Item> tag = toTag(entry);
            if (tag != null) {
                tags.add(tag);
            }
        }
        return List.copyOf(tags);
    }

    /** Rebuild the tag cache when any of the three config lists changed. / 三份配置有变化时重建标签缓存。 */
    private static void refreshTagCache() {
        // Compare the list values directly instead of stringifying them: this runs on every damage event.
        // 直接比较列表值而不是转字符串：本方法在每次伤害事件里都会跑。
        // Changed 2026-12-14 (audit optimisation) / 2026-12-14 变更（审计优化）。
        java.util.List<? extends String> rawAny = EpsConfig.INSTANCE.parryWeaponAllowAny.get();
        java.util.List<? extends String> rawAll = EpsConfig.INSTANCE.parryWeaponAllowAll.get();
        java.util.List<? extends String> rawDeny = EpsConfig.INSTANCE.parryWeaponDeny.get();
        if (rawAny.equals(cachedRawAny) && rawAll.equals(cachedRawAll) && rawDeny.equals(cachedRawDeny)) {
            return;
        }
        cachedRawAny = List.copyOf(rawAny);
        cachedRawAll = List.copyOf(rawAll);
        cachedRawDeny = List.copyOf(rawDeny);
        cachedAny = parse(cachedRawAny);
        cachedAll = parse(cachedRawAll);
        cachedDeny = parse(cachedRawDeny);
        EvasionAndParryStunt.LOG.debug("[EvasionAndParryStunt] parry weapon tags any={} all={} deny={}",
                cachedAny, cachedAll, cachedDeny);
    }

    /** Debug helper: log the parry equipment of a player. / 调试辅助：打印玩家的弹反装备。 */
    public static void logParryEquipment(LivingEntity player) {
        ItemStack stack = findParryStack(player);
        EvasionAndParryStunt.LOG.debug("[EvasionAndParryStunt] parry stack='{}' shield={} weapon={} pay={}",
                stack.isEmpty() ? "<none>" : stack.getHoverName().getString(),
                isShield(stack), isParryWeapon(stack), canPayDurability(stack));
    }
}

package herobrine34187.evasionandparrystunt.logic;

import herobrine34187.evasionandparrystunt.EvasionAndParryStunt;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.item.Item;

/**
 * Tags owned by P2. Both are datapack-editable, so no recompile is needed to change them.
 * P2 自有的标签，两者都可由数据包修改，改标签不需要重新编译。
 *
 * <p>Created 2026-12-10.
 * <p>2026-12-10 创建。
 */
public final class ModTags {
    /**
     * "Physical" damage: melee swings plus arrows/trident/thrown, exactly what a parry may cancel.
     * "物理伤害"：近战挥击加箭/三叉戟/投掷物，即弹反可以取消的伤害。
     */
    public static final TagKey<DamageType> PHYSICAL = TagKey.create(Registries.DAMAGE_TYPE,
            EvasionAndParryStunt.rl("physical"));

    /** Main-hand items that count as a parry weapon (only used when no shield is available). */
    /** 可作弹反武器的主手物品（仅在无盾时使用）。 */
    public static final TagKey<Item> PARRY_WEAPONS = ItemTags.create(EvasionAndParryStunt.rl("parry_weapons"));

    /**
     * Items that should play the "shield block" parry sound (wooden swords by default), instead of the
     * heavy-weapon anvil sound. Shields always use the shield sound and do not need to be in this tag.
     * 应当播放"盾牌格挡"弹反音的物品（默认木剑），而不是重武器的铁砧音。
     * 盾牌永远用盾牌音，不需要写进这个标签。
     *
     * <p>Added 2026-12-14.
     * <p>2026-12-14 新增。
     */
    public static final TagKey<Item> SHIELD_SOUND_PARRY_ITEMS =
            ItemTags.create(EvasionAndParryStunt.rl("shield_sound_parry_items"));

    private ModTags() {
    }
}

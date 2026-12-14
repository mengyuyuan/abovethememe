package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Set;
import java.util.StringJoiner;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/** Run the source's actual Forge checks only at the corresponding game query.
 * In particular an enderman, player, or world must never be fabricated by the inspector. */
public final class WearableRules {
    private WearableRules() {}
    private static final ThreadLocal<ItemStack> CHECKING = new ThreadLocal<>();
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    private static boolean snowItem(Item item) {
        return item==Items.LEATHER_BOOTS || ItemCallbacks.snow(item);
    }

    private static boolean warmItem(Item item) {
        // The set is data-pack controlled and can change on reload.
        return item.builtInRegistryHolder().is(ItemTags.FREEZE_IMMUNE_WEARABLES);
    }

    private static boolean goldItem(Item item) {
        return ItemCallbacks.piglins(item) || item instanceof ArmorItem armor && armor.getMaterial()==ArmorMaterials.GOLD;
    }

    private static boolean maskItem(Item item) {
        return item==Items.CARVED_PUMPKIN || ItemCallbacks.enderMask(item);
    }

    /** Mods may patch a global IForgeItem default rather than override an item
     * method. Only evaluate such armor in its natural slot, with a real wearer.
     * The inspector must not promise an unconditional benefit from that test. */
    private static boolean modArmor(Item item) {
        if (!(item instanceof ArmorItem)) return false;
        var key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
        return key!=null && !"minecraft".equals(key.getNamespace()) && !AboveTheMemeMod.MOD_ID.equals(key.getNamespace());
    }

    public static boolean supports(Item item) {
        return item!=null && (snowItem(item) || warmItem(item) || goldItem(item) || maskItem(item) || modArmor(item));
    }

    public static String describe(ItemStack stack) {
        if (stack==null || stack.isEmpty()) return "";
        var names = new StringJoiner(" · ");
        for (var rule:Rule.values())
            if (!rule.part.missing(stack) && known(stack.getItem(),rule.part)) names.add(rule.part.title);
        return names.toString();
    }

    public static boolean disabled(ItemStack stack) {
        return ItemMechanicInspector.isSpecialSevered(stack) || CHECKING.get()==stack;
    }

    // Some mod sets share a single hook implementation across every piece.
    // Only the head and feet are queried by the game for masks and snow walking.
    static boolean known(Item item,Part part) {
        return switch (part) {
            case SNOW -> snowItem(item) && (!(item instanceof ArmorItem armor) || armor.getEquipmentSlot()==EquipmentSlot.FEET);
            case MASK -> maskItem(item) && (!(item instanceof ArmorItem armor) || armor.getEquipmentSlot()==EquipmentSlot.HEAD);
            case WARMTH -> warmItem(item);
            case PIGLINS -> goldItem(item);
            default -> false;
        };
    }

    public static boolean disabled(ItemStack stack,Rule rule) {
        return disabled(stack) || rule.part.missing(stack);
    }

    public enum Rule {
        SNOW(Part.SNOW,item -> snowItem(item) || modArmor(item) && ((ArmorItem)item).getEquipmentSlot()==EquipmentSlot.FEET),
        WARMTH(Part.WARMTH,WearableRules::warmItem),
        PIGLINS(Part.PIGLINS,item -> goldItem(item) || modArmor(item)),
        MASK(Part.MASK,item -> maskItem(item) || modArmor(item) && ((ArmorItem)item).getEquipmentSlot()==EquipmentSlot.HEAD);

        final Predicate<Item> includes;
        final Part part;
        Rule(Part part,Predicate<Item> includes) { this.part=part; this.includes=includes; }

        EquipmentSlot slot(Item item) {
            return switch (this) {
                case SNOW -> EquipmentSlot.FEET;
                case MASK -> EquipmentSlot.HEAD;
                case PIGLINS, WARMTH -> item instanceof ArmorItem armor ? armor.getEquipmentSlot() : EquipmentSlot.CHEST;
            };
        }
    }

    public static boolean snow(LivingEntity owner) { return check(Rule.SNOW,owner,null); }
    public static boolean warmth(LivingEntity owner) { return check(Rule.WARMTH,owner,null); }
    public static boolean piglins(LivingEntity owner) { return check(Rule.PIGLINS,owner,null); }
    public static boolean mask(Player owner, EnderMan enderman) { return check(Rule.MASK,owner,enderman); }

    private static boolean check(Rule rule, LivingEntity owner, EnderMan enderman) {
        if (owner==null || owner.level()==null || CHECKING.get()!=null || !owner.isAlive() || owner.isSpectator()) return false;
        return InheritanceEngine.any(owner,rule.includes,stack -> test(rule,owner,enderman,stack),rule.part);
    }

    private static boolean test(Rule rule, LivingEntity owner, EnderMan enderman, ItemStack stack) {
        if (stack.isEmpty() || disabled(stack,rule)) return false;
        if (rule==Rule.WARMTH) return stack.is(ItemTags.FREEZE_IMMUNE_WEARABLES);
        var item = stack.getItem();
        CHECKING.set(stack);
        try (var slot = BorrowedEquipment.open(owner,BorrowedEquipment.index(owner,rule.slot(item)),stack)) {
            // Call the Item hook directly. If it asks for its own equipped stack
            // recursively, RuleStackMixin sees CHECKING and stops that recursion.
            boolean answer = switch (rule) {
                case SNOW -> item.canWalkOnPowderedSnow(stack,owner);
                case PIGLINS -> item.makesPiglinsNeutral(stack,owner);
                case MASK -> item.isEnderMask(stack,(Player)owner,enderman);
                case WARMTH -> throw new IllegalStateException("Unexpected warmth callback");
            };
            if (slot.result()!=stack) {
                if (slot.result().is(item)) StackData.deserializeNBT(stack, StackData.serializeNBT(slot.result()));
                else stack.setCount(0);
            }
            return answer;
        } catch (RuntimeException | LinkageError failure) {
            String key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item)+"/"+rule;
            if (WARNED.add(key)) AboveTheMemeMod.LOGGER.warn("Wearable rule unavailable for {}",key,failure);
            return false;
        } finally {
            CHECKING.remove();
        }
    }
}

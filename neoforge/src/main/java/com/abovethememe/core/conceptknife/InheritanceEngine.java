package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT;

/**
 * Discover the source contract once per inspection, verify again at extraction and
 * use the same ordered traversal at each native trigger. A rule owns its condition,
 * not the storage layout, carrier class, persistence or distribution.
 */
public final class InheritanceEngine {
    private InheritanceEngine() {}
    static final EquipmentSlot[] HELD_FIRST = {EquipmentSlot.MAINHAND,EquipmentSlot.OFFHAND,
            EquipmentSlot.CHEST,EquipmentSlot.HEAD,EquipmentSlot.LEGS,EquipmentSlot.FEET};
    private static final ThreadLocal<Boolean> TESTING = new ThreadLocal<>();

    public record Plan(String callbacks,String accessory,String wearable,boolean flight) {
        private static final Plan EMPTY = new Plan("","","",false);
        boolean detected() { return flight || !callbacks.isEmpty() || !accessory.isEmpty() || !wearable.isEmpty(); }
        String conditions() {
            var details = new java.util.LinkedHashSet<String>();
            if (!accessory.isEmpty()) details.add(accessory);
            if (!wearable.isEmpty()) details.add(wearable);
            if (!callbacks.isEmpty()) details.add(callbacks);
            return String.join(" · ",details);
        }
    }

    public static Plan inspect(ItemStack stack) {
        if (stack==null || stack.isEmpty()) return Plan.EMPTY;
        var item = stack.getItem();
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
        if (id==null || AboveTheMemeMod.MOD_ID.equals(id.getNamespace())) return Plan.EMPTY;
        return new Plan(ItemCallbacks.describe(item),CurioApiBridge.describe(stack),
                WearableRules.describe(stack),ItemCallbacks.flight(item));
    }

    /** Reject bound inventory before a third-party tooltip or capability can initialize it.
     * Attribute modifiers and existing grafts have their own extraction paths. */
    static boolean canTransfer(ItemStack source) {
        if (!StackData.hasTag(source)) return true;
        CompoundTag transferable = new CompoundTag();
        for (String key : StackData.getTag(source).getAllKeys())
            if (!key.startsWith("abovethememe:") && !"AttributeModifiers".equals(key))
                transferable.put(key,StackData.getTag(source).get(key));
        return ItemPowerActivation.portable(transferable);
    }

    static boolean lends(Item item) {
        return item!=null && (ItemCallbacks.inventory(item) || ItemCallbacks.armor(item)
                || ItemCallbacks.hit(item) || ItemCallbacks.leftClick(item) || ItemCallbacks.swing(item)
                || ItemCallbacks.tool(item) || ItemPowerActivation.blockAction(item) || ItemCallbacks.flight(item)
                || WearableRules.supports(item) || CurioApiBridge.supports(item));
    }

    static boolean tagged(ItemStack stack) {
        return stack.getCount()==1 && StackData.hasTag(stack) && StackData.getTag(stack).contains(ConceptItemGrafting.TAG_GRAFTED_TRAITS);
    }

    static void equipment(BorrowedItemCallbacks.Session visit,EquipmentSlot[] order,Iterable<ItemStack> accessories) {
        for (var slot : order) {
            if (visit.stopped()) return;
            carrier(visit,visit.owner.getItemBySlot(slot));
        }
        for (var host : accessories) {
            if (visit.stopped()) return;
            carrier(visit,host);
        }
    }

    private static void carrier(BorrowedItemCallbacks.Session visit, ItemStack host) {
        if (visit.wearable!=null && !host.isEmpty()
                && ToolRatings.matches(MiningGrants.on(host),visit.wearable,visit.rule)) {
            visit.cancelled=true;
            return;
        }
        if (!tagged(host)) return;
        var traits = ConceptItemGrafting.getGraftedTraitsTag(host);
        for (int i=0;i<Math.min(64,traits.size()) && !visit.stopped();++i) {
            var entry = traits.getCompound(i);
            if (!entry.getString("keyId").startsWith("item_power:")) continue;
            var paper = entry.getCompound("paperTag");
            visit.use(paper,visit.owner,false);
            if (ItemPowerActivation.spent(paper)) {
                ConceptItemGrafting.discardConsumedPower(host,entry);
                if (i<traits.size() && traits.getCompound(i)!=entry) --i;
            }
        }
    }

    static void surroundings(BorrowedItemCallbacks.Session visit,boolean blocks) {
        var owner = visit.owner;
        if (blocks && !visit.stopped()) {
            var feet = owner.blockPosition();
            var support = BlockPos.containing(owner.getX(),owner.getY()-.04,owner.getZ());
            BlockSkillGrafts.lendItems(visit.level,feet,visit);
            if (!support.equals(feet) && !visit.stopped()) BlockSkillGrafts.lendItems(visit.level,support,visit);
        }
        if (owner.isPassenger() && !visit.stopped()) EntitySkillGrafts.lendItems(owner.getVehicle(),visit);
    }

    // Public for conditional Forge hooks. Never call the predicate during detection.
    public static boolean any(LivingEntity wearer, Predicate<Item> supports, Predicate<ItemStack> test) {
        return any(wearer,supports,test,null);
    }

    static boolean any(LivingEntity wearer, Predicate<Item> supports, Predicate<ItemStack> test, ToolRatings.Part part) {
        if (wearer==null || wearer.level()==null || !wearer.isAlive() || wearer.isRemoved() || wearer.isSpectator()
                || TESTING.get()!=null || ConceptItemGrafting.isInItemPowerProxy()) return false;
        TESTING.set(Boolean.TRUE);
        try {
            if (part!=null && ToolRatings.matches(MiningGrants.active(wearer),part,test)) return true;
            if (wearer.level().isClientSide) {
                Set<Item> seen = new HashSet<>();
                for (var slot : HELD_FIRST)
                    if (preview(wearer.getItemBySlot(slot),supports,test,seen,part)) return true;
                if (CurioApiBridge.available())
                    for (var stack : CurioQueries.equipped(wearer))
                        if (preview(stack,supports,test,seen,part)) return true;
                if (wearer instanceof Player player)
                    for (var stack : BorrowedItemCallbacks.preview(player))
                        if (!stack.isEmpty() && (part==null || !part.missing(stack))
                                && supports.test(stack.getItem()) && seen.add(stack.getItem())
                                && test.test(stack.copy())) return true;
                return false;
            }
            if (!(wearer.level() instanceof ServerLevel level) || !level.getServer().isSameThread()) return false;
            var visit = BorrowedItemCallbacks.Session.rule(level,wearer,supports,test);
            visit.wearable=part;
            equipment(visit,HELD_FIRST,CurioApiBridge.available() ? CurioQueries.equipped(wearer) : List.of());
            if (!visit.stopped()) visit.learned();
            surroundings(visit,hasAnyGraftInLevel(level,GRAFT_ABILITY));
            return visit.cancelled;
        } finally { TESTING.remove(); }
    }

    private static boolean preview(ItemStack host,Predicate<Item> supports,Predicate<ItemStack> test,Set<Item> seen,
                                   ToolRatings.Part part) {
        if (part!=null && !host.isEmpty() && ToolRatings.matches(MiningGrants.on(host),part,test)) return true;
        if (!tagged(host)) return false;
        var traits = ConceptItemGrafting.getGraftedTraitsTag(host);
        for (int i=0;i<Math.min(64,traits.size());++i) {
            var paper = traits.getCompound(i).getCompound("paperTag");
            var item = ItemPowerActivation.source(paper);
            if (item==null || !ItemPowerActivation.isPower(paper) || !supports.test(item)
                    || part!=null && part.missing(paper,false) || !seen.add(item)) continue;
            var entry = sourceEntry(paper,false);
            if (test.test(PlayerUniversalTraitHandler.createProxyFromEntry(entry))) return true;
        }
        return false;
    }

    static CompoundTag sourceEntry(CompoundTag state, boolean learned) {
        if (learned) return state;
        var entry = new CompoundTag();
        entry.putString("itemId",state.getString(com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_ID));
        if (state.contains(TAG_SOURCE_ITEM_NBT)) entry.put("itemNbt",state.getCompound(TAG_SOURCE_ITEM_NBT));
        if (state.contains("source_item_caps")) entry.put("source_item_caps",state.getCompound("source_item_caps"));
        return entry;
    }
}

package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import java.util.List;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/** A single serving. The nutrition sheet and the whole native meal are alternative cuts.
 * Never reconstruct that meal from a carrier's projected FoodProperties. */
public final class NativeMeal {
    private NativeMeal() {}
    public static final String KEY="native_meal:";
    static final String CUT="abovethememe:meal_cut";
    private static final String CAPS="source_item_caps";

    public static boolean cut(ItemStack stack) {
        return stack!=null && StackData.hasTag(stack) && StackData.getTag(stack).getBoolean(CUT);
    }

    private static final NativeItemSource SOURCE=new NativeItemSource(KEY,NativeMeal::food);
    public static boolean paper(CompoundTag tag) { return SOURCE.paper(tag); }

    private static boolean food(ItemStack stack) {
        return stack.getCount()==1 && StackData.isEdible(stack) && stack.getFoodProperties(null)!=null;
    }

    public static String rejection(ItemStack stack) {
        if (stack==null || stack.isEmpty()) return "empty";
        if (cut(stack) || ItemMechanicInspector.isFoodSevered(stack)
                || ItemMechanicInspector.isAlwaysEatSevered(stack)
                || ItemMechanicInspector.hasSeveredFoodEffects(stack)
                || ItemMechanicInspector.isSpecialSevered(stack)) return "already_severed";
        if (has(stack) || ConceptItemGrafting.hasGraftedFood(stack)) return "already_grafted";
        try {
            if (!StackData.isEdible(stack) || stack.getFoodProperties(null)==null) return "not_edible";
            if (!InheritanceEngine.canTransfer(stack)) return "unsafe_nbt";
            if (!ItemPowerActivation.portable(StackData.serializeNBT(stack).getCompound("ForgeCaps"))) return "unsafe_caps";
            return "";
        } catch (RuntimeException | LinkageError e) { return "unreadable_source"; }
    }

    static void describe(ItemStack stack,List<OpenTraitSeverScreenPacket.TraitEntry> entries) {
        if (!cut(stack) && !rejection(stack).isEmpty()) return;
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id==null) return;
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                0,KEY+id,"[原生食用] "+stack.getHoverName().getString(),
                "转移一份完整食物，沿用原食物的动作、效果和返还物\n与营养、单项食物效果互斥 · 吃完保留宿主",
                cut(stack),id.toString()));
    }

    static ItemStack sever(ItemStack donor,String key) {
        if (donor.getCount()!=1 || !rejection(donor).isEmpty()) return ItemStack.EMPTY;
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(donor.getItem());
        if (id==null || !key.equals(KEY+id)) return ItemStack.EMPTY;
        try {
            var sheet=SOURCE.capture(donor,key,"原生食用");
            if (sheet.isEmpty()) return ItemStack.EMPTY;
            ToolRatings.transferredMeal(donor);
            StackData.getOrCreateTag(donor).putBoolean(CUT,true);
            StackData.getOrCreateTag(donor).putBoolean(ItemMechanicInspector.TAG_SEVERED_FOOD,true);
            return sheet;
        } catch (RuntimeException | LinkageError ex) {
            AboveTheMemeMod.LOGGER.warn("Cannot transfer meal {}",id,ex);
            return ItemStack.EMPTY;
        }
    }

    static CompoundTag sanitize(CompoundTag tag) { return SOURCE.sanitize(tag); }
    static ItemStack proxy(CompoundTag tag) { return SOURCE.proxy(tag); }

    static boolean remember(CompoundTag tag,ItemStack returned) {
        if (returned.getCount()!=1 || !InheritanceEngine.canTransfer(returned)) return false;
        var next=tag.copy();
        var caps=StackData.serializeNBT(returned).getCompound("ForgeCaps");
        if (StackData.hasTag(returned)) next.put(TAG_SOURCE_ITEM_NBT,StackData.getTag(returned).copy());
        else next.remove(TAG_SOURCE_ITEM_NBT);
        if (caps.isEmpty()) next.remove(CAPS);
        else next.put(CAPS,caps.copy());
        if (proxy(next).isEmpty()) return false;
        for (String field : List.of(TAG_SOURCE_ITEM_NBT,CAPS)) {
            if (next.contains(field)) tag.put(field,next.getCompound(field));
            else tag.remove(field);
        }
        return true;
    }

    static boolean matches(CompoundTag row) { return SOURCE.matches(row); }
    static CompoundTag row(ItemStack host) { return SOURCE.row(host); }
    public static boolean has(ItemStack host) { return SOURCE.has(host); }
    public static ItemStack preview(ItemStack host) { return SOURCE.preview(host); }

    static boolean canAttach(ItemStack host,CompoundTag tag) {
        return !has(host) && !ConceptItemGrafting.hasGraftedFood(host)
                && ConceptItemGrafting.getGraftedTraitsTag(host).size()<64 && !proxy(tag).isEmpty();
    }

    static String hint(CompoundTag tag) {
        if (proxy(tag).isEmpty()) return "原食物未加载 · 可以切回";
        return "对空长按右键 · 沿用原食物效果、消耗与容器\n吃完保留宿主 · 中断不消耗";
    }
}

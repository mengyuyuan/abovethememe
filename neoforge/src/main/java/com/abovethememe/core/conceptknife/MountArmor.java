package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/** Only mount-specific consumers see the projected armor. The inventory always owns the host. */
public final class MountArmor {
    private MountArmor() {}
    public static final String KEY="mount_armor:";
    static final String CUT="abovethememe:mount_armor_cut";
    static final String LEARNED="abovethememe:mount_armor";
    private static final NativeItemSource SOURCE=new NativeItemSource(KEY,s->MountProfile.of(s.getItem())!=null);

    public static boolean cut(ItemStack stack) {
        return stack!=null && StackData.hasTag(stack) && StackData.getTag(stack).getBoolean(CUT);
    }
    public static boolean has(ItemStack stack) { return SOURCE.has(stack); }
    public static boolean paper(CompoundTag tag) { return SOURCE.paper(tag); }
    static boolean matches(CompoundTag row) { return SOURCE.matches(row) && (!row.getString("keyId").startsWith(KEY)
            || !sanitize(row.getCompound("paperTag")).isEmpty()); }

    static CompoundTag sanitize(CompoundTag tag) {
        var safe=SOURCE.sanitize(tag);
        var payload=safe.getCompound(TAG_SOURCE_ITEM_NBT);
        if (payload.contains("Enchantments") || payload.contains("StoredEnchantments") || payload.contains("Unbreakable")
                || payload.getInt("Damage")<0) return new CompoundTag();
        return safe;
    }

    static ItemStack proxy(CompoundTag tag) {
        var view=SOURCE.proxy(sanitize(tag));
        if (view.isDamageableItem() && view.getDamageValue()>=view.getMaxDamage()) return ItemStack.EMPTY;
        return view;
    }

    public static ItemStack effective(ItemStack physical) {
        if (physical==null || physical.isEmpty() || !StackData.hasTag(physical)) return physical;
        var row=SOURCE.row(physical);
        if (row!=null) return physical.getCount()==1 && matches(row) ? proxy(row.getCompound("paperTag")) : ItemStack.EMPTY;
        return cut(physical) ? ItemStack.EMPTY : physical;
    }

    /** Persist changes made by Forge's horse armor callback without ever returning an extra item. */
    public static void commit(ItemStack physical,ItemStack view) {
        if (physical==view || physical==null || physical.getCount()!=1) return;
        var row=SOURCE.row(physical);
        if (row==null || !matches(row)) return;
        if (view.isEmpty() || view.isDamageableItem() && view.getDamageValue()>=view.getMaxDamage()) {
            ConceptItemGrafting.discardConsumedPower(physical,row);
            return;
        }
        var data=row.getCompound("paperTag");
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(view.getItem());
        if (id==null || !id.toString().equals(data.getString(TAG_SOURCE_ITEM_ID))) return;
        var next=data.copy();
        var caps=StackData.serializeNBT(view).getCompound("ForgeCaps");
        if (caps.isEmpty()) next.remove("source_item_caps");
        else next.put("source_item_caps",caps.copy());
        if (!StackData.hasTag(view)) next.remove(TAG_SOURCE_ITEM_NBT);
        else next.put(TAG_SOURCE_ITEM_NBT,StackData.getTag(view).copy());
        var safe=sanitize(next);
        if (!safe.isEmpty() && !data.equals(safe)) row.put("paperTag",safe);
    }

    static boolean canAttach(ItemStack target,CompoundTag tag) {
        return target.getCount()==1 && !has(target) && ConceptItemGrafting.getGraftedTraitsTag(target).size()<64
                && !proxy(tag).isEmpty();
    }
    public static String hint(CompoundTag data) {
        var source=proxy(data);
        var type=MountProfile.of(source.getItem());
        return type==null ? "来源未加载 · 可以切回" : type.title()+" · 物品放入坐骑对应护甲槽\n手持、赋给生物或站上方块可借防御 · 同部位取一件";
    }

    static void describe(ItemStack stack,List<OpenTraitSeverScreenPacket.TraitEntry> entries) {
        var profile=MountProfile.of(stack.getItem());
        if (profile==null || has(stack)) return;
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id==null || !cut(stack) && !canCut(stack)) return;
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,0,KEY+id,
                "[坐骑护甲] "+stack.getHoverName().getString(),profile.title()+" · 装备到原坐骑保留材质与防御\n赋给自己、生物或脚下方块可借防御",
                cut(stack),id.toString()));
    }
    private static boolean canCut(ItemStack stack) {
        return !cut(stack) && !has(stack) && !ConceptItemGrafting.hasAnyGraft(stack)
                && !ConceptBladeAttachment.isAttached(stack) && !ItemMechanicInspector.hasAnySeveredModification(stack)
                && InheritanceEngine.canTransfer(stack);
    }
    static ItemStack sever(ItemStack donor,String key) {
        if (donor.getCount()!=1 || MountProfile.of(donor.getItem())==null || !canCut(donor)) return ItemStack.EMPTY;
        try {
            var source=donor.copy();
            for (String field:List.of("Enchantments","StoredEnchantments","Unbreakable")) StackData.removeTagKey(source, field);
            var sheet=SOURCE.capture(source,key,"坐骑护甲");
            if (sheet.isEmpty() || proxy(StackData.getTag(sheet)).isEmpty()) return ItemStack.EMPTY;
            StackData.getOrCreateTag(donor).putBoolean(CUT,true);
            return sheet;
        } catch (RuntimeException | LinkageError ex) {
            AboveTheMemeMod.LOGGER.warn("Cannot transfer mount armor {}",key,ex);
            return ItemStack.EMPTY;
        }
    }

    static ListTag learned(LivingEntity target) {
        return target.getPersistentData().getList(LEARNED,Tag.TAG_COMPOUND);
    }
    static boolean same(CompoundTag a,CompoundTag b) {
        var first=MountProfile.of(proxy(a).getItem());
        var second=MountProfile.of(proxy(b).getItem());
        return first!=null && second!=null && first.part()==second.part();
    }

    static Component learn(LivingEntity target,ItemStack sheet) {
        var clean=sanitize(StackData.getTag(sheet));
        var cap=SeveredCapabilityProvider.get(target).orElse(null);
        if (cap==null || proxy(clean).isEmpty() || ConceptItemGrafting.hasAnyGraft(sheet)) return null;
        var list=learned(target);
        String key=clean.getString(TAG_KEY_ID);
        if (list.size()>=4 || cap.getBorrowedSkillKeys().contains(key)) return null;
        for (int i=0;i<list.size();i++) if (same(clean,list.getCompound(i))) return null;
        list.add(clean);
        target.getPersistentData().put(LEARNED,list);
        cap.addBorrowedSkillKey(key);
        SeveredCapabilityProvider.syncToPersistentData(target,cap);
        ConceptKnifeDispatcher.syncSever(target);
        ArmorInheritance.refresh(target);
        return Component.literal(clean.getString(TAG_DISPLAY_LABEL));
    }

    public static ItemStack take(LivingEntity target,String key) {
        var cap=SeveredCapabilityProvider.get(target).orElse(null);
        if (cap==null || !cap.getBorrowedSkillKeys().contains(key)) return ItemStack.EMPTY;
        var list=learned(target);
        for (int i=0;i<list.size();i++) {
            var tag=list.getCompound(i);
            if (!key.equals(tag.getString(TAG_KEY_ID))) continue;
            var clean=sanitize(tag);
            if (clean.isEmpty()) return ItemStack.EMPTY;
            var paper=new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
            StackData.setTag(paper, clean);
            list.remove(i);
            if (list.isEmpty()) target.getPersistentData().remove(LEARNED);
            cap.removeBorrowedSkillKey(key);
            SeveredCapabilityProvider.syncToPersistentData(target,cap);
            ConceptKnifeDispatcher.syncSever(target);
            ArmorInheritance.refresh(target);
            return paper;
        }
        return ItemStack.EMPTY;
    }
}

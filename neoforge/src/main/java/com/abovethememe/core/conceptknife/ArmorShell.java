package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import static com.abovethememe.item.JsonTraitPaperItem.*;

/** Natural armor, durability and the damage-event identity travel together.
 * Enchantments, equipment callbacks, and individually severed stats have their own paths. */
@net.neoforged.fml.common.EventBusSubscriber(modid="abovethememe")
public final class ArmorShell {
    private ArmorShell() {}
    public static final String KEY="armor_shell:";
    static final String CUT="abovethememe:armor_cut";
    static final String LEARNED="abovethememe:worn_shells";
    private static final String CAPS="source_item_caps";

    public static boolean cut(ItemStack stack) {
        return stack!=null && StackData.hasTag(stack) && StackData.getTag(stack).getBoolean(CUT);
    }
    public static boolean disabled(ItemStack stack, EquipmentSlot slot) {
        return cut(stack) && stack.getItem() instanceof ArmorItem armor && slot==armor.getEquipmentSlot();
    }
    public static boolean paper(CompoundTag tag) {
        return tag!=null && KIND_ITEM_SPECIAL.equals(tag.getString(TAG_PAPER_KIND))
                && tag.getString(TAG_KEY_ID).startsWith(KEY);
    }
    static ArmorItem item(CompoundTag tag) {
        if (!paper(tag) || ItemPowerActivation.spent(tag)) return null;
        String id=tag.getString(TAG_SOURCE_ITEM_ID);
        if (!tag.getString(TAG_KEY_ID).equals(KEY+id)) return null;
        var key=ResourceLocation.tryParse(id);
        return key!=null && net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(key).orElse(null) instanceof ArmorItem armor ? armor : null;
    }
    static String hint(CompoundTag tag) {
        var stack=proxy(tag);
        if (!(stack.getItem() instanceof ArmorItem armor)) return "来源护甲未加载 · 可以切回";
        String where=switch (armor.getEquipmentSlot()) {
            case HEAD -> "头部"; case CHEST -> "胸部"; case LEGS -> "腿部"; case FEET -> "脚部"; default -> "";
        };
        return where+" · 同部位实穿优先 · 手持、穿戴或站上方块生效"
                + (stack.isDamageableItem() ? "\n护甲耐久 "+(stack.getMaxDamage()-stack.getDamageValue())+"/"+stack.getMaxDamage()+" · 耗尽即消失" : "");
    }
    private static boolean candidate(ItemStack stack) {
        if (!(stack.getItem() instanceof ArmorItem armor) || ItemMechanicInspector.isSpecialSevered(stack)) return false;
        // An already split attribute must never reappear via a pristine proxy.
        if (StackData.hasTag(stack) && (StackData.getTag(stack).contains(ItemMechanicInspector.TAG_SEVERED_ATTRS)
                || StackData.getTag(stack).contains("AttributeModifiers"))) return false;
        // Masks and other zero-defense gear can enforce their entire mechanic
        // through equipment checks made by the source mod.
        if (!armor.getEquipmentSlot().isArmor()) return false;
        for (var entry : StackData.getAttributeModifiers(stack, armor.getEquipmentSlot()).entries()) {
            double n=entry.getValue().amount();
            if (Double.isNaN(n) || Double.isInfinite(n) && !Double.isFinite(entry.getKey().sanitizeValue(n))) return false;
        }
        return true;
    }
    static void describe(ItemStack stack, List<OpenTraitSeverScreenPacket.TraitEntry> entries) {
        if (!(stack.getItem() instanceof ArmorItem)) return;
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id==null || !cut(stack) && !candidate(stack)) return;
        String name=stack.getHoverName().getString();
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                0,KEY+id,"[原生护甲] "+name,
                "转移穿戴属性、受伤与状态判定、剩余耐久\n实穿优先 · 可给物品、生物、玩家和方块\n附魔和可单切的主动权能分开保留",
                cut(stack),id.toString()));
    }
    static ItemStack sever(ItemStack donor, String key) {
        if (donor.getCount()!=1 || cut(donor) || !(donor.getItem() instanceof ArmorItem)
                || !InheritanceEngine.canTransfer(donor)) return ItemStack.EMPTY;
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(donor.getItem());
        if (id==null || !key.equals(KEY+id)) return ItemStack.EMPTY;
        try {
            var one=donor.copy();
            if (!candidate(one)) return ItemStack.EMPTY;
            var caps=StackData.serializeNBT(one).getCompound("ForgeCaps");
            if (!ItemPowerActivation.portable(caps)) return ItemStack.EMPTY;
            String title=one.getHoverName().getString();
            var nbt=StackData.hasTag(one)?StackData.getTag(one).copy():new CompoundTag();
            nbt.remove("Enchantments");
            nbt.remove("StoredEnchantments");
            nbt.remove("Unbreakable");
            var sheet=JsonTraitPaperItem.createItemSpecialPaper(key,title+" · 原生护甲",title,id,nbt);
            if (!caps.isEmpty()) StackData.getOrCreateTag(sheet).put(CAPS,caps.copy());
            var clean=sanitize(StackData.getTag(sheet));
            var source=proxy(clean);
            if (source.isEmpty() || !candidate(source)) return ItemStack.EMPTY;
            StackData.setTag(sheet, clean);
            StackData.getOrCreateTag(donor).putBoolean(CUT,true);
            return sheet;
        } catch (RuntimeException | LinkageError ex) {
            AboveTheMemeMod.LOGGER.warn("Cannot transfer armor {}",id,ex);
            return ItemStack.EMPTY;
        }
    }
    static CompoundTag sanitize(CompoundTag tag) {
        var result=new CompoundTag();
        if (!paper(tag) || ItemPowerActivation.spent(tag)) return result;
        String id=tag.getString(TAG_SOURCE_ITEM_ID);
        var rl=ResourceLocation.tryParse(id);
        if (id.length()>160 || rl==null || !rl.toString().equals(id) || !tag.getString(TAG_KEY_ID).equals(KEY+id)
                || net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(rl) && item(tag)==null) return result;
        for (String field : List.of(TAG_SOURCE_ITEM_NBT,CAPS)) {
            if (!tag.contains(field)) continue;
            if (!tag.contains(field,Tag.TAG_COMPOUND)) return new CompoundTag();
            var data=tag.getCompound(field);
            if (!ItemPowerActivation.portable(data) || data.contains("AttributeModifiers")
                    || data.contains("Unbreakable") || data.contains("Enchantments") || data.contains("StoredEnchantments")
                    || data.getInt("Damage")<0) return new CompoundTag();
            result.put(field,data.copy());
        }
        result.putString(TAG_SOURCE_ITEM_ID,id);
        result.putString(TAG_PAPER_KIND,KIND_ITEM_SPECIAL);
        result.putString(TAG_KEY_ID,KEY+id);
        for (var field : List.of(TAG_DISPLAY_LABEL,TAG_SOURCE_NAME)) {
            var value=tag.getString(field);
            if (!value.isEmpty()) result.putString(field,value.substring(0,Math.min(value.length(),128)));
        }
        ItemReturn.copySpecialOrigin(tag,result);
        return result;
    }
    static ItemStack proxy(CompoundTag tag) {
        if (item(tag)==null) return ItemStack.EMPTY;
        var clean=sanitize(tag);
        if (clean.isEmpty()) return ItemStack.EMPTY;
        try {
            var copy=PlayerUniversalTraitHandler.createProxyFromEntry(InheritanceEngine.sourceEntry(clean,false));
            return copy.isDamageableItem() && copy.getDamageValue()>=copy.getMaxDamage() ? ItemStack.EMPTY : copy;
        } catch (RuntimeException | LinkageError ex) { return ItemStack.EMPTY; }
    }
    static boolean matches(CompoundTag row) {
        var data=row.getCompound("paperTag");
        String key=row.getString("keyId");
        if (!key.startsWith(KEY) && !paper(data)) return true;
        return KIND_ITEM_SPECIAL.equals(row.getString("graftKind")) && key.equals(data.getString(TAG_KEY_ID))
                && !sanitize(data).isEmpty();
    }
    static boolean canAttach(ItemStack host,CompoundTag tag) {
        var armor=item(tag);
        if (armor==null || proxy(tag).isEmpty()) return false;
        var rows=ConceptItemGrafting.getGraftedTraitsTag(host);
        if (rows.size()>=64) return false;
        for (int i=0;i<rows.size();i++) {
            var other=item(rows.getCompound(i).getCompound("paperTag"));
            if (other!=null && other.getEquipmentSlot()==armor.getEquipmentSlot()) return false;
        }
        return true;
    }
    public static ItemStack preview(ItemStack carrier) {
        if (!InheritanceEngine.tagged(carrier)) return ItemStack.EMPTY;
        var rows=ConceptItemGrafting.getGraftedTraitsTag(carrier);
        for (int i=0;i<Math.min(64,rows.size());i++) {
            var row=rows.getCompound(i);
            if (row.getString("keyId").startsWith(KEY) && matches(row)) return proxy(row.getCompound("paperTag"));
        }
        return ItemStack.EMPTY;
    }
    static ListTag learned(LivingEntity target) {
        return target.getPersistentData().getList(LEARNED,Tag.TAG_COMPOUND);
    }
    static Component learn(LivingEntity target,ItemStack sheet) {
        var clean=sanitize(StackData.getTag(sheet));
        var armor=item(clean);
        var cap=SeveredCapabilityProvider.get(target).orElse(null);
        if (cap==null || armor==null || proxy(clean).isEmpty() || ConceptItemGrafting.hasAnyGraft(sheet)) return null;
        var list=learned(target);
        if (list.size()>=4) return null;
        for (int i=0;i<list.size();i++) {
            var earlier=item(list.getCompound(i));
            if (earlier!=null && earlier.getEquipmentSlot()==armor.getEquipmentSlot()) return null;
        }
        list.add(clean);
        target.getPersistentData().put(LEARNED,list);
        cap.addBorrowedSkillKey(clean.getString(TAG_KEY_ID));
        SeveredCapabilityProvider.syncToPersistentData(target,cap);
        ConceptKnifeDispatcher.syncSever(target);
        ArmorInheritance.refresh(target);
        return Component.literal(clean.getString(TAG_DISPLAY_LABEL));
    }
    static ItemStack take(LivingEntity target,String key) {
        var list=learned(target);
        for (int i=0;i<list.size();i++) {
            var tag=list.getCompound(i);
            if (!key.equals(tag.getString(TAG_KEY_ID))) continue;
            var clean=sanitize(tag);
            if (clean.isEmpty()) return ItemStack.EMPTY;
            var paper=new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
            StackData.setTag(paper, clean);
            remove(target,tag);
            return paper;
        }
        return ItemStack.EMPTY;
    }
    static void remove(LivingEntity target,CompoundTag tag) {
        var list=learned(target);
        if (!list.remove(tag)) return;
        if (list.isEmpty()) target.getPersistentData().remove(LEARNED);
        SeveredCapabilityProvider.get(target).ifPresent(cap -> {
            cap.removeBorrowedSkillKey(tag.getString(TAG_KEY_ID));
            SeveredCapabilityProvider.syncToPersistentData(target,cap);
            ConceptKnifeDispatcher.syncSever(target);
        });
        ArmorInheritance.refresh(target);
    }
    @net.neoforged.bus.api.SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST)
    public static void protectCutArmor(net.neoforged.neoforge.event.entity.living.ArmorHurtEvent event) {
        event.getArmorMap().forEach((slot,entry) -> {
            if(cut(entry.armorItemStack)) event.setNewDamage(slot,0);
        });
    }
}

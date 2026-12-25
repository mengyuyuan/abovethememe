package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.function.Predicate;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/** A narrowly scoped item identity. A carrier never becomes the donor globally.
 * Keep missing registry entries recoverable, but require a real, suitable item
 * for every actual use, both before and after a resource reload. */
record NativeItemSource(String prefix, Predicate<ItemStack> suitable) {
    private static final String CAPS="source_item_caps";

    boolean paper(CompoundTag tag) {
        return tag!=null && KIND_ITEM_SPECIAL.equals(tag.getString(TAG_PAPER_KIND))
                && tag.getString(TAG_KEY_ID).startsWith(prefix);
    }

    ItemStack capture(ItemStack donor,String key,String label) {
        if (donor.getCount()!=1 || !InheritanceEngine.canTransfer(donor)) return ItemStack.EMPTY;
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(donor.getItem());
        if (id==null || !key.equals(prefix+id)) return ItemStack.EMPTY;
        var one=donor.copy();
        String title=one.getHoverName().getString();
        var sheet=JsonTraitPaperItem.createItemSpecialPaper(key,title+" · "+label,title,id,PowerComponents.snapshot(one));
        var caps=StackData.serializeNBT(one).getCompound("ForgeCaps");
        if (!caps.isEmpty()) StackData.getOrCreateTag(sheet).put(CAPS,caps.copy());
        var clean=sanitize(StackData.getTag(sheet));
        if (proxy(clean).isEmpty()) return ItemStack.EMPTY;
        StackData.setTag(sheet, clean);
        return sheet;
    }

    CompoundTag sanitize(CompoundTag tag) {
        var result=new CompoundTag();
        if (!paper(tag) || ItemPowerActivation.spent(tag)) return result;
        var id=tag.getString(TAG_SOURCE_ITEM_ID);
        var rl=ResourceLocation.tryParse(id);
        if (id.length()>160 || rl==null || !rl.toString().equals(id)
                || !tag.getString(TAG_KEY_ID).equals(prefix+id)) return result;
        for (String field : List.of(TAG_SOURCE_ITEM_NBT,CAPS)) {
            if (!tag.contains(field)) continue;
            if (!tag.contains(field,Tag.TAG_COMPOUND)) return new CompoundTag();
            var data=tag.getCompound(field);
            if (!ItemPowerActivation.portable(data) || data.contains("AttributeModifiers")
                    || data.getAllKeys().stream().anyMatch(k->k.startsWith("abovethememe:"))) return new CompoundTag();
            result.put(field,data.copy());
        }
        result.putString(TAG_SOURCE_ITEM_ID,id);
        result.putString(TAG_PAPER_KIND,KIND_ITEM_SPECIAL);
        result.putString(TAG_KEY_ID,prefix+id);
        for (var field : List.of(TAG_DISPLAY_LABEL,TAG_SOURCE_NAME)) {
            var value=tag.getString(field);
            if (!value.isEmpty()) result.putString(field,value.substring(0,Math.min(value.length(),128)));
        }
        ItemReturn.copySpecialOrigin(tag,result);
        return result;
    }

    ItemStack proxy(CompoundTag tag) {
        var data=sanitize(tag);
        if (data.isEmpty()) return ItemStack.EMPTY;
        try {
            var id=ResourceLocation.tryParse(data.getString(TAG_SOURCE_ITEM_ID));
            if (!net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id)) return ItemStack.EMPTY;
            var stack=PlayerUniversalTraitHandler.createProxyFromEntry(InheritanceEngine.sourceEntry(data,false));
            return stack.is(net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).orElse(null)) && suitable.test(stack) ? stack : ItemStack.EMPTY;
        } catch (RuntimeException | LinkageError e) { return ItemStack.EMPTY; }
    }

    boolean matches(CompoundTag row) {
        var data=row.getCompound("paperTag");
        String key=row.getString("keyId");
        if (!key.startsWith(prefix) && !data.getString(TAG_KEY_ID).startsWith(prefix)) return true;
        return KIND_ITEM_SPECIAL.equals(row.getString("graftKind")) && key.equals(data.getString(TAG_KEY_ID))
                && !sanitize(data).isEmpty();
    }

    CompoundTag row(ItemStack host) {
        if (host==null || !StackData.hasTag(host) || !StackData.getTag(host).contains(ConceptItemGrafting.TAG_GRAFTED_TRAITS)) return null;
        var rows=ConceptItemGrafting.getGraftedTraitsTag(host);
        for (int i=0;i<Math.min(64,rows.size());i++) {
            var row=rows.getCompound(i);
            if (row.getString("keyId").startsWith(prefix)) return row;
        }
        return null;
    }

    boolean has(ItemStack host) { return row(host)!=null; }

    ItemStack preview(ItemStack host) {
        var entry=row(host);
        return entry!=null && host.getCount()==1 && matches(entry) ? proxy(entry.getCompound("paperTag")) : ItemStack.EMPTY;
    }


}

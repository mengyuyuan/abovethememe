package com.abovethememe.photo;

import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** Visible scalar variants only. The film never needs inventory NBT, a spell payload,
 * a player's custom name or a capability in order to draw an equipped item. */
final class PhotoWardrobe {
    private static final List<String> VARIANTS=List.of("Skin","skin","Color","color","Variant","variant",
            "Model","model","Mode","mode","Style","style","Texture","texture","Charged","Active","active");
    private static String key(EquipmentSlot slot) { return "Look"+slot.name(); }
    private static void variants(CompoundTag from,CompoundTag to) {
        for (String k:VARIANTS) {
            if (from.contains(k,1) || from.contains(k,2) || from.contains(k,3)) to.put(k,from.get(k).copy());
            else if (from.contains(k,8) && token(from.getString(k))) to.putString(k,from.getString(k));
        }
    }
    static boolean token(String v) {
        if (v.length()>96 || v.isEmpty() || v.contains("..")) return false;
        for (int i=0;i<v.length();i++) {
            char c=v.charAt(i);
            if (!(c>='a' && c<='z' || c>='A' && c<='Z' || c>='0' && c<='9' || "._/-:".indexOf(c)>=0)) return false;
        }
        return true;
    }
    static void capture(CompoundTag row,EquipmentSlot slot,ItemStack item) {
        if (item.isEmpty()) return;
        var look=new CompoundTag();
        try {
            var custom=new CompoundTag();
            variants(PhotoPort.tag(item),custom);
            if (!custom.isEmpty()) look.put("Variant",custom);
            int max=item.getMaxDamage();
            if (max>0 && item.getDamageValue()>0) look.putInt("Wear",Math.min(max,item.getDamageValue()));
            if (item.hasFoil()) look.putBoolean("Shine",true);
            PhotoPort.appearance(item,look);
        } catch (RuntimeException | LinkageError ignored) { /* a client-only model predicate */ }
        if (!look.isEmpty()) row.put(key(slot),look);
    }
    static void copy(CompoundTag raw,CompoundTag out,EquipmentSlot slot) {
        var k=key(slot);
        if (!raw.contains(k,10)) return;
        var from=raw.getCompound(k);
        var look=new CompoundTag();
        for (String field:List.of("Wear","Model","Dye")) if (from.contains(field,3)) look.putInt(field,from.getInt(field));
        if (from.getBoolean("Shine")) look.putBoolean("Shine",true);
        if (from.contains("Variant",10)) {
            var custom=new CompoundTag();
            variants(from.getCompound("Variant"),custom);
            if (!custom.isEmpty()) look.put("Variant",custom);
        }
        PhotoPort.copyLook(from,look);
        if (!look.isEmpty()) out.put(k,look);
    }
    static void dress(CompoundTag row,EquipmentSlot slot,ItemStack image) {
        if (image.isEmpty() || !row.contains(key(slot),10)) return;
        var look=row.getCompound(key(slot));
        try {
            if (look.contains("Variant",10)) variants(look.getCompound("Variant"),PhotoPort.edit(image));
            if (look.getInt("Wear")>0 && image.getMaxDamage()>0)
                image.setDamageValue(Math.min(image.getMaxDamage(),look.getInt("Wear")));
            PhotoPort.dress(image,look);
        } catch (RuntimeException | LinkageError ignored) { /* keep the native model */ }
    }
}

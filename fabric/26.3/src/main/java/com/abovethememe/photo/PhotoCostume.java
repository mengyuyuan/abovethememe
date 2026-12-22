package com.abovethememe.photo;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.*;
import net.minecraft.resources.Identifier;
import java.util.ArrayList;

final class PhotoCostume {
    private static final int MAX=16;
    static void capture(ItemStack item,CompoundTag out) {
        var id=item.get(DataComponents.ITEM_MODEL);
        if (id!=null && !id.equals(item.getItem().components().get(DataComponents.ITEM_MODEL)) &&
                PhotoWardrobe.token(id.toString())) out.putString("Asset",id.toString());
        var dye=item.get(DataComponents.DYED_COLOR);
        if (dye!=null) out.putInt("Dye",dye.rgb()&0xffffff);
        var m=item.get(DataComponents.CUSTOM_MODEL_DATA);
        if (m==null) return;
        for (int i=0;i<Math.min(m.floats().size(),MAX);i++) {
            float v=m.floats().get(i);
            if (Float.isFinite(v)) out.putFloat("F"+i,v);
        }
        for (int i=0;i<Math.min(m.flags().size(),MAX);i++) out.putBoolean("B"+i,m.flags().get(i));
        for (int i=0;i<Math.min(m.strings().size(),MAX);i++) {
            var value=m.strings().get(i);
            out.putString("S"+i,PhotoWardrobe.token(value)?value:"");
        }
        for (int i=0;i<Math.min(m.colors().size(),MAX);i++) out.putInt("C"+i,m.colors().get(i));
    }
    static void copy(CompoundTag from,CompoundTag out) {
        var asset=from.getStringOr("Asset","");
        if (PhotoWardrobe.token(asset)) out.putString("Asset",asset);
        if (!from.contains("F0") && !from.contains("B0") && !from.contains("S0") && !from.contains("C0")) return;
        for (int i=0;i<MAX;i++) {
            float v=from.getFloatOr("F"+i,Float.NaN);
            if (Float.isFinite(v)) out.putFloat("F"+i,v);
            if (from.contains("B"+i)) out.putBoolean("B"+i,from.getBooleanOr("B"+i,false));
            String text=from.getStringOr("S"+i,"");
            if (from.contains("S"+i)) out.putString("S"+i,PhotoWardrobe.token(text)?text:"");
            if (from.contains("C"+i)) out.putInt("C"+i,from.getIntOr("C"+i,0));
        }
    }
    static void apply(ItemStack item,CompoundTag n) {
        if (n.contains("Dye")) item.set(DataComponents.DYED_COLOR,new DyedItemColor(n.getIntOr("Dye",0)&0xffffff));
        if (n.getBooleanOr("Shine",false)) item.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);
        var asset=n.getStringOr("Asset","");
        var id=PhotoWardrobe.token(asset)?Identifier.tryParse(asset):null;
        if (id!=null) item.set(DataComponents.ITEM_MODEL,id);
        if (!n.contains("F0") && !n.contains("B0") && !n.contains("S0") && !n.contains("C0") && !n.contains("Model")) return;
        var floats=new ArrayList<Float>();
        var flags=new ArrayList<Boolean>();
        var strings=new ArrayList<String>();
        var colors=new ArrayList<Integer>();
        for (int i=0;i<MAX && n.contains("F"+i);i++) {
            var v=n.getFloatOr("F"+i,0);
            floats.add(Float.isFinite(v)?v:0f);
        }
        if (floats.isEmpty() && n.contains("Model")) floats.add((float)n.getIntOr("Model",0));
        for (int i=0;i<MAX && n.contains("B"+i);i++) flags.add(n.getBooleanOr("B"+i,false));
        for (int i=0;i<MAX && n.contains("S"+i);i++) {
            String text=n.getStringOr("S"+i,"");
            strings.add(PhotoWardrobe.token(text)?text:"");
        }
        for (int i=0;i<MAX && n.contains("C"+i);i++) colors.add(n.getIntOr("C"+i,0));
        item.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(floats,flags,strings,colors));
    }
}

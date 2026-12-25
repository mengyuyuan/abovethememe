package com.abovethememe.photo;

import net.minecraft.world.item.ItemStack;

final class WardrobeFixture {
    static void dress(ItemStack stack,int variant) {
        stack.getOrCreateTag().putInt("CustomModelData",variant);
        stack.getOrCreateTagElement("display").putInt("color",0xa32652);
        var tag=stack.getOrCreateTag();
        tag.putString("skin","test:storm");
        tag.putString("PrivatePayload","do not publish");
    }

    static boolean matches(ItemStack shown,int variant) {
        return shown.getTag().getInt("CustomModelData")==variant
                && shown.getTag().getCompound("display").getInt("color")==0xa32652
                && shown.getTag().getString("skin").equals("test:storm");
    }
}

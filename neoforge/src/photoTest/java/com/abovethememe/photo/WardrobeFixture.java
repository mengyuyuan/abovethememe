package com.abovethememe.photo;

import net.minecraft.world.item.ItemStack;
import com.abovethememe.port.StackData;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.DyedItemColor;

final class WardrobeFixture {
    static void dress(ItemStack stack,int variant) {
        stack.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(variant));
        stack.set(DataComponents.DYED_COLOR,new DyedItemColor(0xa32652,false));
        var tag=StackData.getOrCreateTag(stack);
        tag.putString("skin","test:storm");
        tag.putString("PrivatePayload","do not publish");
    }

    static boolean matches(ItemStack shown,int variant) {
        return shown.get(DataComponents.CUSTOM_MODEL_DATA).value()==variant
                && shown.get(DataComponents.DYED_COLOR).rgb()==0xa32652
                && StackData.getTag(shown).getString("skin").equals("test:storm");
    }
}

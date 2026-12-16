package com.abovethememe.mixin;

import com.abovethememe.photo.PhotoCues;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
abstract class PhotoItemMergeMixin {
    @Inject(method="merge(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/world/item/ItemStack;)V",at=@At("RETURN"))
    private static void above$joinDrops(ItemEntity into,ItemStack stack,ItemEntity from,ItemStack other,CallbackInfo ci) {
        PhotoCues.merge(into,from);
    }
}

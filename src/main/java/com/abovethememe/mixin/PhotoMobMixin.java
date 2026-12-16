package com.abovethememe.mixin;

import com.abovethememe.photo.PhotoFold;
import com.abovethememe.photo.PhotoCues;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
abstract class PhotoMobMixin {
    @Inject(method="setItemSlot",at=@At("RETURN"))
    private void above$photoEquip(EquipmentSlot slot,ItemStack stack,CallbackInfo ci) {
        var mob=(Mob)(Object)this;
        if (PhotoCues.watching(mob)) PhotoFold.changed(mob);
    }
    @Inject(method="setAggressive",at=@At("HEAD"))
    private void above$photoRaise(boolean raised,CallbackInfo ci) {
        var mob=(Mob)(Object)this;
        if (mob.isAggressive()!=raised && PhotoCues.watching(mob)) PhotoFold.changed(mob);
    }
    @Inject(method="setLeftHanded",at=@At("HEAD"))
    private void above$photoLeft(boolean left,CallbackInfo ci) {
        var mob=(Mob)(Object)this;
        if (mob.isLeftHanded()!=left && PhotoCues.watching(mob)) PhotoFold.changed(mob);
    }
}

package com.abovethememe.mixin;

import com.abovethememe.photo.PhotoCues;
import com.abovethememe.photo.PhotoFold;
import net.minecraft.world.entity.npc.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Villager.class)
abstract class PhotoVillagerMixin {
    @Inject(method="playWorkSound",at=@At("HEAD"))
    private void above$photoWork(CallbackInfo ci) {
        var actor=(Villager)(Object)this;
        PhotoCues.action(actor,"Work");
        PhotoFold.changed(actor);
    }
    @Inject(method="setVillagerData",at=@At("RETURN"))
    private void above$photoJob(VillagerData data,CallbackInfo ci) {
        var actor=(Villager)(Object)this;
        if (PhotoCues.watching(actor)) PhotoFold.changed(actor);
    }
}

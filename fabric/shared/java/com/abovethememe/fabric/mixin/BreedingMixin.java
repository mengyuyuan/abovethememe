package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.animal.Animal;

@Mixin(Animal.class)
abstract class BreedingMixin {
    @Inject(method="finalizeSpawnChildFromBreeding",at=@At("HEAD"))
    private void oob$birth(ServerLevel level,Animal partner,AgeableMob child,CallbackInfo ci) {
        if(child!=null) Platform.EVENT_BUS.post(new BabyEntitySpawnEvent((Animal)(Object)this,child));
    }
}

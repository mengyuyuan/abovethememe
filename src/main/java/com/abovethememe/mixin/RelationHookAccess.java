package com.abovethememe.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(FishingHook.class)
public interface RelationHookAccess {
    @Invoker("setHookedEntity") void abovethememe$connectHook(Entity end);
}

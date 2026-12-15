package com.abovethememe.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(FollowOwnerGoal.class)
public interface OwnerFollowAccess {
    @Accessor("tamable") TamableAnimal above$pet();
    @Accessor("owner") LivingEntity above$owner();
    @Accessor("speedModifier") double above$speed();
    @Accessor("startDistance") float above$start();
    @Accessor("stopDistance") float above$stop();
}

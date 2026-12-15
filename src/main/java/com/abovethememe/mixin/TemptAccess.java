package com.abovethememe.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The game's own hand test covers both Ingredient and Predicate based versions. */
@Mixin(TemptGoal.class)
public interface TemptAccess {
    @Accessor("mob") PathfinderMob above$mob();
    @Accessor("player") Player above$player();
    @Accessor("speedModifier") double above$speed();
    @Invoker("shouldFollow") boolean above$accepts(LivingEntity carrier);
}

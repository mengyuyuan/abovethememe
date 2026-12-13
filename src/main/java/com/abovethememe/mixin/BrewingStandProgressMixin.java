package com.abovethememe.mixin;

import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Vanilla saves BrewTime and the ingredient slot but not this in-flight consistency check. */
@Mixin(BrewingStandBlockEntity.class)
public interface BrewingStandProgressMixin {
    @Accessor("brewTime") int above$time();
    @Accessor("brewTime") void above$time(int time);
    @Accessor("ingredient") Item above$ingredient();
    @Accessor("fuel") int above$fuel();

    @Accessor("ingredient")
    void abovethememe$restoreIngredient(Item ingredient);
}

package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.MaterialRecipe;
import com.mojang.datafixers.util.Pair;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** FastRecipeSearch replaces both vanilla lookup methods rather than calling super. */
@Pseudo
@Mixin(targets = "fast.fastrecipesearch.RecipeManager", remap = false)
public abstract class IndexedMaterialMixin {
    @Inject(method = {"m_44015_", "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;)Ljava/util/Optional;"},
            at = @At("HEAD"), cancellable = true, require = 0)
    private void above$lookup(RecipeType<?> type, Container input, Level level, CallbackInfoReturnable<Optional<?>> cir) {
        if (type == RecipeType.CRAFTING && input instanceof CraftingContainer grid) {
            var material = MaterialRecipe.find((RecipeManager)(Object)this, grid, level);
            if (material != null) cir.setReturnValue(material);
        }
    }

    @Inject(method = {"m_220248_", "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;"},
            at = @At("HEAD"), cancellable = true, require = 0)
    private void above$cached(RecipeType<?> type, Container input, Level level, ResourceLocation last,
                               CallbackInfoReturnable<Optional<?>> cir) {
        if (type == RecipeType.CRAFTING && input instanceof CraftingContainer grid) {
            var material = MaterialRecipe.find((RecipeManager)(Object)this, grid, level);
            if (material != null) cir.setReturnValue(material.map(r -> Pair.of(r.getId(), r)));
        }
    }

    @Inject(method = {"m_44056_", "getRecipesFor"}, at = @At("HEAD"), cancellable = true, require = 0)
    private void above$all(RecipeType<?> type, Container input, Level level, CallbackInfoReturnable<java.util.List<?>> cir) {
        if (type == RecipeType.CRAFTING && input instanceof CraftingContainer grid) {
            var materials = MaterialRecipe.all((RecipeManager)(Object)this, grid, level);
            if (materials != null) cir.setReturnValue(materials);
        }
    }
}

package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.IngredientPower;
import com.mojang.datafixers.util.Pair;
import net.minecraft.resources.ResourceLocation;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.abovethememe.core.conceptknife.RecipeProjection;
import com.abovethememe.core.conceptknife.MaterialRecipe;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.NonNullList;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.Optional;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RecipeManager.class)
public abstract class IngredientRemainderMixin {
    @Inject(method="getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;)Ljava/util/Optional;",at=@At("HEAD"),cancellable=true)
    private void above$materialLookup(RecipeType<?> type, Container input, Level level,
                                       CallbackInfoReturnable<Optional<?>> cir) {
        if (type == RecipeType.CRAFTING && input instanceof CraftingContainer grid) {
            var result = MaterialRecipe.find((RecipeManager)(Object)this, grid, level);
            if (result != null) cir.setReturnValue(result);
        }
    }

    // Preview and ResultSlot's second lookup for remainders must agree. Also guard the
    // cached lookup and all-matches API, which can otherwise still pick e.g. oak planks.
    @Inject(method="getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;)Ljava/util/Optional;",
            at=@At("HEAD"),cancellable=true)
    private void abovethememe$reserveBlade(RecipeType<?> type, Container inputs, Level level,
                                             CallbackInfoReturnable<Optional<?>> cir) {
        if (type == RecipeType.CRAFTING && inputs instanceof CraftingContainer grid && ConceptBladeAttachment.hasAttachment(grid)) {
            cir.setReturnValue(ConceptBladeAttachment.attachedRecipe((RecipeManager)(Object)this, grid, level));
        }
    }

    @Inject(method="getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;",
            at=@At("HEAD"),cancellable=true)
    private void abovethememe$reserveCachedBlade(RecipeType<?> type, Container inputs, Level level, ResourceLocation lastRecipe,
                                                  CallbackInfoReturnable<Optional<?>> cir) {
        if (type == RecipeType.CRAFTING && inputs instanceof CraftingContainer grid && ConceptBladeAttachment.hasAttachment(grid)) {
            var recipe = ConceptBladeAttachment.attachedRecipe((RecipeManager)(Object)this, grid, level);
            cir.setReturnValue(recipe.map(r -> Pair.of(r.getId(), r)));
        } else if (type == RecipeType.CRAFTING && inputs instanceof CraftingContainer grid) {
            var material = MaterialRecipe.find((RecipeManager)(Object)this, grid, level);
            if (material != null) cir.setReturnValue(material.map(r -> Pair.of(r.getId(), r)));
        }
    }

    @Inject(method="getRecipesFor",at=@At("HEAD"),cancellable=true)
    private void abovethememe$reserveAllBlades(RecipeType<?> type, Container inputs, Level level,
                                                CallbackInfoReturnable<List<?>> cir) {
        if (type == RecipeType.CRAFTING && inputs instanceof CraftingContainer grid && ConceptBladeAttachment.hasAttachment(grid)) {
            var recipe = ConceptBladeAttachment.attachedRecipe((RecipeManager)(Object)this, grid, level);
            cir.setReturnValue(recipe.stream().toList());
        } else if (type == RecipeType.CRAFTING && inputs instanceof CraftingContainer grid) {
            var materials = MaterialRecipe.all((RecipeManager)(Object)this, grid, level);
            if (materials != null) cir.setReturnValue(materials);
        }
    }

    @Inject(method="getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;)Ljava/util/Optional;",
            at=@At("RETURN"),cancellable=true)
    private void abovethememe$prefer(RecipeType<?> type, Container inputs, Level world,
                                     CallbackInfoReturnable<Optional<?>> cir) {
        if (type!=RecipeType.CRAFTING || !(inputs instanceof CraftingContainer grid)
                || !(cir.getReturnValue().orElse(null) instanceof CraftingRecipe nativeRecipe)) return;
        var winner=IngredientPower.preferMaterial(nativeRecipe,grid,world);
        if (winner!=nativeRecipe) cir.setReturnValue(Optional.of(winner));
    }

    @WrapOperation(method="getRemainingItemsFor",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/crafting/Recipe;getRemainingItems(Lnet/minecraft/world/Container;)Lnet/minecraft/core/NonNullList;"))
    private NonNullList<ItemStack> abovethememe$remainders(Recipe<?> recipe, Container inputs,
                                                         Operation<NonNullList<ItemStack>> original) {
        return original.call(recipe,recipe instanceof CraftingRecipe crafting && inputs instanceof CraftingContainer grid
                ? RecipeProjection.project(crafting,grid) : inputs);
    }

    @Inject(method={"replaceRecipes","apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V"},at=@At("RETURN"))
    private void abovethememe$invalidate(CallbackInfo ci) {
        IngredientPower.invalidate();
    }
}

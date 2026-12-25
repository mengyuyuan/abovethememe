package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.MaterialRecipe;
import java.util.Optional;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** FastSuite overrides the cached lookup and can skip all vanilla recipe predicates. */
@Pseudo
@Mixin(targets = "dev.shadowsoffire.fastsuite.AuxRecipeManager", remap = false)
public abstract class IndexedMaterialMixin {
    @Inject(method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/item/crafting/RecipeInput;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/crafting/RecipeHolder;)Ljava/util/Optional;",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void above$lookup(RecipeType<?> type, RecipeInput input, Level level, RecipeHolder<?> last,
                               CallbackInfoReturnable<Optional<?>> cir) {
        if (type == RecipeType.CRAFTING && input instanceof CraftingInput grid) {
            var material = MaterialRecipe.find((RecipeManager)(Object)this, grid, level);
            if (material != null) cir.setReturnValue(material);
        }
    }

    @Inject(method = "getRecipesFor", at = @At("HEAD"), cancellable = true, require = 0)
    private void above$all(RecipeType<?> type, RecipeInput input, Level level, CallbackInfoReturnable<java.util.List<?>> cir) {
        if (type == RecipeType.CRAFTING && input instanceof CraftingInput grid) {
            var materials = MaterialRecipe.all((RecipeManager)(Object)this, grid, level);
            if (materials != null) cir.setReturnValue(materials);
        }
    }
}

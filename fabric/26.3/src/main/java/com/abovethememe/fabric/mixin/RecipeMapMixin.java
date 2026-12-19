package com.abovethememe.fabric.mixin;

import com.abovethememe.core.conceptknife.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RecipeMap.class)
abstract class RecipeMapMixin {
    @Inject(method="getRecipesFor",at=@At("HEAD"),cancellable=true)
    private void above$allBlades(RecipeType<?> type,RecipeInput input,Level world,
            CallbackInfoReturnable<java.util.stream.Stream<?>> cir) {
        if (type==RecipeType.CRAFTING && input instanceof CraftingInput grid && world instanceof ServerLevel server
                && ConceptBladeAttachment.hasAttachment(grid)) {
            cir.setReturnValue(ConceptBladeAttachment.attachedRecipe(server.recipeAccess(),grid,world).stream());
        }
    }
}

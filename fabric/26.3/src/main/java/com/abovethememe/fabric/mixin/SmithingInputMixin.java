package com.abovethememe.fabric.mixin;

import com.abovethememe.core.conceptknife.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SmithingRecipe.class)
interface SmithingInputMixin {
    @ModifyVariable(method="matches(Lnet/minecraft/world/item/crafting/SmithingRecipeInput;Lnet/minecraft/world/level/Level;)Z",
            at=@At("HEAD"),argsOnly=true)
    private SmithingRecipeInput above$match(SmithingRecipeInput grid) {
        return (SmithingRecipeInput) SmithingParts.inputs(grid);
    }
}

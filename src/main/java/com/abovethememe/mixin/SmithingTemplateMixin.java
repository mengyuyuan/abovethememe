package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.SmithingParts;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import net.minecraft.world.item.crafting.SmithingTrimRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin({SmithingTransformRecipe.class, SmithingTrimRecipe.class})
public abstract class SmithingTemplateMixin {
    @ModifyVariable(method="isTemplateIngredient",at=@At("HEAD"),argsOnly=true)
    private ItemStack abovethememe$template(ItemStack host) { return SmithingParts.template(host); }

    @ModifyVariable(method={"matches","assemble"},at=@At("HEAD"),argsOnly=true)
    private Container abovethememe$recipe(Container slots) { return SmithingParts.inputs(slots); }
}

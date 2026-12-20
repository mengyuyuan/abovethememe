package com.abovethememe.mixin.client;

import com.abovethememe.client.gui.PaperThreads;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Keep the actual vanilla sleeve and hand underneath the floating page. Render argument only. */
@Mixin(ItemInHandRenderer.class)
abstract class PaperHandMixin {
    @ModifyVariable(method="renderArmWithItem", at=@At("HEAD"), argsOnly=true, ordinal=0)
    private ItemStack above$unfoldSheet(ItemStack stack) {
        return PaperThreads.showPage(stack) ? ItemStack.EMPTY : stack;
    }
}

package com.abovethememe.mixin.client;

import com.abovethememe.client.gui.PaperFolio;
import com.abovethememe.client.gui.PaperThreads;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Keep the actual vanilla sleeve and hand underneath the floating page. Render argument only. */
@Mixin(ItemInHandRenderer.class)
abstract class PaperHandMixin {
    @Unique private boolean above$holdingPaper;

    @ModifyVariable(method="renderArmWithItem", at=@At("HEAD"), argsOnly=true, ordinal=0)
    private ItemStack above$unfoldSheet(ItemStack stack) {
        above$holdingPaper=PaperThreads.showPage(stack);
        return above$holdingPaper ? ItemStack.EMPTY : stack;
    }

    // The player's own arm transform is still on the stack here, including bob, turn, equip and attack.
    @Inject(method="renderPlayerArm",at=@At("TAIL"))
    private void above$onPalm(PoseStack poses,MultiBufferSource buffers,int light,float equip,float swing,
                              HumanoidArm arm,CallbackInfo ci) {
        PaperFolio.draw(poses,buffers,arm,swing,above$holdingPaper);
    }
}

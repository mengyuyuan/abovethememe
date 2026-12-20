package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Shadow;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.abovethememe.fabric.client.TooltipContext;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

@Mixin(AbstractContainerScreen.class)
abstract class InventoryTooltipMixin {
    @Shadow protected Slot hoveredSlot;

    @WrapMethod(method="renderTooltip")
    private void oob$inventory(GuiGraphics gui,int x,int y,Operation<Void> render) {
        if(hoveredSlot==null || !hoveredSlot.hasItem()) render.call(gui,x,y);
        else TooltipContext.show(hoveredSlot.getItem(),()->render.call(gui,x,y));
    }
}

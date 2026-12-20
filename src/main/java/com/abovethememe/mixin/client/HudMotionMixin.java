package com.abovethememe.mixin.client;

import com.abovethememe.client.gui.AnomalyHud;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Move vanilla artwork and its decoration together, including absorption and blink layers. */
@Mixin(Gui.class)
abstract class HudMotionMixin {
    @ModifyVariable(method="renderSlot",at=@At("HEAD"),argsOnly=true,ordinal=1)
    private int oob$slotY(int y,GuiGraphics gui,int x) {
        return y+AnomalyHud.offset(x,false);
    }

    @ModifyVariable(method="renderHeart",at=@At("HEAD"),argsOnly=true,ordinal=1)
    private int oob$heartY(int y,GuiGraphics gui,@Coerce Object type,int x) {
        return y+AnomalyHud.offset(x,true);
    }
}

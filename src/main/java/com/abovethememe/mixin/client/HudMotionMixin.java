package com.abovethememe.mixin.client;

import com.abovethememe.client.gui.AnomalyHud;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Move vanilla artwork and its decoration together, including absorption and blink layers. */
@Mixin(Gui.class)
abstract class HudMotionMixin {
    @ModifyExpressionValue(method="renderPlayerHealth",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/player/Player;getHealth()F"))
    private float oob$heartPoints(float actual) { return AnomalyHud.heartPoints(actual); }

    @ModifyExpressionValue(method="renderPlayerHealth",at=@At(value="INVOKE",
            target="Ljava/lang/Math;max(FF)F",remap=false))
    private float oob$heartRows(float actual) { return AnomalyHud.heartCapacity(actual); }

    @ModifyExpressionValue(method="renderPlayerHealth",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/player/Player;getAbsorptionAmount()F"))
    private float oob$absorptionRows(float actual) { return AnomalyHud.heartCapacity(actual); }

    @ModifyVariable(method="renderSlot",at=@At("HEAD"),argsOnly=true,ordinal=1)
    private int oob$slotY(int y,GuiGraphics gui,int x) {
        return y+AnomalyHud.offset(x,false);
    }

    @ModifyVariable(method="renderHeart",at=@At("HEAD"),argsOnly=true,ordinal=1)
    private int oob$heartY(int y,GuiGraphics gui,@Coerce Object type,int x) {
        return y+AnomalyHud.offset(x,true);
    }
}

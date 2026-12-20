package com.abovethememe.mixin.client;

import com.abovethememe.client.gui.AnomalyHud;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Forge 47 draws the player's hearts in its own overlay instead of Gui.renderPlayerHealth. */
@Mixin(value = ForgeGui.class, remap = false)
abstract class ForgeHealthRowsMixin {
    @ModifyVariable(method="renderHealth", at=@At("STORE"), index=5)
    private int oob$health(int current) { return (int)Math.ceil(AnomalyHud.heartPoints(current)); }

    @ModifyVariable(method="renderHealth", at=@At("STORE"), index=9)
    private float oob$capacity(float max) { return AnomalyHud.heartCapacity(max); }

    @ModifyVariable(method="renderHealth", at=@At("STORE"), index=10)
    private int oob$absorption(int extra) { return (int)AnomalyHud.heartCapacity(extra); }
}

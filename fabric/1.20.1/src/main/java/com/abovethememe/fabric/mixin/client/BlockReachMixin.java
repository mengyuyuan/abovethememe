package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.abovethememe.fabric.GameAttributes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;

@Mixin(MultiPlayerGameMode.class)
abstract class BlockReachMixin {
    @ModifyReturnValue(method="getPickRange",at=@At("RETURN"))
    private float oob$block(float original) {
        return Math.max(0,original+(float)GameAttributes.adjustment(Minecraft.getInstance().player,GameAttributes.BLOCK_REACH));
    }
}

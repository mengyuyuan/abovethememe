package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.abovethememe.fabric.GameAttributes;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(ServerPlayerGameMode.class)
abstract class MiningReachMixin {
    @Shadow @Final protected ServerPlayer player;

    @ModifyExpressionValue(method="handleBlockBreakAction",at=@At(value="FIELD",
            target="Lnet/minecraft/server/network/ServerGamePacketListenerImpl;MAX_INTERACTION_DISTANCE:D"))
    private double oob$handleBlockBreakAction(double limit) {
        return GameAttributes.serverLimit(limit,player,GameAttributes.BLOCK_REACH);
    }
}

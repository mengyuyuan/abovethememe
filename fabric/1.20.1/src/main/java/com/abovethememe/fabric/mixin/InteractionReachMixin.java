package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Shadow;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.abovethememe.fabric.GameAttributes;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class InteractionReachMixin {
    @Shadow public ServerPlayer player;

    @ModifyExpressionValue(method="handleUseItemOn",at=@At(value="FIELD",
            target="Lnet/minecraft/server/network/ServerGamePacketListenerImpl;MAX_INTERACTION_DISTANCE:D"))
    private double oob$handleUseItemOn(double limit) {
        return GameAttributes.serverLimit(limit,player,GameAttributes.BLOCK_REACH);
    }

    @ModifyExpressionValue(method="handleInteract",at=@At(value="FIELD",
            target="Lnet/minecraft/server/network/ServerGamePacketListenerImpl;MAX_INTERACTION_DISTANCE:D"))
    private double oob$handleInteract(double limit) {
        return GameAttributes.serverLimit(limit,player,GameAttributes.ENTITY_REACH);
    }

    @ModifyConstant(method="handleUseItemOn",constant=@Constant(doubleValue=64D))
    private double oob$use(double limit) {
        return GameAttributes.serverLimit(limit,player,GameAttributes.BLOCK_REACH);
    }
}

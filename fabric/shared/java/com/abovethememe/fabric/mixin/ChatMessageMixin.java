package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.Shadow;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.network.chat.PlayerChatMessage;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class ChatMessageMixin {
    @Shadow public ServerPlayer player;

    @WrapMethod(method="broadcastChatMessage")
    private void oob$chat(PlayerChatMessage message,Operation<Void> next) {
        var original=message.decoratedContent();
        var chat=Platform.EVENT_BUS.fire(new ServerChatEvent(player,message.signedContent(),original));
        if(!chat.isCanceled()) next.call(original.equals(chat.getMessage())?message:message.withUnsignedContent(chat.getMessage()));
    }
}

package com.abovethememe.mixin.client;

import java.util.List;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ChatComponent.class)
public interface ChatLinesAccess {
    @Accessor("trimmedMessages") List<GuiMessage.Line> above$lines();
    @Invoker("getLineHeight") int above$lineHeight();
}

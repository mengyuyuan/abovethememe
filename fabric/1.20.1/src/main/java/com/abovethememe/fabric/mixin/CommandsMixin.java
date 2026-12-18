package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.mojang.brigadier.ParseResults;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

@Mixin(Commands.class)
abstract class CommandsMixin {
    @Inject(method="performCommand",at=@At("HEAD"))
    private void oob$command(ParseResults<CommandSourceStack> command,String input,CallbackInfoReturnable<Integer> ci) {
        Platform.EVENT_BUS.post(new CommandEvent(command));
    }
}

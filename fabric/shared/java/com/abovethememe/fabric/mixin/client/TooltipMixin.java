package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Shadow;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.abovethememe.fabric.client.TooltipContext;
import com.mojang.datafixers.util.Either;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.*;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import java.util.*;

@Mixin(GuiGraphics.class)
abstract class TooltipMixin {
    @Shadow private void renderTooltipInternal(Font font,List<ClientTooltipComponent> lines,int x,int y,ClientTooltipPositioner pos) {
        throw new AssertionError();
    }

    @WrapMethod(method="renderTooltip(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;II)V")
    private void oob$item(Font font,ItemStack item,int x,int y,Operation<Void> next) {
        TooltipContext.show(item,()->next.call(font,item,x,y));
    }

    @Inject(method="renderTooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;Ljava/util/Optional;II)V",
            at=@At("HEAD"),cancellable=true)
    private void oob$elements(Font font,List<Component> lines,Optional<TooltipComponent> image,int x,int y,CallbackInfo ci) {
        var item=TooltipContext.current();
        if(item.isEmpty()) return;
        var elements=new ArrayList<Either<FormattedText,TooltipComponent>>(lines.size()+3);
        for(var line:lines) elements.add(Either.left(line));
        image.ifPresent(value->elements.add(Math.min(1,elements.size()),Either.right(value)));
        int width=((GuiGraphics)(Object)this).guiWidth();
        var gather=Platform.EVENT_BUS.fire(new RenderTooltipEvent.GatherComponents(item,elements,width));
        ci.cancel();
        if(gather.isCanceled()) return;
        var parts=new ArrayList<ClientTooltipComponent>();
        for(var line:elements) {
            line.ifLeft(text->{
                if(font.width(text)>width-24) {
                    for(var wrapped:font.split(text,Math.max(1,width-24))) parts.add(ClientTooltipComponent.create(wrapped));
                } else parts.add(ClientTooltipComponent.create(Language.getInstance().getVisualOrder(text)));
            }).ifRight(extra->parts.add(ClientTooltipComponent.create(extra)));
        }
        renderTooltipInternal(font,parts,x,y,DefaultTooltipPositioner.INSTANCE);
    }

    @WrapMethod(method="renderTooltipInternal")
    private void oob$layout(Font font,List<ClientTooltipComponent> lines,int x,int y,ClientTooltipPositioner positioner,
            Operation<Void> next) {
        var event=Platform.EVENT_BUS.fire(new RenderTooltipEvent.Pre(TooltipContext.current(),lines,y));
        if(!event.isCanceled()) next.call(font,lines,x,event.y,positioner);
    }
}

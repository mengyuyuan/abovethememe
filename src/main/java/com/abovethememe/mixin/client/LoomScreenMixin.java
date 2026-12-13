package com.abovethememe.mixin.client;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.core.conceptknife.LoomSession;
import com.abovethememe.network.LoomPatternsPacket;
import com.abovethememe.network.ModNetwork;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.LoomScreen;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.inventory.LoomMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LoomScreen.class)
public abstract class LoomScreenMixin {
    @org.spongepowered.asm.mixin.Shadow private int startRow;
    @org.spongepowered.asm.mixin.Shadow private boolean displayPatterns;

    @org.spongepowered.asm.mixin.injection.Inject(method="render",at=@At("TAIL"))
    private void abovethememe$patternNames(net.minecraft.client.gui.GuiGraphics g,int mouseX,int mouseY,float partial,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        var screen=(LoomScreen)(Object)this;
        var menu=screen.getMenu();
        var session=LoomSession.of(menu);
        if (!displayPatterns || !session.extended() || !ConceptSight.canSee(Minecraft.getInstance().player)) return;
        var choices=menu.getSelectablePatterns();
        int originX=screen.getGuiLeft()+60,originY=screen.getGuiTop()+13;
        int chosen=menu.getSelectedBannerPatternIndex();
        int first=startRow*4;
        for (int i=first;i<Math.min(first+16,choices.size());i++) {
            int x=originX+(i%4)*14,y=originY+((i-first)/4)*14;
            if (session.shared(choices.get(i))) g.fill(x+2,y+12,x+12,y+13,0xFF52DDCF);
            if (mouseX>=x && mouseX<x+14 && mouseY>=y && mouseY<y+14) chosen=i;
        }
        boolean explicit=!menu.getPatternSlot().getItem().isEmpty();
        if (chosen<0 || chosen>=choices.size() || !explicit && !session.shared(choices.get(chosen))) return;
        var id=LoomSession.id(choices.get(chosen));
        if (id==null) return;
        var dye=menu.getDyeSlot().getItem().getItem() instanceof net.minecraft.world.item.DyeItem d ? d.getDyeColor()
                : net.minecraft.world.item.DyeColor.WHITE;
        String translation="block.minecraft.banner."+id.getPath()+"."+dye.getName();
        var title=net.minecraft.network.chat.Component.translatableWithFallback(translation,id.getPath());
        var label=net.minecraft.network.chat.Component.literal(explicit ? "嫁接图案" : "共享图案");
        int left=screen.getGuiLeft()+screen.getXSize()+7;
        int top=screen.getGuiTop()+4;
        var font=Minecraft.getInstance().font;
        int width=Math.min(127,screen.width-left-6);
        if (width<96) {
            int dx=mouseX-originX,dy=mouseY-originY;
            if (dx>=0 && dx<56 && dy>=0 && dy<56)
                g.renderComponentTooltip(font,java.util.List.of(title,label.withStyle(net.minecraft.ChatFormatting.AQUA)),mouseX,mouseY);
            return;
        }
        int accent=explicit ? 0xFFCBA2FF : 0xFF71E4D6;
        g.fill(left,top,left+width,top+54,0xEA0E1928);
        g.fill(left,top,left+2,top+54,accent);
        g.fill(left+8,top+20,left+width-8,top+21,0x60466072);
        g.drawString(font,label,left+8,top+7,accent,false);
        g.drawString(font,font.plainSubstrByWidth(title.getString(),width-15),left+8,top+26,0xFFF3F7FA,false);
        g.drawString(font,font.plainSubstrByWidth(id.getNamespace(),width-15),left+8,top+39,0xFF97B1CF,false);
    }

    @WrapOperation(method="mouseClicked",at=@At(value="INVOKE",target=
            "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;handleInventoryButtonClick(II)V"))
    private void abovethememe$choose(MultiPlayerGameMode game,int container,int index,Operation<Void> original) {
        var user=Minecraft.getInstance().player;
        if (user!=null && user.containerMenu instanceof LoomMenu loom && loom.containerId==container
                && (LoomSession.of(loom).extended() || index>Byte.MAX_VALUE)
                && index>=0 && index<loom.getSelectablePatterns().size()) {
            var key=LoomSession.id(loom.getSelectablePatterns().get(index));
            if (key!=null) ModNetwork.sendToServer(new LoomPatternsPacket.Choose(container,key));
            return;
        }
        original.call(game,container,index);
    }
}

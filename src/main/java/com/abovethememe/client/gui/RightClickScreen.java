package com.abovethememe.client.gui;

import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** A layer keeps the inventory and its carried paper alive while the server awaits one choice. */
final class RightClickScreen extends Screen {
    private static final String[] ACTIONS={"换触发","替换右键","一起执行"};
    private static final String[] NOTES={"右键打开界面，技能键发动技能","右键发动技能，技能键打开界面","一次右键打开界面，同时发动技能"};
    private final OpenTraitSeverScreenPacket preview;
    private int x,y,w;
    private boolean sent;

    private RightClickScreen(OpenTraitSeverScreenPacket preview) {
        super(Component.literal("两种用法共用右键"));
        this.preview=preview;
    }

    static void open(Minecraft mc,OpenTraitSeverScreenPacket preview) {
        if (mc.player==null || mc.player.containerMenu.containerId!=preview.entityId() || preview.entries().size()!=1) return;
        if (mc.screen instanceof RightClickScreen) mc.popGuiLayer();
        mc.pushGuiLayer(new RightClickScreen(preview));
    }

    @Override protected void init() {
        w=Math.min(width-14,334);
        x=(width-w)/2;
        y=(height-202)/2;
    }

    @Override public boolean isPauseScreen() { return false; }

    private void answer(int choice) {
        if (sent) return;
        sent=true;
        ModNetwork.sendToServer(new SeverTraitRequestPacket(preview.targetMode(),preview.entityId(),preview.targetPos(),
                SeverTraitRequestPacket.ACTION_RULE,choice,preview.entries().get(0).keyId(),0));
        minecraft.popGuiLayer();
    }

    @Override public void onClose() { answer(0); }

    private int hover(double mx,double my) {
        if (mx<x+10 || mx>=x+w-10) return 0;
        for (int i=0;i<3;i++) {
            int top=y+78+i*31;
            if (my>=top && my<top+27) return i+1;
        }
        return 0;
    }

    @Override public boolean mouseClicked(double mx,double my,int button) {
        if (button==0) {
            int choice=hover(mx,my);
            if (choice!=0) answer(choice);
            else if (mx>=x && mx<x+w && my>=y+173 && my<y+202) onClose();
        }
        return true;
    }

    @Override public boolean keyPressed(int key,int scan,int mods) {
        if (key>=GLFW.GLFW_KEY_1 && key<=GLFW.GLFW_KEY_3) answer(key-GLFW.GLFW_KEY_0);
        else if (key==GLFW.GLFW_KEY_ESCAPE) onClose();
        return true;
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        g.fill(0,0,width,height,0xB406101B);
        g.fill(x-1,y-1,x+w+1,y+203,0xFF445E70);
        g.fill(x,y,x+w,y+202,0xFF0D1A27);
        g.fill(x,y,x+w,y+2,0xFF60E5C8);
        g.drawString(font,"概念刀   /   右键接法",x+13,y+12,0xFF73E7CE);
        var name=font.plainSubstrByWidth(preview.entityName(),w-150);
        g.drawString(font,name,x+w-13-font.width(name),y+12,0xFFBED2E2);
        var row=preview.entries().get(0);
        g.drawString(font,"两种用法共用对空右键",x+13,y+30,0xFFF8D392);
        String ui="打开 "+row.detail(),skill=row.title();
        g.drawString(font,font.plainSubstrByWidth("当前    "+(row.traitBit()==1 ? skill : ui),w-26),x+13,y+46,0xFFAFC6DA);
        g.drawString(font,font.plainSubstrByWidth("新增    "+(row.traitBit()==1 ? ui : skill),w-26),x+13,y+61,0xFFFFFFFF);
        int hover=hover(mx,my);
        for (int i=0;i<3;i++) {
            boolean hot=hover==i+1;
            int top=y+78+i*31;
            g.fill(x+10,top,x+w-10,top+27,hot ? 0xFF1F4751 : 0xFF192D40);
            g.fill(x+10,top,x+12,top+27,hot ? 0xFF63E8CA : 0xFF3D6078);
            g.drawString(font,""+(i+1),x+19,top+9,0xFF77E0C9);
            g.drawString(font,ACTIONS[i],x+35,top+9,hot ? 0xFFFFFFFF : 0xFFDBE7F2);
            g.drawString(font,font.plainSubstrByWidth(NOTES[i],w-107),x+94,top+9,hot ? 0xFFDCFFF8 : 0xFFAFC6DA);
        }
        g.drawCenteredString(font,"Esc   取消并保留特性纸",width/2,y+182,my>=y+173 && my<y+202 ? 0xFFFFFFFF : 0xFFAFC6DA);
    }
}

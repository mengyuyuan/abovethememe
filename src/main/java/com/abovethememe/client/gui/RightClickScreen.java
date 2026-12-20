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
    private final long opened=ThreadCanvas.clock();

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
        var c=new ThreadCanvas(g,font,ThreadCanvas.clock()-opened);
        c.opacity=ThreadCanvas.ease(c.time*4.2f);
        c.shadeWorld(width,height,c.opacity,.7f);
        int mid=width/2,base=y+56;
        c.tetherLight(mid,y+105,w+74,255);
        var row=preview.entries().get(0);
        String ui="打开 "+row.detail(),skill=row.title();
        c.center("右键相遇",mid,y+10,ThreadCanvas.PEARL,1);
        c.center(c.fit(preview.entityName(),w-30),mid,y+25,ThreadCanvas.SILVER,.8f);
        for (int i=0;i<2;i++) {
            int side=i==0 ? -1 : 1, ax=mid+side*w/4;
            c.center(i==0?"原有":"接入",ax,base-12,i==0?ThreadCanvas.SILVER:ThreadCanvas.WARM,.86f);
            String name=(row.traitBit()==1)==(i==0)?skill:ui;
            c.center(c.fit(name,w/2-12),ax,base,ThreadCanvas.PEARL,1);
            var line=new ThreadCanvas.Silk(ax,base+7,mid,base+17,side*6);
            c.silk(line,0,1,i==0?ThreadCanvas.SILVER:ThreadCanvas.WARM,.72f,.63f,true,i);
        }
        c.glint(mid,base+17,4.6f,ThreadCanvas.WARM,1);
        int hover=hover(mx,my);
        for (int i=0;i<3;i++) {
            int cy=y+91+31*i;
            boolean hot=hover==i+1;
            float sx=x+12,sy=cy+ThreadCanvas.sin(c.time*1.3f+i*1.2f);
            float reveal=ThreadCanvas.ease((c.time-.05f*i)*3.5f);
            var wire=new ThreadCanvas.Silk(mid,base+17,sx,sy,8+i*10);
            int col=hot?ThreadCanvas.WARM:ThreadCanvas.SILVER;
            c.silk(wire,0,reveal,col,hot?.94f:.38f,hot?.95f:.46f,hot,i*.31f);
            c.splinter(sx,sy,-.85f,hot?5:3,1.15f,0,col,reveal);
            c.word((i+1)+"  "+ACTIONS[i],x+55,cy,75,hot,hot);
            c.text(c.fit(NOTES[i],w-114),x+101,cy-4,ThreadCanvas.PEARL,hot?1:.84f);
        }
        c.word("Esc   取消并保留特性纸",mid,y+187,w-24,false,my>=y+173 && my<y+202);
        c.submit();
    }
}

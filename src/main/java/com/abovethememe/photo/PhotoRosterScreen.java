package com.abovethememe.photo;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;

final class PhotoRosterScreen extends Screen {
    private final CompoundTag data;
    private final boolean blade;
    private int page;
    PhotoRosterScreen(CompoundTag data) {
        super(Component.literal(data.getBoolean("Knife")?"概念刀 · 切下关系":"手稿 · 相片中的人"));
        this.data=data;
        blade=data.getBoolean("Knife");
        page=Math.max(0,Math.min(data.getInt("Page"),(data.getList("People",10).size()-1)/5));
    }
    private void action(String op,CompoundTag row) {
        var n=data.copy();
        n.remove("People");
        n.remove("Title");
        n.putInt("Page",page);
        n.putUUID("Guest",row.getUUID("Guest"));
        Viewer.send(op,n);
    }
    private void button(int x,int y,int width,String text,Runnable click) {
        addRenderableWidget(Button.builder(Component.literal(text),b->click.run()).bounds(x,y,width,18).build());
    }
    @Override protected void init() {
        int x=width/2,y=height/2;
        var rows=data.getList("People",10);
        for (int i=page*5;i<Math.min(page*5+5,rows.size());i++) {
            var row=rows.getCompound(i);
            int top=y-48+i%5*22;
            if (blade) button(x+45,top,74,"切下关系",()->action("cutGuest",row));
            else {
                button(x-8,top,72,row.getBoolean("Keep")?"解除保留":"按指时保留",()->action("keepGuest",row));
                button(x+68,top,51,"放回",()->action("returnGuest",row));
            }
        }
        if (page>0) button(x-118,y+68,50,"上一页",()->{ page--;rebuildWidgets(); });
        if ((page+1)*5<rows.size()) button(x+68,y+68,50,"下一页",()->{ page++;rebuildWidgets(); });
        button(x-27,y+68,54,"合上",this::onClose);
    }
    @Override public boolean isPauseScreen() { return false; }
    // 1.21 draws its default blur from super.render, after we have already painted the print.
    public void renderBackground(GuiGraphics g,int mx,int my,float partial) {}
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        int x=width/2,y=height/2;
        g.fill(x-131,y-85,x+131,y+94,0xffeee6d7);
        g.fill(x-119,y-61,x+119,y-60,0xff87633e);
        g.drawString(font,title,x-118,y-76,0xff402f24,false);
        var rows=data.getList("People",10);
        var label=font.plainSubstrByWidth(data.getString("Title"),119);
        g.drawString(font,label,x+118-font.width(label),y-76,0xff705a42,false);
        if (rows.isEmpty()) g.drawCenteredString(font,"相片里没有在线的真人",x,y,0xff66584d);
        for (int i=page*5;i<Math.min(page*5+5,rows.size());i++) {
            var row=rows.getCompound(i);
            int top=y-43+i%5*22;
            g.drawString(font,font.plainSubstrByWidth(row.getString("Name"),103),x-118,top,0xff3c3733,false);
            if (blade) g.drawString(font,row.getBoolean("Taken")?"入镜者":"访客",x-6,top,0xff566959,false);
        }
        super.render(g,mx,my,partial);
    }
}

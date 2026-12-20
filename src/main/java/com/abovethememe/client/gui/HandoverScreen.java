package com.abovethememe.client.gui;

import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.XiaoshiPacket;
import com.abovethememe.yulong.FieldLog;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Only the explicit submission sends text to the shared world journal. */
final class HandoverScreen extends Screen {
    private final OobArchiveScreen parent;
    private final String id;
    private EditBox note;
    private String draft="";
    private int x,y,w;
    private long sent;
    private String message="";

    HandoverScreen(OobArchiveScreen parent,OobArchiveRepository.ArchiveEntry entry) {
        super(Component.literal(entry.title()+"   /   交接笔记"));
        this.parent=parent;
        this.id=entry.id();
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override protected void init() {
        w=Math.min(width-24,318);
        x=(width-w)/2; y=height/2-60;
        note=new EditBox(font,x+14,y+51,w-28,15,title);
        note.setBordered(false);
        note.setMaxLength(FieldLog.NOTE_LENGTH);
        note.setTextColor(0xffe3f5f4);
        note.setValue(draft);
        note.setResponder(value->draft=value);
        addRenderableWidget(note);
        setInitialFocus(note);
    }

    void receive(net.minecraft.nbt.CompoundTag response) {
        if(sent==0 || !id.equals(response.getString("Archive")) || !response.contains("Receipt")) return;
        message=response.getString("Receipt");
        sent=0;
        if("已交班".equals(message)) {
            parent.receive(response);
            onClose();
        }
    }

    @Override public void render(GuiGraphics g,int mx,int my,float dt) {
        if(sent!=0 && ThreadCanvas.clock()-sent>5000) { sent=0;message="回执尚未送达，草稿已保留"; }
        g.fill(0,0,width,height,0x5a061217);
        g.fill(x,y,x+w,y+120,0xee0a191f);
        g.fill(x,y,x+2,y+120,0xff86e5cc);
        g.drawString(font,title,x+12,y+11,0xffc8fff3,false);
        g.drawString(font,"本存档可见   ·   每人一条，保留最近六位的笔记",x+12,y+29,0xff91b6bf,false);
        g.fill(x+11,y+44,x+w-11,y+67,0xff10272c);
        g.fill(x+11,y+66,x+w-11,y+67,0xff407671);
        String mark=sent!=0?"等待回执":message.isBlank()?draft.length()+" / "+FieldLog.NOTE_LENGTH:message;
        g.drawString(font,mark,x+13,y+73,0xff92b6ba,false);
        g.drawString(font,"返回",x+13,y+98,0xffbbd4d4,false);
        boolean hot=mx>=x+w-86 && mx<x+w-10 && my>=y+90 && my<y+112;
        g.fill(x+w-86,y+90,x+w-10,y+112,hot?0xff225051:0xff133338);
        g.drawCenteredString(font,"交给研究员",x+w-48,y+97,draft.isBlank()?0xff8daab1:0xff97f5dc);
        super.render(g,mx,my,dt);
    }

    @Override public boolean mouseClicked(double mx,double my,int button) {
        if(button==0 && my>=y+90 && my<y+112) {
            if(mx>=x+6 && mx<x+63) { onClose();return true; }
            if(mx>=x+w-86 && mx<x+w-10) {
                if(sent==0 && !draft.isBlank()) {
                    sent=ThreadCanvas.clock();
                    ModNetwork.sendToServer(new XiaoshiPacket.Call(FieldLog.WRITE,id,draft));
                }
                return true;
            }
        }
        return super.mouseClicked(mx,my,button);
    }
}

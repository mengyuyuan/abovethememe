package com.abovethememe.photo;

import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** The list is requested only while inside the print. A choice changes only my camera. */
final class PhotoFinder extends Screen {
    private final PhotoScreen back;
    private final UUID id,preferred;
    private CompoundTag data;
    private int page;
    private int nextRequest;
    private boolean waiting;
    private final Button[] left=new Button[PhotoCast.PAGE],right=new Button[PhotoCast.PAGE];
    PhotoFinder(PhotoScreen back,UUID id,UUID preferred) {
        super(Component.literal("找人和事件"));
        this.back=back; this.id=id; this.preferred=preferred;
    }
    @Override public boolean isPauseScreen() { return false; }
    public void renderBackground(GuiGraphics g,int mx,int my,float partial) {}
    @Override public void onClose() {
        var clock=Viewer.clock();
        if (!clock.getBoolean("Inside")) { super.onClose(); return; }
        back.update(clock);
        minecraft.setScreen(back);
    }
    private void request(int page,UUID select) {
        var n=new CompoundTag();
        n.putUUID("Id",id);
        n.putInt("Page",page);
        if (select!=null) n.putUUID("Subject",select);
        Viewer.send("cast",n);
        waiting=true;
    }
    void receive(CompoundTag n) {
        if (!id.equals(n.getUUID("Id"))) return;
        data=n; page=n.getInt("Page"); waiting=false;
        rebuildWidgets();
    }
    private Button button(int x,int y,int w,String name,Runnable run) {
        return addRenderableWidget(Button.builder(Component.literal(name),b->run.run()).bounds(x,y,w,18).build());
    }
    private boolean present(CompoundTag row) {
        UUID id=row.getUUID("Subject");
        return Viewer.figure(id)!=null && !Viewer.clock().getBoolean("Gap");
    }
    private void choose(CompoundTag row,boolean second) {
        var n=new CompoundTag();
        n.putUUID("Id",id);
        n.putUUID("Subject",row.getUUID("Subject"));
        boolean visible=present(row);
        n.putBoolean("Eyes",visible?second:PhotoView.eyes);
        if (!visible) n.putInt("Part",second?1:-1);
        Viewer.send("focus",n);
        super.onClose();
    }
    private void event(String op) {
        var msg=new CompoundTag();
        msg.putUUID("Id",id);
        Viewer.send(op,msg);
        request(page,null);
    }
    @Override protected void init() {
        int x=width/2,y=height/2;
        button(x-128,y+77,59,"时间轴",this::onClose);
        button(x-65,y+77,63,"上一事件",()->event("prevCue"));
        button(x+2,y+77,63,"下一事件",()->event("nextCue"));
        button(x+69,y+77,59,PhotoView.active()?"返回现场":"关闭",()->{
            if (PhotoView.active()) PhotoView.end();
            super.onClose();
        });
        if (data==null) { if (!waiting) request(0,preferred); return; }
        if (page>0) button(x+45,y-95,38,"上页",()->request(page-1,null));
        if ((page+1)*PhotoCast.PAGE<data.getInt("Count")) button(x+88,y-95,38,"下页",()->request(page+1,null));
        var rows=data.getList("Roles",10);
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            int top=y-67+i*31;
            left[i]=button(x+15,top,53,"跟随",()->choose(row,false));
            right[i]=button(x+71,top,55,"当时视角",()->choose(row,true));
        }
        refresh();
    }
    private void refresh() {
        var rows=data.getList("Roles",10);
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            boolean visible=present(row);
            left[i].setMessage(Component.literal(visible?"跟随":"上一段"));
            right[i].setMessage(Component.literal(visible?"当时视角":"下一段"));
            left[i].active=visible || row.contains("PreviousPart");
            right[i].active=visible || row.contains("NextPart");
        }
    }
    @Override public void tick() {
        var clock=Viewer.clock();
        if (!clock.getBoolean("Inside") || !id.equals(clock.getUUID("Id"))) { super.onClose(); return; }
        if (data==null || waiting || minecraft.player.tickCount<nextRequest) return;
        for (var raw:data.getList("Roles",10)) {
            var row=(CompoundTag)raw;
            if (present(row)!=row.getBoolean("Visible")) {
                nextRequest=minecraft.player.tickCount+6;
                request(page,null);
                return;
            }
        }
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        int x=width/2,y=height/2;
        g.fill(0,0,width,height,0x7004090d);
        g.fill(x-136,y-102,x+136,y+102,0xff192324);
        g.fill(x-136,y-102,x+136,y-100,0xffdab67e);
        g.drawString(font,title,x-123,y-89,0xfff9d596,false);
        if (data==null) g.drawCenteredString(font,"正在查找入镜者",x,y,0xffeee1cd);
        else {
            g.drawString(font,"第 "+(page+1)+" 页  /  共 "+data.getInt("Count")+" 位",x-54,y-89,0xffb3c5bb,false);
            var rows=data.getList("Roles",10);
            if (rows.isEmpty()) g.drawCenteredString(font,"这张照片没有可回放的人物或生物",x,y-11,0xffeee1cd);
            for (int i=0;i<rows.size();i++) {
                var row=rows.getCompound(i);
                int top=y-72+i*31;
                UUID key=row.getUUID("Subject");
                boolean selected=key.equals(preferred);
                g.fill(x-129,top,x+129,top+28,selected?0xff3a5049:0xff253132);
                if (selected) g.fill(x-129,top,x-127,top+28,0xffe5b777);
                var actor=Viewer.figure(key);
                if (actor!=null) {
                    g.enableScissor(x-126,top+1,x-97,top+27);
                    int scale=Math.max(1,Math.min(21,(int)(21/Math.max(.2,Math.max(actor.getBbWidth(),actor.getBbHeight())))));
                    PhotoClient.drawPlayer(g,actor,x-111,top+25,scale,actor.yBodyRot+155,0);
                    g.disableScissor();
                }
                g.drawString(font,font.plainSubstrByWidth(PhotoView.name(row),106),x-96,top+4,0xfff7ead1,false);
                var p=BlockPos.of(row.getLong("Place"));
                String pos=actor==null?"此刻未入镜":p.getX()+"  "+p.getY()+"  "+p.getZ();
                g.drawString(font,font.plainSubstrByWidth(pos,106),x-96,top+16,0xffafd0c4,false);
            }
        }
        var c=Viewer.clock();
        String note=c.getBoolean("Gap")?"剪口内没有记录":c.contains("AtCue")?c.getString("AtCue"):
                "坐标取最靠近快门的记录";
        g.drawCenteredString(font,PhotoScreen.precise(c.getInt("Time"))+"    "+note,x,y+58,0xffedd8ae);
        super.render(g,mx,my,partial);
    }
}

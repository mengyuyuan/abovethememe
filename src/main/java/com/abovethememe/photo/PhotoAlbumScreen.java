package com.abovethememe.photo;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** A contact sheet of the server's existing thumbnails. Browsing never requests scenes or live poses. */
final class PhotoAlbumScreen extends Screen {
    private static final int ROWS=3;
    private final Screen parent;
    private List<CompoundTag> entries=List.of();
    private UUID selected;
    private boolean trash;
    private int page;
    private String filter="",notice="";
    private long notified;
    private Button print,move,previous,next,album,bin;

    PhotoAlbumScreen(Screen parent) {
        super(Component.literal("我的底片"));
        this.parent=parent;
    }

    private Button button(int x,int y,int w,String label,Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label),b->action.run()).bounds(x,y,w,18).build());
    }

    @Override protected void init() {
        int x=width/2,y=height/2;
        album=button(x-53,y-99,62,"相册",()->tab(false));
        bin=button(x+12,y-99,77,"回收站",()->tab(true));
        button(x+92,y-99,51,"返回",this::onClose);
        var search=addRenderableWidget(new EditBox(font,x-142,y-69,105,17,Component.literal("片名或拍摄者")));
        search.setMaxLength(128);
        search.setValue(filter);
        search.setSuggestion(filter.isEmpty()?"片名或拍摄者":null);
        search.setResponder(s->{
            filter=s;
            search.setSuggestion(s.isEmpty()?"片名或拍摄者":null);
            selected=null; page=0;
            refresh();
        });
        previous=button(x-142,y+61,27,"<",()->page(-1));
        next=button(x-64,y+61,27,">",()->page(1));
        print=button(x-26,y+61,82,"重新冲洗",()->act("reprint"));
        move=button(x+59,y+61,84,"移入回收站",()->act(trash?"restorePrint":"recycle"));
        refresh();
    }

    private void tab(boolean recycle) {
        trash=recycle;
        notice="";
        selected=null;
        page=0;
        refresh();
    }

    void refresh() {
        String term=filter.strip().toLowerCase(Locale.ROOT);
        boolean creative=minecraft.player!=null && minecraft.player.isCreative();
        var mine=PhotoCatalog.cards.values().stream().filter(c->creative || c.getBoolean("Personal")).toList();
        int removed=(int)mine.stream().filter(c->c.getBoolean("Recycled")).count();
        album.setMessage(Component.literal("相册 "+(mine.size()-removed)));
        bin.setMessage(Component.literal("回收站 "+removed));
        entries=mine.stream().filter(c->c.getBoolean("Recycled")==trash)
                .filter(c->c.getString("Title").toLowerCase(Locale.ROOT).contains(term)
                        || c.getString("Author").toLowerCase(Locale.ROOT).contains(term))
                .sorted(Comparator.comparing((CompoundTag c)->c.getString("Date"))
                        .thenComparingLong(c->c.getLong("Taken")).reversed().thenComparing(c->c.getUUID("Id")))
                .toList();
        for (int i=0;i<entries.size();i++) if (entries.get(i).getUUID("Id").equals(selected)) {
            page=i/ROWS;
            select(i);
            return;
        }
        page=Math.min(page,lastPage());
        select(page*ROWS);
    }
    private int lastPage() { return Math.max(0,(entries.size()-1)/ROWS); }
    private void page(int delta) {
        page=Math.max(0,Math.min(lastPage(),page+delta));
        select(page*ROWS);
    }
    private void select(int index) {
        var card=index>=entries.size()?null:entries.get(index);
        selected=card==null?null:card.getUUID("Id");
        previous.active=page>0;
        next.active=page<lastPage();
        print.visible=!trash;
        print.active=card!=null && !card.contains("Waiting");
        move.active=card!=null;
        move.setMessage(Component.literal(trash?"还原到相册":"移入回收站"));
    }
    private void act(String op) {
        if (selected==null) return;
        var n=new CompoundTag();
        n.putUUID("Id",selected);
        Viewer.send(op,n);
    }
    void result(CompoundTag n) {
        notice=n.getString("Message");
        notified=System.nanoTime();
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        int x=width/2,y=height/2;
        if (button==0 && mx>=x-143 && mx<x-36 && my>=y-46 && my<y+56) {
            int index=page*ROWS+(int)(my-y+46)/34;
            if (index<entries.size()) { select(index);notice="";return true; }
        }
        return super.mouseClicked(mx,my,button);
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
    public void renderBackground(GuiGraphics g,int mx,int my,float partial) {}
    private String fit(String value,int max) {
        return font.width(value)<=max?value:font.plainSubstrByWidth(value,max-font.width("…"))+"…";
    }
    private void preview(GuiGraphics g,CompoundTag card,int x,int y) {
        g.fill(x-24,y-68,x+145,y+55,0x66000000);
        g.fill(x-26,y-70,x+143,y+53,0xffede6d6);
        g.fill(x-22,y-66,x+138,y+24,0xff302e2b);
        if (card.getByteArray("Cover").length==PhotoCatalog.BYTES) Viewer.cover(g,card,x-22,y-66,160,90);
        else g.drawCenteredString(font,"未留缩略图",x+58,y-25,0xffc8bda8);
        g.drawString(font,fit(card.getString("Title"),157),x-21,y+28,0xff382f26,false);
        String kind=PhotoCatalog.kind(card);
        String span=card.getBoolean("Ordinary")?card.getString("Date"):
                PhotoScreen.stamp(-card.getInt("Before"))+" / "+PhotoScreen.stamp(card.getInt("End"));
        g.drawString(font,fit(span,153-font.width(kind)),x-21,y+40,0xff685945,false);
        g.drawString(font,kind,x+137-font.width(kind),y+40,0xff44645e,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        int x=width/2,y=height/2;
        g.fill(0,0,width,height,0x7d090d11);
        g.fill(x-151,y-106,x+151,y+106,0xfc192122);
        g.fill(x-151,y-107,x+151,y-105,0xffdcb77c);
        g.drawString(font,title,x-142,y-94,0xfff3d294,false);
        int tab=x+(trash?12:-53);
        g.fill(tab,y-81,tab+(trash?77:62),y-79,trash?0xffe09a7d:0xff8ddcc3);
        g.fill(x-143,y-76,x+143,y-75,0xff465353);
        for (int i=0;i<ROWS && page*ROWS+i<entries.size();i++) {
            var c=entries.get(page*ROWS+i);
            int top=y-46+i*34;
            boolean here=c.getUUID("Id").equals(selected);
            boolean over=mx>=x-143 && mx<x-36 && my>=top && my<top+32;
            g.fill(x-143,top,x-36,top+32,here?0xff384a49:over?0xff2f3a3c:0xff101617);
            g.fill(x-143,top,x-141,top+32,here?0xfff6ce8e:PhotoShelf.tint(c));
            for (int dx=0;dx<6;dx++) {
                g.fill(x-138+dx*7,top+2,x-135+dx*7,top+4,0xff746d60);
                g.fill(x-138+dx*7,top+28,x-135+dx*7,top+30,0xff746d60);
            }
            Viewer.cover(g,c,x-138,top+5,40,22);
            g.drawString(font,fit(c.getString("Title"),55),x-94,top+5,0xfff5eddc,false);
            g.drawString(font,fit(c.getString("Author"),55),x-94,top+18,0xffb4c6bf,false);
            if (here) preview(g,c,x,y);
        }
        if (entries.isEmpty()) g.drawCenteredString(font,!filter.isBlank()?"没有匹配的底片":
                trash?"回收站是空的":"相册里还没有底片",x+58,y-13,0xffd9d3c3);
        g.drawCenteredString(font,(page+1)+" / "+(lastPage()+1),x-89,y+66,0xffdbc69c);
        g.fill(x-143,y+84,x+143,y+85,0xff465353);
        String hint=trash?"还原后，可在相册里重新冲洗":"重新冲洗共用原底片，移入回收站只影响你的相册";
        boolean recent=!notice.isEmpty() && System.nanoTime()-notified<3000000000L;
        g.drawCenteredString(font,fit(recent?notice:hint,282),x,y+90,recent?0xff99e7ce:0xffb6c3be);
        super.render(g,mx,my,partial);
    }
}

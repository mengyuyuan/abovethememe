package com.abovethememe.photo;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import java.util.Locale;

final class PhotoScreen extends Screen {
    private final CompoundTag card;
    private final boolean setup,inside;
    private int before,after,time,end,age;
    private boolean playing,gap;
    private Integer startMark;
    private int push,dent,quiet;
    private boolean imprint;
    private Button playback;
    PhotoScreen(CompoundTag card,boolean setup) {
        super(Component.literal(setup?"留影相机":"留影相册"));
        this.card=card;
        this.setup=setup;
        inside=card.getBoolean("Inside");
        before=card.getInt("Before");
        after=card.getInt("After");
        update(card);
    }
    void update(CompoundTag n) {
        // A late clock packet for the previous print must not change this one.
        if (n!=card && (setup || !n.hasUUID("Id") || !card.hasUUID("Id") || !n.getUUID("Id").equals(card.getUUID("Id")))) return;
        quiet=n.getInt("Quiet");
        imprint=n.getBoolean("Imprint");
        if (n.contains("TakeCount")) card.putInt("TakeCount",n.getInt("TakeCount"));
        if (n.contains("Before") && !setup && (before!=n.getInt("Before") || after!=n.getInt("After"))) {
            before=n.getInt("Before");
            after=n.getInt("After");
            if (minecraft!=null) rebuildWidgets();
        }
        time=n.getInt("Time");
        end=n.getInt("End");
        playing=n.getBoolean("Playing");
        gap=n.getBoolean("Gap");
        push=n.getInt("Push");
        dent=n.getInt("Dent");
        if (playback!=null) playback.setMessage(Component.literal(playing?"暂停":"播放"));
    }
    private void border(GuiGraphics g,int x,int y) {
        if (card.contains("Waiting")) return;
        boolean still=card.getBoolean("Ordinary");
        // Perforated film for an ordinary exposure, a silver glint for a
        // live window and a pressed gold edge for the last grouped portrait.
        int tint=still?0xff523a29:imprint?0xff85602f:0xff263337;
        for (int side:new int[]{-1,1}) {
            int left=side<0?x-128:x+117;
            g.fill(left,y-101,left+11,y+31,tint);
            int mid=left+5;
            if (still) {
                for (int i=0;i<13;i++) g.fill(mid-2,y-97+i*10,mid+3,y-93+i*10,0xffe2d0b4);
            } else if (imprint) {
                g.fill(mid-3,y-100,mid-2,y+30,0xffd2aa67);
                g.fill(mid+3,y-100,mid+4,y+30,0xffd2aa67);
                for (int i=0;i<8;i++) {
                    int cy=y-91+i*16;
                    g.fill(mid-1,cy,mid+2,cy+1,0xfff0d699);
                    g.fill(mid,cy-1,mid+1,cy+2,0xfff0d699);
                }
            } else {
                g.fill(mid,y-99,mid+1,y+29,0xff56676a);
                int glint=(age*2+side*21+160)%160;
                for (int i=0;i<16;i++) {
                    int py=y-101+glint-i;
                    if (py>=y-101 && py<y+31) g.fill(mid-1,py,mid+2,py+1,((16-i)*14<<24)|0xbbf8ef);
                }
            }
        }
        if (quiet>0) {
            int at=y+30-(int)Math.round(132*Math.min(1,quiet/80.0));
            g.fill(x-117,at,x+117,y+31,0x34f2dbac);
            g.fill(x-117,at,x+117,at+1,0xd4fff6d4);
        }
        if (still || imprint) {
            g.fill(x-128,y+31,x+128,y+32,imprint?0xffbf9753:0xffab9579);
            int ink=imprint?0xff84612b:0xff685441;
            if (still || before+after==0)
                g.drawCenteredString(font,still?"普通底片":"最后的合影",x,y+41,ink);
        }
    }

    private Button button(int x,int y,int w,String name,Runnable run) {
        return addRenderableWidget(Button.builder(Component.literal(name),b->run.run()).bounds(x,y,w,18).build());
    }
    private void send(String op) {
        CompoundTag t=new CompoundTag();
        if (card.hasUUID("Id")) t.putUUID("Id",card.getUUID("Id"));
        if (startMark!=null) t.putInt("Start",startMark);
        if (card.contains("Mount")) t.putLong("Mount",card.getLong("Mount"));
        if (card.contains("Frame")) t.putInt("Frame",card.getInt("Frame"));
        if (op.equals("play")) t.putBoolean("Playing",!playing);
        t.putInt("Time",time);
        t.putInt("Before",before);
        t.putInt("After",after);
        Viewer.send(op,t);
    }
    private void action(String op) { send(op); onClose(); }
    @Override protected void init() {
        int x=width/2, y=height/2;
        if (setup) {
            for (int row=0;row<2;row++) {
                final boolean first=row==0;
                for (int d:new int[]{-1,1}) button(x+(d==-1?-103:73),y-41+row*30,30,d<0?"−":"+",
                        () -> {
                            if (first) before=Math.max(0,Math.min(card.getInt("MaxB"),before+d));
                            else after=Math.max(0,Math.min(card.getInt("MaxA"),after+d));
                        }).active=card.getBoolean("CanSet");
            }
            button(x-104,y+44,68,"保存",this::onClose);
            button(x-34,y+44,68,"延时合影",() -> { send("set"); action("timer"); });
            button(x+36,y+44,68,"补进旧照",() -> { send("set"); action("append"); }).active=card.getBoolean("Append");
            button(x-104,y+67,208,"打开照片文件夹",Viewer::folder);
        } else {
            if (card.contains("Waiting")) {
                button(x-48,y+63,96,"关闭",this::onClose);
                return;
            }
            boolean still=card.getBoolean("Ordinary");
            int bottom=y+63;
            if (!still) {
                if (before+after>0) playback=button(x-124,bottom,53,playing?"暂停":"播放",()->send("play"));
                button(x-69,bottom,49,"快门",() -> { time=0;send("seek"); });
                button(x-18,bottom,65,inside?"离开相片":"进入相片",()->action(inside?"leave":"enter"));
                if (card.getBoolean("Brush"))
                    button(x+24,bottom+(card.getBoolean("Knife")?42:21),100,"手稿 · 相片中的人",()->send("roster"));
                if (Viewer.joined && !card.contains("Frame")) button(x-124,bottom+21,98,"指尖压住相纸",()->action("suppress"));
                if (before+after>0 && card.getBoolean("Knife")) {
                    button(x-24,bottom+21,70,"标记起点",()->{ startMark=time; send("seek"); });
                    button(x+48,bottom+21,76,"剪到这里",()->{ if (startMark!=null) action("splice"); });
                }
            }
            button(x+(still?-40:49),bottom,75,"导出照片包",()->send("export"));
        }
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { if (setup) send("set"); else if (!inside) send("lower"); super.onClose(); }
    @Override public void tick() { if (!setup && !card.contains("Waiting") && age++%20==0) send("view"); }
    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if (!setup && !card.contains("Waiting") && !card.getBoolean("Ordinary") && before+after>0) {
            if (key==org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT || key==org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT) {
                send(key==org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT?"back":"forward");
                return true;
            }
        }
        return super.keyPressed(key,scan,modifiers);
    }
    private boolean scrub(double px,double py,int b) {
        if (setup || b!=0 || before+after<=0 || Math.abs(py-height/2-38)>6 || Math.abs(px-width/2)>118) return false;
        int scale=before>0 && after>0?118:236;
        int origin=width/2+(before==0?-118:after==0?118:0);
        time=Math.min(end,(int)Math.round((px-origin)/scale*(px<origin?before:after)));
        send("seek");
        return true;
    }
    // Forge 1.20 uses one scroll axis. NeoForge 1.21 supplies two.
    public boolean mouseScrolled(double x,double y,double delta) {
        if (setup || before+after==0 || delta==0 || Math.abs(y-height/2-38)>15 || Math.abs(x-width/2)>122) return false;
        time=Math.max(-before,Math.min(end,time+(delta>0?20:-20)));
        send("seek");
        return true;
    }
    public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        return mouseScrolled(x,y,vertical);
    }
    private int coordinate(int t) {
        int span=before>0 && after>0?118:236;
        int origin=width/2+(before==0?-118:after==0?118:0);
        return origin+(int)Math.round((double)t*span/Math.max(1,t<0?before:after));
    }
    @Override public boolean mouseClicked(double a,double b,int i) {
        if (i==0 && !setup && !card.contains("Waiting") && !card.getBoolean("Ordinary") && before+after>0 &&
                b>=height/2+45 && b<height/2+58 && Math.abs(a-width/2)<45) {
            send(a<width/2?"back":"forward");
            return true;
        }
        return scrub(a,b,i)||super.mouseClicked(a,b,i);
    }
    @Override public boolean mouseDragged(double a,double b,int i,double dx,double dy) { return scrub(a,b,i)||super.mouseDragged(a,b,i,dx,dy); }

    static String precise(int t) {
        return stamp(t)+String.format(Locale.ROOT,".%02d",Math.abs(t%20)*5);
    }
    static String stamp(int t) {
        return String.format(Locale.ROOT,"%s%02d:%02d",t<0?"−":t>0?"+":"",Math.abs(t)/1200,Math.abs(t)/20%60);
    }
    // 1.21 draws its default blur from super.render, after we have already painted the print.
    public void renderBackground(GuiGraphics g,int mx,int my,float partial) {}
    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        int x=width/2,y=height/2;
        if (setup) {
            g.fill(x-121,y-84,x+121,y+96,0xf21a1e20);
            g.fill(x-121,y-85,x+121,y-83,0xffddb76e);
            g.drawCenteredString(font,"留 影   /   显 影 时 间",x,y-69,0xffefd4a5);
            g.drawCenteredString(font,"快门前    "+before+" 分钟",x,y-35,0xfff6f2e7);
            g.drawCenteredString(font,"快门后    "+after+" 分钟",x,y-5,0xfff6f2e7);
            if (card.getBoolean("Append")) {
                var old=card.getCompound("Target");
                g.fill(x-100,y+11,x-48,y+41,0xffeee9db);
                Viewer.cover(g,old,x-98,y+12,48,27);
                g.drawString(font,font.plainSubstrByWidth("补拍到  "+old.getString("Title"),144),x-40,y+14,0xffefd4a5,false);
                g.drawString(font,"此刻已有  "+stamp(-card.getInt("Available")),x-40,y+28,0xff96b5b4,false);
            } else g.drawCenteredString(font,"此刻已有  "+stamp(-card.getInt("Available")),x,y+21,0xff96b5b4);
        } else {
            g.fill(0,0,width,height,0x620a0c10);
            g.fill(x-131,y-103,x+137,y+64,0x6d0a0b0f);
            g.fill(x-134,y-106,x+134,y+60,0xffeee9db);
            g.fill(x-128,y-101,x+128,y+31,0xff181a1c);
            Viewer.cover(g,card,x-117,y-101,234,132);
            if (card.contains("Waiting")) {
                g.fill(x-117,y-5,x+117,y+31,0xd11a1815);
                g.drawWordWrap(font,Component.literal(card.getString("Waiting")),x-112,y,220,0xffffe0bd);
                g.drawCenteredString(font,"原包已保留，补齐内容后重启游戏",x,y+41,0xff4a3a2e);
            }
            if (gap) g.fill(x-117,y-101,x+117,y+31,0xffe5e0d4);
            else Viewer.preview(g,card,x,y-35);
            border(g,x,y);
            if (push>0) {
                int gap=Math.min(120,push);
                g.fill(x-gap,y+57,x+gap,y+59,0xff877966);
                g.fill(x-gap+1,y+56,x+gap-1,y+58,0xffffffff);
            }
            if (dent>0) for (int i=-12;i<=12;i++) {
                int dy=3+dent*(12-Math.abs(i))/32;
                g.fill(x+i,y+dy+18,x+i+1,y+dy+19,0x96151313);
                g.fill(x+i,y+dy+17,x+i+1,y+dy+18,0xb2f9f2d9);
            }
            if (card.contains("Date") && my>y+2 && my<y+32 && Math.abs(mx-x)<117) {
                var pos=net.minecraft.core.BlockPos.of(card.getLong("Center"));
                int tick=(card.getInt("DayTime")+6000)%24000;
                String clock=card.contains("DayTime")?String.format(Locale.ROOT,"   %02d:%02d",tick/1000,tick%1000*60/1000):"";
                String date=card.getString("Date")+"   第 "+card.getLong("Day")+" 天"+clock;
                String count=card.getInt("TakeCount")>1?card.getInt("TakeCount")+" 次曝光   ":"";
                String place=count+pos.getX()+" / "+pos.getY()+" / "+pos.getZ();
                g.fill(x-117,y+4,x+117,y+31,0xba101715);
                g.drawCenteredString(font,font.plainSubstrByWidth(date,230),x,y+7,0xffece4d1);
                g.drawCenteredString(font,font.plainSubstrByWidth(place,230),x,y+19,0xffece4d1);
            }
            if (!card.getBoolean("Ordinary") && before+after>0) {

                int start=x-118;
                g.fill(start,y+37,start+236,y+40,0xffcbc4b8);
                g.fill(start,y+37,coordinate(end),y+40,0xff365451);
                for (var t:card.getList("Cuts",10)) {
                    var r=(CompoundTag)t;
                    g.fill(coordinate(r.getInt("In")),y+36,coordinate(r.getInt("Out"))+1,y+41,0xffffffff);
                }
                if (startMark!=null) g.fill(coordinate(startMark),y+32,coordinate(startMark)+2,y+44,0xffb79438);
                int mid=coordinate(0), pin=coordinate(time);
                g.fill(mid,y+33,mid+1,y+43,0xff252627);
                g.fill(pin-1,y+32,pin+2,y+44,0xffb0442a);
                g.drawString(font,stamp(-before),start,y+46,0xff414446,false);
                String right=stamp(end);
                g.drawString(font,right,x+118-font.width(right),y+46,0xff414446,false);
                String current="<  "+precise(time)+"  >";
                g.drawString(font,current,x-font.width(current)/2,y+46,0xff9d412d,false);
            }
        }
        super.render(g,mx,my,partial);
    }
}

package com.abovethememe.client.yulong;

import com.abovethememe.client.ClientSetup;
import com.abovethememe.client.gui.OobArchiveScreen;
import com.abovethememe.yulong.Briefing;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import static com.abovethememe.client.yulong.XiaoshiClient.*;
import static com.abovethememe.yulong.Briefing.*;

/** Private retinal overlay. No mission is a prerequisite for using an anomaly. */
public final class DispatchScreen extends Screen {
    private static final int W=344,H=210, LOW=0xff204049, BRIGHT=0xff11493f;
    private static final String[] NAMES={"善良","马化","苦闷","认知同化"};
    private boolean review;
    private Briefing projected;
    private net.minecraft.world.item.ItemStack sample;
    private float zoom;
    private int lx,ly;

    public DispatchScreen() { super(Component.literal("小时 · 玉龙基地")); }
    @Override public boolean isPauseScreen() { return false; }

    @Override protected void init() {
        zoom=Math.min(1.28f,Math.min((width-12f)/W,(height-14f)/H));
        lx=(int)((width-W*zoom)/2);
        ly=(int)((height-H*zoom)/2);
    }

    private int x(double raw) { return (int)Math.floor((raw-lx)/zoom); }
    private int y(double raw) { return (int)Math.floor((raw-ly)/zoom); }
    private static boolean inside(int x,int y,int a,int b,int w,int h) {
        return x>=a && x<a+w && y>=b && y<b+h;
    }

    private static Briefing current() { return Briefing.of(state.getInt("Job")); }
    private boolean targetable() { return current()!=ECHO; }

    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partial) {
        int mx=x(mouseX),my=y(mouseY);
        var job=current();
        int stage=state.getInt("Stage");
        g.fillGradient(0,0,width,height,0x62102231,0xa0071119);
        g.pose().pushPose();
        g.pose().translate(lx,ly,0);
        g.pose().scale(zoom,zoom,1);
        g.fill(-1,-1,W+1,H+1,0xff346069);
        g.fillGradient(0,0,W,H,0xfa0d202b,0xfc091923);
        g.fill(0,0,64,2,MINT);
        for (int i=0;i<3;i++) g.fill(68+6*i,0,71+6*i,2,0xff328479);
        if (job!=projected) {
            projected=job;
            sample=XiaoshiClient.sample(job);
        }
        float wave=com.abovethememe.client.gui.AnomalyHud.reduced()?0:
                (float)Math.sin((minecraft.player.tickCount+partial)*.1f);
        g.fillGradient(137,2,182,26,0x052ebf9e,0x3810daba);
        g.fill(146,25,173,26,MINT);
        g.renderItem(sample,152,6+Math.round(wave));
        g.drawString(font,"小时",12,11,MINT,false);
        g.drawString(font,"/  玉龙基地",41,11,PAPER,false);
        button(g,202,6,113,state.getBoolean("InYulong")?"返回原处":"展开 3614 号门",inside(mx,my,202,6,113,17));
        g.drawString(font,"×",W-16,11,inside(mx,my,W-24,0,24,26)?PAPER:GRAY,false);
        g.fill(0,29,W,30,LOW);
        for (var b:Briefing.values()) {
            int y=37+31*b.ordinal();
            boolean active=job==b;
            boolean seen=state.contains(b.name());
            g.fill(8,y,111,y+28,active?BRIGHT:inside(mx,my,8,y,103,28)?0xff1d3b48:0x76061622);
            if (active) g.fill(8,y,10,y+28,MINT);
            g.drawString(font,b.code,16,y+4,active?MINT:GRAY,false);
            if (seen) g.drawString(font,"已核实",73,y+4,MINT,false);
            g.drawString(font,b.title,16,y+16,active?PAPER:0xffbed2d9,false);
        }
        g.fill(118,37,119,158,LOW);
        g.drawString(font,job.title,128,41,PAPER,false);
        boolean done=state.contains(job.name());
        String right=done?"回执已存":"值勤简报";
        g.drawString(font,right,332-font.width(right),41,done?MINT:AMBER,false);
        String intro=review && state.contains("Last")?"最近收到  /  "+state.getString("Last"):job.note(stage);
        var lines=font.split(Component.literal(intro),204);
        for (int i=0;i<lines.size();i++) g.drawString(font,lines.get(i),128,57+i*12,GRAY,false);
        g.fill(128,96,334,97,LOW);
        String next=done?state.getString(job.name()):job.next(stage);
        var steps=font.split(Component.literal(next),205);
        for (int i=0;i<steps.size();i++) g.drawString(font,steps.get(i),128,102+i*11,PAPER,false);
        int[] progress=state.getIntArray("Condition");
        g.fill(8,161,W-8,182,0xc508131b);
        for (int i=0;i<4;i++) {
            int p=i<progress.length?progress[i]:0;
            g.drawString(font,NAMES[i]+" "+p+"%",16+i*78,168,p>0?AMBER:GRAY,false);
        }
        boolean guide=state.contains("Target");
        String info="";
        if (guide) {
            var dest=BlockPos.of(state.getLong("Target"));
            info=state.getString("Waypoint")+"  "+dest.getX()+" / "+dest.getZ();
        } else if (job==SHIFT && stage==3) info="上次读数   马化  "+state.getInt("Reading")+"%";
        else if (job==ECHO) info="当前高度  Y "+minecraft.player.getBlockY();
        else if (job==SHIFT && !done) info="站内记录  ·  "+stage+" / 4";
        else if (!done) info="拿在手里即可核对  ·  无需上交";
        g.drawString(font,info,128,129,MINT,false);
        g.drawString(font,"数字键 1-4 切换任务",128,145,GRAY,false);
        button(g,8,188,103,review?"返回简报":"最近消息",inside(mx,my,8,188,103,17));
        button(g,128,188,95,"调阅档案",inside(mx,my,128,188,95,17));
        String title=guide?"关闭指引":targetable()?job==SHIFT?(state.getBoolean("InYulong")?"定位设备":"寻找井盖"):job==PHOTO?"定位留影馆":"定位收容台":"收起简报";
        button(g,230,188,104,title,inside(mx,my,230,188,104,17));
        g.pose().popPose();
    }

    private void button(GuiGraphics g,int x,int y,int w,String label,boolean hot) {
        g.fill(x,y,x+w,y+17,hot?MINT:LOW);
        g.drawString(font,label,x+(w-font.width(label))/2,y+5,hot?0xff081c22:PAPER,false);
    }

    @Override public boolean mouseClicked(double rawX,double rawY,int button) {
        int x=x(rawX),y=y(rawY);
        if (button!=0) return false;
        if (inside(x,y,137,2,45,25)) {
            XiaoshiClient.exhibit(current().archive,current().title,XiaoshiClient.sample(current()));
            return true;
        }
        if (inside(x,y,202,6,113,17)) { request(TRANSIT); return true; }
        if (inside(x,y,W-24,0,24,26)) { onClose(); return true; }
        for (var b:Briefing.values()) if (inside(x,y,8,37+b.ordinal()*31,103,28)) {
            review=false;
            request(SELECT+b.ordinal());
            return true;
        }
        if (inside(x,y,8,188,103,17)) review=!review;
        else if (inside(x,y,128,188,95,17)) minecraft.setScreen(new OobArchiveScreen(current().archive,this));
        else if (inside(x,y,230,188,104,17)) {
            if (state.contains("Target")) request(HIDE);
            else if (targetable()) request(GUIDE);
            else onClose();
        } else return false;
        return true;
    }

    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if (ClientSetup.XIAOSHI.matches(key,scan)) { onClose(); return true; }
        if (key>=GLFW.GLFW_KEY_1 && key<=GLFW.GLFW_KEY_4) {
            review=false;
            request(SELECT+key-GLFW.GLFW_KEY_1);
            return true;
        }
        return super.keyPressed(key,scan,modifiers);
    }
}

package com.abovethememe.photo;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import java.util.Locale;

final class PhotoScreen extends Screen {
    private final CompoundTag card;
    private final boolean setup,inside;
    private int before,after,time,end,age;
    private boolean playing,gap,naming,more;
    private int speed=4;
    private String prevCue="",nextCue="",atCue="";
    private String skyTime="";
    private int prevTime,nextTime;
    private EditBox titleField;
    private Integer startMark;
    Integer loopStart;
    int loopA,loopB;
    private PhotoBookmarks bookmarks;
    private PhotoJournalScreen journal;
    void journal() {
        if (journal==null) journal=new PhotoJournalScreen(this,card,bookmarks);
        minecraft.setScreen(journal);
    }
    int cursor() { return time; }
    void jump(int at) {
        time=Math.max(-before,Math.min(end,at));
        send("seek");
        minecraft.setScreen(this);
    }
    private boolean touching,brushing,inverted,creased;
    private double touchX,touchY;
    private long turnedAt;
    private float turnStart;
    private float turnProgress() {
        float t=Math.min(1,(System.nanoTime()-turnedAt)/370000000f);
        return turnStart+((inverted?1:0)-turnStart)*(t*t*(3-2*t));
    }
    private double printX(double x) { return inverted?2*(width/2)-x:x; }
    private double printY(double y) { return inverted?2*(height/2-35)-y:y; }
    void lift(GuiGraphics g,int x,int y) {
        if (!physical()) return;
        float progress=turnProgress();
        float angle=(float)Math.PI*progress;
        float fit=1-.46f*(float)Math.abs(Math.sin(angle));
        g.pose().translate(x,y,0);
        g.pose().scale(fit,fit,1);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotation(angle));
        g.pose().translate(-x,-y,0);
    }
    private int push,dent,quiet;
    private boolean physical() {
        return viewingPrint() && !naming && !inside && !gap && !card.getBoolean("Ordinary") && quiet<=0;
    }
    private void touch(String op,double x,double y,double toX,double toY) {
        var n=target();
        x=printX(x); y=printY(y); toX=printX(toX); toY=printY(toY);
        n.putString("Touch",op);
        n.putFloat("U",(float)((x-width/2+117)/234));
        n.putFloat("V",(float)((y-height/2+101)/132));
        n.putFloat("EndU",(float)((toX-width/2+117)/234));
        n.putFloat("EndV",(float)((toY-height/2+101)/132));
        Viewer.send("paper",n);
    }
    private boolean brush() {
        return minecraft.player!=null && minecraft.player.isHolding(com.abovethememe.registry.ModItems.AUTHOR_BRUSH.get());
    }
    private boolean imprint,panning;
    private Button playback,splice;
    private final EditBox[] fields=new EditBox[2];
    PhotoScreen(CompoundTag card,boolean setup) {
        super(Component.literal(setup?"留影相机":"留影相册"));
        this.card=card;
        this.setup=setup;
        inside=card.getBoolean("Inside");
        before=card.getInt("Before");
        after=card.getInt("After");
        update(card);
    }
    boolean viewingPrint() { return !setup && card.hasUUID("Id") && !card.contains("Waiting"); }
    void find() {
        net.minecraft.client.Minecraft.getInstance().setScreen(new PhotoFinder(this,card.getUUID("Id"),
                PhotoView.active()?PhotoView.subject:Viewer.pointed()));
    }
    // Card updates are broadcast to all readers on a cut or a reset. Keep the local
    // viewer controls and full resolution print, which are absent from the public card.
    void edition(CompoundTag n) {
        if (!viewingPrint() || !card.getUUID("Id").equals(n.getUUID("Id"))) return;
        if (n.contains("Title")) card.putString("Title",n.getString("Title"));
        if (n.contains("Mode")) card.putString("Mode",n.getString("Mode"));
        var cuts=n.getList("Cuts",10);
        if (!cuts.equals(card.getList("Cuts",10))) {
            card.put("Cuts",cuts.copy());
            if (startMark!=null && !PhotoReel.intact(card,startMark,startMark)) startMark=null;
        }
        gap=n.getBoolean("Gap");
        skyTime="";
        if (!gap && n.contains(PhotoWeather.KEY)) {
            var sky=PhotoWeather.sample(n.getLongArray(PhotoWeather.KEY),time);
            if (sky!=null) {
                int kind=n.getInt(PhotoWeather.GRID);
                if (n.getBoolean("Inside") && minecraft!=null && minecraft.player!=null)
                    kind=PhotoSky.type(n.getIntArray(PhotoWeather.GRID),minecraft.player.getBlockX(),minecraft.player.getBlockZ());
                String weather=sky.rain()==0?"晴":kind==0?"阴":kind==2?"雪":sky.thunder()>.1?"雷雨":"雨";
                int tick=Math.floorMod(sky.day()+6000,24000);
                skyTime=String.format(Locale.ROOT,"回放   第 %d 天   %02d:%02d   %s",Math.floorDiv(sky.day(),24000)+1,
                        tick/1000,tick%1000*60/1000,weather);
            }
        }
    }
    void update(CompoundTag n) {
        // A late clock packet for the previous print must not change this one.
        if (n!=card && (setup || !n.hasUUID("Id") || !card.hasUUID("Id") || !n.getUUID("Id").equals(card.getUUID("Id")))) return;
        quiet=n.getInt("Quiet");
        imprint=n.getBoolean("Imprint");
        if (n.contains("TakeCount")) card.putInt("TakeCount",n.getInt("TakeCount"));
        for (var key:java.util.List.of("MotionActors","MotionStart","MotionEnd","MotionForms","PoseDamage","PoseLimit",
                "SparkFrames","DustLimit","DustDamage","MotionPixels"))
            if (n.contains(key)) card.put(key,n.get(key));
        if (n.contains("Before") && !setup && (before!=n.getInt("Before") || after!=n.getInt("After"))) {
            before=n.getInt("Before");
            after=n.getInt("After");
            if (minecraft!=null) rebuildWidgets();
        }
        time=n.getInt("Time");
        end=n.getInt("End");
        playing=n.getBoolean("Playing");
        gap=n.getBoolean("Gap");
        if (PhotoPlayhead.allowed(n.getInt("Speed"))) speed=n.getInt("Speed");
        if (n.contains("Speed")) {
            loopA=n.getInt("LoopA"); loopB=n.getInt("LoopB");
            prevCue=n.getString("PrevCueName"); prevTime=n.getInt("PrevCue");
            nextCue=n.getString("NextCueName"); nextTime=n.getInt("NextCue");
            atCue=n.getString("AtCue");
        }
        push=n.getInt("Push");
        dent=n.getInt("Dent");
        if (inverted!=n.getBoolean("Inverted")) {
            turnStart=turnProgress();
            inverted=!inverted;
            turnedAt=System.nanoTime();
        }
        creased=n.getBoolean("Creased");
        if (playback!=null) playback.setMessage(Component.literal(playing?"暂停":"播放"));
    }
    private void surface(GuiGraphics g,int x,int y,int mx,int my) {
        if (creased) {
            g.fill(x-1,y-101,x,y+31,0xb54c423c);
            g.fill(x,y-101,x+1,y+31,0xc1f5ebcf);
        }
        if (touching && brushing) {
            int endX=Math.max(x-117,Math.min(x+116,mx)),endY=Math.max(y-101,Math.min(y+30,my));
            int count=(int)Math.hypot(endX-touchX,endY-touchY)+1;
            for (int i=0;i<=count;i++) {
                int u=(int)(touchX+(endX-touchX)*i/count),v=(int)(touchY+(endY-touchY)*i/count);
                g.fill(u-1,v-1,u+1,v+1,0xe9181014);
            }
        }
        if (age>65 && (Math.abs(mx-x)>=117 || my<y-101 || my>=y+31)) return;
        String turn=card.contains("Frame") || card.contains("Mount")?"":inverted?"F 翻正   ":"F 倒转   ";
        String hint=turn+(creased?"G 展平":"G 对折")+"   右键 敲击   拖动 "+(brush()?"落墨":"晃动");
        int span=font.width(hint)/2+6;
        g.fill(x-span,y+15,x+span,y+29,0xac151d21);
        g.drawCenteredString(font,hint,x,y+18,0xfff0eadb);
    }
    private void border(GuiGraphics g,int x,int y,float partial) {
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
                int glint=(int)(((age+partial)*2+side*21+160)%160);
                for (int i=0;i<16;i++) {
                    int py=y-101+glint-i;
                    if (py>=y-101 && py<y+31) g.fill(mid-1,py,mid+2,py+1,((16-i)*14<<24)|0xbbf8ef);
                }
            }
        }
        if (quiet>0) {
            int at=y+30-(int)Math.round(132*Math.max(0,Math.min(1,(quiet-Viewer.sinceClock())/80.0)));
            g.fill(x-117,at,x+117,y+31,0x34f2dbac);
            g.fill(x-117,at,x+117,at+1,0xd4fff6d4);
        }
        if (!still && !imprint && before+after==0)
            g.drawCenteredString(font,"快门此刻",x,y+41,0xff44635b);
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
    CompoundTag target() {
        CompoundTag t=new CompoundTag();
        if (card.hasUUID("Id")) t.putUUID("Id",card.getUUID("Id"));
        if (card.contains("Mount")) t.putLong("Mount",card.getLong("Mount"));
        if (card.contains("Frame")) t.putInt("Frame",card.getInt("Frame"));
        return t;
    }
    private void send(String op) {
        CompoundTag t=target();
        if (startMark!=null) t.putInt("Start",startMark);
        if (op.equals("play")) t.putBoolean("Playing",!playing);
        if (op.equals("speed")) t.putInt("Speed",speed);
        if (op.equals("mode")) t.putBoolean("Seal",card.getBoolean("Seal"));
        if (op.equals("rename")) t.putString("Title",titleField.getValue().strip());
        t.putInt("Time",time);
        t.putInt("Before",before);
        t.putInt("After",after);
        Viewer.send(op,t);
    }
    private void saveChoice() {
        // Merely inspecting the back of a new camera should leave the
        // player's defaults under the server's control.
        if (card.getBoolean("CanSet") && (before!=card.getInt("Before") || after!=card.getInt("After"))) send("set");
    }
    private void enter(CompoundTag destination) {
        if (!PhotoPass.enter(card,destination)) {
            Viewer.send(destination.hasUUID("Subject")?"enterFocus":"enter",destination);
            onClose();
        }
    }
    private void action(String op) {
        if (setup) { saveChoice(); send(op); super.onClose(); }
        else { send(op); onClose(); }
    }
    private int limit(int row) { return card.getInt(row==0?"MaxB":"MaxA"); }
    private int minutes(int row) { return row==0?before:after; }
    private int center(int row) { return width/2+(row==0?-58:58); }
    private void adjust(int row,int step) {
        if (card.getBoolean("CanSet"))
            fields[row].setValue(Integer.toString(Math.max(0,Math.min(limit(row),minutes(row)+step))));
    }
    private void dial(int row) {
        int x=center(row),y=height/2-36;
        boolean canSet=card.getBoolean("CanSet");
        for (int d:new int[]{-1,1}) button(x+42*d-10,y-9,20,d<0?"−":"+",()->adjust(row,d)).active=canSet;
        var field=new EditBox(font,x-16,y-5,32,12,Component.literal(row==0?"快门前分钟数":"快门后分钟数"));
        field.setBordered(false);
        field.setMaxLength(4);
        field.setTextColor(0xffffe6aa);
        field.setTextColorUneditable(0xffced8d3);
        field.setEditable(canSet);
        field.active=canSet;
        field.setFilter(s->s.chars().allMatch(c->c>='0' && c<='9'));
        field.setResponder(s->{
            if (s.isEmpty()) return;
            int value=Integer.parseInt(s);
            if (value>limit(row)) { field.setValue(Integer.toString(limit(row))); return; }
            if (row==0) before=value;
            else after=value;
        });
        field.setValue(Integer.toString(minutes(row)));
        fields[row]=addRenderableWidget(field);
    }
    private void drawDial(GuiGraphics g,int row) {
        int x=center(row),y=height/2-36,cap=limit(row);
        var field=fields[row];
        boolean focus=field.isFocused();
        field.setX(x-font.width(field.getValue())/2);
        int brass=card.getBoolean("CanSet")?0xffe2bb78:0xff8e938e;
        g.drawCenteredString(font,row==0?"快门前":"快门后",x,y-42,0xfff6f2e7);
        int lit=cap==0?0:Math.round(24f*minutes(row)/cap);
        for (int i=0;i<=24;i++) {
            double angle=Math.toRadians(-140+i*280.0/24);
            int radius=i%6==0?3:1;
            int u=x+(int)Math.round(Math.sin(angle)*26),v=y-(int)Math.round(Math.cos(angle)*26);
            int color=i==lit?0xffffefd2:i<lit?brass:0xff515b59;
            g.fill(u-radius/2,v-radius/2,u+radius/2+1,v+radius/2+1,color);
        }
        g.fill(x-19,y-9,x+19,y+8,0xff101617);
        g.fill(x-19,y+8,x+19,y+9,focus?brass:0xff546260);
        g.drawCenteredString(font,"分钟",x,y+14,0xffc8d3cc);
        g.drawCenteredString(font,"上限  "+cap,x,y+31,0xff9eaba7);
    }
    private String available() {
        long elapsed=card.contains("OpenedAt") && minecraft.level!=null?
                Math.max(0,minecraft.level.getGameTime()-card.getLong("OpenedAt")):0;
        int recorded=(int)Math.min(before*1200L,card.getInt("Available")+elapsed);
        return "本次可留  "+stamp(-recorded)+"  /  "+stamp(after*1200);
    }
    private void mode(boolean seal) {
        card.putBoolean("Seal",seal);
        send("mode");
    }
    private void editTitle(boolean editing) {
        naming=editing;
        titleField=null;
        rebuildWidgets();
    }
    private void saveTitle() {
        if (titleField.getValue().isBlank()) return;
        send("rename");
        editTitle(false);
    }
    private int axis() { return inside?height-83:height/2; }
    private void dock(int x) {
        int y=height-22;
        if (card.hasUUID("FirstSubject")) {
            button(x-144,y-28,24,"初见",()->{
                var n=target();
                n.putUUID("Subject",card.getUUID("FirstSubject"));
                n.putBoolean("First",true);
                Viewer.send("focus",n);
                onClose();
            }).setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                    "跟随至首次出现  "+precise(card.getInt("FirstTime")))));
        }
        playback=button(x-144,y,46,playing?"暂停":"播放",()->send("play"));
        playback.active=before+after>0;
        button(x-96,y,46,"快门",()->{time=0;send("seek");});
        button(x-48,y,46,"找人",this::find);
        button(x,y,46,"事件",this::journal);
        button(x+48,y,46,more?"收起":"更多",()->{more=!more;rebuildWidgets();});
        button(x+96,y,48,"离片",()->action("leave"));
        if (!more) return;
        button(x-144,y-53,55,"改名",()->editTitle(true));
        button(x-87,y-53,56,"导出",()->send("export"));
        if (card.getBoolean("Knife")) {
            button(x-29,y-53,56,"切下关系",()->send("bladeRoster"));
            if (before+after>0) {
                button(x+29,y-53,56,"标起点",()->{startMark=time;send("seek");});
                splice=button(x+87,y-53,57,"剪到这",()->{if(startMark!=null)send("splice");});
            }
        }
        if (card.getBoolean("Brush")) button(x-144,y-74,113,"手稿 · 相片中的人",()->send("roster"));
        if (Viewer.joined && !card.contains("Frame")) button(x+29,y-74,115,"指尖压住相纸",()->action("suppress"));
    }
    @Override protected void init() {
        int x=width/2, y=height/2;
        if (naming) {
            String draft=titleField==null?card.getString("Title"):titleField.getValue();
            titleField=addRenderableWidget(new EditBox(font,x-110,y-11,220,18,Component.literal("照片名字")));
            titleField.setMaxLength(256);
            titleField.setFilter(s->s.codePoints().noneMatch(c->Character.isISOControl(c) || c=='§'));
            titleField.setValue(draft);
            setInitialFocus(titleField);
            titleField.setCursorPosition(draft.length());
            titleField.setHighlightPos(0);
            button(x-110,y+16,108,"取消",()->editTitle(false));
            button(x+2,y+16,108,"保存名字",this::saveTitle);
        } else if (setup) {
            button(x-110,y-103,108,"记录 · 留在外面",()->mode(false));
            button(x+2,y-103,108,"封印 · 收进相片",()->mode(true));
            dial(0);
            dial(1);
            button(x-110,y+58,72,"保存",this::onClose);
            button(x-36,y+58,72,"延时合影",() -> action("timer"));
            button(x+38,y+58,72,"补进旧照",() -> action("append")).active=card.getBoolean("Append");
            button(x-110,y+79,108,"我的底片",PhotoShelf::album);
            button(x+2,y+79,108,"照片文件夹",Viewer::folder);
        } else {
            if (card.contains("Waiting")) {
                button(x-48,y+63,96,"关闭",this::onClose);
                return;
            }
            if (inside) {
                if (bookmarks==null) bookmarks=new PhotoBookmarks(minecraft.player.getUUID(),card.getUUID("Id"));
                dock(x);return;
            }
            button(x+78,Math.max(0,y-126),46,"改名",()->editTitle(true));
            boolean still=card.getBoolean("Ordinary");
            if (!still) {
                if (bookmarks==null) bookmarks=new PhotoBookmarks(minecraft.player.getUUID(),card.getUUID("Id"));
                int top=Math.max(0,y-126);
                button(x+29,top,46,"事件",this::journal);
            }
            int bottom=y+61;
            if (!still) {
                if (before+after>0) playback=button(x-124,bottom,53,playing?"暂停":"播放",()->send("play"));
                button(x-69,bottom,49,"快门",() -> { time=0;send("seek"); });
                button(x-18,bottom,65,"进入相片",()->enter(target()));
                boolean blade=card.getBoolean("Knife"),brush=card.getBoolean("Brush");
                boolean occupied=blade && before+after>0 || Viewer.joined && !card.contains("Frame");
                int tools=bottom+(occupied?40:20);
                if (blade) button(brush?x-124:x-58,tools,116,"概念刀 · 切下关系",()->send("bladeRoster"));
                if (brush) button(blade?x+8:x-58,tools,116,"手稿 · 相片中的人",()->send("roster"));
                if (Viewer.joined && !card.contains("Frame")) button(x-124,bottom+21,98,"指尖压住相纸",()->action("suppress"));
                if (before+after>0 && card.getBoolean("Knife")) {
                    button(x-24,bottom+21,70,"标记起点",()->{ startMark=time; send("seek"); });
                    splice=button(x+48,bottom+21,76,"剪到这里",()->{ if (startMark!=null) send("splice"); });
                }
            }
            button(x+(still?-40:49),bottom,75,"导出照片包",()->send("export"));
        }
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() {
        PhotoPass.cancel();
        if (setup) saveChoice(); else if (!inside) send("lower");
        super.onClose();
    }
    @Override public void tick() { if (!setup && !card.contains("Waiting") && age++%20==0) send("view"); }
    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if (PhotoPass.busy()) {
            if (key==org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) PhotoPass.cancel();
            return true;
        }
        if (naming) {
            if (key==org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) { editTitle(false); return true; }
            if (key==org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key==org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
                saveTitle();
                return true;
            }
            return super.keyPressed(key,scan,modifiers);
        }
        if (physical() && (key==org.lwjgl.glfw.GLFW.GLFW_KEY_G ||
                key==org.lwjgl.glfw.GLFW.GLFW_KEY_F && !card.contains("Frame") && !card.contains("Mount"))) {
            touch(key==org.lwjgl.glfw.GLFW.GLFW_KEY_F?"flip":"crease",width/2,height/2-35,0,0);
            return true;
        }
        if (!inside && viewingPrint() && !card.getBoolean("Ordinary") && minecraft.options.keyUp.matches(key,scan)) {
            enter(target());return true;
        }
        if (inside && com.abovethememe.client.ClientSetup.PHOTO_VIEW.matches(key,scan)) { onClose();return true; }
        if (setup && (key==org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key==org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER)) {
            onClose();
            return true;
        }
        if (!setup && !card.contains("Waiting") && !card.getBoolean("Ordinary") && before+after>0) {
            switch (key) {
                case org.lwjgl.glfw.GLFW.GLFW_KEY_E -> { journal(); return true; }
                case org.lwjgl.glfw.GLFW.GLFW_KEY_COMMA -> { send("prevTick"); return true; }
                case org.lwjgl.glfw.GLFW.GLFW_KEY_PERIOD -> { send("nextTick"); return true; }
                case org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_BRACKET -> { send("prevCue"); return true; }
                case org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_BRACKET -> { send("nextCue"); return true; }
                case org.lwjgl.glfw.GLFW.GLFW_KEY_K -> { send("play"); return true; }
                case org.lwjgl.glfw.GLFW.GLFW_KEY_J -> {
                    speed=PhotoPlayhead.cycle(playing,speed,true);
                    send("speed"); return true;
                }
                case org.lwjgl.glfw.GLFW.GLFW_KEY_L -> {
                    speed=PhotoPlayhead.cycle(playing,speed,false);
                    send("speed"); return true;
                }
            }
            if (key==org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT || key==org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT) {
                send(key==org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT?"back":"forward");
                return true;
            }
        }
        return super.keyPressed(key,scan,modifiers);
    }
    private boolean scrub(double px,double py,int b) {
        if (naming || setup || b!=0 || before+after<=0 || Math.abs(py-axis()-38)>6 || Math.abs(px-width/2)>118) return false;
        int scale=before>0 && after>0?118:236;
        int origin=width/2+(before==0?-118:after==0?118:0);
        time=Math.min(end,(int)Math.round((px-origin)/scale*(px<origin?before:after)));
        send("seek");
        return true;
    }
    // Forge 1.20 uses one scroll axis. NeoForge 1.21 supplies two.
    public boolean mouseScrolled(double x,double y,double delta) {
        if (naming) return false;
        if (setup && delta!=0 && card.getBoolean("CanSet") && Math.abs(y-height/2+36)<=40) {
            int row=x<width/2?0:1;
            if (Math.abs(x-center(row))>54) return false;
            adjust(row,delta>0?1:-1);
            return true;
        }
        if (setup || before+after==0 || delta==0 || PhotoPass.busy()) return false;
        if (!inside && (Math.abs(y-axis()-38)>15 || Math.abs(x-width/2)>122)) return false;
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
        if (PhotoPass.busy()) return true;
        if (naming) return super.mouseClicked(a,b,i);
        if (i==1 && physical() && Math.abs(a-width/2)<117 && b>=height/2-101 && b<height/2+31) {
            touching=true;
            brushing=brush();
            touchX=a; touchY=b;
            return true;
        }
        if (i==0 && inside && !PhotoView.active() && b<height-(more?98:55)) {
            panning=true;
            return true;
        }
        if (i==0 && viewingPrint() && !gap && !inside && !card.getBoolean("Ordinary") &&
                Math.abs(a-width/2)<117 && b>=height/2-101 && b<height/2+31) {
            var actor=Viewer.portrait(printX(a),printY(b));
            if (actor!=null) {
                var n=new CompoundTag();
                for (String k:java.util.List.of("Id","Frame","Mount")) if (card.contains(k)) n.put(k,card.get(k));
                n.putUUID("Subject",actor);
                enter(n);
                return true;
            }
        }
        if (setup && i==0 && card.getBoolean("CanSet")) {
            for (int row=0;row<2;row++) if (fields[row].getValue().isEmpty()) adjust(row,0);
            for (int row=0;row<2;row++) {
                if (Math.abs(a-center(row))<=20 && Math.abs(b-height/2+36)<=10) {
                    var field=fields[row];
                    setFocused(field);
                    field.setCursorPosition(field.getValue().length());
                    field.setHighlightPos(0);
                    return true;
                }
            }
        }
        if (i==0 && !setup && !card.contains("Waiting") && !card.getBoolean("Ordinary") && before+after>0 &&
                b>=axis()+45 && b<axis()+58 && Math.abs(a-width/2)<45) {
            send(a<width/2?"back":"forward");
            return true;
        }
        boolean handled=scrub(a,b,i)||super.mouseClicked(a,b,i);
        // Button dispatch focuses the clicked widget after its callback rebuilt the form.
        if (naming) setFocused(titleField);
        return handled;
    }
    @Override public boolean mouseDragged(double a,double b,int i,double dx,double dy) {
        if (touching && i==1) return true;
        if (panning && i==0 && minecraft.player!=null) {
            double factor=600.0/Math.max(1,width);
            minecraft.player.turn(-dx*factor,-dy*factor);
            return true;
        }
        return scrub(a,b,i)||super.mouseDragged(a,b,i,dx,dy);
    }
    @Override public boolean mouseReleased(double a,double b,int i) {
        if (i==1 && touching) {
            touching=false;
            if (physical()) {
                boolean drag=Math.hypot(a-touchX,b-touchY)>5;
                touch(!drag?"tap":brushing?"ink":"shake",touchX,touchY,a,b);
            }
            return true;
        }
        if (i==0 && panning) { panning=false;return true; }
        return super.mouseReleased(a,b,i);
    }

    static String precise(double tick) {
        long value=Math.round(Math.abs(tick)*5);
        return String.format(Locale.ROOT,"%s%02d:%02d.%02d",tick<0?"−":tick>0?"+":"",value/6000,value/100%60,value%100);
    }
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
        if (naming) {
            g.fill(0,0,width,height,0x78000000);
            g.fill(x-124,y-44,x+124,y+44,0xff1a2021);
            g.fill(x-124,y-45,x+124,y-43,0xffddb76e);
            g.drawCenteredString(font,PhotoCatalog.kind(card)+"  /  给照片起名",x,y-32,0xffefd4a5);
        } else if (setup) {
            g.fill(x-124,y-107,x+124,y+105,0xfa1a2021);
            g.fill(x-124,y-108,x+124,y-106,0xffddb76e);
            boolean seal=card.getBoolean("Seal");
            int left=x+(seal?2:-110);
            g.fill(left,y-85,left+108,y-83,seal?0xffec9e76:0xff8ae0c4);
            g.fill(x,y-79,x+1,y+2,0xff43514d);
            drawDial(g,0);
            drawDial(g,1);
            g.drawCenteredString(font,card.getBoolean("CanSet")?"点击数字输入  ·  滚轮微调":"服主指定时长",x,y+9,0xffb5c2bc);
            if (card.getBoolean("Append")) {
                var old=card.getCompound("Target");
                g.fill(x-110,y+23,x-58,y+54,0xffeee9db);
                Viewer.cover(g,old,x-108,y+25,48,27);
                g.drawString(font,font.plainSubstrByWidth("补拍到  "+old.getString("Title"),159),x-49,y+26,0xffefd4a5,false);
                g.drawString(font,available(),x-49,y+41,0xff96b5b4,false);
            } else g.drawCenteredString(font,available(),x,y+33,0xff96b5b4);
        } else {
            if (inside) {
                y=axis();
                g.fill(x-148,y+28,x+148,height,0xf21b292d);
                g.fill(x-145,y+29,x+145,y+59,0xffe6e2d8);
                g.fill(x-144,y+30,x+144,y+31,0xffc8aa70);
            } else {
                g.fill(0,0,width,height,0x620a0c10);
                if (!card.contains("Waiting")) {
                    int top=Math.max(0,y-126);
                    g.fill(x-124,top,x+77,top+18,0xdc1a2021);
                    String type=PhotoCatalog.kind(card);
                    int start=x-117+font.width(type)+9;
                    g.drawString(font,type,x-117,top+5,0xffefd4a5,false);
                    int stop=x+(card.getBoolean("Ordinary")?71:inside?-23:25);
                    g.drawString(font,font.plainSubstrByWidth(card.getString("Title"),Math.max(0,stop-start)),start,top+5,0xfff3f5eb,false);
                }
                g.fill(x-131,y-103,x+137,y+64,0x6d0a0b0f);
                g.fill(x-134,y-106,x+134,y+60,0xffeee9db);
                g.fill(x-128,y-101,x+128,y+31,0xff181a1c);
                g.pose().pushPose();
                try {
                    lift(g,x,y-35);
                    Viewer.cover(g,card,x-117,y-101,234,132);
                } finally { g.pose().popPose(); }
                if (card.contains("Waiting")) {
                    g.fill(x-117,y-5,x+117,y+31,0xd11a1815);
                    g.drawWordWrap(font,Component.literal(card.getString("Waiting")),x-112,y,220,0xffffe0bd);
                    g.drawCenteredString(font,"原包已保留，补齐内容后重启游戏",x,y+41,0xff4a3a2e);
                }
                if (gap) g.fill(x-117,y-101,x+117,y+31,0xffe5e0d4);
                else Viewer.preview(g,card,x,y-35);
                if (PhotoPass.zoom(g,x,y-35)) return;
                border(g,x,y,partial);
                if (physical()) surface(g,x,y,mx,my);
                if (!inside && !gap && !card.getBoolean("Ordinary") && !card.contains("Waiting")
                        && Math.abs(mx-x)<117 && my>=y-101 && my<y+31 && Viewer.portrait(printX(mx),printY(my))!=null) {
                    g.fill(x-49,y-99,x+49,y-84,0xdc142527);
                    g.drawCenteredString(font,"点击入片跟随",x,y-96,0xfffce0a7);
                }
                if (push>0) {
                    int gap=Math.min(120,Math.round(push+Viewer.sinceClock()));
                    g.fill(x-gap,y+57,x+gap,y+59,0xff877966);
                    g.fill(x-gap+1,y+56,x+gap-1,y+58,0xffffffff);
                }
                if (dent>0) for (int i=-12;i<=12;i++) {
                    int dy=3+Math.round(Math.max(0,dent-Viewer.sinceClock())*(12-Math.abs(i))/32);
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
                    boolean hasRig=card.getInt("Characters")>0;
                    boolean motion=card.contains("MotionActors") || card.getBoolean("PoseDamage");
                    boolean sparks=card.contains("SparkFrames") || card.getBoolean("DustDamage") || card.getBoolean("DustLimit");
                    int top=y+(hasRig?-8:4)-(motion?12:0)-(sparks?12:0);
                    g.fill(x-117,top-(skyTime.isEmpty()?0:12),x+117,y+31,0xba101715);
                    if (!skyTime.isEmpty()) g.drawCenteredString(font,skyTime,x,top-9,0xffacddff);
                    if (sparks) {
                        String status=card.getBoolean("DustDamage")?" · 部分损坏":card.getBoolean("DustLimit")?" · 已达上限":"";
                        g.drawCenteredString(font,"模组粒子  "+card.getInt("SparkFrames")+" 刻"+status,x,top+3,0xffacddff);
                        top+=12;
                    }
                    if (motion) {
                        String status=card.getBoolean("PoseDamage")?"部分损坏":card.getBoolean("PoseLimit")?"已达上限":
                                card.contains("MotionForms")?"变体 "+card.getInt("MotionForms"):"可间断";
                        if (card.contains("MotionPixels") && !card.getBoolean("PoseDamage") && !card.getBoolean("PoseLimit"))
                            status=card.contains("MotionForms")?"变体 "+card.getInt("MotionForms")+" · 动态贴图":"动态贴图";
                        String span=card.contains("MotionActors")?card.getInt("MotionActors")+" 位  "+
                                precise(card.getInt("MotionStart"))+" 至 "+precise(card.getInt("MotionEnd")):"";
                        g.drawCenteredString(font,font.plainSubstrByWidth("近景动作 "+span+" · "+status,230),x,top+3,0xffb2dfcc);
                    }
                    if (hasRig) {
                        String details="模型 "+card.getInt("Characters")+" · 基础步态 · 特殊动作 "+card.getInt("Expressions");
                        g.drawCenteredString(font,details,x,y-5,0xffdfc590);
                    }
                    g.drawCenteredString(font,font.plainSubstrByWidth(date,230),x,y+7,0xffece4d1);
                    g.drawCenteredString(font,font.plainSubstrByWidth(place,230),x,y+19,0xffece4d1);
                }
            }
            if (!card.getBoolean("Ordinary") && before+after>0) {

                int start=x-118;
                g.fill(start,y+37,start+236,y+40,0xffcbc4b8);
                g.fill(start,y+37,coordinate(end),y+40,0xff365451);
                if (loopA<loopB) g.fill(coordinate(loopA),y+33,coordinate(loopB)+1,y+36,0xff5286ae);
                if (loopStart!=null) g.fill(coordinate(loopStart),y+32,coordinate(loopStart)+2,y+42,0xff5286ae);
                if (bookmarks!=null) bookmarks.draw(g,y+40,this::coordinate);
                for (var t:card.getList("Cuts",10)) {
                    var r=(CompoundTag)t;
                    g.fill(coordinate(r.getInt("In")),y+36,coordinate(r.getInt("Out"))+1,y+41,0xffffffff);
                }
                if (splice!=null) {
                    int from=startMark==null?time:Math.min(startMark,time);
                    int to=startMark==null?time:Math.max(startMark,time);
                    splice.active=from<to && PhotoReel.intact(card,from,to);
                    if (startMark!=null) {
                        int begin=coordinate(startMark);
                        int tint=splice.active?0xff9f6418:0xffa74633;
                        g.fill(coordinate(from),y+32,coordinate(to)+1,y+35,tint);
                        g.fill(begin,y+32,begin+2,y+44,tint);
                        String length=from==to?"移动到另一端":splice.active?"剪取 "+precise(to-from).substring(1):"这段已有白痕";
                        int r=font.width(length)/2;
                        int top=inside?y-(more?32:0):y-99;
                        g.fill(x-r-5,top,x+r+5,top+15,0xe21c2225);
                        g.drawCenteredString(font,length,x,top+3,splice.active?0xffffdf9b:0xfff4cbbb);
                    }
                }
                double displayTime=playing && card.hasUUID("Id")?Viewer.currentTime(card.getUUID("Id"),time):time;
                int mid=coordinate(0);
                if (inside && card.hasUUID("FirstSubject")) {
                    int at=coordinate(card.getInt("FirstTime"));
                    g.fill(at-1,y+32,at+2,y+39,0xff247393);
                    g.fill(at-2,y+32,at+3,y+34,0xff247393);
                }
                if (!prevCue.isEmpty()) g.fill(coordinate(prevTime)-1,y+34,coordinate(prevTime)+1,y+39,0xffe6a049);
                if (!nextCue.isEmpty()) g.fill(coordinate(nextTime)-1,y+34,coordinate(nextTime)+1,y+39,0xffe6a049);
                double pin=mid+displayTime*(before>0 && after>0?118:236)/Math.max(1,displayTime<0?before:after);
                g.fill(mid,y+33,mid+1,y+43,0xff252627);
                g.pose().pushPose();
                g.pose().translate(pin,0,0);
                g.fill(-1,y+32,2,y+44,0xffb0442a);
                g.pose().popPose();
                g.drawString(font,before%20==0?stamp(-before):precise(-before),start,y+46,0xff414446,false);
                String right=end%20==0?stamp(end):precise(end);
                g.drawString(font,right,x+118-font.width(right),y+46,0xff414446,false);
                String rate=speed==4?"":(speed<0?"◀ ":"")+switch(Math.abs(speed)) {
                    case 1 -> "0.25"; case 2 -> "0.5"; default -> ""+Math.abs(speed/4);
                }+"× ";
                String current=rate+precise(displayTime);
                g.drawString(font,current,x-font.width(current)/2,y+46,0xff9d412d,false);
                if (!inside && Math.abs(mx-x)<=118 && Math.abs(my-y-38)<=7 && !naming) {
                    g.fill(x-117,y-9,x+117,y+31,0xe21c2225);
                    String label="[ "+(prevCue.isEmpty()?"上一事件":prevCue)+"     "+
                            (atCue.isEmpty()?"事件":atCue)+"     "+(nextCue.isEmpty()?"下一事件":nextCue)+" ]";
                    g.drawCenteredString(font,label,x,y-5,0xffffdf9b);
                    g.drawCenteredString(font,"J 倒放   K 暂停/播放   L 正放",x,y+7,0xfff4efdd);
                    g.drawCenteredString(font,"连按变速     , / . 单刻     ← / → 两刻",x,y+19,0xffe6ded0);
                }
            }
        }
        super.render(g,mx,my,partial);
    }
}

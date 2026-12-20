package com.abovethememe.client.gui;

import com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.mimicry.MimicryCapabilityProvider;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.config.ClientConfig;
import com.abovethememe.core.conceptknife.*;
import com.abovethememe.core.longji.SpineBody;
import com.abovethememe.core.longji.SpineForm;
import com.abovethememe.entity.DayunTruckEntity;
import com.abovethememe.entity.SpineProjection;
import com.abovethememe.photo.Viewer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.player.Player;

import java.lang.ref.WeakReference;
import static com.abovethememe.client.gui.ThreadCanvas.*;

/** Local sensory effects. No mirrored inventory, world changes or extra input handler. */
public final class AnomalyHud {
    private AnomalyHud() {}
    private static WeakReference<Player> owner = new WeakReference<>(null);
    private static int sample = Integer.MIN_VALUE, liquid, ranks, phantomAt, lastTruckSearch;
    private static boolean paper, wet, pail, stone, uneasy, missingBar;
    private static float pressure, mining, sadness, sway, lastY, phase;
    private static long lastFrame;
    private static double lastX, lastZ;
    private static WeakReference<DayunTruckEntity> truck = new WeakReference<>(null);

    public static boolean full() { return ClientConfig.hudStyle()==3 || Screen.hasAltDown(); }
    public static boolean reduced() { return ClientConfig.hudStyle()==2; }

    /** Expire even when looking at a static target. A one-frame miss must not flash help again. */
    public enum Hint {
        KNIFE, SKILL, TARGET, BLOCK, BRUSH, CAMERA, FLAT, RIDE, FOLLOW, CAPTIVE, EGG, MODE, HOTBAR;
        private int key, start, last;
        private boolean valid;
        public boolean show(int state) { return strength(state)>.025f; }
        public float strength(int state) {
            Minecraft mc=Minecraft.getInstance();
            if(mc.player==null) return 0;
            int now=mc.player.tickCount;
            if(!valid || state!=key || now<last || now-last>18) {
                valid=true;
                start=now;
                key=state;
            }
            last=now;
            return opacity();
        }
        public float opacity() {
            return full() || !valid ? 1 : smooth((72-(last-start))/14f);
        }
    }

    public static void hint(GuiGraphics g,String text,int y,int ink) {
        hint(g,text,y,ink,1);
    }

    public static void hint(GuiGraphics g,String text,int y,int ink,float alpha) {
        if(alpha<.025f) return;
        var font=Minecraft.getInstance().font;
        int w=g.guiWidth();
        if(font.width(text)>w-20) text=font.plainSubstrByWidth(text,w-27)+"…";
        if (sadness>0) {
            int gray=(54*(ink>>16&255)+183*(ink>>8&255)+19*(ink&255))>>8;
            ink=color((Math.round(mix(ink>>16&255,gray,sadness))<<16)
                    | (Math.round(mix(ink>>8&255,gray,sadness))<<8)
                    | Math.round(mix(ink&255,gray,sadness)),1);
        }
        int x=(w-font.width(text))/2;
        g.fill(x-5,y-3,w-x+5,y+11,color(0x111620,.46f*alpha));
        g.fill(x-5,y-1,x-4,y+9,color(ink,.76f*alpha));
        if(sadness>.05f && !reduced()) {
            float drift=.74f*sadness*sin(phase*.93f);
            g.pose().pushPose();
            g.pose().translate(drift,0,0);
            g.drawString(font,text,x,y,color(ink,alpha));
            g.pose().popPose();
        } else g.drawString(font,text,x,y,color(ink,alpha));
    }

    /** Place the short verb beside the crosshair, clear of the subject and the egg's right-hand view. */
    static void focus(GuiGraphics g,String line,int rgb,float opacity) {
        if (opacity<.025f) return;
        var mc=Minecraft.getInstance();
        int x=g.guiWidth()/2-18,y=g.guiHeight()/2-5;
        int available=x-13;
        if(mc.font.width(line)>available) line=mc.font.plainSubstrByWidth(line,Math.max(16,available-8))+"…";
        var t=new ThreadCanvas(g,mc.font,clock());
        int from=x-mc.font.width(line);
        int shade=color(0x10101c,.64f*opacity);
        t.face(from-11,y-3,from-11,y+11,x+3,y+11,x+3,y-3,0,0,shade,shade);
        t.fade(x+2,y+4,x+12,y+4,.66f,rgb,opacity,0);
        t.text(line,from,y,rgb,opacity);
        t.submit();
    }

    /** No persistent subtitle while the unpaired shell is idle. */
    public static void shell(GuiGraphics g,int ticks,boolean oneWay) {
        int x=12,y=g.guiHeight()-14;
        float breath=reduced()?.7f:.62f+.26f*sin(ticks*.11f);
        var t=new ThreadCanvas(g,Minecraft.getInstance().font,clock());
        int glow=oneWay?0xaad4dc:0xf0d6a1;
        t.glow(x,y,6,glow,.22f*breath);
        for(int i=0;i<16;i++) {
            float a=i*.3927f,b=a+.3927f;
            t.line(x+(3+.55f*sin(a))*cos(a),y+4.25f*sin(a),x+(3+.55f*sin(b))*cos(b),y+4.25f*sin(b),
                    1.7f,0x11131d,.52f);
            t.line(x+(3+.55f*sin(a))*cos(a),y+4.25f*sin(a),x+(3+.55f*sin(b))*cos(b),y+4.25f*sin(b),
                    .73f,glow,breath);
        }
        if (oneWay) t.line(x-1,y,x+1,y,.8f,glow,breath);
        t.submit();
    }

    private static void sample(Minecraft mc,Player p) {
        boolean reset=owner.get()!=p || sample>p.tickCount;
        if(reset) {
            owner=new WeakReference<>(p);
            for(Hint hint:Hint.values()) hint.valid=false;
            truck.clear();
            lastTruckSearch=-10;
            phantomAt=-100;
            lastX=p.getX();
            lastZ=p.getZ();
            sway=0;
            lastY=p.getYRot();
        } else if(sample==p.tickCount) return;
        sample=p.tickCount;
        var flat=Flat2dCapabilityProvider.get(p).orElse(null);
        paper=flat!=null && flat.is2d();
        wet=paper && flat.getWetTicks()>0;
        var cap=SeveredCapabilityProvider.get(p).orElse(null);
        liquid=cap!=null && cap.getLiquidSolidifyTicks()<=0 ? LivingLiquefactionHandler.getLiquidForm(cap) : 0;
        pail=cap!=null && cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_BUCKETED_LIQUID);
        stone=cap!=null && cap.hasSeveredKey(PlayerBlockCaptivityManager.KEY_MINED_AS_BLOCK);
        missingBar=pail || stone || cap!=null && cap.hasSeveredKey(HudConceptHandler.KEY_HUD_HOTBAR_ALL);
        mining=cap==null?0:unit(cap.getEntityMineProgress());
        var bitter=BitterMelancholyCapabilityProvider.get(p).orElse(null);
        sadness=bitter!=null && bitter.isAfflicted() && bitter.getStage()>=2 ? unit(.22f*bitter.getStage()):0;
        var imp=MimicryCapabilityProvider.get(p).orElse(null);
        uneasy=imp!=null && imp.isAfflicted() && imp.getStage()>=3;
        if(uneasy && sample%397==Math.floorMod(p.getId(),397)) phantomAt=sample;
        if(!uneasy) phantomAt=-100;
        ranks=SpineBody.giant(p)?SpineForm.COUNT:p.getVehicle() instanceof SpineProjection seat
                && seat.form()==SpineForm.NINE && seat.age()<SpineForm.NINE.duration ? SpineForm.ranks(seat.age()):0;
        // Look only in the local player's vicinity. A truck offscreen still rattles the bar.
        if(sample-lastTruckSearch>=6) {
            lastTruckSearch=sample;
            DayunTruckEntity nearest=null;
            double best=24*24;
            for(var e:p.level().getEntitiesOfClass(DayunTruckEntity.class,p.getBoundingBox().inflate(24))) {
                double d=p.distanceToSqr(e);
                if(d<best && e.getDayunState()!=DayunTruckEntity.STATE_FOLD_INTO_2D) {
                    nearest=e; best=d;
                }
            }
            if(nearest!=truck.get()) truck=new WeakReference<>(nearest);
        }
        var engine=truck.get();
        pressure=engine!=null && engine.isAlive() ? unit(1-p.distanceTo(engine)/24f):0;
        float turn=net.minecraft.util.Mth.wrapDegrees(p.getYRot()-lastY);
        // Bucket captives follow the carrier's server position even when their velocity is zero.
        double angle=Math.toRadians(p.getYRot());
        double step=(p.getX()-lastX)*Math.cos(angle)+(p.getZ()-lastZ)*Math.sin(angle);
        sway=.82f*sway+.18f*clamp((float)step*4+turn*.05f,-1,1);
        lastX=p.getX(); lastZ=p.getZ(); lastY=p.getYRot();
    }

    private static boolean live(Minecraft mc) {
        return mc.player!=null && mc.level!=null && mc.screen==null && !mc.options.hideGui &&
            !mc.player.isSpectator() && !Viewer.lost() && !Viewer.backdrop() && ClientConfig.hudStyle()!=3;
    }

    /** Applies to the existing slot contents/heart layers. Hit boxes and counts never move. */
    public static int offset(int x,boolean heart) {
        Minecraft mc=Minecraft.getInstance();
        if(!live(mc) || reduced()) return 0;
        sample(mc,mc.player);
        float dx=x+(heart?4:8)-mc.getWindow().getGuiScaledWidth()/2;
        if(heart) return liquid!=0 ? Math.round(1.35f*sin(phase*3.2f+dx*.135f)) : 0;
        if(Math.abs(dx)>88) return 0;
        float bend=paper?-(dx*dx/3200f)*(.78f+.22f*sin(phase*2.25f)):0;
        if(liquid!=0) bend+=1.2f*sin(phase*3.2f+dx*.09f);
        if(pressure>0) bend+=pressure*2.6f*sin(phase*34+dx*.17f);
        if(sadness>0) bend-=sadness*(1+sin(phase*.74f+dx*.04f));
        return Math.round(clamp(bend,-3,2));
    }

    // The vanilla renderer allocates a heart for every two HP. Bound drawing, never the actual health.
    public static float heartCapacity(float value) { return value>1024 ? 20 : value; }
    public static float heartPoints(float value) {
        if (Minecraft.getInstance().getCameraEntity() instanceof Player p && p.getMaxHealth()>1024)
            return Math.min(20, value/p.getMaxHealth()*20);
        return value;
    }

    private static String hpNumber(float value) {
        return value>=1.0e7f ? Float.toString(value) : value==(int)value ? Integer.toString((int)value) : Float.toString(value);
    }

    public static void draw(GuiGraphics g) {
        Minecraft mc=Minecraft.getInstance();
        if(!live(mc)) return;
        Player p=mc.player;
        sample(mc,p);
        long now=clock();
        if(!mc.isPaused() && !reduced()) phase+=Math.min(100,now-lastFrame)*.001f;
        lastFrame=now;
        boolean phantom=uneasy && sample-phantomAt<24;
        if (!missingBar && !p.isCreative() && !p.isSpectator() && p.getMaxHealth()>1024 && mc.getCameraEntity()==p) {
            String label=hpNumber(p.getHealth())+" / "+hpNumber(p.getMaxHealth());
            int left=g.guiWidth()/2-91, y=g.guiHeight()-52;
            if (p.getArmorValue()>0) y-=10;
            int extra=(int)Math.ceil(heartCapacity(p.getAbsorptionAmount())/20f);
            y-=extra*Math.max(3,11-extra);
            g.drawString(mc.font,label,left,y,0xffffd4cd,true);
        }
        if(!paper && !pail && liquid==0 && !stone && mining<.01f && ranks==0 && sadness==0 && !phantom) return;
        int w=g.guiWidth(),h=g.guiHeight(),cx=w/2;
        ThreadCanvas t=new ThreadCanvas(g,mc.font,now);
        if(sadness>0) {
            int ash=color(0x55616a,.15f*sadness);
            t.face(0,0,w,0,w,h,0,h,ash,ash,ash,ash);
            int edge=color(0x101628,.35f*sadness);
            t.face(0,0,w,0,w,h*.28f,0,h*.28f,edge,edge,0,0);
            t.face(0,h*.7f,w,h*.7f,w,h,0,h,0,0,edge,edge);
        }
        if(pail) bucket(t,w,h);
        if(stone || mining>.01f) crack(t,w,h,stone?1:mining);
        if(!missingBar && (paper || liquid!=0)) bar(t,cx,h);
        if(!missingBar && phantom && !reduced()) extra(t,cx,h);
        if(ranks>0) spine(t,p,cx,h);
        t.submit();
    }

    private static void bar(ThreadCanvas t,int cx,int h) {
        int ink=liquid==0?(wet?0x485c7d:0xf4e1b4):liquidInk();
        float last=h-22;
        for(int i=0;i<=36;i++) {
            float dx=i*5-90;
            float y=h-22+offset(Math.round(cx+dx-8),false);
            if(i!=0) {
                t.line(cx+dx-5,last,cx+dx,y,1.6f,0x171920,.60f);
                t.line(cx+dx-5,last-.5f,cx+dx,y-.5f,.65f,ink,.78f);
                int c=color(ink,wet?.32f:.17f);
                t.face(cx+dx-5,last,cx+dx,y,cx+dx,h-8,cx+dx-5,h-8,c,c,0,0);
            }
            if(wet && i%7==2) {
                float bleed=3+3*sin(i+phase*.82f);
                t.fade(cx+dx,y,cx+dx+1,y+bleed,2,0x172336,.82f,.05f);
                t.fade(cx+dx+1,y,cx+dx+1,y+bleed*1.6f,.7f,0x182f53,.76f,0);
            } else if(liquid!=0 && i%6==4) {
                float q=phase*.63f+i*.36f; q-=Math.floor(q);
                t.line(cx+dx,y-1-q*5,cx+dx+1,y-1-q*5,.9f,ink,.7f*sin(q*3.14f));
            }
            last=y;
        }
        if(paper) for(int side=-1;side<=1;side+=2) {
            int x=cx+91*side;
            int light=color(ink,.84f), shade=color(0x6d695a,.78f);
            t.face(x,h-12,x+side*3,h-26,x-side*9,h-22,x-side*4,h-19,shade,light,light,shade);
            t.line(x,h-12,x-side*4,h-19,.8f,0xfff1d6,.8f);
        }
    }

    private static int liquidInk() {
        return liquid==LivingLiquefactionHandler.LIQUID_LAVA || liquid==LivingLiquefactionHandler.LIQUID_FIRE
                ?0xffa24c:0x82ddea;
    }

    private static void bucket(ThreadCanvas t,int w,int h) {
        // Bevels follow the edge. The meniscus rocks across the lower corners.
        int light=liquidInk(), dark=0x0b121b;
        float tilt=reduced()?0:clamp(sway*12,-12,12);
        for(int side=-1;side<=1;side+=2) {
            float lastX=0,lastY=0;
            for(int i=0;i<=24;i++) {
                float v=i/24f, y=v*h;
                float x=(side<0?0:w)-side*(5+w*.047f*(1-sin(v*3.141593f)));
                if(i>0) {
                    int c=color(dark,.89f);
                    t.face(side<0?0:w,lastY,lastX,lastY,x,y,side<0?0:w,y,c,c,c,c);
                    t.line(lastX,lastY,x,y,3,0x465262,.82f);
                    t.line(lastX-side,lastY,x-side,y,.8f,v>.65f?light:0xe3edf4,.19f+.44f*v);
                }
                lastX=x; lastY=y;
            }
        }
        float last=0, lip=0;
        for(int i=0;i<=40;i++) {
            float u=i/40f,x=u*w,q=2*u-1;
            float rim=3+(h*.088f*q*q)-q*tilt*.22f;
            float y=h-5-(.155f*h*q*q)+q*tilt+sin(phase*2.8f+u*8)*2;
            if(i>0) {
                float from=x-w/40f;
                int c=color(light,.21f),base=color(dark,.52f);
                int wall=color(0x131b22,.91f),inner=color(0x374554,.78f);
                t.face(from,0,x,0,x,rim,from,lip,wall,wall,inner,inner);
                t.line(from,lip,x,rim,1.6f,0x161e24,.87f);
                t.line(from,lip+.35f,x,rim+.35f,.58f,0xc0d4e6,.59f);
                t.line(from,lip-1.7f,x,rim-1.7f,.68f,0x9ab0c7,.28f);
                t.face(x-w/40f,last,x,y,x,h,x-w/40f,h,c,c,base,base);
                t.line(from,last,x,y,1.1f,light,.6f);
                t.line(from,last+1.7f,x,y+1.7f,.65f,0xd4eff9,.29f);
            }
            lip=rim; last=y;
        }
    }

    private static void crack(ThreadCanvas t,int w,int h,float p) {
        float size=Math.min(w*.31f,h*.42f);
        for(int corner=0;corner<4;corner++) {
            float dx=corner%2==0?1:-1, dy=corner<2?1:-1;
            float x=dx>0?0:w,y=dy>0?0:h;
            for(int k=0;k<9;k++) {
                float q=unit((p*10-k-corner*.26f));
                if(q<=0) break;
                float a=corner*19.71f+k*43.637f+k*k*3.76f;
                float nx=x+dx*(.092f+.074f*sin(a))*size*q, ny=y+dy*(.077f+.073f*cos(a+3))*size*q;
                float stroke=(1.8f-k*.14f)*(.75f+.25f*q);
                t.line(x+dx,y+dy,nx+dx,ny+dy,.65f,0xe6edf0,.43f);
                t.line(x,y,nx,ny,stroke,0x0b111b,.84f);
                if((k&1)==1) {
                    float tx=nx+dx*size*(.025f+.067f*cos(a))*q, ty=ny+dy*size*(.063f+.055f*sin(a))*q;
                    int face=color(0xb5c2ce,.16f*q);
                    t.face(x,y,nx,ny,tx,ty,x,y,0,face,0,0);
                    t.fade(nx,ny,tx,ty,.87f,0x111622,.88f,.14f);
                    t.fade(tx,ty,tx+dx*size*.084f*q,ty+dy*2,.67f,0x111622,.56f,0);
                }
                x=nx; y=ny;
            }
        }
    }

    private static void extra(ThreadCanvas t,int cx,int h) {
        // A tenth, hollow socket. Never copy or spoof an item, count or selected slot.
        float a=unit((24-(sample-phantomAt))/6f);
        Player p=Minecraft.getInstance().player;
        boolean right=p==null || p.getMainArm()==net.minecraft.world.entity.HumanoidArm.RIGHT || p.getOffhandItem().isEmpty();
        int x=cx+(right?92:-111),y=h-21;
        int c=color(0x171612,.48f*a);
        t.face(x,y,x+19,y,x+19,y+20,x,y+20,c,c,c,c);
        t.line(x,y,x+19,y,2,0x979797,.73f*a);
        t.line(x+19,y,x+19,y+20,2,0xb3b3b3,.67f*a);
        t.line(x,y+20,x+19,y+20,2,0xababab,.77f*a);
        t.line(x+2,y+2,x+17,y+2,2,0x111111,.86f*a);
    }

    private static void spine(ThreadCanvas t,Player p,int cx,int h) {
        boolean creative=p.isCreative();
        float by=h-(creative?25:29);
        double age=p.getVehicle() instanceof SpineProjection seat && seat.form()==SpineForm.NINE ?
                seat.age()+ThreadMesh.partial() : SpineForm.NINE.duration;
        float strength=reduced()?ranks/9f:(float)SpineForm.mass(age);
        // Wrap the outside of the vanilla heart rows; leave the health and absorption icons untouched.
        if (!creative) {
            int rows=Math.max(1,Math.min(12,(int)Math.ceil((heartCapacity(p.getMaxHealth())+heartCapacity(p.getAbsorptionAmount()))/20f)));
            int high=h-40-(rows-1)*Math.max(3,12-rows);
            int left=cx-92,right=cx-9;
            for(int side=-1;side<=1;side+=2) {
                float x=(side<0?left:right)+side*2*strength;
                t.fade(x,by,x,high,.86f,0xe39c50,.75f*strength,.23f*strength);
                t.fade(x,high,x-side*9,high-.7f,1,0xffc48c,.75f*strength,0);
                t.line(x,by,x-side*2,by,1,0xd48d45,.76f*strength);
                t.line(x,high+4,x+side*2,high+1,.74f,0xeac993,.77f*strength);
            }
        }
        for(int i=0;i<ranks;i++) {
            float gate=reduced()?1:(float)SpineForm.growth(age,i);
            int tint=com.abovethememe.client.longji.DragonKind.trimAt(i);
            float x=cx-87+i*9, y=by+sin(i*1.25f+phase*2)*.37f;
            t.line(x-4,by,x+5,by,2.7f,0x2d1c13,.89f*gate);
            t.fade(x-4,by+1,x+5,by+1,.7f,0xc78e45,.22f*gate,.85f*gate);
            float l=x-4,b=by;
            for(int k=1;k<=7;k++) {
                float a=k*.83f+phase*2+i, nx=x-4+k*gate,ny=y+sin(a)*1.1f;
                t.line(l,b,nx,ny,k<3?.74f:1.19f,tint,.93f*gate);
                l=nx; b=ny;
            }
            t.line(l-2,b-2,l,b,.8f,0xffda91,gate);
            t.line(l-.7f,b-1.85f,l+.3f,b,.58f,0xffcc70,gate);
            t.line(l,b,l+1.4f,b,1.3f,0xffefab,gate);
            if(gate<1) t.glint(l,b,3,tint,gate);
        }
    }

    /** A thin pair of lids opens outside the picture. Never masks another player's UI. */
    public static void iris(GuiGraphics g,int x,int y,int w,int h,float age,int pulse) {
        if(ClientConfig.hudStyle()==3) return;
        var t=new ThreadCanvas(g,Minecraft.getInstance().font,clock());
        float open=reduced()?1:ease(age*2.7f);
        float echo=pulse<10 && pulse>=0?(10-pulse)*.1f:0;
        for(int side=-1;side<=1;side+=2) {
            float cx=x+w*.5f, base=side<0?y-1:y+h+1, last=base;
            for(int i=1;i<=32;i++) {
                float s=i/32f,lid=sin(s*3.14159f);
                float edge=base+side*lid*(open*3+echo*2);
                float a=cx+(i-17)*w/32f,b=cx+(i-16)*w/32f;
                t.line(a,last,b,edge,1.7f,0x101923,.83f);
                t.line(a,last,b,edge,.68f,0xffdfaa,.28f+.56f*lid);
                last=edge;
            }
        }
        t.glint(x-2,y+h*.5f,1.8f+echo*3,0xf9e6c3,.84f);
        t.submit();
    }

    public static void film(GuiGraphics g) {
        if(ClientConfig.hudStyle()!=1) return;
        int width=g.guiWidth(), height=g.guiHeight();
        int seed=(int)(clock()/112);
        for(int i=0;i<64;i++) {
            seed=1664525*seed+1013904223;
            int x=(seed&65535)*width/65536, y=(seed>>>16)*height/65536;
            g.fill(x,y,x+1,y+1,(seed&32)==0?0x1ffffff1:0x150e0718);
        }
        if((seed&63)==0) {
            int x=width/8+(seed>>>16)*width/90000;
            g.fill(x,height/4,x+1,height*2/3,0x12fff7ec);
        }
    }
}

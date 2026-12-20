package com.abovethememe.client.gui;

import com.abovethememe.client.render.ItemSurface;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.ConceptBranch;
import com.abovethememe.core.conceptknife.ItemLooks;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import java.util.IdentityHashMap;
import java.util.Locale;

import static com.abovethememe.client.gui.ThreadCanvas.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

/** Properties decorate the same curve used for hit-testing. There are no additional cut targets. */
public final class ThreadMatter {
    private final IdentityHashMap<TraitEntry,Kind> types=new IdentityHashMap<>();
    private int[] pixels;
    private boolean sampled;
    private float beat, volume;
    private long heard;
    private static ThreadMatter listening;
    final com.abovethememe.photo.ThreadGlass glass=new com.abovethememe.photo.ThreadGlass();
    private double sx,sy,sz;
    private float reach;

    enum Kind {
        PLAIN(0xded9fa), LIFE(0xf8a8b1), WEIGHT(0xc9bfdc), VOICE(0xa2e2de), TIME(0xbdcafa),
        MEMORY(0xe2baf7), SURFACE(0xd1c3f9), PRISM(0xe4f2ff), FIRE(0xffba75), FROST(0xa2e7fd),
        ARC(0xc2c7ff), POWER(0xdfc4ff);
        final int ink;
        Kind(int ink) { this.ink=ink; }
    }

    void reset() {
        glass.close();
        types.clear();
        sampled=false;
        pixels=null;
        volume=0;
        if(listening==this) listening=null;
    }

    static Kind classify(TraitEntry row) {
        if (ConceptBranch.infection(row)) return Kind.LIFE;
        String key=(row.keyId()+" "+row.title()).toLowerCase(Locale.ROOT);
        int block=row.kind()==KIND_BLOCK_TRAIT ? row.traitBit() : 0;
        if(block==BlockMechanicManager.BLOCK_GRAVITY || key.contains("gravity") || key.contains("重力")) return Kind.WEIGHT;
        if(key.contains("voice") || key.contains("sound:") || key.contains("脚步") || key.contains("声音")) return Kind.VOICE;
        if(key.contains("health") || key.contains("生命") || key.contains("心跳") || key.contains("血量")) return Kind.LIFE;
        if(key.contains("memory") || key.contains("记忆") || key.contains("经历") || key.contains("回忆")) return Kind.MEMORY;
        if(key.contains("time_") || key.contains("时间") || key.contains("时停") || key.contains("回溯")) return Kind.TIME;
        if(block==BlockMechanicManager.BLOCK_TRANSPARENCY || block==BlockMechanicManager.BLOCK_OPACITY
                || block==BlockMechanicManager.BLOCK_LIGHT || key.contains("透光") || key.contains("折射")) return Kind.PRISM;
        if(key.contains("appearance:") || key.contains("texture") || key.contains("材质") || key.contains("贴图")) return Kind.SURFACE;
        if(key.contains("fire") || key.contains("火") || key.contains("熔岩")) return Kind.FIRE;
        if(key.contains("frost") || key.contains("ice_") || key.contains("冰") || key.contains("霜")) return Kind.FROST;
        if(key.contains("lightning") || key.contains("雷") || key.contains("闪电")) return Kind.ARC;
        return row.kind()==KIND_NATIVE_ACTIVE_SKILL || row.kind()==KIND_NATIVE_ON_HIT || key.contains("skill:") ? Kind.POWER : Kind.PLAIN;
    }

    Kind kind(TraitEntry row,ConceptBranch branch) {
        Kind k=types.computeIfAbsent(row,ThreadMatter::classify);
        if(k==Kind.PLAIN && branch!=null) return switch(branch) {
            case SOUND -> Kind.VOICE;
            case FORM -> Kind.SURFACE;
            case SKILL, EFFECT -> Kind.POWER;
            default -> k;
        };
        return k;
    }

    /** Called from the existing positional sound handler. No audio samples are stored. */
    public static void sound(double x,double y,double z) {
        ThreadMatter m=listening;
        if(m==null || !(Minecraft.getInstance().screen instanceof TraitSeverScreen view) || !view.weaving()) {
            listening=null;
            return;
        }
        double dx=x-m.sx,dy=y-m.sy,dz=z-m.sz;
        if(dx*dx+dy*dy+dz*dz<m.reach*m.reach) {
            m.heard=clock();
            m.volume=1-.42f*(float)Math.sqrt(dx*dx+dy*dy+dz*dz)/m.reach;
        }
    }

    private static LivingEntity living(OpenTraitSeverScreenPacket data) {
        var mc=Minecraft.getInstance();
        if(data.targetMode()==MODE_SELF) return mc.player;
        return data.targetMode()==MODE_ENTITY && mc.level!=null &&
                mc.level.getEntity(data.entityId()) instanceof LivingEntity target ? target:null;
    }

    void frame(OpenTraitSeverScreenPacket data,float time) {
        var target=living(data);
        listening=this;
        if(target!=null) {
            sx=target.getX(); sy=target.getY()+.45*target.getBbHeight(); sz=target.getZ();
            reach=Math.max(1.15f,.7f*target.getBbHeight());
        } else {
            sx=data.targetPos().getX()+.5; sy=data.targetPos().getY()+.5; sz=data.targetPos().getZ()+.5;
            reach=data.targetMode()==MODE_BLOCK?1:0;
        }
        float health=unit(data.currentHp()/Math.max(1,data.maxHp()));
        float phase=time*(1.14f+(1-health)*.98f);
        float q=phase-(float)Math.floor(phase);
        beat=unit(1-Math.abs(q-.13f)*11)+.6f*unit(1-Math.abs(q-.31f)*14);
        if(target!=null && target.hurtTime>0) beat=Math.max(beat,.95f);
    }

    void pulse(ThreadCanvas c,float x,float end,float alpha) {
        if(AnomalyHud.reduced() || end-x<5) return;
        float t=c.time*.59f;
        float pos=mix(x,end,t-(float)Math.floor(t));
        c.glow(pos,28,3+5*beat,0xff91a1,alpha*(.14f+.42f*beat));
        c.fade(Math.max(x,pos-10),28,pos,28,1f+beat,0xffd1c8,0,alpha*(.35f+.55f*beat));
    }

    private void sample(OpenTraitSeverScreenPacket data) {
        if(sampled) return;
        sampled=true;
        var mc=Minecraft.getInstance();
        String id="";
        var target=living(data);
        if(target!=null) id=ItemLooks.donor(target);
        else if(data.targetMode()==MODE_BLOCK && mc.level!=null) {
            var key=BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(data.targetPos()).getBlock());
            id="abovethememe:surface/"+key.getNamespace()+"/"+key.getPath();
        } else if(!data.previewItem().isEmpty())
            id=BuiltInRegistries.ITEM.getKey(data.previewItem().getItem()).toString();
        if(!id.isEmpty()) pixels=ItemSurface.swatch(id);
    }

    Silk tension(Silk s,Kind kind,float mx,float my,float amount) {
        if(AnomalyHud.reduced()) return s;
        float t=s.at(mx);
        float pull=unit(1-s.distance(mx,my)/13f)*4*t*(1-t);
        float weight=kind==Kind.WEIGHT?Math.min(8,Math.abs(s.x()-s.u())*.12f):0;
        float bow=(s.bow()+weight)*(1-.86f*pull*amount);
        return new Silk(s.x(),s.y(),s.u(),s.v(),bow,s.turn());
    }

    void ornament(ThreadCanvas c,OpenTraitSeverScreenPacket data,Kind k,Silk s,float lit,float opacity,long now) {
        if(AnomalyHud.reduced() || opacity<.02f || k==Kind.PLAIN) return;
        float p=c.time*.53f;
        p-=(float)Math.floor(p);
        float at=.36f+.49f*p;
        float x=s.atX(at),y=s.atY(at),a=opacity*(.33f+.67f*lit);
        float q=sin(p*3.14159f);
        int ink=k.ink;
        switch(k) {
            case LIFE -> {
                c.glow(x,y,3+4*beat,ink,a*q);
                c.silk(s,at-.06f,at,PEARL,a*q,1.3f+beat,false,0);
            }
            case WEIGHT -> {
                float u=s.atX(.61f),v=s.atY(.61f);
                c.fade(u,v,u,v+3,.6f,ink,a,.08f*a);
                c.splinter(u,v+2.4f,1.56f,2.4f,1.38f,.45f,ink,a);
            }
            case VOICE -> {
                float power=volume*unit(1-(now-heard)/420f);
                for(int i=0;i<9;i++) {
                    float u=.4f+i*.05f,px=s.atX(u),py=s.atY(u);
                    float level=(1.86f+1.25f*lit+5*power)*(.59f+.41f*sin(i*4+c.time*12));
                    c.line(px,py-level,px,py+level,.64f,ink,Math.max(0.66f*opacity,a));
                }
            }
            case TIME, MEMORY -> {
                if (k==Kind.MEMORY && lit>.35f) glass.glimpse(s.atX(.59f),s.atY(.59f));
                for(int i=0;i<3;i++) {
                    float u=at-i*.08f;
                    float dy=i*1.25f;
                    if(k==Kind.TIME) c.line(s.atX(u),s.atY(u)-1.9f-dy,s.atX(u),s.atY(u)+1.9f-dy,.81f,ink,a*q*(1-i*.24f));
                    else c.splinter(s.atX(u),s.atY(u)-dy,-.94f,2.57f,1.32f,.36f,ink,a*q*(1-i*.24f));
                }
            }
            case SURFACE -> {
                sample(data);
                for(int i=0;i<5;i++) {
                    float u=.42f+i*.091f,px=s.atX(u),py=s.atY(u)+2.6f*sin(c.time*1.8f+i*1.5f);
                    int tint=pixels==null?ink:pixels[(i*11+7)%pixels.length];
                    float r=.8f+lit*.63f;
                    int fill=color(tint,.94f*opacity);
                    c.quad(px-r,py-r,px-r,py+r,px+r,py+r,px+r,py-r,fill,fill,fill,fill);
                    c.line(px-r,py-r,px+r,py-r,.5f,PEARL,a);
                }
            }
            case PRISM -> {
                float px=s.atX(.59f),py=s.atY(.59f);
                if (lit>.24f) glass.refract(px,py);
                c.splinter(px,py,-.86f,4.1f,2.2f,.49f,ink,a);
                c.fade(px,py,s.atX(.76f),s.atY(.76f)-2.8f,.74f,0x99ddff,a,0);
                c.fade(px,py,s.atX(.76f),s.atY(.76f)+2.8f,.74f,0xe9a8ff,a,0);
            }
            case ARC -> {
                float fx=x-5,fy=y;
                for(int i=1;i<=4;i++) {
                    float nx=fx+2.5f,ny=y+(i==4?0:sin(i*4+(int)(c.time*11))*2.65f);
                    c.line(fx,fy,nx,ny,.9f,ink,a*q);
                    fx=nx;fy=ny;
                }
            }
            case FIRE -> {
                c.glow(x,y,4,ink,a*q);
                for(int i=0;i<3;i++) c.splinter(x-i*1.7f,y-6*p+i,-1.27f,1.52f,.61f,.65f,i==0?PEARL:ink,a*q);
            }
            case FROST, POWER -> c.glint(x,y,k==Kind.FROST?4.5f:3f,ink,a*q);
            default -> {}
        }
    }
}

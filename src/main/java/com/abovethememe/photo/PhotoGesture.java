package com.abovethememe.photo;

import com.abovethememe.core.egg.EggBond;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Only what a bystander could see. No item, peer, contract, private feed or suppression authority. */
public final class PhotoGesture {
    static final String MOUTH="Cheek", HAND="Knuckle";
    private final Set<UUID> mouths=new HashSet<>(4);
    private long sampled=Long.MIN_VALUE;
    private final Map<LivingEntity,Long> bites=new WeakHashMap<>();
    private record Press(long tick,boolean self,boolean bounce) {}
    private final Map<ServerPlayer,Press> presses=new WeakHashMap<>();

    // Clicks processed between server ticks cannot appear in a frame already stored.
    private static long firstFrame(FrameHistory history,LivingEntity e) {
        return Math.max(history.now+1,e.level().getGameTime());
    }

    // A two-seat snapshot, shared across the normal animal pass and all developing exposures.
    private boolean wearing(LivingEntity e,long now) {
        if (now!=sampled) {
            mouths.clear();
            EggBond.visibleMouths(e.getServer(),mouths);
            sampled=now;
        }
        return mouths.contains(e.getUUID());
    }
    public static void mouth(LivingEntity e,boolean held) {
        var history=PhotoCues.recording(e.level());
        if (history==null) return;
        var state=history.gestures;
        state.sampled=Long.MIN_VALUE;
        if (held) state.bites.put(e,firstFrame(history,e));
        else state.bites.remove(e);
        change(history,e,held?"Bite":"Spit",e.getEyePosition());
    }
    static void join(ServerPlayer p,boolean joined) {
        var history=PhotoCues.recording(p.level());
        if (history==null) return;
        history.gestures.presses.remove(p);
        change(history,p,joined?"Join":"Unjoin",p.getEyePosition());
    }
    static void touch(ServerPlayer p,Vec3 point,boolean self,boolean bounce) {
        var history=PhotoCues.recording(p.level());
        if (history==null) return;
        history.gestures.presses.put(p,new Press(firstFrame(history,p),self,bounce));
        change(history,p,bounce?"Recoil":"Touch",point);
    }
    private static void change(FrameHistory history,LivingEntity actor,String kind,Vec3 point) {
        if (actor.isInvisible() || actor.isSpectator()) return;
        history.changedLooks.add(actor.getUUID());
        history.cue(firstFrame(history,actor),PhotoCues.at(kind,point));
    }
    public static void restored(LivingEntity actor) {
        var history=PhotoCues.recording(actor.level());
        if (history!=null) change(history,actor,"RestoreFace",actor.getEyePosition());
    }

    // The mouth moves once per 80 ticks. Store its phase at the sample, six ticks of
    // opening, and the local breathing clock. Neither entity id nor world time travels.
    static int mouth(LivingEntity e) {
        if (!e.isAlive() || e.isInvisible() || e.isSpectator()) return 0;
        var history=PhotoCues.recording(e.level());
        long now=e.level().getGameTime();
        var state=history==null?null:history.gestures;
        if (state==null?!EggBond.wearing(e):!state.wearing(e,now)) return 0;
        Long bite=state==null?null:state.bites.get(e);
        int age=bite==null?6:(int)Math.min(6,Math.max(0,now-bite));
        return pack(Math.floorMod(now+23L*e.getId(),80),age,e.tickCount);
    }
    static int pack(int phase,int age,int breath) {
        return (1+phase) | age<<7 | (breath&0x1fffff)<<10;
    }
    static int advance(int packed,long ticks) {
        if ((packed&127)<1 || (packed&127)>80 || (packed>>7&7)>6 || packed<0 || ticks<0) return 0;
        return pack(Math.floorMod((packed&127)-1+ticks,80),(int)Math.min(6,(packed>>7&7)+ticks),
                (packed>>10)+(int)ticks);
    }
    static void writeMouth(CompoundTag row,int packed) {
        if (packed!=0) row.putInt(MOUTH,packed);
    }
    static void record(LivingEntity e,CompoundTag row) {
        if (row.contains("GateView") || row.contains("FluidView") || row.contains("MissingSkin")) return;
        writeMouth(row,mouth(e));
        if (!(e instanceof ServerPlayer p) || row.contains("Mob") || !Finger.attached(p)) return;
        long now=p.level().getGameTime();
        var data=p.getPersistentData();
        int joined=data.contains("OobJoinAt")?(int)Math.min(25,Math.max(0,now-data.getLong("OobJoinAt"))):25;
        var history=PhotoCues.recording(p.level());
        var press=history==null?null:history.gestures.presses.get(p);
        int bits=joined+1;
        if (press!=null && now>=press.tick && now-press.tick<12)
            bits|=(1+(int)(now-press.tick))<<5 | (press.self?512:0) | (press.bounce?1024:0);
        row.putShort(HAND,(short)bits);
    }
    static int hand(int bits,int ticks) {
        int age=bits&31,press=bits>>5&15;
        if (age<1 || age>26 || press>12 || bits>>>11!=0 || ticks<0) return 0;
        int next=Math.min(26,age+ticks);
        if (press>0 && press+ticks<=12) next|=(press+ticks)<<5 | bits&1536;
        return next;
    }
    static void edge(CompoundTag row,int ticks) {
        if (row.contains(MOUTH)) row.putInt(MOUTH,advance(row.getInt(MOUTH),ticks));
        if (row.contains(HAND)) row.putShort(HAND,(short)hand(row.getInt(HAND),ticks));
    }

    /** Owned by one playback actor. Even a bare face overrides any matching live UUID. */
    public static final class Pose {
        private int cheek,hand;
        private float elapsed;
        void sample(CompoundTag row,float delta) {
            cheek=advance(row.getInt(MOUTH),0);
            hand=hand(row.getInt(HAND),0);
            elapsed=Mth.clamp(delta,0,8);
        }
        public boolean held() { return cheek!=0; }
        public float roll() { return (cheek&127)-1+elapsed; }
        public float bite() { return Math.min(6,(cheek>>7&7)+elapsed); }
        public float breath() { return (cheek>>10)+elapsed; }
        boolean joined() { return hand!=0; }
        float age() { return (hand&31)-1+elapsed; }
        boolean self() { return (hand&512)!=0; }
        private boolean bounce() { return (hand&1024)!=0; }
        private float press() { return (hand>>5&15)-1+elapsed; }
        float reach() {
            if ((hand&480)==0) return 0;
            float t=press();
            if (t<4) return t/4;
            float u=Mth.clamp((t-4)/(bounce()?4:8),0,1);
            return 1-u*u*(3-2*u);
        }
        float recoil() {
            float t=press()-4;
            return bounce() && t>=0 && t<6?(float)Math.sin(t*Math.PI/6):0;
        }
    }
}

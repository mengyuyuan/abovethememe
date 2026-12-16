package com.abovethememe.photo;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.*;

/** Keep the original click until we know whether the finger or ordinary interaction wins. */
public final class FingerGesture {
    private static final Minecraft mc=Minecraft.getInstance();
    private static final int CONTACT=10;
    private record Click(Player owner,HitResult aim,ItemStack other,Runnable tap) {
        boolean self() { return !(aim instanceof EntityHitResult) && other.isEmpty(); }
        boolean valid() {
            if (owner!=mc.player || !owner.isAlive() || !owner.getMainHandItem().isEmpty() ||
                    !ItemStack.matches(other,owner.getOffhandItem())) return false;
            return !(aim instanceof EntityHitResult hit) || (hit.getEntity().isAlive() &&
                    hit.getEntity().level()==mc.level && owner.distanceToSqr(hit.getEntity())<=36);
        }
    }
    private record Finish(long start,boolean self,boolean bounce) {}
    private static final Map<UUID,Finish> endings=new HashMap<>();
    private static Click click;
    private static int age;
    private static boolean replay;

    public static boolean defer(Runnable tap) {
        if (replay) return false;
        if (click!=null) return true;
        var p=mc.player;
        if (!Viewer.joined || p==null || !p.getMainHandItem().isEmpty() || p.isUsingItem() ||
                !mc.options.keyUse.isDown() || mc.screen!=null || Viewer.lost() || p.isSpectator()) return false;
        var aim=mc.hitResult;
        var other=p.getOffhandItem();
        if (aim==null || aim.getType()==HitResult.Type.BLOCK) return false;
        if (!(aim instanceof EntityHitResult) && !other.isEmpty() && !PhotoCuts.camera(other) &&
                PhotoCatalog.id(other)==null) return false;
        click=new Click(p,aim,other.copy(),tap);
        age=0;
        return true;
    }

    static void tick() {
        if (!endings.isEmpty()) endings.values().removeIf(v->mc.level.getGameTime()-v.start>12);
        var current=click;
        if (current==null) return;
        if (!Viewer.joined || mc.screen!=null || Viewer.lost() || current.owner!=mc.player) {
            click=null;
            return;
        }
        if (!mc.options.keyUse.isDown()) {
            click=null;
            if (age>=CONTACT || !current.valid()) return;
            var saved=mc.hitResult;
            try {
                mc.hitResult=current.aim;
                replay=true;
                current.tap.run();
            } finally {
                replay=false;
                mc.hitResult=saved;
            }
            return;
        }
        if (++age!=CONTACT || !current.valid()) return;
        var tag=new CompoundTag();
        tag.putInt("Target",current.aim instanceof EntityHitResult hit?hit.getEntity().getId():-1);
        Viewer.send("touch",tag);
    }

    static int progress() { return click==null?0:age; }
    static void clear() { click=null; endings.clear(); }
    static void release(CompoundTag tag) {
        if (mc.level!=null && tag.hasUUID("Hand"))
            endings.put(tag.getUUID("Hand"),new Finish(mc.level.getGameTime(),tag.getBoolean("Self"),tag.getBoolean("Bounce")));
    }
    private static boolean active(Player p) {
        return click!=null && p==click.owner && age<=CONTACT;
    }
    static boolean self(Player p) {
        var replay=AvatarPlayer.gesture(p);
        if (replay!=null) return replay.self();
        if (active(p)) return click.self();
        var end=endings.get(p.getUUID());
        return end!=null && end.self;
    }
    static float reach(Player p,float partial) {
        var replay=AvatarPlayer.gesture(p);
        if (replay!=null) return replay.reach();
        if (!Viewer.fingers.contains(p.getUUID())) return 0;
        if (active(p)) {
            float u=Math.min(1,(age+partial)/CONTACT);
            return u*u*(3-2*u);
        }
        var end=endings.get(p.getUUID());
        if (end==null) return 0;
        float t=p.level().getGameTime()-end.start+partial;
        if (t<0 || t>=12) return 0;
        if (p!=mc.player && t<4) return t/4;
        float u=Math.min(1,Math.max(0,(t-(p==mc.player?0:4))/(end.bounce?4:8)));
        return 1-u*u*(3-2*u);
    }
    static float recoil(Player p,float partial) {
        var replay=AvatarPlayer.gesture(p);
        if (replay!=null) return replay.recoil();
        var end=endings.get(p.getUUID());
        if (end==null || !end.bounce || active(p)) return 0;
        double t=p.level().getGameTime()-end.start+partial-(p==mc.player?0:4);
        return t>=0 && t<6?(float)Math.sin(t*Math.PI/6):0;
    }
}

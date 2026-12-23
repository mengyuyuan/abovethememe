package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** A sheet affects visitors, never the recorded actors or the archived blocks.
 * This entire object is transient, including the folds and brush stroke. */
final class PhotoSurface {
    PhotoDepth depth;
    private long soaked=-1,turned=-1,knock=-100,rattle=-100,markUntil=-1,foldUntil=-1;
    private float u=.5f,v=.5f;
    private Vec3 tap=Vec3.ZERO,a,b,left,right;
    private UUID turner;
    private long turning=-1;
    private final Set<UUID> crossed=new HashSet<>();
    private final Map<UUID,Long> jolted=new HashMap<>();
    private final Map<UUID,Double> lifting=new HashMap<>();
    private final Set<UUID> landing=new HashSet<>();

    void expose(long now,boolean wet,boolean inverted) {
        if (wet) soaked=now+6;
        if (inverted) turned=now+6;
    }

    private boolean inverted(Photos m,Photo f) {
        if (turner!=null) {
            var p=m.server.getPlayerList().getPlayer(turner);
            if (turning<m.now() || p==null || p.level()==m.studio() || !p.isAlive() ||
                    !f.id.equals(PhotoCatalog.id(p.getMainHandItem())) && !f.id.equals(PhotoCatalog.id(p.getOffhandItem())))
                turner=null;
        }
        return turner!=null || turned>=m.now();
    }

    void held(ServerPlayer p,boolean open,long now) {
        if (p.getUUID().equals(turner)) {
            if (open) turning=now+26;
            else turner=null;
        }
    }

    private static float unit(float f) { return Float.isFinite(f)?Math.min(1,Math.max(0,f)):.5f; }

    private static Vec3 point(Photo f,float x,float y) {
        var lens=PhotoLens.from(f);
        var ray=lens.forward();
        var across=Vec3.directionFromRotation(0,lens.yaw()+90);
        var center=Vec3.atCenterOf(f.toWorld(f.center));
        double distance=Math.max(3,Math.min(16,center.subtract(lens.eye()).dot(ray)));
        return lens.eye().add(ray.scale(distance)).add(across.scale((2*x-1)*distance*lens.tangent()*lens.aspect()))
                .add(across.cross(ray).scale((1-2*y)*distance*lens.tangent()));
    }

    // Fold two places already open in the photograph. Never load land to find a fold.
    private static Vec3 floor(Photos m,Photo f,Vec3 desired) {
        var level=m.studio();
        if (level==null) return null;
        var base=BlockPos.containing(desired);
        for (var pos:BlockPos.withinManhattan(base,2,6,2)) {
            if (!f.loaded.contains(f.key(f.toSource(pos))) || !level.hasChunkAt(pos) ||
                    level.isOutsideBuildHeight(pos) || !Photos.safeSurface(level,pos,pos.below())) continue;
            if (level.getBlockState(pos).getCollisionShape(level,pos).isEmpty() &&
                    level.getBlockState(pos.above()).getCollisionShape(level,pos.above()).isEmpty())
                return Vec3.atBottomCenterOf(pos);
        }
        return null;
    }

    private boolean bind(Photos m,Photo f) {
        Vec3 axis=Vec3.directionFromRotation(0,f.data.getFloat("Yaw")+90);
        Vec3 center=Vec3.atBottomCenterOf(f.toWorld(f.center));
        left=right=null;
        for (int distance=12;distance>=2 && (left==null || right==null);distance--) {
            if (left==null) left=floor(m,f,center.add(axis.scale(-distance)));
            if (right==null) right=floor(m,f,center.add(axis.scale(distance)));
        }
        return left!=null && right!=null && left.distanceToSqr(right)>=9;
    }

    void action(Photos m,Photo f,ServerPlayer p,CompoundTag n,boolean inHand) {
        long now=m.now();
        float x=unit(n.getFloat("U")),y=unit(n.getFloat("V"));
        switch (n.getString("Touch")) {
            case "tap","shake" -> {
                boolean shake=n.getString("Touch").equals("shake");
                if (shake?now-rattle<8:now-knock<3) return;
                knock=now;
                if (shake) rattle=now;
                u=x; v=y;
                tap=point(f,x,y);
            }
            case "flip" -> {
                if (!inHand) return;
                turner=p.getUUID().equals(turner)?null:p.getUUID();
                turning=now+26;
            }
            case "crease" -> {
                if (foldUntil>=now) foldUntil=-1;
                else {
                    left=right=null;
                    if (!f.loaded.isEmpty() && !bind(m,f)) {
                        Photos.message(p,"折痕两侧还没有可以落脚的实景");
                        return;
                    }
                    foldUntil=now+400;
                    crossed.clear();
                }
            }
            case "ink" -> {
                if (!p.isHolding(ModItems.AUTHOR_BRUSH.get())) return;
                a=point(f,x,y);
                b=point(f,unit(n.getFloat("EndU")),unit(n.getFloat("EndV")));
                markUntil=a.distanceToSqr(b)<.04?-1:now+300;
            }
            default -> { return; }
        }
        p.level().playSound(null,p.blockPosition(),SoundEvents.BOOK_PAGE_TURN,SoundSource.PLAYERS,.5f,.8f+x*.3f);
    }

    void clear(UUID id) {
        movingAway(id);
        if (id.equals(turner)) turner=null;
    }
    private void movingAway(UUID id) {
        lifting.remove(id);
        landing.remove(id);
        jolted.remove(id);
        crossed.remove(id);
    }

    void step(Photos m,Photo f,ServerPlayer p) {
        long t=m.now();
        UUID id=p.getUUID();
        if (p.isSpectator() || p.getPersistentData().getBoolean(Photos.LOST)) { movingAway(id); return; }
        var initial=p.getDeltaMovement();
        var speed=initial;
        var at=p.position();
        if (inverted(m,f) && !p.isPassenger() && !p.getAbilities().flying) {
            // The reverse side of the paper is a soft ceiling. Stop below build height.
            double ceiling=lifting.computeIfAbsent(id,k->Math.min(Scene.HIGH-3,at.y+6));
            double rise=Math.min(.34,Math.max(-.12,(ceiling-at.y)*.23+.14*Math.sin(t*.19)));
            speed=new Vec3(speed.x,rise,speed.z);
            landing.add(id);
            p.fallDistance=0;
        } else {
            lifting.remove(id);
            if (landing.contains(id)) {
                p.fallDistance=0;
                if (p.onGround() || p.getAbilities().flying) landing.remove(id);
            }
        }
        // Packet handling may run just before the level clock advances. Apply each shake once.
        if (t>=rattle && t-rattle<=2 && jolted.getOrDefault(id,-1L)!=rattle) {
            jolted.put(id,rattle);
            Vec3 sideways=Vec3.directionFromRotation(0,f.data.getFloat("Yaw")+90);
            speed=speed.add(sideways.scale(u<.5?.42:-.42)).add(0,.24,0);
        }
        if (t<=markUntil) {
            Vec3 middle=at.add(0,p.getBbHeight()*.5,0);
            Vec3 line=b.subtract(a);
            Vec3 nearest=a.add(line.scale(Math.max(0,Math.min(1,middle.subtract(a).dot(line)/line.lengthSqr()))));
            Vec3 away=middle.subtract(nearest);
            if (away.lengthSqr()<1.1) {
                if (away.lengthSqr()<.001) away=PhotoLens.from(f).forward();
                speed=away.normalize().scale(.32);
            }
        }
        if (speed!=initial) {
            p.setDeltaMovement(speed);
            p.hurtMarked=true;
        }
        if (t<=foldUntil && (left==null || right==null) && !f.loaded.isEmpty() && !bind(m,f)) foldUntil=-1;
        if (t<=foldUntil && left!=null && right!=null && !p.isPassenger()) {
            if (at.distanceToSqr(left)>1.8 && at.distanceToSqr(right)>1.8) crossed.remove(id);
            if (crossed.contains(id)) return;
            Vec3 to=at.distanceToSqr(left)<1?right:at.distanceToSqr(right)<1?left:null;
            if (to!=null) {
                Vec3 dest=floor(m,f,to);
                if (dest==null || !m.studio().noCollision(p,p.getBoundingBox().move(dest.subtract(at)))) return;
                crossed.add(id);
                p.teleportTo(dest.x,dest.y,dest.z);
                p.fallDistance=0;
                p.level().playSound(null,p.blockPosition(),SoundEvents.BOOK_PAGE_TURN,SoundSource.PLAYERS,.82f,.65f);
            }
        }
    }

    private static void vector(CompoundTag n,String key,Vec3 p) {
        n.putDouble(key+"X",p.x); n.putDouble(key+"Y",p.y); n.putDouble(key+"Z",p.z);
    }

    void write(Photos m,Photo f,CompoundTag n) {
        long t=m.now();
        if (soaked>=t) n.putBoolean("Soaked",true);
        if (inverted(m,f)) n.putBoolean("Inverted",true);
        if (t-knock<24) {
            n.putInt("TouchAge",(int)(t-knock));
            n.putFloat("U",u); n.putFloat("V",v);
            vector(n,"Tap",tap);
        }
        if (t-rattle<12) n.putInt("Shake",(int)(12-t+rattle));
        if (markUntil>=t) { vector(n,"InkA",a); vector(n,"InkB",b); }
        if (foldUntil>=t) {
            n.putBoolean("Creased",true);
            if (left!=null && right!=null) { vector(n,"FoldL",left); vector(n,"FoldR",right); }
        }
    }
}

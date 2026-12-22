package com.abovethememe.client.gui;

import com.abovethememe.client.ClientSetup;
import com.abovethememe.core.authorbrush.InkBells;
import com.abovethememe.core.authorbrush.LiveScene;
import com.abovethememe.core.authorbrush.SuspendedInk;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.lang.ref.WeakReference;

import static com.abovethememe.client.gui.InkArt.*;
import static com.abovethememe.client.gui.ThreadCanvas.*;

/** Inline live words are calculated locally. Only the selected object's UUID crosses the wire.
 * A short sight memory lets X catch an arrow that just crossed the reticle. */
final class InkMoment {
    private static WeakReference<Entity> selected=new WeakReference<>(null);
    private static int sample=-1,scene;
    private static final java.util.Map<Projectile,Trail> paths=new java.util.WeakHashMap<>();
    private static final java.util.List<WeakReference<Projectile>> crossing=new java.util.ArrayList<>();
    private record Point(Vec3 at,long time) {}
    private static final class Trail {
        final java.util.Deque<Point> path=new java.util.ArrayDeque<>();
        void remember(Vec3 p,long now) {
            while (!path.isEmpty() && (path.size()>=12 || now-path.getFirst().time>620)) path.removeFirst();
            if (path.isEmpty() || path.getLast().at.distanceToSqr(p)>.0025) path.addLast(new Point(p,now));
        }
    }
    private InkMoment() {}
    private static final java.util.Map<Integer,Integer> chases=new java.util.HashMap<>();
    private static int world;
    static boolean receive(com.abovethememe.core.authorbrush.InkReply note) {
        if (note.serial()!=0 || !LiveScene.CHASING.equals(note.message())) return false;
        chases.clear();
        world=System.identityHashCode(Minecraft.getInstance().level);
        for (String line:note.words().split("\\n")) {
            var pair=line.split(" ");
            if (pair.length!=2) continue;
            try { chases.put(Integer.parseInt(pair[0]),Integer.parseInt(pair[1])); }
            catch (NumberFormatException invalid) { continue; }
        }
        return true;
    }
    static LivingEntity quarry(Entity e) {
        if (!(e instanceof net.minecraft.world.entity.Mob) || world!=System.identityHashCode(e.level())) return null;
        var id=chases.get(e.getId());
        return id!=null && e.level().getEntity(id) instanceof LivingEntity target && target.isAlive()?target:null;
    }
    static boolean happening(Entity e) { return LiveScene.happening(e) || quarry(e)!=null; }
    static String describe(Entity e) {
        var prey=quarry(e);
        return prey==null || LiveScene.pausable(e)?LiveScene.sentence(e):
                e.getName().getString()+"正追着"+prey.getName().getString()+"……";
    }
    static Entity sight(Minecraft mc) {
        var player=mc.player;
        if (player==null || mc.level==null) return null;
        int id=System.identityHashCode(mc.level);
        if (scene!=id || player.tickCount<sample) { paths.clear();selected.clear();scene=id;sample=-1; }
        if (sample==player.tickCount) return selected.get();
        sample=player.tickCount;
        var eye=player.getEyePosition();
        var look=player.getLookAngle();
        var end=eye.add(look.scale(32));
        long now=clock();
        double score=Double.MAX_VALUE;
        Entity current=null;
        crossing.clear();
        var box=new AABB(eye,end).inflate(3);
        var shots=new java.util.ArrayList<Projectile>();
        for (var e:mc.level.getEntities(player,box,InkMoment::happening)) {
            if (e.isSpectator() || e.isInvisibleTo(player)) continue;
            var at=e.getBoundingBox().getCenter();
            var delta=at.subtract(eye);
            double d=delta.dot(look);
            if (d<.1 || d>32) continue;
            double radius=e instanceof Projectile?Math.min(2,.55+.065*d):Math.max(.58,e.getBbWidth()*.68);
            double deviation=delta.subtract(look.scale(d)).length()/radius;
            if (deviation>1 && (!(e instanceof Projectile) || deviation>3)) continue;
            var hit=mc.level.clip(new ClipContext(eye,at,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
            if (hit.getType()!=HitResult.Type.MISS && eye.distanceToSqr(hit.getLocation())+.3<delta.lengthSqr()) continue;
            if (e instanceof Projectile shot && (paths.containsKey(shot) || paths.size()<32))
                paths.computeIfAbsent(shot,k->new Trail()).remember(at,now);
            if (deviation>1) continue;
            if (e instanceof Projectile shot) shots.add(shot);
            if (deviation+d*.01<score) { current=e;score=deviation+d*.01; }
        }
        paths.values().removeIf(t->t.path.isEmpty() || now-t.path.getLast().time>620);
        // Following a fading path is intentional. Never transfer a draft to a different arrow.
        if (current==null && mc.crosshairPickEntity==null) {
            for (var pair:paths.entrySet()) for (var point:pair.getValue().path) {
                Vec3 gap=point.at.subtract(eye);
                double along=gap.dot(look);
                if (along<=0 || along>32) continue;
                double off=gap.subtract(look.scale(along)).length();
                if (off>Math.min(1.3,.45+.04*along)) continue;
                double n=off+(now-point.time)/1200.0;
                if (n<score) { score=n;current=pair.getKey(); }
                if (!shots.contains(pair.getKey())) shots.add(pair.getKey());
            }
        }
        if (current instanceof Projectile) for (var shot:shots)
            if (shot!=current && crossing.size()<2) crossing.add(new WeakReference<>(shot));
        selected=new WeakReference<>(current);
        return current;
    }
    static Entity pick(Minecraft mc) { return sight(mc); }
    static void alternatives(java.util.List<SceneFocus> list,Entity picked) {
        if (!(picked instanceof Projectile)) return;
        for (var option:crossing) {
            var p=option.get();
            if (p!=null && picked.level()==p.level() && p!=picked) list.add(SceneFocus.ongoing(p));
        }
    }
    static void thread(ThreadCanvas c,Entity e,int w,int h,boolean selected) {
        if (!(e instanceof Projectile shot) || AnomalyHud.reduced()) return;
        var trail=paths.get(shot);
        if (trail==null) return;
        float x=0,y=0;
        int i=0;
        long now=clock();
        for (var sample:trail.path) {
            var spot=ThreadMesh.project(sample.at,w,h);
            if (spot==null) { i=0;continue; }
            float alpha=selected?(.86f-.52f*unit((now-sample.time)/620f)):.18f;
            if (i++>0) brush(c,x,y,spot.x,spot.y,selected?1.15f:.65f,selected?GOLDLIGHT:JADE,alpha);
            x=spot.x;y=spot.y;
        }
    }
    static void draw(ThreadCanvas c,Entity e,int w,int h) {
        var point=ThreadMesh.project(e.getBoundingBox().getCenter(),w,h);
        if (point==null) return;
        thread(c,e,w,h,true);
        for (var other:crossing) thread(c,other.get(),w,h,false);
        boolean gone=e.isRemoved() || !happening(e);
        String words=c.fit(gone?"这一笔刚刚落下……":describe(e),w-42);
        int wide=c.font.width(words);
        float x=clamp(point.x,wide*.5f+8,w-wide*.5f-8),y=clamp(Math.min(h*.5f-27,point.y-23),24,h-54);
        float a=AnomalyHud.reduced()?1:.94f+.06f*sin(c.time*3.5f);
        trace(c,point.x,point.y,x,y+10,-7,1,GOLDLIGHT,.56f*a);
        c.glint(point.x,point.y,2.9f,GOLDLIGHT,a);
        veil(c,x,y,wide*.9f+24,22,INK,.80f);
        c.center(words,x,y-3,PALE,a);
        String key=ClientSetup.KEY_OPEN_DISSECT_PANEL.getTranslatedKeyMessage().getString();
        String help=gone?key+" 翻回这一笔":SuspendedInk.held(e)?"悬笔中":LiveScene.pausable(e)?key+" 改写   长按悬笔":key+" 改写";
        c.center(help,x,y+10,GOLDLIGHT,.88f);
    }

    /** Shot target evidence comes only from the forward ray, never from the nearest name. */
    static Entity along(Projectile p) {
        var start=p.position();
        var end=start.add(p.getDeltaMovement().normalize().scale(32));
        Vec3 tip=p.level().clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getLocation();
        Entity front=null;
        double closest=Double.MAX_VALUE;
        for (var e:p.level().getEntities(p,new AABB(start,tip).inflate(1.1),n->n instanceof LivingEntity && n.isAlive() && !n.isSpectator())) {
            if (e==p.getOwner()) continue;
            var hit=e.getBoundingBox().inflate(.24).clip(start,tip).orElse(null);
            if (hit!=null && hit.distanceToSqr(start)<closest) { closest=hit.distanceToSqr(start); front=e; }
        }
        return front;
    }
    record Aim(String text,String draft,Vec3 point) {}
    static Aim aim(SceneFocus focus,SceneFocus target,String draft) {
        if (target==null || target==focus || target.entity()!=null && target.entity()==focus.entity()) return null;
        var mc=Minecraft.getInstance();
        var p=target.place();
        if (p!=null && target.trace()==null) {
            if (mc.level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.BELL)) {
                String key=(draft.startsWith("下次") || draft.startsWith("以后"))?draft.split("=",2)[0]:"敲钟";
                boolean shot=focus.entity() instanceof Projectile;
                boolean history=focus.trace()!=null && !LiveScene.NOW.equals(focus.scope());
                if (!shot && !history) return null;
                if ("敲钟".equals(key) && history && "EXPLOSION".equals(focus.trace().entry().categoryName()))
                    key="下次爆炸修墙";
                String label="敲钟".equals(key)?"敲响这口钟":key+" · 这口钟";
                return new Aim(label,key+"="+InkBells.format(p),InkBells.aimPoint(p));
            }
            if (focus.entity() instanceof Projectile)
                return new Aim(target.title(),"落点="+InkBells.format(p),Vec3.atCenterOf(p));
        }
        if (focus.entity() instanceof net.minecraft.world.entity.animal.Wolf
                && target.entity() instanceof net.minecraft.world.entity.item.ItemEntity bone
                && bone.getItem().is(net.minecraft.world.item.Items.BONE))
            return new Aim("扑向这根骨头","扑向骨头="+bone.getUUID(),target.at());
        if (!(target.entity() instanceof LivingEntity living)) return null;
        if (draft.startsWith("归属=") && focus.entity() instanceof Projectile)
            return new Aim("归属改为"+target.title(),"归属="+living.getUUID(),target.at());
        if (draft.startsWith("明早送给") && living instanceof net.minecraft.world.entity.player.Player)
            return new Aim("明早交给"+target.title(),"明早送给"+living.getUUID(),target.at());
        if (focus.trace()!=null && "DAMAGE".equals(focus.trace().entry().categoryName()))
            return new Aim("把这一击转给"+target.title(),"转给=对象#"+living.getUUID(),target.at());
        if (focus.trace()!=null && "TARGET".equals(focus.trace().entry().categoryName())
                && !focus.trace().entry().detail().matches("landed|deflected|ink_bell"))
            return new Aim("追逐"+target.title(),"追逐=对象#"+living.getUUID(),target.at());
        if (LiveScene.NOW.equals(focus.scope()) && (focus.entity() instanceof Projectile || quarry(focus.entity())!=null))
            return new Aim("转向"+target.title(),"转向="+living.getUUID(),target.at());
        return null;
    }
    static Aim closest(SceneFocus focus,java.util.List<BlockPos> bells,String draft,int width,int height,int mx,int my) {
        var mc=Minecraft.getInstance();
        var player=mc.player;
        Aim candidate=null;
        double best=23;
        for (var bell:bells) {
            var p=ThreadMesh.project(Vec3.atCenterOf(bell),width,height);
            if (p==null) continue;
            double d=Math.hypot(mx-p.x,my-p.y);
            if (d<best) {
                var a=aim(focus,SceneFocus.block(bell),draft);
                if (a!=null) { candidate=a; best=d; }
            }
        }
        if (focus.entity() instanceof net.minecraft.world.entity.animal.Wolf) {
            for (var bone:mc.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    focus.entity().getBoundingBox().inflate(20),item->item.getItem().is(net.minecraft.world.item.Items.BONE))) {
                var p=ThreadMesh.project(bone.getBoundingBox().getCenter(),width,height);
                if (p==null) continue;
                double d=Math.hypot(mx-p.x,my-p.y);
                if (d>=best || !player.hasLineOfSight(bone)) continue;
                var a=aim(focus,SceneFocus.entity(bone),draft);
                if (a!=null) { candidate=a; best=d; }
            }
        }
        for (var body:mc.level.getEntitiesOfClass(LivingEntity.class,player.getBoundingBox().inflate(32),
                body->body!=player && body!=focus.entity() && body.isAlive() && !body.isSpectator() && !body.isInvisibleTo(player))) {
            var p=ThreadMesh.project(body.getBoundingBox().getCenter(),width,height);
            if (p==null) continue;
            double d=Math.hypot(mx-p.x,my-p.y);
            if (d>=best || !player.hasLineOfSight(body)) continue;
            var a=aim(focus,SceneFocus.entity(body),draft);
            if (a!=null) { candidate=a;best=d; }
        }
        return candidate;
    }
}

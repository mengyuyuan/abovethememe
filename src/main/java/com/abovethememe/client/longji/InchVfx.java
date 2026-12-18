package com.abovethememe.client.longji;

import com.abovethememe.client.shader.ShaderCompatBridge;
import com.abovethememe.core.longji.InchStrike;
import com.abovethememe.registry.ModSounds;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.lang.ref.WeakReference;
import java.util.ArrayList;

import static com.abovethememe.client.longji.Cuboids.ease;

/** One small packet on a confirmed impact. All motion after that is drawn locally. */
public final class InchVfx {
    private InchVfx() {}
    private static final ArrayList<Burst> HITS=new ArrayList<>();
    private static WeakReference<ClientLevel> world=new WeakReference<>(null);
    static float handPartial;

    record Burst(InchStrike hit,long start,Vec3 targetAt) {
        double age(ClientLevel level,float partial) { return level.getGameTime()-start+partial; }
        double charge(ClientLevel level,float partial) {
            return 1-ease(age(level,partial),InchStrike.WINDOW-6,InchStrike.WINDOW);
        }
    }

    static void tick(ClientLevel level) {
        if(level!=world.get()) {
            HITS.clear();
            world=new WeakReference<>(level);
        } else if(level!=null && !HITS.isEmpty()) {
            long now=level.getGameTime();
            HITS.removeIf(b->now<b.start || now-b.start>InchStrike.WINDOW);
        }
    }

    public static void accept(InchStrike hit) {
        var level=Minecraft.getInstance().level;
        if(level==null) return;
        tick(level);
        var target=level.getEntity(hit.victim());
        if(HITS.size()>=48) HITS.remove(0);
        HITS.add(new Burst(hit,level.getGameTime(),target==null?null:target.position()));
        if(!hit.silent()) {
            var sound=hit.lethal()?ModSounds.INCH_RECALL:hit.critical()?ModSounds.INCH_FANG:ModSounds.INCH;
            var at=hit.entry();
            level.playLocalSound(at.x,at.y,at.z,sound.get(),SoundSource.PLAYERS,
                    .77f+.043f*hit.rank(),1.045f-.012f*hit.rank(),false);
        }
    }

    static Burst last(Player p) {
        if(p.level()!=world.get()) return null;
        for(int i=HITS.size()-1;i>=0;i--) {
            var b=HITS.get(i);
            if(b.hit.bearer()==p.getId()) return b;
        }
        return null;
    }

    static double kick(Player p,float partial) {
        Burst last=last(p);
        return last==null?0:1-ease(last.age((ClientLevel)p.level(),partial),1.38,4.07);
    }

    static void render(PoseStack stack,Vec3 camera,float partial) {
        if(HITS.isEmpty()) return;
        var mc=Minecraft.getInstance();
        var level=mc.level;
        if(level==null || level!=world.get() || ShaderCompatBridge.isRenderingShadowPass()) return;
        var buffers=mc.renderBuffers().bufferSource();
        var scales=RenderType.entityTranslucentCull(SpineRenderer.ATLAS);
        var light=RenderType.eyes(SpineVisual.FIRE);
        boolean refracted=false;
        for(int i=HITS.size()-1;i>=0;i--) {
            var b=HITS.get(i);
            var hit=b.hit;
            double t=b.age(level,partial);
            if(t<0 || t>=(hit.lethal()?23:10.5)) continue;
            var start=hit.entry();
            var victim=level.getEntity(hit.victim());
            if(victim!=null && b.targetAt!=null) {
                var delta=victim.getPosition(partial).subtract(b.targetAt);
                if(delta.lengthSqr()<9) start=start.add(delta.scale(1-ease(t,3.2,8.5)));
            }
            var view=camera.subtract(start);
            if(view.lengthSqr()>64*64) continue;
            if(!refracted && t<5.6 && view.lengthSqr()<13*13)
                refracted=InchRefraction.draw(stack,view.scale(-1),t,hit.rank(),hit.critical());
            var home=hit.travel().scale(-2.1);
            if(hit.lethal() && level.getEntity(hit.bearer()) instanceof Player p) {
                var back=Vec3.directionFromRotation(0,Mth.rotLerp(partial,p.yBodyRotO,p.yBodyRot)).scale(-.24);
                home=p.getPosition(partial).add(back).add(0,p.getBbHeight()*.67,0).subtract(start);
                if(home.lengthSqr()>24*24) home=hit.travel().scale(-2.1);
            }
            stack.pushPose();
            try {
                stack.translate(-view.x,-view.y,-view.z);
                boolean close=view.lengthSqr()<24*24;
                var eye=view.toVector3f();
                var glow=close?new SpineGlow():null;
                var mesh=new GhostMesh(SpineRenderer.vertices(stack,buffers.getBuffer(scales)),eye,
                        .86*(1-ease(t,19,23)),glow);
                InchScene.impact(mesh,t,hit.travel().toVector3f(),home.toVector3f(),
                        hit.rank(),hit.critical(),hit.lethal(),close);
                buffers.endBatch(scales);
                if(glow!=null && glow.any()) {
                    glow.emit(SpineRenderer.vertices(stack,buffers.getBuffer(light)),eye);
                    buffers.endBatch(light);
                }
            } finally {
                stack.popPose();
            }
        }
    }
}

package com.abovethememe.client.vfx;

import com.abovethememe.port.Meshes;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.client.desktop.DesktopWalkController;
import com.abovethememe.config.ClientConfig;
import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import org.joml.Matrix4f;
import java.util.ArrayDeque;
import static com.abovethememe.network.AuthorCalligraphyVfxPacket.*;
import static java.lang.Math.*;

/** Companion layer for server-confirmed actions. Never inferred from the writing animation. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class BrushImpactRenderer {
    private BrushImpactRenderer() {}

    static final class Burst {
        final AuthorCalligraphyVfxPacket packet;
        final long start, length;
        Vec3 anchor;
        Burst(AuthorCalligraphyVfxPacket p, long time, long duration) {
            packet = p;
            start = time;
            length = duration;
            anchor = new Vec3(p.x(),p.y(),p.z());
        }
    }
    private static final ArrayDeque<Burst> ACTIVE = new ArrayDeque<>();
    private static final int LIMIT = 32;

    static void clear() {
        ACTIVE.clear();
        BrushCosmicImpacts.clear();
    }

    static void accept(AuthorCalligraphyVfxPacket p) {
        // The prism shader draws its own ripple. Only the fallback path needs a separate wave.
        if (p.phase() == PHASE_IMPRISON_IMPACT && com.abovethememe.client.shader.ShaderCompatBridge
                .canUseCustomWorldShader(com.abovethememe.client.shader.ModShaders.voidCubeBarrier)) return;
        add(p, System.nanoTime()/1_000_000);
    }

    static int size() { return ACTIVE.size(); }

    static void add(AuthorCalligraphyVfxPacket p, long now) {
        if (p.casterUuid() == null || p.customText() == null || !Double.isFinite(p.x()+p.y()+p.z())
                || !Float.isFinite(p.lookX()+p.lookY()+p.lookZ())) return;
        int phase = p.phase();
        if (phase == PHASE_IMPRISON_SYNC) {
            // The original six faces already animate the closing of the prison.
            if (!BrushCosmicImpacts.matches(p) || p.durationTicks() <= 0) {
                ACTIVE.removeIf(b -> b.packet.phase() == PHASE_IMPRISON_IMPACT
                        && b.packet.customText().equals(p.customText())
                        && (p.durationTicks() > 0 || b.packet.seed() == p.seed()));
            }
            BrushCosmicImpacts.sync(p);
            return;
        }
        if (phase == PHASE_IMPRISON_IMPACT && (p.durationTicks() != 18 || !BrushCosmicImpacts.matches(p))) return;
        // The attached ignition has its own surface trail. Never cover it with a second ground detonation.
        if (phase == PHASE_FIRE_ASH && com.abovethememe.core.authorbrush.FireContact.TAG.equals(p.customText())) return;
        if (phase == PHASE_FIRE_ASH && p.customText().startsWith("@fireblock:") && p.lookY() < .5f) return;
        if (phase == PHASE_WIND_FLAY && ("@wind:body".equals(p.customText()) || p.durationTicks() < 110)) return;
        if (phase == PHASE_IMPRINT_IMPACT && !("摹".equals(p.customText()) || "赋".equals(p.customText())
                || "印".equals(p.customText()) || "涤".equals(p.customText()))) return;
        long length = switch (phase) {
            case PHASE_HAMMER_RING -> 800;
            case PHASE_IMPRISON_IMPACT -> 950;
            case PHASE_BANISH_IMPLODE -> 1200;
            case PHASE_MOUNTAIN_IMPACT -> 3200;
            case PHASE_FALLING_MOUNTAIN, PHASE_BANISH_RIFT, PHASE_WATER_SUBMERGE, PHASE_FIRE_ASH,
                 PHASE_WIND_FLAY, PHASE_LIGHTNING_DRAGON, PHASE_LIGHTNING_SNAKES,
                 PHASE_DEATH_ENTITY_ASH, PHASE_DEATH_BLOCK_ASH, PHASE_DEATH_SKY_WITHER,
                 PHASE_LIFE_RECONSTRUCT, PHASE_IMPRINT_IMPACT -> min(10_000L, 50L*p.durationTicks());
            default -> 0;
        };
        if (length <= 0) return;
        ACTIVE.removeIf(b -> now-b.start >= b.length);
        if (phase == PHASE_MOUNTAIN_IMPACT) {
            ACTIVE.removeIf(b -> b.packet.phase() == PHASE_FALLING_MOUNTAIN
                    && b.packet.seed() == p.seed() && b.packet.casterUuid().equals(p.casterUuid()));
        }
        if (phase == PHASE_BANISH_IMPLODE) {
            ACTIVE.removeIf(b -> b.packet.phase() == PHASE_BANISH_RIFT
                    && b.packet.seed() == p.seed() && b.packet.casterUuid().equals(p.casterUuid()));
        }
        var burst = new Burst(p,now,length);
        for (var b : ACTIVE) {
            var prev = b.packet;
            if (prev.phase() != phase || !prev.casterUuid().equals(p.casterUuid())) continue;
            long age = now-b.start;
            if (phase == PHASE_WIND_FLAY && age < 120) return;
            if (phase == PHASE_FIRE_ASH && age < 150 && b.anchor.distanceToSqr(burst.anchor)<20) return;
            // A single resurrection has a ground packet followed by the entity binding at tick 16.
            if (phase == PHASE_LIFE_RECONSTRUCT && b.anchor.distanceToSqr(burst.anchor) < .49
                    && (prev.seed() == p.seed() || age < 120 || p.lookZ() > .5f)) return;
            if (phase == PHASE_IMPRISON_IMPACT) {
                if (age < 160 && prev.customText().equals(p.customText()) && prev.seed() == p.seed()) return;
                continue;
            }
            if (prev.seed() == p.seed() && prev.targetEntityId() == p.targetEntityId()
                    && b.anchor.distanceToSqr(burst.anchor) < .001) return;
        }
        if (ACTIVE.size() >= LIMIT) ACTIVE.removeLast();
        ACTIVE.addFirst(burst);
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent e) {
        if (e.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES || ACTIVE.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) { clear(); return; }
        long now = System.nanoTime()/1_000_000;
        ACTIVE.removeIf(b -> now-b.start >= b.length);
        if (ACTIVE.isEmpty() || DesktopWalkController.isActive()) return;
        BrushCosmicImpacts.terrain(mc.level);
        Vec3 cam = e.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        CalligraphyVfxTextures.ensureInitialized();
        var layer = RenderType.entityTranslucentEmissive(CalligraphyVfxTextures.IMPACT_RL, false);
        var v = buffers.getBuffer(layer);
        float quality = ClientConfig.getVfxDensityMultiplier();
        int remaining = (int)(4500*quality);
        int visible = 0;
        try {
            for (var b : ACTIVE) {
                if (remaining < 48) break;
                var p = b.packet;
                int phase = p.phase();
                if (p.targetEntityId() >= 0 && (phase == PHASE_DEATH_ENTITY_ASH || phase == PHASE_IMPRINT_IMPACT
                        || phase == PHASE_FIRE_ASH || phase == PHASE_LIGHTNING_DRAGON)) {
                    var ent = mc.level.getEntity(p.targetEntityId());
                    if (ent != null && !ent.isRemoved()) {
                        Vec3 pos = ent.getPosition(e.getPartialTick().getGameTimeDeltaPartialTick(false));
                        if (phase == PHASE_IMPRINT_IMPACT || phase == PHASE_LIGHTNING_DRAGON)
                            pos = pos.add(0,ent.getBbHeight()*.5,0);
                        if (pos.distanceToSqr(b.anchor) < 144) b.anchor = pos;
                    }
                }
                Vec3 eye = cam.subtract(b.anchor);
                boolean mountain = phase == PHASE_MOUNTAIN_IMPACT || phase == PHASE_FALLING_MOUNTAIN;
                double distance = eye.length();
                boolean banish = phase == PHASE_BANISH_RIFT || phase == PHASE_BANISH_IMPLODE;
                if (distance > (mountain ? 310 : banish ? 288 : 170)) continue;
                boolean close = phase == PHASE_IMPRINT_IMPACT && distance < 1.55;
                double scale = distance / (mountain ? 150 : 45);
                double density = quality * (scale>2?.36:scale>1?.7:1) * (visible++>=4?.42:1);
                Vec3 tip = AuthorCalligraphyRenderer.getCasterBrushTipWorldPos(mc,p.casterUuid(),e.getPartialTick().getGameTimeDeltaPartialTick(false));
                if (tip == null) {
                    if (phase == PHASE_DEATH_ENTITY_ASH || phase == PHASE_DEATH_BLOCK_ASH
                            || phase == PHASE_DEATH_SKY_WITHER) continue;
                    tip = Vec3.ZERO;
                } else tip = tip.subtract(b.anchor);
                Matrix4f mat = new Matrix4f(e.getPoseStack().last().pose())
                        .translate((float)-eye.x,(float)-eye.y,(float)-eye.z);
                double opacity = close ? .54 : phase == PHASE_WIND_FLAY &&
                        com.abovethememe.client.shader.ShaderCompatBridge.isShaderPackActive() ? .30 : 1;
                var canvas = new ImpactCanvas(eye, new Vec3(p.lookX(),p.lookY(),p.lookZ()),tip,density,
                        min(remaining, 1100), (a,d,f,g,rgb,alpha,profile) -> {
                    float pad = .5f/ImpactCanvas.TILE;
                    float top = (profile+pad)/ImpactCanvas.PROFILES;
                    float bottom = (profile+1-pad)/ImpactCanvas.PROFILES;
                    int strength = (int)(alpha*opacity);
                    vertex(v,mat,a,rgb,strength,pad,top);
                    vertex(v,mat,d,rgb,strength,1-pad,top);
                    vertex(v,mat,f,rgb,strength,1-pad,bottom);
                    vertex(v,mat,g,rgb,strength,pad,bottom);
                });
                draw(canvas,p,min(1f,(now-b.start)/(float)b.length));
                remaining -= canvas.used();
            }
        } finally {
            buffers.endBatch(layer);
        }
    }

    static void draw(ImpactCanvas c, AuthorCalligraphyVfxPacket p, float t) {
        switch (p.phase()) {
            case PHASE_HAMMER_RING -> ShockRing.draw(c,p.seed(),t);
            case PHASE_IMPRISON_IMPACT, PHASE_FALLING_MOUNTAIN, PHASE_MOUNTAIN_IMPACT,
                    PHASE_BANISH_RIFT, PHASE_BANISH_IMPLODE -> BrushCosmicImpacts.draw(c,p,t);
            case PHASE_WATER_SUBMERGE, PHASE_FIRE_ASH, PHASE_WIND_FLAY, PHASE_LIGHTNING_DRAGON,
                    PHASE_LIGHTNING_SNAKES -> BrushElementImpacts.draw(c,p,t);
            case PHASE_DEATH_ENTITY_ASH, PHASE_DEATH_BLOCK_ASH, PHASE_DEATH_SKY_WITHER,
                    PHASE_LIFE_RECONSTRUCT, PHASE_IMPRINT_IMPACT -> BrushSoulImpacts.draw(c,p,t);
            default -> { }
        }
    }

    private static void vertex(VertexConsumer v, Matrix4f m, Vec3 pt, int rgb, int alpha, float u, float w) {
        Meshes.vertex(v, m,(float)pt.x,(float)pt.y,(float)pt.z).setColor(rgb>>16&255,rgb>>8&255,rgb&255,alpha)
                .setUv(u,w).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0,0,1);
    }
}

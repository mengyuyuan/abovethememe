package com.abovethememe.client.vfx;

import com.abovethememe.port.Meshes;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ClientConfig;
import com.abovethememe.core.resonance.EchoSource;
import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import com.abovethememe.network.RuleEchoPacket;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.List;

/** Source imprints emerge along the cut, spiral inward on graft, or travel through the casting plane. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class RuleEchoRenderer {
    private record Pulse(RuleEchoPacket msg, long tick, int life, List<TextureAtlasSprite> frames) {}
    private static final ArrayDeque<Pulse> ACTIVE = new ArrayDeque<>();
    private static final int MAX_ACTIVE = 18;
    private static final Vec3 UP = new Vec3(0,1,0);
    private RuleEchoRenderer() {}

    static void clear() { ACTIVE.clear(); StrikeProjection.clear(); }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e) { clear(); }
    @SubscribeEvent public static void unload(LevelEvent.Unload e) {
        if (e.getLevel().isClientSide()) clear();
    }

    static boolean enabled() {
        return !ClientConfig.SPEC.isLoaded() || ClientConfig.ENABLE_RULE_ECHO.get();
    }

    public static void onWriting(AuthorCalligraphyVfxPacket p) {
        var level = Minecraft.getInstance().level;
        if (level == null || !enabled() || p.targetEntityId() < 0) return;
        Entity target = level.getEntity(p.targetEntityId());
        if (target == null) return;
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        if (id == null || "minecraft".equals(id.getNamespace())) return;
        accept(new RuleEchoPacket(RuleEchoPacket.BRUSH, id, target.position().add(0,
                Math.min(target.getBbHeight()*0.6, 4.0), 0),
                new Vec3(p.lookX(),p.lookY(),p.lookZ()), Math.max(0.85f,target.getBbWidth()*0.7f), EchoSource.color(id)));
    }

    private static boolean diagnostic(RuleEchoPacket msg) {
        return msg.mode() == RuleEchoPacket.GRAFT || msg.mode() == RuleEchoPacket.EXTRACT;
    }

    public static void accept(RuleEchoPacket msg) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || !enabled() || mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(msg.center()) > 80*80) return;
        if (diagnostic(msg) && !ConceptSight.canSee(mc.player)) return;
        if (msg.mode() == RuleEchoPacket.EXTRACT && com.abovethememe.client.gui.TraitSeverScreen
                .showsCutAt(msg.center().x, msg.center().y, msg.center().z)) return;
        long now = mc.level.getGameTime();
        for (var pulse : ACTIVE) {
            if (now - pulse.tick < 3 && pulse.msg.mode() == msg.mode() && pulse.msg.source().equals(msg.source())
                    && pulse.msg.center().distanceToSqr(msg.center()) < 0.25) return;
        }
        while (ACTIVE.size() >= MAX_ACTIVE) ACTIVE.removeFirst();
        ACTIVE.addLast(new Pulse(msg, now, msg.mode() == RuleEchoPacket.BRUSH ? 22 : 15, RuleEchoSprites.frames(msg.source())));
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        StrikeProjection.render(event.getPoseStack(),event.getCamera().getPosition(),event.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (ACTIVE.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || !enabled()) { clear(); return; }
        long now = mc.level.getGameTime();
        boolean canInspect = ConceptSight.canSee(mc.player);
        ACTIVE.removeIf(p -> now < p.tick || now - p.tick >= p.life || (!canInspect && diagnostic(p.msg)));
        Vec3 cam = event.getCamera().getPosition();
        var ps = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        int detail = Math.round(8 * ClientConfig.getVfxDensityMultiplier());
        for (Pulse pulse : ACTIVE) {
            RuleEchoPacket p = pulse.msg;
            double d2 = cam.distanceToSqr(p.center());
            if (d2 > 80*80) continue;
            float t = Mth.clamp((now - pulse.tick + event.getPartialTick().getGameTimeDeltaPartialTick(false)) / pulse.life, 0, 1);
            float fade = Mth.sin(Mth.PI * (float)Math.sqrt(t));
            if (fade <= 0.01f) continue;
            int count = d2 > 32*32 ? 3 : detail;
            int n = pulse.frames.size();
            TextureAtlasSprite sprite = n == 0 ? null : pulse.frames.get(Math.min(n-1,(int)(t*n)));
            ResourceLocation atlas = sprite == null ? CalligraphyVfxTextures.getWhitePixelRl() : sprite.atlasLocation();
            RenderType type = RenderType.entityTranslucentEmissive(atlas, false);
            Vec3 axis = p.mode() == RuleEchoPacket.CAST ? p.direction() : UP;
            Vec3 right = axis.cross(Math.abs(axis.y) > .98 ? new Vec3(1,0,0) : UP).normalize();
            Vec3 side = axis.cross(right);
            float spin = (p.source().hashCode() & 255)*0.02454f;
            VertexConsumer vc = buffers.getBuffer(type);
            try {
                for (int i=0; i<count; i++) {
                    float u = i / (float)count;
                    float angle = spin + Mth.TWO_PI*u + (p.mode() == RuleEchoPacket.GRAFT ? -1 : 1)*t*2.8f;
                    float r, h;
                    switch (p.mode()) {
                        case RuleEchoPacket.GRAFT -> {
                            r = 1.6f*(1-t)*(1-t)+0.08f;
                            h = (u-.5f)*(1-t)*2.4f;
                        }
                        case RuleEchoPacket.CAST -> {
                            r = .45f + .68f*t;
                            h = 1.8f*t*t;
                        }
                        case RuleEchoPacket.BRUSH -> {
                            r = 1.1f-.35f*t;
                            h = (2*t-1)*1.05f + Mth.sin(angle*2)*.25f;
                        }
                        default -> {
                            r = .25f+1.24f*(1-(1-t)*(1-t));
                            h = (i%2 == 0 ? -1 : 1)*(.14f + t*.49f);
                        }
                    }
                    var at = p.center().subtract(cam).add(right.scale(Mth.cos(angle)*r*p.radius()))
                            .add(side.scale(Mth.sin(angle)*r*p.radius())).add(axis.scale(h*p.radius()));
                    if (at.lengthSqr() < .16) continue;
                    float size = (.055f+.089f*fade)*p.radius()*(1-.25f*(i%3));
                    ps.pushPose();
                    try {
                        ps.translate(at.x,at.y,at.z);
                        ps.mulPose(event.getCamera().rotation());
                        ps.mulPose(com.mojang.math.Axis.ZP.rotation(sprite == null ? angle : .24f*Mth.sin(angle)));
                        Matrix4f mat = ps.last().pose();
                        if (sprite != null) {
                            float f = (i%3 == 0 ? .15f : .55f);
                            int tint = blend(p.rgb(), f);
                            face(vc, mat, size, size, tint, (int)(fade*222), sprite.getU0(),sprite.getV0(),sprite.getU1(),sprite.getV1());
                        } else {
                            face(vc, mat, size*.16f, size, p.rgb(), (int)(fade*170), 0,0,1,1);
                            face(vc, mat, size*.53f, size*.061f, blend(p.rgb(),.65f), (int)(fade*225), 0,0,1,1);
                        }
                    } finally { ps.popPose(); }
                }
            } finally {
                buffers.endBatch(type);
            }
        }
    }

    private static int blend(int rgb, float w) {
        return (int)Mth.lerp(w, (rgb>>16)&255, 255)<<16 | (int)Mth.lerp(w, (rgb>>8)&255, 255)<<8
                | (int)Mth.lerp(w, rgb&255, 255);
    }

    private static void face(VertexConsumer v, Matrix4f m, float x, float y, int c, int a, float u0, float v0, float u1, float v1) {
        vertex(v,m,-x,-y,c,a,u0,v1); vertex(v,m,x,-y,c,a,u1,v1);
        vertex(v,m,x,y,c,a,u1,v0); vertex(v,m,-x,y,c,a,u0,v0);
    }

    private static void vertex(VertexConsumer v, Matrix4f m, float x, float y, int c, int a, float u, float w) {
        Meshes.vertex(v, m,x,y,0).setColor(c>>16&255,c>>8&255,c&255,a).setUv(u,w).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(0,0,1);
    }
}

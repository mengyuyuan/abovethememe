package com.abovethememe.client.vfx;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.MotionClips;
import com.abovethememe.network.StrikeCue;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;

/** Locally pose one detached model for each live attack. Never add a client entity or tick its AI. */
public final class StrikeProjection {
    private record Image(StrikeCue event, Mob model, MotionClips.Clip clip, long birth) {}
    private static final ArrayList<Image> IMAGES = new ArrayList<>();
    private StrikeProjection() {}

    static void clear() { IMAGES.clear(); }

    public static void accept(StrikeCue cue) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || cue.source() == null || !Float.isFinite(cue.yaw())) return;
        IMAGES.removeIf(v -> v.event.actor() == cue.actor() && v.event.start() <= cue.start());
        if (cue.cancel() || !RuleEchoRenderer.enabled() || !Double.isFinite(cue.origin().lengthSqr())) return;
        try {
            var type = BuiltInRegistries.ENTITY_TYPE.getOptional(cue.source()).orElse(null);
            if (type == null || !(type.create(mc.level) instanceof Mob model)) return;
            var clip = MotionClips.find(model,cue.name());
            if (clip == null || !MotionClips.pose(model,clip,0)) return;
            float yaw = cue.yaw();
            model.yHeadRotO = model.yHeadRot = model.yBodyRotO = model.yBodyRot = yaw;
            model.setYRot(yaw);
            model.yRotO = yaw;
            model.setPos(cue.origin());
            if (IMAGES.size() >= 24) IMAGES.remove(0);
            long now = mc.level.getGameTime();
            long birth = now >= cue.start() && now - cue.start() < clip.length() ? cue.start() : now;
            IMAGES.add(new Image(cue,model,clip,birth));
        } catch (RuntimeException | LinkageError unavailable) {
            AboveTheMemeMod.LOGGER.debug("Strike image unavailable for {}",cue.source(),unavailable);
        }
    }

    static void render(PoseStack stack, Vec3 camera, float partial) {
        if (IMAGES.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || !RuleEchoRenderer.enabled()) { clear(); return; }
        var buffers = mc.renderBuffers().bufferSource();
        long now = mc.level.getGameTime();
        for (var it = IMAGES.iterator(); it.hasNext();) {
            var v = it.next();
            StrikeCue cue = v.event;
            Mob model = v.model;
            long age = now - v.birth;
            if (model.level() != mc.level || age < 0 || age >= v.clip.length()) { it.remove(); continue; }
            var anchor = mc.level.getEntity(cue.actor());
            Vec3 at = anchor == null ? cue.origin() : anchor.getPosition(partial);
            if (at.distanceToSqr(camera) > 72 * 72) continue;
            boolean local = anchor == mc.player && mc.options.getCameraType().isFirstPerson();
            float t = age + partial;
            float edge = Mth.clamp(Math.min(t/4,(v.clip.length()-t)/6),0,1);
            float scale = Math.min(1.12f, (local ? 1.9f : 2.52f)
                    / Math.max(.01f,Math.max(model.getBbHeight(),model.getBbWidth())));
            Vec3 forward = Vec3.directionFromRotation(0,cue.yaw());
            Vec3 shoulder = new Vec3(-forward.z, 0, forward.x);
            float strike = Mth.clamp(1-Math.abs(t-v.clip.first())/7,0,1);
            Vec3 origin = at.add(shoulder.scale((local ? 1.12 : .66) * (1 - .4*strike)))
                    .add(forward.scale((local ? -.68 : .18) + .64*strike)).add(0,.07+.12*(1-edge),0).subtract(camera);
            model.tickCount = (int)age;
            model.setPos(at);
            if (!MotionClips.pose(model,v.clip,(int)age)) { it.remove(); continue; }
            stack.pushPose();
            try {
                stack.translate(origin.x,origin.y,origin.z);
                stack.scale(scale,scale,scale);
                var texture = mc.getEntityRenderDispatcher().getRenderer(model).getTextureLocation(model);
                if (texture == null) { it.remove(); continue; }
                var layer = RenderType.entityTranslucent(texture);
                float opacity = (local ? .18f : .39f) * edge;
                MultiBufferSource ghost = ignored -> new ProjectionTint(buffers.getBuffer(layer),opacity);
                mc.getEntityRenderDispatcher().getRenderer(model).render(model,cue.yaw(),partial,stack,ghost,0xf000f0);
            } catch (RuntimeException | LinkageError unsupported) {
                it.remove();
                AboveTheMemeMod.LOGGER.debug("Strike renderer unavailable for {}",cue.source(),unsupported);
            } finally {
                stack.popPose();
            }
        }
    }
}

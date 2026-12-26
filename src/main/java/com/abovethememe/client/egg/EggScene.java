package com.abovethememe.client.egg;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.egg.EggFrame;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import org.joml.Matrix4f;

import java.util.*;

final class EggScene {
    private static TextureTarget image;
    private static EggFrame previous;
    private static EggMotion motion = new EggMotion();
    private static final Map<String,LivingEntity> models = new HashMap<>();
    private static final Set<String> skipped = new HashSet<>();

    static void clear() {
        previous = null;
        motion = new EggMotion();
        models.clear();
        skipped.clear();
        if (image != null) {
            image.destroyBuffers();
            image = null;
        }
    }

    static void show(GuiGraphics gui, EggFrame frame, int x, int y, int w, int h, float age) {
        draw(gui,motion.sample(frame,System.nanoTime()),x,y,w,h,age);
    }

    private static void draw(GuiGraphics gui, EggFrame frame, int x, int y, int w, int h, float age) {
        var mc = Minecraft.getInstance();
        if (frame != previous) {
            gui.flush();
            if (image == null) image = new TextureTarget(768, 432, true, Minecraft.ON_OSX);
            int color = frame.sky();
            image.setClearColor(((color >> 16) & 255)/255f, ((color >> 8) & 255)/255f, (color & 255)/255f, 1);
            image.clear(Minecraft.ON_OSX);
            image.bindWrite(true);
            var projection = new Matrix4f().perspective((float)Math.toRadians(EggFrame.FOV),16/9f,.045f,40);
            EggSurface.world(projection, () -> paint(mc,frame));
            previous = frame;
        }
        EggSurface.blit(gui,image.getColorTextureId(),frame.vision(),age,x,y,w,h);
    }

    private static void paint(Minecraft mc, EggFrame f) {
        var pose = new PoseStack();
        pose.mulPose(Axis.XP.rotationDegrees(f.pitch()));
        pose.mulPose(Axis.YP.rotationDegrees(f.yaw()+180));
        var buffers = mc.renderBuffers().bufferSource();
        var blocks = mc.getBlockRenderer();
        var faces = buffers.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        try {
            for (var c : f.cells()) {
                var state = Block.stateById(c.block());
                if (state.getRenderShape() != RenderShape.MODEL && !state.liquid()) continue;
                String key = "b" + c.block();
                if (skipped.contains(key)) continue;
                pose.pushPose();
                try {
                    pose.translate(c.dx()-f.x(),c.dy()-f.y(),c.dz()-f.z());
                    int light = Math.max(2, c.light());
                    if (f.vision() == EggFrame.CAT || f.vision() == EggFrame.BAT) light = Math.max(12,light);
                    int packed = LightTexture.pack(light,light);
                    if (state.liquid()) {
                        EggWater.draw(mc, faces, pose, state, packed);
                    } else {
                        int tint = mc.getBlockColors().getColor(state, null, null, 0);
                        blocks.getModelRenderer().renderModel(pose.last(), faces, state, blocks.getBlockModel(state),
                                ((tint>>16)&255)/255f, ((tint>>8)&255)/255f, (tint&255)/255f,
                                packed,OverlayTexture.NO_OVERLAY);
                    }
                } catch (RuntimeException | LinkageError ex) {
                    if (skipped.add(key)) AboveTheMemeMod.LOGGER.warn("Skipped egg view block {}", state, ex);
                } finally { pose.popPose(); }
            }
            buffers.endBatch();
            if (models.size() > 48) models.clear();
            for (var fig : f.figures()) showFigure(mc, fig, pose, buffers);
        } finally {
            buffers.endBatch();
        }
    }

    private static void showFigure(Minecraft mc, EggFrame.Figure f, PoseStack view, MultiBufferSource buffers) {
        String key = f.type().toString() + "/" + f.skin();
        if (skipped.contains(key)) return;
        // Each preview has a disposable pose. Never mutate an actual player or insert a replica into the world.
        var pose = new PoseStack();
        pose.last().pose().set(view.last().pose());
        pose.last().normal().set(view.last().normal());
        pose.translate(f.x(),f.y(),f.z());
        try {
            LivingEntity actor = models.get(key);
            if (actor == null || actor.level() != mc.level) {
                var type = BuiltInRegistries.ENTITY_TYPE.getOptional(f.type()).orElse(null);
                if (type == EntityType.PLAYER) {
                    actor = new RemotePlayer(mc.level,new GameProfile(f.skin(), "Echo"));
                } else if (type != null && type.create(mc.level) instanceof LivingEntity mob) actor = mob;
                else { skipped.add(key); return; }
                actor.setSilent(true);
                models.put(key,actor);
            }
            actor.setPos(mc.player.position().add(f.x(),f.y(),f.z()));
            actor.setYRot(f.yaw());
            actor.setXRot(f.pitch());
            actor.xRotO = f.pitch();
            actor.yBodyRot = actor.yBodyRotO = f.yaw();
            actor.yHeadRot = actor.yHeadRotO = f.head();
            actor.tickCount = mc.player.tickCount;
            actor.hurtTime = f.hurt() ? 5 : 0;
            actor.setPose(f.crouch() ? Pose.CROUCHING : Pose.STANDING);
            if (actor instanceof Mob mob && mob.isBaby()!=f.baby()) mob.setBaby(f.baby());
            var renderer = mc.getEntityRenderDispatcher().getRenderer(actor);
            renderer.render(actor, f.yaw(), 1, pose, buffers, LightTexture.FULL_BRIGHT);
        } catch (RuntimeException | LinkageError ex) {
            if (skipped.add(key)) AboveTheMemeMod.LOGGER.warn("Skipped egg view entity {}",f.type(),ex);
        }
    }
}

package com.abovethememe.client.desktop;

import com.abovethememe.port.Meshes;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import javax.annotation.Nullable;

public final class DesktopEntityRenderer {

    private DesktopEntityRenderer() {
    }

    public static void renderDesktopPlayer(GuiGraphics g, Player player, float px, float py, int scale,
                                           float mouseGuiX, float mouseGuiY, float velX, float velY,
                                           float heightAboveSurface) {
        long now = System.currentTimeMillis();
        drawSoftContactShadow(g, px, py + Math.max(0.0f, heightAboveSurface), 18.0f, heightAboveSurface);

        boolean flying = DesktopSandboxState.flying;
        float bobY = flying ? Mth.sin(now * 0.006f) * 3.2f : 0.0f;
        int drawX = Math.round(px);
        int drawY = Math.round(py + bobY);

        // Sprint / dash / flight forward lean + somersault spin
        float maxSpeedLean = Math.abs(velX) > 9.0f ? 18.0f : 12.0f;
        float speedLeanDeg = Mth.clamp((velX / 7.5f) * maxSpeedLean, -20.0f, 20.0f);
        if (flying && Math.abs(velX) > 1.5f) {
            speedLeanDeg += Math.signum(velX) * 14.0f;
        }
        float spinDeg = DesktopSandboxState.spinAngle;

        Quaternionf poseRot = new Quaternionf()
                .rotateZ((float) Math.PI + (speedLeanDeg + spinDeg) * Mth.DEG_TO_RAD)
                .rotateX(flying ? -8.0f * Mth.DEG_TO_RAD : 0.0f);
        Quaternionf camRot = new Quaternionf();

        float prevBody = player.yBodyRot;
        float prevBodyO = player.yBodyRotO;
        float prevYaw = player.getYRot();
        float prevPitch = player.getXRot();
        float prevHead = player.yHeadRot;
        float prevHeadO = player.yHeadRotO;
        float prevWalkSpeed = player.walkAnimation.speed();
        float prevAttack = player.attackAnim;
        float prevOAttack = player.oAttackAnim;
        boolean prevInv = player.isInvisible();

        // In InventoryScreen convention: 104° faces right on screen, 256° faces left on screen
        float lookBias = Mth.clamp((px - mouseGuiX) * 0.09f, -18.0f, 18.0f);
        float pitchLook = Mth.clamp((mouseGuiY - (py - scale)) * 0.14f, -26.0f, 26.0f);
        float bodyYaw = DesktopSandboxState.smoothBodyYaw;
        float headYaw = bodyYaw + lookBias;

        player.setInvisible(false);
        player.yBodyRot = bodyYaw;
        player.yBodyRotO = bodyYaw;
        player.setYRot(headYaw);
        player.setXRot(pitchLook);
        player.yHeadRot = headYaw;
        player.yHeadRotO = headYaw;

        float runFactor = Mth.clamp(Math.abs(velX) / 5.5f, 0.0f, 1.0f);
        player.walkAnimation.setSpeed(flying ? 0.35f : runFactor);
        player.walkAnimation.update(flying ? 0.25f : (runFactor * 0.85f), 0.38f);

        float swing = DesktopSandboxState.slashSwingProgress;
        player.attackAnim = swing;
        player.oAttackAnim = Math.max(0.0f, swing - 0.15f);

        Minecraft mc = Minecraft.getInstance();
        g.flush();
        GuiGraphics isolatedG = new GuiGraphics(mc, g.bufferSource());
        isolatedG.pose().last().pose().set(g.pose().last().pose());
        isolatedG.pose().last().normal().set(g.pose().last().normal());
        try {
            InventoryScreen.renderEntityInInventory(isolatedG, drawX, drawY, scale, new org.joml.Vector3f(), poseRot, camRot, player);
        } catch (Throwable ignored) {
        } finally {
            try {
                isolatedG.flush();
            } catch (Throwable ignoredFlush) {
            }
            mc.getEntityRenderDispatcher().setRenderShadow(true);
            Lighting.setupFor3DItems();
            player.yBodyRot = prevBody;
            player.yBodyRotO = prevBodyO;
            player.setYRot(prevYaw);
            player.setXRot(prevPitch);
            player.yHeadRot = prevHead;
            player.yHeadRotO = prevHeadO;
            player.walkAnimation.setSpeed(prevWalkSpeed);
            player.attackAnim = prevAttack;
            player.oAttackAnim = prevOAttack;
            player.setInvisible(prevInv);
        }
    }

    public static void renderRemoteDesktopPlayer(GuiGraphics g, @Nullable Player remotePlayer, String displayName,
                                                 float px, float py, int scale, float vx,
                                                 boolean facingRight, boolean flying, float slashProgress,
                                                 float heightAboveSurface) {
        long now = System.currentTimeMillis();
        drawSoftContactShadow(g, px, py + Math.max(0.0f, heightAboveSurface), 16.0f, heightAboveSurface);

        float bobY = flying ? Mth.sin(now * 0.006f) * 3.0f : 0.0f;
        int drawX = Math.round(px);
        int drawY = Math.round(py + bobY);
        if (remotePlayer != null) {
            float leanDeg = Mth.clamp((vx / 7.5f) * 14.0f, -18.0f, 18.0f);
            Quaternionf poseRot = new Quaternionf()
                    .rotateZ((float) Math.PI + leanDeg * Mth.DEG_TO_RAD)
                    .rotateX(flying ? -8.0f * Mth.DEG_TO_RAD : 0.0f);
            Quaternionf camRot = new Quaternionf();

            float prevBody = remotePlayer.yBodyRot;
            float prevBodyO = remotePlayer.yBodyRotO;
            float prevYaw = remotePlayer.getYRot();
            float prevPitch = remotePlayer.getXRot();
            float prevHead = remotePlayer.yHeadRot;
            float prevHeadO = remotePlayer.yHeadRotO;
            float prevWalkSpeed = remotePlayer.walkAnimation.speed();
            float prevAttack = remotePlayer.attackAnim;
            float prevOAttack = remotePlayer.oAttackAnim;
            boolean prevInv = remotePlayer.isInvisible();

            float bodyYaw = facingRight ? 104.0f : 256.0f;
            remotePlayer.setInvisible(false);
            remotePlayer.yBodyRot = bodyYaw;
            remotePlayer.yBodyRotO = bodyYaw;
            remotePlayer.setYRot(bodyYaw);
            remotePlayer.setXRot(0.0f);
            remotePlayer.yHeadRot = bodyYaw;
            remotePlayer.yHeadRotO = bodyYaw;

            float runFactor = Mth.clamp(Math.abs(vx) / 5.5f, 0.0f, 1.0f);
            remotePlayer.walkAnimation.setSpeed(flying ? 0.35f : runFactor);
            remotePlayer.walkAnimation.update(flying ? 0.25f : (runFactor * 0.85f), 0.38f);
            remotePlayer.attackAnim = slashProgress;
            remotePlayer.oAttackAnim = Math.max(0.0f, slashProgress - 0.15f);

            Minecraft mc = Minecraft.getInstance();
            g.flush();
            GuiGraphics isolatedG = new GuiGraphics(mc, g.bufferSource());
            isolatedG.pose().last().pose().set(g.pose().last().pose());
            isolatedG.pose().last().normal().set(g.pose().last().normal());
            try {
                InventoryScreen.renderEntityInInventory(isolatedG, drawX, drawY, scale, new org.joml.Vector3f(), poseRot, camRot, remotePlayer);
            } catch (Throwable ignored) {
            } finally {
                try {
                    isolatedG.flush();
                } catch (Throwable ignoredFlush) {
                }
                mc.getEntityRenderDispatcher().setRenderShadow(true);
                Lighting.setupFor3DItems();
                remotePlayer.yBodyRot = prevBody;
                remotePlayer.yBodyRotO = prevBodyO;
                remotePlayer.setYRot(prevYaw);
                remotePlayer.setXRot(prevPitch);
                remotePlayer.yHeadRot = prevHead;
                remotePlayer.yHeadRotO = prevHeadO;
                remotePlayer.walkAnimation.setSpeed(prevWalkSpeed);
                remotePlayer.attackAnim = prevAttack;
                remotePlayer.oAttackAnim = prevOAttack;
                remotePlayer.setInvisible(prevInv);
            }
        } else {
            // Cyan-violet holographic visitor silhouette when across dimension / outside client tracking range
            int bodyH = Math.max(18, Math.round(scale * 1.45f));
            int halfW = Math.max(5, Math.round(scale * 0.24f));
            g.fill(drawX - halfW, drawY - bodyH, drawX + halfW, drawY, 0xAA3BE8FF);
            g.fill(drawX - halfW + 1, drawY - bodyH + 1, drawX + halfW - 1, drawY - bodyH + halfW * 2, 0xCC99AAFF);
        }

        if (displayName != null && !displayName.isEmpty()) {
            Minecraft mc = Minecraft.getInstance();
            int nameY = drawY - Math.round(scale * 2.05f) - 10;
            int nw = mc.font.width(displayName) + 8;
            g.fill(drawX - nw / 2, nameY - 2, drawX + nw / 2, nameY + 9, 0x99070C18);
            g.fill(drawX - nw / 2, nameY - 2, drawX + nw / 2, nameY - 1, 0xCC66EEFF);
            g.drawCenteredString(mc.font, displayName, drawX, nameY, 0xFFE6FAFF);
        }
    }

    public static void renderDesktopMob(GuiGraphics g, LivingEntity entity, DesktopSandboxState.DesktopMob mob,
                                        int scale, float groundY) {
        float alt = Math.max(0.0f, groundY - mob.y);
        drawSoftContactShadow(g, mob.x, Math.max(mob.y, groundY), 15.0f, alt);

        float bodyYaw = mob.facingRight ? 110.0f : 250.0f;
        float leanDeg = mob.kicked ? Mth.clamp(mob.vx * 2.5f, -32.0f, 32.0f)
                : Mth.clamp(mob.vx * 1.4f, -14.0f, 14.0f);

        Quaternionf poseRot = new Quaternionf()
                .rotateZ((float) Math.PI + leanDeg * Mth.DEG_TO_RAD);
        Quaternionf camRot = new Quaternionf();

        float prevBody = entity.yBodyRot;
        float prevBodyO = entity.yBodyRotO;
        float prevYaw = entity.getYRot();
        float prevPitch = entity.getXRot();
        float prevHead = entity.yHeadRot;
        float prevHeadO = entity.yHeadRotO;
        boolean prevInv = entity.isInvisible();

        entity.setInvisible(false);
        entity.yBodyRot = bodyYaw;
        entity.yBodyRotO = bodyYaw;
        entity.setYRot(bodyYaw);
        entity.setXRot(0.0f);
        entity.yHeadRot = bodyYaw;
        entity.yHeadRotO = bodyYaw;
        entity.walkAnimation.setSpeed(mob.onGround && Math.abs(mob.vx) > 0.25f ? 0.75f : 0.15f);
        entity.walkAnimation.update(0.55f, 0.35f);

        boolean mobFailed = false;
        Minecraft mc = Minecraft.getInstance();
        g.flush();
        GuiGraphics isolatedG = new GuiGraphics(mc, g.bufferSource());
        isolatedG.pose().last().pose().set(g.pose().last().pose());
        isolatedG.pose().last().normal().set(g.pose().last().normal());
        try {
            InventoryScreen.renderEntityInInventory(
                    isolatedG, Math.round(mob.x), Math.round(mob.y), scale, new org.joml.Vector3f(), poseRot, camRot, entity);
        } catch (Throwable ignored) {
            mobFailed = true;
        } finally {
            try {
                isolatedG.flush();
            } catch (Throwable ignoredFlush) {
            }
            mc.getEntityRenderDispatcher().setRenderShadow(true);
            Lighting.setupFor3DItems();
            entity.yBodyRot = prevBody;
            entity.yBodyRotO = prevBodyO;
            entity.setYRot(prevYaw);
            entity.setXRot(prevPitch);
            entity.yHeadRot = prevHead;
            entity.yHeadRotO = prevHeadO;
            entity.setInvisible(prevInv);
        }
        if (mobFailed) {
            int mx = Math.round(mob.x);
            int my = Math.round(mob.y);
            int hw = Math.max(6, Math.round(scale * 0.28f));
            int h = Math.max(16, Math.round(scale * 1.35f));
            g.fill(mx - hw, my - h, mx + hw, my, 0xCCFF4477);
            g.fill(mx - hw + 1, my - h + 1, mx + hw - 1, my - 1, 0xCC220B1C);
        }
    }

    public static void drawSoftContactShadow(GuiGraphics g, float cx, float cy, float baseRadius, float heightAboveGround) {
        float distFade = Mth.clamp(1.0f - heightAboveGround / 220.0f, 0.18f, 1.0f);
        float rx = baseRadius * (0.55f + 0.45f * distFade);
        float ry = Math.max(2.0f, rx * 0.24f);
        int centerA = Math.round(135.0f * distFade);

        Matrix4f mat = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder bb = null;
        try {
            bb = Meshes.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            int segs = 16;
            for (int i = 0; i < segs; i++) {
                float a0 = (i / (float) segs) * Mth.TWO_PI;
                float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
                Meshes.vertex(bb, mat, cx, cy, 0.0f).setColor(4, 6, 14, centerA);
                Meshes.vertex(bb, mat, cx + Mth.cos(a0) * rx, cy + Mth.sin(a0) * ry, 0.0f).setColor(4, 6, 14, 0);
                Meshes.vertex(bb, mat, cx + Mth.cos(a1) * rx, cy + Mth.sin(a1) * ry, 0.0f).setColor(4, 6, 14, 0);
            }
            BufferUploader.drawWithShader(Meshes.end(bb));
        } finally {
            if (Meshes.building(bb)) {
                Meshes.abort();
            }
            RenderSystem.disableBlend();
        }
    }
}

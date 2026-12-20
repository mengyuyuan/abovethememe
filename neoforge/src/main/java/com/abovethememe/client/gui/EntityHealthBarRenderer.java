package com.abovethememe.client.gui;

import com.abovethememe.port.Meshes;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.client.desktop.DesktopWalkController;
import com.abovethememe.client.shader.DesktopTearPass;
import com.abovethememe.config.ClientConfig;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.item.KindnessSwordItem;
import com.abovethememe.item.SeveredHealthBarItem;
import com.abovethememe.util.EntityUtils;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class EntityHealthBarRenderer {
    private static LivingEntity cachedTarget;
    private static long lastTargetSeenMs;

    private EntityHealthBarRenderer() {
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        cachedTarget = null;
        lastTargetSeenMs = 0L;
    }

    @SubscribeEvent
    public static void onRenderOverlayPost(RenderGuiLayerEvent.Post event) {
        if (com.abovethememe.photo.Viewer.lost()) return;
        if (!event.getName().equals(VanillaGuiLayers.CROSSHAIR)
                || DesktopWalkController.isActive()
                || DesktopTearPass.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null || mc.options.hideGui || mc.screen != null) {
            return;
        }

        boolean canInspect = ConceptSight.canSee(player);
        boolean hasTool = canInspect || com.abovethememe.item.AuthorBrushItem.hasAuthorBrushInInventory(player);
        boolean holdingBlade = ConceptBladeAttachment.isConceptBlade(player.getMainHandItem())
                || ConceptBladeAttachment.isConceptBlade(player.getOffhandItem());
        boolean playerMemeBlind = player.getMainHandItem().getItem() instanceof KindnessSwordItem
                || KindnessCapabilityProvider.get(player).map(c -> c.isInfected() || c.isSwordHost()).orElse(false);

        if (!hasTool && !playerMemeBlind) {
            cachedTarget = null;
            return;
        }
        LivingEntity aimed = raycastLiving(mc, player, 24.0);
        if (aimed != null) {
            cachedTarget = aimed;
            lastTargetSeenMs = System.currentTimeMillis();
        } else if (cachedTarget != null) {
            if (!cachedTarget.isAlive() || cachedTarget.level() != mc.level
                    || System.currentTimeMillis() - lastTargetSeenMs > 2200L) {
                cachedTarget = null;
            } else {
                aimed = cachedTarget;
            }
        }

        if (aimed == null) {
            return;
        }

        ISeveredCapability cap = canInspect ? SeveredCapabilityProvider.get(aimed).orElse(null) : null;
        boolean damagedOrSevered = aimed.getHealth() < aimed.getMaxHealth() - 0.05f
                || (cap != null && (cap.getSeveredJsonMask() != 0 || cap.getMaxHealthCutFactor() < 0.999));
        if (!holdingBlade && !damagedOrSevered && !playerMemeBlind) {
            return;
        }

        renderTargetHudBar(event.getGuiGraphics(), mc, aimed, cap, net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledWidth());
    }

    private static void renderTargetHudBar(GuiGraphics g, Minecraft mc, LivingEntity target,
                                           ISeveredCapability cap, int sw) {
        float hp = Math.max(0.0f, target.getHealth());
        float maxHp = Math.max(1.0f, target.getMaxHealth());
        double cutFactor = cap != null ? Mth.clamp(cap.getMaxHealthCutFactor(), 0.01, 1.0) : 1.0;
        float originalEstimatedMax = (float) (maxHp / cutFactor);

        ResourceLocation regId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        String modNs = regId != null ? regId.getNamespace() : "minecraft";
        String title = target.getDisplayName().getString();
        int titleColor = 0xFFF2FBFF;
        boolean memePolluted = (!ClientConfig.SPEC.isLoaded() || ClientConfig.ENABLE_TOOLTIP_POLLUTION.get())
                && mc.player != null
                && KindnessCapabilityProvider.get(mc.player).map(c -> c.isInfected() || c.isSwordHost()).orElse(false)
                && (target instanceof Enemy || target.getType().getCategory() == MobCategory.MONSTER);
        if (memePolluted) {
            String prefix = switch (Math.abs(target.getId()) % 4) {
                case 0 -> "眼神孤独的 ";
                case 1 -> "看起来好痛的 ";
                case 2 -> "渴望拥抱的 ";
                default -> "在悄悄哭泣的 ";
            };
            title = prefix + title;
            titleColor = 0xFFFFD6E8;
        }

        int boxW = 216;
        int boxH = 34;
        int x = (sw - boxW) / 2;
        int y = 12;
        if (x < 184 && mc.player != null && com.abovethememe.core.authorbrush.BrushTraces.held(mc.player)) {
            if (sw >= 184 + boxW + 10) x = 184;
            else y = 42;
        }

        // Pixel-glass panel
        g.fill(x, y, x + boxW, y + boxH, 0x7A10192D);
        g.fill(x + 1, y + 1, x + boxW - 1, y + boxH - 1, 0x2692DCFF);
        g.fill(x, y, x + boxW, y + 1, 0xCCFFFFFF);
        g.fill(x, y + 1, x + 1, y + boxH, 0xAAFFFFFF);
        g.fill(x, y + boxH - 1, x + boxW, y + boxH, 0xAA8866FF);

        // Name + [modNamespace]
        String nsBadge = "[" + modNs + "]";
        int nsW = mc.font.width(nsBadge);
        g.drawString(mc.font, title, x + 7, y + 4, titleColor);
        g.drawString(mc.font, nsBadge, x + boxW - nsW - 7, y + 4, 0xFF8BE5FF);

        // Health bar track
        int barX = x + 7;
        int barY = y + 16;
        int barW = boxW - 14;
        int barH = 8;
        g.fill(barX, barY, barX + barW, barY + barH, 0xCC0A0F1A);

        // Ghost region representing severed Max HP portion
        int activeMaxPx = cutFactor < 0.995
                ? Math.max(10, Math.round(barW * (float) cutFactor))
                : barW;
        if (activeMaxPx < barW) {
            g.fill(barX + activeMaxPx, barY + 1, barX + barW, barY + barH - 1, 0x44FF55CC);
            g.fill(barX + activeMaxPx, barY - 1, barX + activeMaxPx + 1, barY + barH + 1, 0xEEFFFFFF);
        }

        float fillFrac = Mth.clamp(hp / maxHp, 0.0f, 1.0f);
        int fillPx = Math.round(activeMaxPx * fillFrac);
        int barCol = maxHp >= 150.0f ? 0xFFE0359B : (maxHp >= 60.0f ? 0xFFFF9A2E : 0xFF39E57A);
        if (fillPx > 0) {
            g.fill(barX, barY + 1, barX + fillPx, barY + barH - 1, barCol);
            g.fill(barX, barY + 1, barX + fillPx, barY + 2, 0x66FFFFFF);
        }

        String hpText = String.format(Locale.ROOT, "%.1f / %.1f HP", hp, maxHp);
        if (cutFactor < 0.995) {
            hpText += String.format(Locale.ROOT, "  (原%.0f)", originalEstimatedMax);
        }
        g.drawCenteredString(mc.font, hpText, x + boxW / 2, barY, 0xFFFFFFFF);

        // Real severed-trait badges below the bar if any
        if (cap != null && cap.getSeveredJsonMask() != 0) {
            List<String> tags = buildTraitBadgeKeys(cap);
            if (!tags.isEmpty()) {
                int bx = x;
                int by = y + boxH + 3;
                for (String key : tags) {
                    Component badge = Component.translatable(key);
                    int bw = mc.font.width(badge) + 8;
                    if (bx + bw > x + boxW + 20) {
                        bx = x;
                        by += 13;
                    }
                    g.fill(bx, by, bx + bw, by + 11, 0x99261038);
                    g.fill(bx, by, bx + bw, by + 1, 0xAAFF77CC);
                    g.drawString(mc.font, badge, bx + 4, by + 2, 0xFFFFCCEE);
                    bx += bw + 3;
                }
            }
        }
    }

    private static List<String> buildTraitBadgeKeys(ISeveredCapability cap) {
        List<String> keys = new ArrayList<>();
        if (cap.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES)) keys.add("hud.abovethememe.badge.no_immunities");
        if (cap.hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS)) keys.add("hud.abovethememe.badge.no_physics");
        if (cap.hasSeveredTrait(ISeveredCapability.TRAIT_ATTRIBUTES)) keys.add("hud.abovethememe.badge.no_attributes");
        if (cap.hasSeveredTrait(ISeveredCapability.TRAIT_LOOT_TABLE)) keys.add("hud.abovethememe.badge.no_loot");
        if (cap.hasSeveredTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE)) keys.add("hud.abovethememe.badge.no_texture");
        if (cap.hasSeveredTrait(ISeveredCapability.TRAIT_AI_GOALS)) keys.add("hud.abovethememe.badge.no_ai");
        return keys;
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        if (DesktopWalkController.isActive() || DesktopTearPass.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }

        boolean canInspect = ConceptSight.canSee(player);
        boolean hasTool = canInspect || com.abovethememe.item.AuthorBrushItem.hasAuthorBrushInInventory(player);
        boolean holdingBlade = ConceptBladeAttachment.isConceptBlade(player.getMainHandItem())
                || ConceptBladeAttachment.isConceptBlade(player.getOffhandItem());

        if (!hasTool) return;
        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        PoseStack pose = event.getPoseStack();
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();

        // 1. 3D floating health bars above nearby mobs (only shown to Knife/Brush holders)
        boolean drewAny = false;
        boolean reading=TraitSeverScreen.readingWorld();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof LivingEntity living && living.isAlive() && living != player) {
                if (reading) continue;
                double distSq = living.distanceToSqr(player);
                if (distSq > 16.0 * 16.0) {
                    continue;
                }
                ISeveredCapability cap = canInspect ? SeveredCapabilityProvider.get(living).orElse(null) : null;
                boolean damagedOrSevered = living.getHealth() < living.getMaxHealth() - 0.05f
                        || (cap != null && (cap.getSeveredJsonMask() != 0 || cap.getMaxHealthCutFactor() < 0.999));
                if (!holdingBlade && !damagedOrSevered) {
                    continue;
                }
                renderWorldLivingBar(pose, buf, camera, camPos, mc, living, cap, pt);
                drewAny = true;
            } else if (canInspect && e instanceof ItemEntity itemEnt && itemEnt.isAlive()
                    && itemEnt.getItem().getItem() instanceof SeveredHealthBarItem) {
                if (itemEnt.distanceToSqr(player) <= 20.0 * 20.0) {
                    renderDroppedHealthBarVfx(pose, buf, camera, camPos, mc, itemEnt, pt);
                    drewAny = true;
                }
            }
        }
        if (drewAny) {
            buf.endBatch();
        }
    }

    private static void renderWorldLivingBar(PoseStack pose, MultiBufferSource.BufferSource buf,
                                             Camera camera, Vec3 camPos, Minecraft mc,
                                             LivingEntity living, ISeveredCapability cap, float pt) {
        double lx = Mth.lerp(pt, living.xo, living.getX()) - camPos.x;
        double ly = Mth.lerp(pt, living.yo, living.getY()) + living.getBbHeight() + 0.58 - camPos.y;
        double lz = Mth.lerp(pt, living.zo, living.getZ()) - camPos.z;

        float hp = Math.max(0.0f, living.getHealth());
        float maxHp = Math.max(1.0f, living.getMaxHealth());
        double cutFactor = cap != null ? Mth.clamp(cap.getMaxHealthCutFactor(), 0.01, 1.0) : 1.0;

        pose.pushPose();
        try {
            pose.translate(lx, ly, lz);
            pose.mulPose(camera.rotation());
            pose.scale(-0.022f, -0.022f, 0.022f);

            float halfW = 28.0f;
            float barH = 4.2f;
            Matrix4f mat = pose.last().pose();

            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            BufferBuilder bb = null;
            try {
                RenderSystem.setShader(GameRenderer::getPositionColorShader);

                bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                emitQuad(bb, mat, -halfW - 1, -barH * 0.5f - 1, halfW + 1, barH * 0.5f + 1, 12, 18, 32, 195);

                float activeW = (halfW * 2.0f) * (float) cutFactor;
                if (cutFactor < 0.995) {
                    emitQuad(bb, mat, -halfW + activeW, -barH * 0.5f, halfW, barH * 0.5f, 255, 80, 195, 75);
                }
                float fillFrac = Mth.clamp(hp / maxHp, 0.0f, 1.0f);
                float fillW = activeW * fillFrac;
                int r = maxHp >= 150.0f ? 230 : (maxHp >= 60.0f ? 255 : 65);
                int gCol = maxHp >= 150.0f ? 55 : (maxHp >= 60.0f ? 155 : 230);
                int bCol = maxHp >= 150.0f ? 155 : (maxHp >= 60.0f ? 45 : 120);
                if (fillW > 0.2f) {
                    emitQuad(bb, mat, -halfW, -barH * 0.5f, -halfW + fillW, barH * 0.5f, r, gCol, bCol, 240);
                }
                com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                        Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);
            } finally {
                if (Meshes.building(bb)) {
                    Meshes.abort();
                }
                RenderSystem.enableCull();
                RenderSystem.disableBlend();
            }

            String txt = String.format(Locale.ROOT, "%.0f / %.0f", hp, maxHp);
            float tx = -mc.font.width(txt) * 0.5f;
            mc.font.drawInBatch(txt, tx, -11.5f, 0xFFF2FBFF, true, mat, buf, Font.DisplayMode.NORMAL, 0x550A1220, LightTexture.FULL_BRIGHT);
        } finally {
            pose.popPose();
        }
    }

    private static void renderDroppedHealthBarVfx(PoseStack pose, MultiBufferSource.BufferSource buf,
                                                  Camera camera, Vec3 camPos, Minecraft mc,
                                                  ItemEntity itemEnt, float pt) {
        ItemStack stack = itemEnt.getItem();
        float severedHp = SeveredHealthBarItem.getSeveredHp(stack);
        int col = SeveredHealthBarItem.getBarColorRgb(stack);
        int r = (col >> 16) & 0xFF;
        int gr = (col >> 8) & 0xFF;
        int b = col & 0xFF;

        double ix = Mth.lerp(pt, itemEnt.xo, itemEnt.getX()) - camPos.x;
        double iy = Mth.lerp(pt, itemEnt.yo, itemEnt.getY()) + 0.68 - camPos.y;
        double iz = Mth.lerp(pt, itemEnt.zo, itemEnt.getZ()) - camPos.z;

        pose.pushPose();
        try {
            pose.translate(ix, iy, iz);
            pose.mulPose(camera.rotation());
            pose.scale(-0.02f, -0.02f, 0.02f);

            Matrix4f mat = pose.last().pose();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            BufferBuilder bb = null;
            try {
                RenderSystem.setShader(GameRenderer::getPositionColorShader);

                bb = Meshes.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                emitQuad(bb, mat, -20.0f, -2.2f, 20.0f, 2.2f, 15, 10, 24, 210);
                emitQuad(bb, mat, -19.0f, -1.5f, 19.0f, 1.5f, r, gr, b, 245);
                emitQuad(bb, mat, -19.0f, -1.5f, 19.0f, -0.5f, 255, 255, 255, 120);
                com.abovethememe.client.shader.ShaderCompatBridge.drawVfxBuffer(
                        Meshes.end(bb), com.abovethememe.client.shader.ShaderCompatBridge.VfxRenderMode.TRANSLUCENT);
            } finally {
                if (Meshes.building(bb)) {
                    Meshes.abort();
                }
                RenderSystem.enableCull();
                RenderSystem.disableBlend();
            }

            String label = String.format(Locale.ROOT, "%.1f HP", severedHp);
            mc.font.drawInBatch(label, -mc.font.width(label) * 0.5f, -11.0f, 0xFFFFD8EC, true, mat, buf,
                    Font.DisplayMode.NORMAL, 0x66120618, LightTexture.FULL_BRIGHT);
        } finally {
            pose.popPose();
        }
    }

    private static LivingEntity raycastLiving(Minecraft mc, Player player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 end = eye.add(look.scale(range));
        AABB search = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.2);
        LivingEntity best = null;
        double bestDist = range + 1.0;
        for (Entity e : mc.level.getEntities(player, search, ent -> ent.isAlive() && ent != player)) {
            LivingEntity liv = EntityUtils.unwrapLiving(e);
            if (liv != null) {
                Optional<Vec3> hit = e.getBoundingBox().inflate(0.35).clip(eye, end);
                if (hit.isPresent()) {
                    double d = eye.distanceTo(hit.get());
                    if (d < bestDist) {
                        bestDist = d;
                        best = liv;
                    }
                }
            }
        }
        return best;
    }

    private static void emitQuad(BufferBuilder bb, Matrix4f mat,
                                 float x0, float y0, float x1, float y1,
                                 int r, int g, int b, int a) {
        Meshes.vertex(bb, mat, x0, y0, 0.0f).setColor(r, g, b, a);
        Meshes.vertex(bb, mat, x1, y0, 0.0f).setColor(r, g, b, a);
        Meshes.vertex(bb, mat, x1, y1, 0.0f).setColor(r, g, b, a);
        Meshes.vertex(bb, mat, x0, y1, 0.0f).setColor(r, g, b, a);
    }
}

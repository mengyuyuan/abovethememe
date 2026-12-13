package com.abovethememe.client.slice;

import com.abovethememe.port.Meshes;

import com.abovethememe.AboveTheMemeMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Additional passes share the exact triangulation of the terrain-conforming liquid surface. */
final class FluidSurfaceOverlay {
    private static final ResourceLocation REFLECTION = ResourceLocation.fromNamespaceAndPath(
            AboveTheMemeMod.MOD_ID, "textures/misc/white.png");
    private final PoseStack.Pose pose;
    private final int light, sectors, center;
    private final float centerY;
    private final float[][] x, y, z;
    private final float[] u, v;
    private final int[] alpha;
    private final int[] shade;

    private FluidSurfaceOverlay(PoseStack.Pose pose, int light, float centerY, float[][] x, float[][] y, float[][] z) {
        this.pose = pose;
        this.light = light;
        this.x = x;
        this.y = y;
        this.z = z;
        this.centerY = centerY;
        sectors = x[0].length;
        center = x.length * sectors;
        u = new float[center + 1];
        v = new float[center + 1];
        alpha = new int[center + 1];
        shade = new int[center + 1];
        java.util.Arrays.fill(shade, 255);
    }

    static void render(LivingEntity entity, float partialTick, PoseStack.Pose pose, MultiBufferSource buffers,
                       int light, FluidAppearance material, float melt, float time, float radius, float span,
                       float centerY, float[][] x, float[][] y, float[][] z) {
        FluidSurfaceOverlay mesh = new FluidSurfaceOverlay(pose, light, centerY, x, y, z);
        if (entity instanceof AbstractClientPlayer player && !player.isInvisible() && melt > 0.25f) {
            mesh.skin(player, partialTick, buffers, material, melt, time, radius);
        }
        // Different batches keep the thin reflective film out of the atlas quad depth sort.
        // Adjacent rings otherwise occlude the pigment underneath them at oblique angles.
        VertexConsumer atlas = buffers.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS, false));
        mesh.current(atlas, material, time, span);
        VertexConsumer film = buffers.getBuffer(RenderType.entityTranslucent(REFLECTION));
        mesh.reflection(film, material, entity, partialTick, time);
    }

    // Refract the player's own face and outer skin layer under the current. Rotating the
    // projection with head yaw keeps the eyes oriented where the player looks.
    private void skin(AbstractClientPlayer player, float pt, MultiBufferSource buffers, FluidAppearance material,
                      float melt, float time, float radius) {
        float yaw = Mth.rotLerp(pt, player.yHeadRotO, player.yHeadRot) * Mth.DEG_TO_RAD;
        float sin = Mth.sin(yaw), cos = Mth.cos(yaw);
        float strength = (melt - 0.25f) / 0.75f * material.alpha() * 0.56f;
        for (int i = 0; i <= center; i++) {
            float dx = i == center ? 0 : x[i / sectors][i % sectors] / radius;
            float dz = i == center ? 0 : z[i / sectors][i % sectors] / radius;
            float fx = dx * cos + dz * sin + 0.022f * Mth.sin(time * 0.17f + dz * 6);
            float fz = dz * cos - dx * sin + 0.019f * Mth.cos(time * 0.15f - dx * 8);
            u[i] = Mth.clamp(12 + 8 * fx, 8.04f, 15.96f) / 64;
            v[i] = Mth.clamp(12 + 8 * fz, 8.04f, 15.96f) / 64;
            float fade = Mth.clamp((0.34f - dx * dx - dz * dz) * 4.6f, 0, 1);
            alpha[i] = Math.round(strength * fade);
        }
        VertexConsumer skin = buffers.getBuffer(RenderType.entityTranslucent(player.getSkin().texture()));
        int r = 176 + material.red() * 79 / 255;
        int g = 176 + material.green() * 79 / 255;
        int b = 176 + material.blue() * 79 / 255;
        draw(skin, r, g, b, 0.0015f);
        if (player.isModelPartShown(PlayerModelPart.HAT)) {
            for (int i = 0; i <= center; i++) u[i] += 32.0f / 64;
            draw(skin, r, g, b, 0.003f);
        }
    }

    private void current(VertexConsumer atlas, FluidAppearance material, float time, float span) {
        TextureAtlasSprite flow = material.flow();
        for (int i = 0; i <= center; i++) {
            float dx = i == center ? 0 : x[i / sectors][i % sectors] / span;
            float dz = i == center ? 0 : z[i / sectors][i % sectors] / span;
            float ripple = Mth.sin(time * 0.10f + 5 * dx - 3 * dz);
            float swell = Mth.cos(time * 0.065f + 4 * dz + 2 * dx);
            u[i] = flow.getU(8 + 6 * dx + 0.65f * ripple);
            v[i] = flow.getV(8 + 6 * dz + 0.85f * swell);
            alpha[i] = Math.round(material.alpha() * (0.24f + 0.08f * ripple + 0.065f * swell));
        }
        draw(atlas, material.red(), material.green(), material.blue(), 0.0045f);
    }

    private void reflection(VertexConsumer film, FluidAppearance material, LivingEntity entity, float pt, float time) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition().subtract(entity.getPosition(pt));
        float sun = entity.level().getSunAngle(pt);
        float dir = Mth.cos(sun) < 0 ? -1 : 1;
        float sky = LightTexture.sky(light) / 15.0f;
        float shine = sky * (dir < 0 ? 0.12f : 0.48f) * (1 - entity.level().getRainLevel(pt));
        float sunX = -dir * Mth.sin(sun), sunY = dir * Mth.cos(sun);
        Vector3f n = new Vector3f(), radial = new Vector3f(), view = new Vector3f(), half = new Vector3f();
        for (int i = 0; i <= center; i++) {
            n.set(0, 1, 0);
            view.set((float) eye.x, (float) eye.y, (float) eye.z);
            if (i != center) {
                int r = i / sectors, s = i % sectors;
                int prev = (s + sectors - 1) % sectors, next = (s + 1) % sectors;
                int outer = Math.min(r + 1, x.length - 1);
                view.sub(x[r][s], y[r][s], z[r][s]);
                radial.set(x[outer][s], y[outer][s], z[outer][s]);
                if (r == 0) radial.sub(0, centerY, 0);
                else radial.sub(x[r - 1][s], y[r - 1][s], z[r - 1][s]);
                n.set(x[r][next] - x[r][prev], y[r][next] - y[r][prev], z[r][next] - z[r][prev]).cross(radial);
                // Clipping at a wall or slice can collapse a whole row of vertices.
                if (n.y < 1.0e-6f) n.set(0, 1, 0);
                else n.normalize();
            } else {
                view.y -= centerY;
            }
            float px = i == center ? 0 : x[i / sectors][i % sectors];
            float pz = i == center ? 0 : z[i / sectors][i % sectors];
            n.add(0.06f * Mth.cos(time * 0.13f + px * 7 - pz * 5), 0,
                    0.055f * Mth.sin(time * 0.18f + pz * 6 + px * 8)).normalize();
            if (view.lengthSquared() < 1.0e-8f) view.set(0, 1, 0);
            else view.normalize();
            half.set(view).add(sunX, sunY, 0);
            float spec = half.lengthSquared() < 1.0e-8f ? 0 : Mth.clamp(half.normalize().dot(n), 0, 1);
            float facing = Mth.clamp(n.dot(view), 0, 1);
            float horizon = Math.max(0, 1 - Math.abs(2 * facing * n.y - view.y - 0.12f));
            float fresnel = 0.018f + 0.32f * (float) Math.pow(1 - facing, 4);
            float reflection = fresnel + shine * (float) Math.pow(spec, 40)
                    + sky * 0.18f * (float) Math.pow(horizon, 6);
            // Combine absorption through the sloped rim and reflected light in a single film.
            float shadow = 0.32f * (1 - n.y) + 0.14f * (1 - Math.max(0, n.x * sunX + n.y * sunY));
            float opacity = reflection + (1 - reflection) * shadow;
            alpha[i] = Math.round(material.alpha() * opacity);
            shade[i] = Math.round(255 * reflection / opacity);
            u[i] = v[i] = 0.5f;
        }
        draw(film, 239, 246, 255, 0.006f);
    }

    private void draw(VertexConsumer buffer, int red, int green, int blue, float lift) {
        for (int i = 0; i < center; i++) {
            int next = (i + 1) % sectors == 0 ? i + 1 - sectors : i + 1;
            int a = i < sectors ? center : i - sectors;
            int b = i < sectors ? center : next - sectors;
            if ((alpha[a] | alpha[b] | alpha[next] | alpha[i]) == 0) continue;
            vertex(buffer, a, red, green, blue, lift);
            vertex(buffer, b, red, green, blue, lift);
            vertex(buffer, next, red, green, blue, lift);
            vertex(buffer, i, red, green, blue, lift);
        }
    }

    private void vertex(VertexConsumer buffer, int i, int red, int green, int blue, float lift) {
        int r = i / sectors, s = i % sectors;
        float px = i == center ? 0 : x[r][s];
        float py = i == center ? centerY : y[r][s];
        float pz = i == center ? 0 : z[r][s];
        int value = shade[i];
        Meshes.vertex(buffer, pose.pose(), px, py + lift, pz)
                .setColor(red * value / 255, green * value / 255, blue * value / 255, alpha[i])
                .setUv(u[i], v[i]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, 0, 1, 0);
    }
}

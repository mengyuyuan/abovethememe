package com.abovethememe.client;

import com.abovethememe.port.Meshes;

import com.abovethememe.client.shader.ShaderCompatBridge;
import com.abovethememe.config.ClientConfig;
import com.abovethememe.entity.WirePulseEntity;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;

/** The light follows the rider's actual position and the connected branches of the wire. */
public final class WirePulseRenderer extends EntityRenderer<WirePulseEntity> {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 X = new Vec3(1, 0, 0);
    private static final Vec3 Z = new Vec3(0, 0, 1);
    private static final int TAIL_TICKS = 9;
    private record Sample(int tick, Vec3 pos) {}
    private final Map<WirePulseEntity, ArrayDeque<Sample>> paths = new WeakHashMap<>();

    /** Emissive pass with normal world depth testing. Never write a transparent halo into the depth buffer. */
    private static final class Light extends RenderType {
        private Light() {
            super("abovethememe_wire_light", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS,
                    32768, false, false, () -> {}, () -> {});
        }
        static final RenderType TYPE = create("abovethememe_wire_light", DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS, 32768, false, false, CompositeState.builder()
                        .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));
    }

    public WirePulseRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0;
    }

    @Override
    public ResourceLocation getTextureLocation(WirePulseEntity pulse) {
        return InventoryMenu.BLOCK_ATLAS;
    }

    @Override
    public void render(WirePulseEntity pulse, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        if (ShaderCompatBridge.isRenderingShadowPass()) return;
        Vec3 origin = pulse.getPosition(partialTick);
        Vec3 eye = entityRenderDispatcher.camera.getPosition().subtract(origin);
        double distSq = eye.lengthSqr();
        if (distSq < 0.002) return;
        float time = pulse.tickCount + partialTick;
        boolean live = pulse.powered();
        float density = ClientConfig.getVfxDensityMultiplier();
        var q = entityRenderDispatcher.cameraOrientation();
        Vec3 right = new Vec3(q.transformPositiveX(new Vector3f()));
        Vec3 up = new Vec3(q.transformPositiveY(new Vector3f()));
        var fx = new Glow(pose.last().pose(), buffers.getBuffer(Light.TYPE), eye,
                live ? 0xff2a08 : 0x4093c5, live ? 0xffb264 : 0x90dbff);
        float beat = 0.94f + 0.06f * Mth.sin(time * (live ? 1.12f : 0.31f));
        Vec3 core = UP.scale(0.043 + 0.018 * Mth.sin(time * 0.43f));
        if (distSq < 0.36) {
            // The camera may be just above the wire in a tunnel or in first person.
            // Keep the near plane clear, with only contact light and advancing arcs visible.
            fx.halo(UP.scale(-0.018), X, Z, 0.30, 0.30, fx.hot, 0.25f);
        } else {
            fx.halo(UP.scale(-0.018), X, Z, 0.58, 0.58, fx.hot, live ? 0.59f : 0.19f);
            fx.halo(core, right, up, 0.38, 0.38, fx.hot, beat * (live ? 0.74f : 0.31f));
            fx.halo(core, right, up, 0.19, 0.19, fx.warm, beat * (live ? 0.79f : 0.48f));
            fx.halo(core, right, up, 0.082, 0.082, 0xfff6ee, beat * 0.89f);
            fx.halo(core, right, up, 0.42, 0.025, fx.warm, beat * 0.78f);
        }
        if (distSq > 32 * 32) return;
        trail(fx, pulse, origin, core, partialTick, live);
        if (distSq > 18 * 18) return;

        int seed = pulse.getId() * 97;
        int segments = density > 0.6f ? 10 : 6;
        var pos = BlockPos.containing(origin);
        boolean connected = false;
        if (pulse.delayRemaining() > 0) {
            // Charge creeps up the two pins until the repeater passes the signal on.
            Vec3 axis = Vec3.atLowerCornerOf(pulse.heading().getNormal());
            Vec3 pin = UP.scale(0.255);
            for (int side : new int[]{-1, 1}) {
                Vec3 cap = pin.add(axis.scale(side * 0.295));
                fx.arc(core, cap, time, seed + 911 * side, live ? 0.85f : 0.50f, 7);
                fx.halo(cap, right, up, 0.13, 0.13, fx.warm, beat * 0.60f);
            }
            return;
        }
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos next = WirePulseEntity.neighbor(pulse.level(), pos, dir);
            if (next == null) continue;
            connected = true;
            Vec3 destination = Vec3.atBottomCenterOf(next).add(0, 0.065, 0).subtract(origin);
            boolean forward = pulse.heading() == dir;
            int pattern = seed + dir.get3DDataValue() * 173;
            float phase = Mth.frac(time * (live ? 0.12f : 0.06f) + pattern * 0.43f);
            boolean back = dir == pulse.heading().getOpposite();
            float amplitude = (live ? 1 : 0.56f) * (forward ? 1 : back ? 0.58f : 0.80f);
            double reach = Math.min(1.0, (forward ? 0.94 : back ? 0.55 : 0.79) / Math.max(0.01, destination.length()));
            Vec3 end = core.lerp(destination, reach * (0.62 + 0.37 * phase));
            fx.arc(core, end, time, pattern, amplitude, segments);
            if (!back) {
                Vec3 tip = core.lerp(destination, reach * phase);
                fx.halo(tip, right, up, 0.092, 0.092, fx.warm, Mth.sin(phase * Mth.PI) * 0.76f);
            }
        }
        if (distSq < 0.36) return;
        // Short, self-returning corona. Its height follows the charge, not the camera.
        int n = live ? Math.round(density * 4) : 1;
        for (int i = 0; i < n; ++i) {
            float a = time * 0.24f + i * 2.4f + seed;
            double r = (connected ? 0.17 : 0.21) * (live ? 1 : 0.6);
            Vec3 end = new Vec3(Mth.cos(a) * r, 0.07 + 0.085 * Mth.cos(1.7f * a), Mth.sin(a) * r);
            fx.arc(core.lerp(end, 0.27), end, time, seed + 83 * i, live ? 0.60f : 0.38f, 5);
        }
    }

    private void trail(Glow fx, WirePulseEntity pulse, Vec3 origin, Vec3 core, float partial, boolean live) {
        var path = paths.computeIfAbsent(pulse, e -> new ArrayDeque<>());
        int tick = pulse.tickCount;
        if (!path.isEmpty() && (tick < path.getFirst().tick || origin.distanceToSqr(path.getFirst().pos) > 2.25))
            path.clear();
        while (!path.isEmpty() && tick - path.getLast().tick >= TAIL_TICKS) path.removeLast();
        if (path.isEmpty() || path.getFirst().tick < tick) path.addFirst(new Sample(tick, origin));
        Vec3 start = core;
        for (var sample : path) {
            float fade = 1 - (tick + partial - sample.tick) / TAIL_TICKS;
            Vec3 point = sample.pos.subtract(origin).add(0, 0.017 + 0.018 * fade, 0);
            if (point.horizontalDistanceSqr() < 0.001) continue;
            fx.ribbon(start, point, 0.078 * fade, fx.hot, (live ? 0.52f : 0.32f) * fade);
            fx.ribbon(start, point, 0.021 * fade, fx.warm, 0.84f * fade);
            start = point;
        }
    }

    private record Glow(Matrix4f matrix, VertexConsumer out, Vec3 eye, int hot, int warm) {
        private void vertex(Vec3 p, int rgb, float alpha) {
            Meshes.vertex(out, matrix, (float) p.x, (float) p.y, (float) p.z)
                    .setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, (int) (255 * alpha));
        }

        private void halo(Vec3 p, Vec3 x, Vec3 y, double width, double height, int color, float alpha) {
            Vec3 previous = p.add(x.scale(width));
            for (int i = 1; i <= 20; ++i) {
                float angle = i * (Mth.TWO_PI / 20);
                Vec3 edge = p.add(x.scale(width * Mth.cos(angle))).add(y.scale(height * Mth.sin(angle)));
                vertex(p, color, alpha);
                vertex(previous, color, 0);
                vertex(edge, color, 0);
                vertex(p, color, alpha);
                previous = edge;
            }
        }

        private void ribbon(Vec3 a, Vec3 b, double width, int color, float strength) {
            Vec3 side = b.subtract(a).cross(eye.subtract(a)).normalize().scale(width);
            // The middle is bright but the shoulders disappear without a hard edge.
            vertex(a.subtract(side), color, 0);
            vertex(b.subtract(side), color, 0);
            vertex(b, color, strength);
            vertex(a, color, strength);
            vertex(a, color, strength);
            vertex(b, color, strength);
            vertex(b.add(side), color, 0);
            vertex(a.add(side), color, 0);
        }

        private void arc(Vec3 a, Vec3 b, float time, int seed, float strength, int count) {
            Vec3 lateral = b.subtract(a).cross(UP).normalize();
            float frame = time * 0.73f;
            int tick = Mth.floor(frame);
            float blend = frame - tick;
            Vec3 previous = a;
            for (int i = 1; i <= count; i++) {
                float u = i / (float) count;
                float envelope = Mth.sin(u * Mth.PI);
                int key = seed + i * 113;
                double x = envelope * 0.075 * Mth.lerp(blend, noise(key, tick), noise(key, tick + 1));
                double y = envelope * 0.077 * (1 + Mth.lerp(blend, noise(key + 29, tick), noise(key + 29, tick + 1)));
                Vec3 point = a.lerp(b, u).add(lateral.scale(x)).add(0, y, 0);
                float power = strength * (1 - 0.55f * u);
                ribbon(previous, point, 0.053 * strength, hot, 0.79f * power);
                ribbon(previous, point, 0.015 * strength, warm, power);
                previous = point;
            }
        }

        private static float noise(int id, int frame) {
            int n = (id * 0x9e3779b9) ^ (frame * 0x45d9f3b);
            n = (n ^ n >>> 16) * 0x45d9f3b;
            return ((n ^ n >>> 16) & 65535) / 32768f - 1;
        }
    }
}

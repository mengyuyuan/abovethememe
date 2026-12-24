package com.abovethememe.client.dayun;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.entity.DayunFlatEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The projected truck and its driver share one surface frame, even under a ceiling. */
public final class DayunPlane {
    private static final ResourceLocation SIDE = texture("entity/dayun_flat");
    private static final ResourceLocation TOP = texture("entity/dayun_flat_top");
    private static final ResourceLocation WHITE = texture("misc/white");
    private static final float WIDTH = 2.5f, HEIGHT = 1.3f;
    private static final float BODY = .02f, DRIVER = .044f, RIM = .064f;

    private DayunPlane() {}

    private static ResourceLocation texture(String path) {
        return ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "textures/" + path + ".png");
    }

    static ResourceLocation texture(Direction face) {
        return face.getAxis().isHorizontal() ? SIDE : TOP;
    }

    public static boolean visible() {
        var viewer = Minecraft.getInstance().player;
        return viewer != null && (viewer.isSpectator() ||
                Flat2dCapabilityProvider.get(viewer).map(IFlat2dCapability::is2d).orElse(false));
    }

    // The nose in both projections points along local -X. Local +Y is the surface normal.
    private static boolean orient(PoseStack pose, Direction face, float yaw, float pitch) {
        if (face == Direction.UP) {
            pose.mulPose(Axis.YP.rotationDegrees(90 - yaw));
            return false;
        }
        if (face == Direction.DOWN) {
            pose.mulPose(Axis.XP.rotationDegrees(180));
            pose.mulPose(Axis.YP.rotationDegrees(yaw - 90));
            pose.last().normal().scale(1, -1, 1);
            return false;
        }
        float wall = switch (face) {
            case WEST -> -90;
            case NORTH -> 180;
            case EAST -> 90;
            default -> 0;
        };
        pose.mulPose(Axis.YP.rotationDegrees(wall));
        pose.mulPose(Axis.XP.rotationDegrees(90));
        boolean mirror=Mth.sin((yaw + wall) * ((float)Math.PI / 180)) < -.001f;
        if (Math.abs(pitch)>.01) pose.mulPose(Axis.YP.rotationDegrees(mirror?-pitch:pitch));
        return mirror;
    }

    private static float pitch(DayunFlatEntity truck, float partial) {
        return truck!=null && (truck.isTamed() || truck.isApproaching()) ? Mth.lerp(partial,truck.xRotO,truck.getXRot()) : 0;
    }

    public static void seat(PoseStack pose, AbstractClientPlayer driver, DayunFlatEntity truck, float partial) {
        // Undo the vanilla player renderer's body rotation, axis flip and 15/16 scale.
        float body = Mth.rotLerp(partial, driver.yBodyRotO, driver.yBodyRot);
        pose.mulPose(Axis.YP.rotationDegrees(-body));
        pose.mulPose(Axis.XP.rotationDegrees(180));
        pose.scale(16f / 15, 16f / 15, 16f / 15);
        Vec3 offset = truck.getPosition(partial).subtract(driver.getPosition(partial));
        pose.translate(offset.x, offset.y, offset.z);

        boolean driving=Flat2dView.driving(truck);
        Direction face = driving ? Direction.UP : truck.getAttachedFace();
        boolean side = face.getAxis().isHorizontal();
        float angle=driving ? truck.screenYaw() : Mth.rotLerp(partial, truck.yRotO, truck.getYRot());
        boolean mirror = orient(pose, face, angle, pitch(truck, partial));
        float neckU = side ? .168f : .389f;
        float neckV = side ? .325f : .5f;
        pose.translate(x(neckU, mirror), DRIVER, z(neckV));
        if (!side) pose.mulPose(Axis.YP.rotationDegrees(90));
        pose.mulPose(Axis.XP.rotationDegrees(90));
        float scale = side ? .318f : .44f;
        pose.scale(scale, scale, .008f);
        pose.translate(0, 1.501f, 0); // vanilla translates the model down by this amount next
    }

    static void draw(Direction face, float yaw, boolean approaching, boolean buck, boolean tamed, float age,
                     PoseStack pose, MultiBufferSource buffers, DayunFlatEntity truck, float partial) {
        boolean show = visible();
        if (!show && !approaching) return;
        boolean side = face.getAxis().isHorizontal();
        boolean occupied = truck != null && truck.getFirstPassenger() instanceof AbstractClientPlayer driver
                && Flat2dPose.active(driver);
        pose.pushPose();
        try {
            float pitch = pitch(truck, partial);
            boolean mirror = orient(pose, face, yaw, pitch);
            var frame = pose.last();
            if (approaching) DayunFlatRenderer.reflect(frame, buffers, age);
            if (!show) return;
            var skin = buffers.getBuffer(RenderType.entityCutoutNoCull(texture(face)));
            int tint = buck && ((int)age / 2) % 2 == 0 ? 0xffaf41 : 0xffffff;
            quad(skin, frame, mirror, 0, 0, 1, 1, BODY, tint);
            if (side && truck != null) {
                Vec3 pos = truck.getPosition(partial);
                // Phase follows actual travel, so stopping, reversing and pause never spin the hubs in place.
                double along = Math.abs(pitch) >= 35 ? Math.copySign(1, pitch) * pos.y
                        : pos.x * face.getStepZ() - pos.z * face.getStepX();
                float angle = (float)((along / (mirror ? -.204 : .204)) % (2 * Math.PI));
                hub(skin, frame, mirror, 239, angle, tint);
                hub(skin, frame, mirror, 657, angle, tint);
                hub(skin, frame, mirror, 866, angle, tint);
            }
            // The door and the back of the cab cover the lower half of the live player rig.
            if (occupied) {
                if (side) quad(skin, frame, mirror, .055f, .397f, .285f, .735f, RIM, tint);
                else quad(skin, frame, false, .478f, .15f, .74f, .85f, RIM, tint);
            }
            if (side && mirror) {
                // Preserve the reading direction of the 006 insignia when travelling right.
                quad(skin, frame, true, .105f, .488f, .233f, .595f, RIM + .003f, tint, .233f, .105f);
            }
            if (!occupied && !tamed) return;
            var trim = buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
            if (occupied && !side) {
                quad(trim, frame, false, .288f, .251f, .484f, .749f, .024f, 0x7e302a);
                quad(trim, frame, false, .293f, .264f, .478f, .736f, .028f, 0x181d29);
                quad(trim, frame, false, .302f, .285f, .468f, .715f, .032f, 0x384758);
                quad(trim, frame, false, .469f, .264f, .479f, .736f, RIM + .002f, 0x141823);
                // A small instrument cluster and two hands behind its rim.
                quad(trim, frame, false, .444f, .420f, .468f, .580f, RIM, 0x131a23);
                quad(trim, frame, false, .448f, .438f, .453f, .562f, RIM + .002f, 0x68757f);
                quad(trim, frame, false, .458f, .472f, .464f, .528f, RIM + .002f, 0xeaae51);
            }
            if (tamed) {
                if (side) quad(trim, frame, mirror, .212f, .443f, .246f, .452f, RIM + .003f, 0x71ffcc);
                else quad(trim, frame, false, .271f, .441f, .278f, .559f, RIM + .003f, 0x71ffcc);
            }
        } finally {
            pose.popPose();
        }
    }

    static void track(PoseStack pose, VertexConsumer out, Direction face, float angle, int alpha) {
        boolean side = face.getAxis().isHorizontal();
        orient(pose, face, angle, side ? angle : 0);
        if (side) {
            tread(out, pose.last(), .55f, alpha);
        } else {
            tread(out, pose.last(), -.44f, alpha);
            tread(out, pose.last(), .44f, alpha);
        }
    }

    private static void tread(VertexConsumer out, PoseStack.Pose frame, float center, int alpha) {
        // Thin contact shadows, behind the vehicle and fading into the surface.
        for (int i = -1; i <= 1; i++) {
            float z = center + i * .037f;
            int opacity = i == 0 ? alpha : alpha / 2;
            DayunFlatRenderer.point(out, frame, -.38f, .004f, z + .014f, 0, 1, 0x222023, opacity);
            DayunFlatRenderer.point(out, frame,  .38f, .004f, z + .014f, 1, 1, 0x222023, opacity);
            DayunFlatRenderer.point(out, frame,  .38f, .004f, z - .014f, 1, 0, 0x222023, opacity);
            DayunFlatRenderer.point(out, frame, -.38f, .004f, z - .014f, 0, 0, 0x222023, opacity);
        }
    }

    // Rotate the wheel centres inside the original 1024 x 512 side projection. Leave the fenders fixed.
    private static void hub(VertexConsumer out, PoseStack.Pose frame, boolean mirror, float center,
                            float angle, int tint) {
        float u = center / 1024, v = 397f / 512;
        for (int i = 0; i < 16; i += 2) {
            DayunFlatRenderer.point(out, frame, x(u, mirror), BODY + .003f, z(v), u, v, tint, 255);
            for (int k = i; k <= i + 2; k++) {
                float a = k * (float)Math.PI / 8;
                float s = u + Mth.cos(a) * (43f / 1024);
                float t = v + Mth.sin(a) * (43f / 512);
                float px = x(u + Mth.cos(a + angle) * (43f / 1024), mirror);
                float pz = z(v + Mth.sin(a + angle) * (43f / 512));
                DayunFlatRenderer.point(out, frame, px, BODY + .003f, pz, s, t, tint, 255);
            }
        }
    }

    private static float x(float u, boolean mirror) {
        return (mirror ? .5f - u : u - .5f) * WIDTH;
    }

    private static float z(float v) {
        return (v - .5f) * HEIGHT;
    }

    private static void quad(VertexConsumer out, PoseStack.Pose frame, boolean mirror, float u, float v,
                             float right, float bottom, float depth, int color) {
        quad(out, frame, mirror, u, v, right, bottom, depth, color, u, right);
    }

    private static void quad(VertexConsumer out, PoseStack.Pose frame, boolean mirror, float u, float v,
                             float right, float bottom, float depth, int color, float u0, float u1) {
        float x0 = x(u, mirror), x1 = x(right, mirror);
        DayunFlatRenderer.point(out, frame, x0, depth, z(bottom), u0, bottom, color, 255);
        DayunFlatRenderer.point(out, frame, x1, depth, z(bottom), u1, bottom, color, 255);
        DayunFlatRenderer.point(out, frame, x1, depth, z(v), u1, v, color, 255);
        DayunFlatRenderer.point(out, frame, x0, depth, z(v), u0, v, color, 255);
    }
}

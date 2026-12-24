package com.abovethememe.client.dayun;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode;
import com.abovethememe.client.ClientSetup;
import com.abovethememe.core.dayun.SurfaceGrid;
import com.abovethememe.entity.DayunFlatEntity;
import com.abovethememe.photo.PhotoView;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A local camera over the current surface. Vanilla owns the F5 setting and player rotation. */
public final class Flat2dView {
    private Flat2dView() {}

    public record Shot(Vec3 point, float yaw, float pitch) {}

    private static LivingEntity owner;
    private static CameraType entryView;
    private static boolean showing;
    private static Direction lastFace;
    private static float heading, yaw, pitch, startYaw, startPitch;
    private static long turnStart;

    record Controls(Vec3 look, float forward, float strafe) {}
    private record Stride(int actor, int tick, Direction face, float yaw, float forward,
                          float strafe, Vec3 direction, boolean turned) {}
    private static Stride held;

    /** A held key follows the unfolded path. Re-pressing a key uses the new screen axes. */
    static Controls controls(LivingEntity actor, Direction face, float forward, float strafe) {
        boolean wall=face.getAxis().isHorizontal(), plane=owner==actor;
        float yaw=actor.getYRot();
        Vec3 look=Vec3.directionFromRotation(0,plane ? heading : yaw);
        Vec3 up=SurfaceGrid.normal(Direction.UP);
        Vec3 front=wall ? up : look;
        Vec3 right=wall ? up.cross(SurfaceGrid.normal(face)) : look.cross(up);
        boolean same=held!=null && held.actor==actor.getId() && actor.tickCount-held.tick>=0 && actor.tickCount-held.tick<=2
                && held.forward==forward && held.strafe==strafe
                && (wall || plane || Math.abs(Mth.wrapDegrees(yaw-held.yaw))<1f);
        boolean turn=same && (held.turned || held.face!=face);
        float raw=plane && face==Direction.DOWN ? -forward : forward;
        Vec3 direction=turn ? SurfaceGrid.turn(held.direction,held.face,face)
                : front.scale(raw).add(right.scale(strafe)).normalize();
        held=new Stride(actor.getId(),actor.tickCount,face,yaw,forward,strafe,direction,turn);
        return new Controls(look,(float)direction.dot(front),(float)direction.dot(right));
    }

    static void release() { held=null; }

    public static void reset() {
        held = null;
        owner = null;
        entryView = null;
        lastFace = null;
        showing = false;
    }

    public static void tick(Minecraft mc) {
        boolean toggle = false;
        while (ClientSetup.FLAT_VIEW.consumeClick()) toggle = true;
        if (owner == null && !toggle) return;
        var player = mc.player;
        if (player == null || mc.level == null || !player.isAlive() || player.isSpectator()
                || mc.getCameraEntity() != player || !Flat2dCapabilityProvider.get(player)
                        .map(Flat2dView::available).orElse(false)) {
            reset();
            return;
        }
        // F5 during surface view is an explicit request to use the new vanilla perspective.
        if (owner != player || entryView != mc.options.getCameraType()) reset();
        if (!toggle || mc.screen != null || PhotoView.active()) return;
        if (owner != null) {
            reset();
        } else {
            owner = player;
            entryView = mc.options.getCameraType();
        }
    }

    static String hint() {
        return ClientSetup.FLAT_VIEW.getTranslatedKeyMessage().getString() + "  "
                + Component.translatable(owner == null ? "hint.abovethememe.flat_view"
                        : "hint.abovethememe.normal_view").getString();
    }

    private static boolean available(IFlat2dCapability cap) {
        return cap.is2d() && cap.getSurfaceMode() != SurfaceMode.BOUND_BOOK;
    }

    static float heading() { return heading; }
    public static void beginFrame() { showing = false; }
    public static boolean rendering() {
        return showing && owner == Minecraft.getInstance().getCameraEntity();
    }

    public static Shot camera(Entity cameraEntity, float partial) {
        LivingEntity player = owner;
        if (player == null || player != cameraEntity) return null;
        var cap = Flat2dCapabilityProvider.get(player).orElse(null);
        if (cap == null || !available(cap)) return null;
        boolean free = cap.getSurfaceMode() == SurfaceMode.STANDING_PAPER;
        var mount = player.getVehicle() instanceof DayunFlatEntity flat ? flat : null;
        boolean riding = mount != null;
        Direction face = riding ? mount.getAttachedFace() : free ? Direction.UP : cap.getAttachedFace();
        Vec3 focus = (riding ? mount : player).getPosition(partial);
        if (!riding) focus = focus.add(0, face.getAxis().isHorizontal() ? .9 : .1, 0);

        // Keep the wall's heading when rounding its edge onto the floor or ceiling.
        // Free movement and driving still use the player's mouse heading.
        if (face.getAxis().isHorizontal()) {
            heading = switch (face) {
                case SOUTH -> 180;
                case EAST -> 90;
                case WEST -> -90;
                default -> 0;
            };
        } else if (lastFace == null || riding || free) {
            // Driving uses the unmodified server-side yaw even underneath a ceiling.
            heading = player.getViewYRot(partial) + (riding && face == Direction.DOWN ? 180 : 0);
        }
        long now = System.nanoTime();
        if (lastFace != face) {
            startYaw = yaw;
            startPitch = pitch;
            turnStart = lastFace == null ? 0 : now;
            lastFace = face;
        }
        float t = turnStart == 0 ? 1 : Mth.clamp((now - turnStart) / 200_000_000f, 0, 1);
        t = t * t * (3 - 2 * t);
        yaw = startYaw + Mth.wrapDegrees(heading - startYaw) * t;
        pitch = Mth.lerp(t, startPitch, face.getStepY() * 90f);

        Vec3 back = Vec3.directionFromRotation(pitch, yaw).scale(-1);
        double distance = clearDistance(player, focus, back, riding ? 4.25 : 4.9);
        if (distance < .2) return null;
        showing = true;
        return new Shot(focus.add(back.scale(distance)), yaw, pitch);
    }

    /** Clip the center and corners of the near plane, including while orbiting an edge. */
    private static double clearDistance(Entity player, Vec3 focus, Vec3 back, double distance) {
        Vec3 right = Vec3.directionFromRotation(0, yaw + 90).scale(.1);
        Vec3 up = Vec3.directionFromRotation(pitch - 90, yaw).scale(.075);
        for (int i = 0; i < 5; i++) {
            Vec3 start = i == 0 ? focus : focus.add(right.scale((i & 1) == 0 ? 1 : -1))
                    .add(up.scale(i <= 2 ? 1 : -1));
            var hit = player.level().clip(new ClipContext(start, start.add(back.scale(distance)),
                    ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
            if (hit.getType() != HitResult.Type.MISS) {
                distance = Math.min(distance, start.distanceTo(hit.getLocation()) - .13);
                if (distance < .2) break;
            }
        }
        return distance;
    }
}

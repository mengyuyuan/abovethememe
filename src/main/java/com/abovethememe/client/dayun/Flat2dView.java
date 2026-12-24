package com.abovethememe.client.dayun;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode;
import com.abovethememe.client.ClientSetup;
import com.abovethememe.core.dayun.SurfaceGrid;
import com.abovethememe.core.dayun.SurfaceMotion;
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
    private static boolean inside;
    private static LivingEntity sectionOwner;
    private static LivingEntity resumeSurface;
    private static SurfaceWindow window;
    private static DayunFlatEntity vehicle;
    private static FoldFrame.Ride ride;
    public static SurfaceWindow window() { return window; }
    static boolean driving(DayunFlatEntity truck) {
        return truck==vehicle && window!=null && window.frame()!=null;
    }
    static boolean projecting(LivingEntity p,IFlat2dCapability cap) {
        return p==owner && window!=null && !inside && !cap.inSection()
                && cap.getSurfaceMode()==SurfaceMode.SURFACE_CLING;
    }
    public static boolean selected(LivingEntity p) { return p!=null && owner==p; }
    private static Direction lastFace;
    private static float heading, yaw, pitch, startYaw, startPitch;
    private static long turnStart;

    record Controls(Vec3 look, float forward, float strafe) {}
    private record Stride(int actor, int tick, Direction face, float yaw, float forward,
                          float strafe, Vec3 direction, boolean turned) {}
    private static Stride held;

    /** The screen, movement and aim share one pair of axes. A folded body
     * transports its head around an edge, even when a single key stays down. */
    static Vec3 surfaceUp(IFlat2dCapability cap) {
        Direction face=cap.getAttachedFace();
        if (cap.getFold()!=null) return cap.getFold().head(face);
        return face.getAxis().isHorizontal()?SurfaceGrid.normal(Direction.UP)
                :Vec3.directionFromRotation(0,cap.getFacingPlaneYaw());
    }

    /** A held key follows the unfolded path. Re-pressing a key uses the new screen axes. */
    static Controls controls(LivingEntity actor, Direction face, float forward, float strafe) {
        boolean wall=face.getAxis().isHorizontal(), plane=owner==actor || inside;
        float yaw=actor.getYRot();
        Vec3 look=Vec3.directionFromRotation(0,plane ? heading : yaw);
        Vec3 up=SurfaceGrid.normal(Direction.UP);
        Vec3 front=wall ? up : look;
        Vec3 right=wall ? up.cross(SurfaceGrid.normal(face)) : look.cross(up);
        var cap=Flat2dCapabilityProvider.existing(actor);
        if (SurfaceMotion.wrapping(cap) || owner==actor && cap!=null && !cap.inSection()
                && cap.getSurfaceMode()==SurfaceMode.SURFACE_CLING && !SurfaceMotion.buried(actor,cap)) {
            Vec3 head=surfaceUp(cap);
            Vec3 travel=head.scale(forward).add(head.cross(SurfaceGrid.normal(face)).scale(strafe));
            held=new Stride(actor.getId(),actor.tickCount,face,yaw,forward,strafe,travel.normalize(),true);
            return new Controls(look,(float)travel.dot(front),(float)travel.dot(right));
        }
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
        SurfaceCursor.clear();
        SurfaceWindow.clear();
        vehicle=null;
        ride=null;
        owner = null;
        entryView = null;
        lastFace = null;
        showing = false;
        inside=false;
        sectionOwner=null;
        resumeSurface=null;
        window=null;
    }

    /** F8 temporarily hands the view back to vanilla. A later F5 or F6
     * choice takes precedence over resuming the old overhead camera. */
    public static void freeChanged(Minecraft mc,boolean free) {
        if (free) {
            boolean remember=owner!=null && owner==mc.player && sectionOwner==null;
            reset();
            if (remember) {
                resumeSurface=mc.player;
                entryView=mc.options.getCameraType();
            }
        } else if (resumeSurface!=null) {
            if (resumeSurface==mc.player && mc.options.getCameraType()==entryView)
                owner=resumeSurface;
            resumeSurface=null;
        }
    }

    public static void tick(Minecraft mc) {
        boolean toggle = false;
        while (ClientSetup.FLAT_VIEW.consumeClick()) toggle = true;
        var player = mc.player;
        if (resumeSurface!=null && (toggle || player!=resumeSurface || entryView!=mc.options.getCameraType()))
            resumeSurface=null;
        boolean side=player!=null && Flat2dCapabilityProvider.get(player).map(IFlat2dCapability::inSection).orElse(false);
        if (side && player!=sectionOwner) {
            sectionOwner=player;
            owner=player;
            entryView=mc.options.getCameraType();
            lastFace=null;
        } else if (!side) sectionOwner=null;
        if (owner == null && !toggle) return;
        if (player == null || mc.level == null || !player.isAlive() || player.isSpectator()
                || mc.getCameraEntity() != player || !Flat2dCapabilityProvider.get(player)
                        .map(Flat2dView::available).orElse(false)) {
            reset();
            return;
        }
        // F5 during surface view is an explicit request to use the new vanilla perspective.
        if (owner != player || entryView != mc.options.getCameraType()) {
            reset();
            if (side) sectionOwner=player;
        }
        if (!toggle || mc.screen != null || PhotoView.active()) return;
        if (owner != null) {
            reset();
            if (side) sectionOwner=player;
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

    static String roamHint(IFlat2dCapability cap) {
        return ClientSetup.FREE_ROAM.getTranslatedKeyMessage().getString()+"  "
                +Component.translatable(cap.isFreeRoam()?"hint.abovethememe.flat_attach":"hint.abovethememe.free_roam").getString();
    }

    private static boolean available(IFlat2dCapability cap) {
        return cap.is2d() && cap.getSurfaceMode() != SurfaceMode.BOUND_BOOK;
    }

    static float heading() { return heading; }
    public static void beginFrame() { showing=false; inside=false; window=null; }
    public static boolean rendering() {
        return showing && (inside || owner == Minecraft.getInstance().getCameraEntity());
    }

    public static Shot camera(Entity cameraEntity, float partial) {
        if (!(cameraEntity instanceof LivingEntity player) || !player.isAlive() || player.isSpectator()) return null;
        var cap = Flat2dCapabilityProvider.get(player).orElse(null);
        if (cap == null || !available(cap)) return null;
        boolean around=SurfaceMotion.wrapping(cap) && !player.isPassenger();
        boolean buried=!player.isPassenger() && SurfaceMotion.buried(player,cap);
        inside=around || buried;
        if (owner!=player && !inside) return null;
        boolean free = cap.getSurfaceMode() == SurfaceMode.STANDING_PAPER;
        var mount = player.getVehicle() instanceof DayunFlatEntity flat ? flat : null;
        boolean riding = mount != null;
        Direction face = riding ? mount.getAttachedFace() : free ? Direction.UP : cap.getAttachedFace();
        var driven=riding && mount.isTamed() && !cap.inSection()?mount:null;
        if (vehicle!=driven) {
            vehicle=driven;
            ride=driven==null?null:new FoldFrame.Ride(driven);
            SurfaceWindow.clear();
        }
        boolean projected=ride!=null || !riding && !inside && !cap.inSection() && cap.getSurfaceMode()==SurfaceMode.SURFACE_CLING;
        FoldFrame frame=ride!=null?ride.sample():projected?FoldFrame.sample(player,cap):null;
        if (frame!=null) face=frame.point().face();
        Vec3 focus = (riding ? mount : player).getPosition(partial);
        if (!riding) focus = focus.add(0, face.getAxis().isHorizontal() ? .9 : .1, 0);

        if (inside) {
            if (around) focus=Vec3.atCenterOf(cap.getAttachedBlockPos());
            else focus=SurfaceMotion.pose(player,cap).point(cap.getAttachedBlockPos(),face).world();
        }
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

        if (frame!=null) focus=frame.point().world();
        if (inside || cap.inSection() || projected) {
            // A normal third-person camera cannot see between two opaque blocks.
            // Project just the occupied layer, with a small oblique angle on a single cube.
            // A moving third-person camera would flash the full 3D world at
            // every crease. Keep looking straight at the unfolding surface.
            // Rotate the unfolded mesh into a fixed screen, not the world
            // camera into each successive wall. Keep its proxy in the same
            // air cell when the player walks around the inside of a corner.
            float a=around || projected?180:yaw;
            float b=around || projected?0:pitch;
            double d=around?2.19:cap.inSection()?6.45:projected?SurfaceWindow.DISTANCE:4.3;
            Vec3 back=Vec3.directionFromRotation(b,a).scale(-1);
            window=new SurfaceWindow(focus,back,a,b,d,frame==null?cap.getAttachedBlockPos():frame.point().block(),
                    face,around,cap.inSection(),frame);
            showing=true;
            // Keep the real near plane away from block boundaries. SurfaceWindow
            // renders relative to focus, so moving this proxy never moves the slice.
            Vec3 proxy=projected?focus.add(SurfaceGrid.normal(face).scale(.02)):focus.add(back.scale(d));
            return new Shot(around?focus:Vec3.atCenterOf(net.minecraft.core.BlockPos.containing(proxy)),a,b);
        }
        Vec3 back = Vec3.directionFromRotation(pitch, yaw).scale(-1);
        double distance = clearDistance(player, focus, back, riding ? 4.25 : 4.9);
        if (!riding && !free && distance<2 && cap.getSurfaceMode()==SurfaceMode.SURFACE_CLING) {
            focus=SurfaceMotion.pose(player,cap).point(cap.getAttachedBlockPos(),face).world();
            window=new SurfaceWindow(focus,back,yaw,pitch,4.3,cap.getAttachedBlockPos(),face,false,false,null);
            distance=4.3;
        }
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

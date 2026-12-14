package com.abovethememe.client.vfx;

import com.abovethememe.core.authorbrush.AuthorCalligraphySpell;
import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.List;
import java.util.UUID;

/** A single tear in world space, keyed by inscription even when the target is no longer tracked. */
final class BanishRift {
    private static final int LIMIT = 32;
    static final long AFTERGLOW = 900;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 EAST = new Vec3(1, 0, 0);

    final UUID caster;
    final long seed, startMs, durationMs;
    final int targetEntityId;
    final double x, y, z;
    final Vec3 center, right, up, normal;
    private long closedMs = -1;

    BanishRift(AuthorCalligraphyVfxPacket p, long now, boolean closing) {
        caster = p.casterUuid();
        seed = p.seed();
        targetEntityId = p.targetEntityId();
        x = p.x();
        y = p.y();
        z = p.z();
        center = new Vec3(x, y, z);
        Vec3 look = new Vec3(p.lookX(), p.lookY(), p.lookZ());
        Vec3 forward = look.lengthSqr() < .0001 ? new Vec3(0, 0, 1) : look.normalize();
        Vec3 horizontal = forward.cross(UP);
        right = horizontal.lengthSqr() < .0001 ? EAST : horizontal.normalize();
        up = right.cross(forward).normalize();
        normal = right.cross(up).normalize();
        durationMs = closing ? 3200L : Math.max(50, p.durationTicks() * 50L);
        startMs = closing ? now - durationMs : now;
        if (closing) closedMs = now;
    }

    static boolean receive(List<BanishRift> rifts, AuthorCalligraphyVfxPacket p, long now) {
        boolean closing = p.phase() == AuthorCalligraphyVfxPacket.PHASE_BANISH_IMPLODE;
        if (p.casterUuid() == null || !Double.isFinite(p.x()+p.y()+p.z())
                || !Float.isFinite(p.lookX()+p.lookY()+p.lookZ())) return false;
        rifts.removeIf(r -> r.isExpired(now));
        for (BanishRift r : rifts) {
            if (r.seed == p.seed() && r.caster.equals(p.casterUuid())) {
                if (!closing || r.closedMs >= 0) return false;
                r.closedMs = now;
                return true;
            }
        }
        // A viewer entering the area during suction may only receive the closing packet.
        if (!closing && p.targetEntityId() >= 0) {
            rifts.removeIf(r -> r.targetEntityId == p.targetEntityId());
        }
        if (rifts.size() >= LIMIT) rifts.remove(0);
        rifts.add(new BanishRift(p, now, closing));
        return true;
    }

    float progress(long now) {
        return Math.max(0, Math.min(1, (now - startMs) / (float) durationMs));
    }

    float closure(long now) {
        // Packet loss or walking out of range still leaves a complete, bounded tail.
        long end = closedMs >= 0 ? closedMs : startMs + durationMs + 350;
        return Math.min(1, Math.max(0, (now - end) / (float) AFTERGLOW));
    }

    boolean isExpired(long now) {
        return closure(now) >= 1;
    }

    boolean pulling(long now) {
        return closedMs < 0 && closure(now) == 0;
    }

    static float ease(double t) {
        t = Math.min(1, Math.max(0, t));
        return (float) (t*t*(3-2*t));
    }

    // The final sweep of 辶 is already sampled by the writer. Centre the opening
    // at its midpoint so its physical and visual centres coincide.
    private static float[][] sweep() {
        var strokes = AuthorCalligraphySpell.BANISH.strokes();
        return strokes.get(strokes.size() - 1);
    }

    static Vec3 stroke(double u) {
        float[][] points = sweep();
        double index = Math.max(0, Math.min(1, u)) * (points.length - 1);
        int i = Math.min((int) index, points.length - 2);
        double k = index - i;
        return new Vec3(points[i][0]*(1-k)+points[i+1][0]*k, points[i][1]*(1-k)+points[i+1][1]*k, 0);
    }

    Vec3 local(double along, double vertical, double depth) {
        return right.scale(along).add(up.scale(vertical)).add(normal.scale(depth));
    }

    Vec3 spine(double u) {
        Vec3 p = stroke(u).subtract(stroke(.5));
        return local(p.x*20, p.y*13, 0);
    }

    /** Transform the live renderer once, around the body centre and along the pull vector. */
    void pull(LivingEntity living, float pt, PoseStack pose, long now, boolean primary) {
        float p = progress(now);
        double height = living.getBbHeight() * .5;
        Vec3 delta = center.subtract(living.getPosition(pt).add(0, height, 0));
        double distance = delta.length();
        float strain = ease(p/.22) * (primary ? 1 : .22f * ease(1-distance/8) * ease((1-p)/.2));
        float swallowed = primary ? ease((p-.26)/.67) : 0;
        float side = (1 - .31f*strain) * (1 - .975f*swallowed);
        float along = (1 + .56f*strain) * (1 - .97f*ease((swallowed-.25)/.75));
        Vec3 toward = distance < .1 ? UP : delta.scale(1/distance);
        Quaternionf align = new Quaternionf().rotationTo(0, 1, 0, (float)toward.x, (float)toward.y, (float)toward.z);
        pose.translate(0, height, 0);
        pose.mulPose(align);
        pose.scale(side, along, side);
        pose.mulPose(align.conjugate());
        pose.translate(0, -height, 0);
    }
}

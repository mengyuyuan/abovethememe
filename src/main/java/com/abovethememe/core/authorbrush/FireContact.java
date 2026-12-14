package com.abovethememe.core.authorbrush;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Body-relative, in units of width / height / width. The writer can move during the inscription. */
public record FireContact(float x, float y, float z) {
    public static final String TAG = "@fire:skin";

    public static FireContact aim(LivingEntity target, Vec3 from, Vec3 direction) {
        return aim(target.getBoundingBox(), target.yBodyRot, from, direction);
    }

    static FireContact aim(AABB bounds, float yaw, Vec3 from, Vec3 direction) {
        Vec3 center = bounds.getCenter();
        Vec3 ray = direction.normalize();
        Vec3 end = from.add(ray.scale(from.distanceTo(center) + bounds.getSize()*3 + 1));
        Vec3 point = bounds.clip(from, end).orElseGet(() -> {
            // Generous selection and multipart entities may miss the physical bounds.
            // Project the nearest point along the ray onto the undilated body.
            double t = Math.max(0, center.subtract(from).dot(ray));
            Vec3 near = from.add(ray.scale(t));
            return new Vec3(clamp(near.x, bounds.minX, bounds.maxX),
                    clamp(near.y, bounds.minY, bounds.maxY), clamp(near.z, bounds.minZ, bounds.maxZ));
        });
        Vec3 local = point.subtract(center).yRot((float)Math.toRadians(yaw));
        double width = Math.max(1e-5, bounds.getXsize());
        return new FireContact((float)(local.x/width),
                (float)((point.y-bounds.minY)/Math.max(1e-5, bounds.getYsize())), (float)(local.z/width));
    }

    private static double clamp(double v, double min, double max) {
        return Math.min(max, Math.max(min, v));
    }

    public Vec3 offset(float width, float height, float yaw) {
        return new Vec3(x*width, y*height, z*width).yRot((float)Math.toRadians(-yaw));
    }

    Vec3 world(LivingEntity target) {
        return target.position().add(offset(target.getBbWidth(), target.getBbHeight(), target.yBodyRot));
    }
}

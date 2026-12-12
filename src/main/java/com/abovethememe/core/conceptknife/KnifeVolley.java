package com.abovethememe.core.conceptknife;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Compact, bounded vector sample for a single game tick. No entity NBT, owner,
 * position or world identifiers travel with the paper. Each shot uses four bytes.
 */
final class KnifeVolley {
    static final int MAX_SHOTS = 7;
    private static final double SPEED_SCALE = 40.0;
    private static final int MAX_SPEED = 160;

    private KnifeVolley() {}

    static byte[] append(byte[] previous, Vec3 motion) {
        if (previous.length % 4 != 0 || previous.length >= MAX_SHOTS * 4) return previous;
        double speed = motion.length();
        if (!Double.isFinite(speed) || speed < 0.025) return previous;
        byte[] result = java.util.Arrays.copyOf(previous, previous.length + 4);
        int i = previous.length;
        result[i] = (byte) Math.round(motion.x / speed * 127.0);
        result[i + 1] = (byte) Math.round(motion.y / speed * 127.0);
        result[i + 2] = (byte) Math.round(motion.z / speed * 127.0);
        result[i + 3] = (byte) Math.min(MAX_SPEED, Math.round(speed * SPEED_SCALE));
        return result;
    }

    static String encode(byte[] sample) {
        if (sample.length > MAX_SHOTS * 4 || sample.length % 4 != 0) return "";
        return Base64.getUrlEncoder().withoutPadding().encodeToString(sample);
    }

    /**
     * Aim the centre of the original burst at the new target. Rotating the whole
     * orthonormal basis preserves vertical patterns and unequal projectile speeds.
     */
    static List<Vec3> replay(String payload, Vec3 aim) {
        if (payload == null || payload.isEmpty() || payload.length() > 40 || !valid(aim)) return List.of();
        byte[] sample;
        try {
            sample = Base64.getUrlDecoder().decode(payload);
        } catch (IllegalArgumentException ignored) {
            return List.of();
        }
        if (sample.length == 0 || sample.length > MAX_SHOTS * 4 || sample.length % 4 != 0) return List.of();
        List<Vec3> directions = new ArrayList<>(sample.length / 4);
        Vec3 centre = Vec3.ZERO;
        for (int i = 0; i < sample.length; i += 4) {
            Vec3 direction = new Vec3(sample[i], sample[i + 1], sample[i + 2]);
            int speed = sample[i + 3] & 255;
            if (!valid(direction) || speed == 0 || speed > MAX_SPEED) return List.of();
            direction = direction.normalize();
            directions.add(direction);
            centre = centre.add(direction);
        }
        Basis original = basis(valid(centre) ? centre : directions.get(0));
        Basis next = basis(aim);
        List<Vec3> result = new ArrayList<>(directions.size());
        for (int i = 0; i < directions.size(); i++) {
            Vec3 v = directions.get(i);
            Vec3 rotated = next.right.scale(v.dot(original.right))
                    .add(next.up.scale(v.dot(original.up)))
                    .add(next.forward.scale(v.dot(original.forward)));
            result.add(rotated.scale((sample[i * 4 + 3] & 255) / SPEED_SCALE));
        }
        return result;
    }

    /** Use the full measured vectors when present. The compact legacy codec above
     * remains readable even in saves that predate the settings archive. */
    static List<Vec3> rotate(List<Vec3> vectors, Vec3 aim) {
        if (vectors.isEmpty() || !valid(aim)) return List.of();
        Vec3 centre = Vec3.ZERO;
        for (Vec3 v : vectors) {
            if (!valid(v)) return List.of();
            centre = centre.add(v.normalize());
        }
        Basis original = basis(valid(centre) ? centre : vectors.get(0));
        Basis next = basis(aim);
        List<Vec3> result = new ArrayList<>(vectors.size());
        for (Vec3 v : vectors) result.add(rotateOne(v, original, next));
        return result;
    }

    static Vec3 rotateOffset(Vec3 offset, Vec3 direction, Vec3 aim) {
        return rotateOne(offset, basis(direction), basis(aim));
    }

    private static Vec3 rotateOne(Vec3 v, Basis from, Basis to) {
        return to.right.scale(v.dot(from.right)).add(to.up.scale(v.dot(from.up))).add(to.forward.scale(v.dot(from.forward)));
    }

    private static boolean valid(Vec3 v) {
        return v != null && Double.isFinite(v.lengthSqr()) && v.lengthSqr() > 1.0E-8;
    }

    private record Basis(Vec3 right, Vec3 up, Vec3 forward) {}

    private static Basis basis(Vec3 direction) {
        Vec3 forward = direction.normalize();
        Vec3 right = forward.horizontalDistanceSqr() < 1.0E-8 ? new Vec3(1, 0, 0)
                : new Vec3(forward.z, 0, -forward.x).normalize();
        return new Basis(right, forward.cross(right), forward);
    }
}

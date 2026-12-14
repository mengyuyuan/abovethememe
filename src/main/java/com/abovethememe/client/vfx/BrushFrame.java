package com.abovethememe.client.vfx;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** World-space nibs actually drawn this frame. The glyph can outlive its brush. */
final class BrushFrame {
    private final Map<UUID, Vec3> tips = new HashMap<>();

    // The death packet arrives after writing. Keep the slot until the last ash
    // pass ends, even if a second verdict overwrites the first inscription.
    private final Map<UUID, Long> offHands = new HashMap<>();
    private final Map<UUID, Long> receiving = new HashMap<>();

    void start(UUID caster, boolean offHand, long now, long duration) {
        if (offHand) offHands.put(caster, now + duration + 10_000);
        else offHands.remove(caster);
    }

    void receive(UUID caster, long until) {
        receiving.merge(caster, until, Math::max);
    }

    boolean receiving(UUID caster, long now) {
        Long until = receiving.get(caster);
        return until != null && until > now;
    }

    Iterable<UUID> receivers() { return receiving.keySet(); }
    boolean hasReceivers() { return !receiving.isEmpty(); }

    void beginFrame(long now) {
        clear();
        if (!receiving.isEmpty()) receiving.values().removeIf(end -> end <= now);
        if (!offHands.isEmpty()) offHands.values().removeIf(end -> end <= now);
    }

    void reset() {
        clear();
        offHands.clear();
        receiving.clear();
    }

    @Nullable InteractionHand hand(UUID caster, boolean main, boolean off) {
        if (off && (!main || offHands.containsKey(caster))) return InteractionHand.OFF_HAND;
        return main ? InteractionHand.MAIN_HAND : null;
    }

    // A target faces the author across the page. Reverse just the horizontal
    // reading direction on the far side, retaining the same page and up vector.
    static Vec3 readingRight(Vec3 right, Vec3 forward, Vec3 center, Vec3 viewer) {
        return viewer.subtract(center).dot(forward) > 0 ? right.scale(-1) : right;
    }

    static Vec3 writingCenter(Vec3 origin, Vec3 forward, Vec3 up, boolean sky) {
        // The broadcast origin lies 2.15 blocks in front of the author's eyes.
        return origin.add(forward.scale((sky ? 24.0 : 2.85) - 2.15)).add(up.scale(sky ? 2.4 : 1.35));
    }

    void clear() { tips.clear(); }

    void drawn(UUID caster, Vec3 tip) { tips.put(caster, tip); }

    @Nullable Vec3 tip(UUID caster) { return tips.get(caster); }

    boolean replaces(UUID caster, @Nullable InteractionHand held, InteractionHand rendering) {
        return held == rendering && tips.containsKey(caster);
    }

    // Interpolate in projected space. A sky inscription is 24 blocks away, but the hand
    // is less than one block from the camera. Linear world motion would snap at the end.
    static float travel(float t, double startDepth, double endDepth) {
        if (startDepth <= 0 || endDepth <= 0) return t;
        return (float) (t * startDepth / ((1 - t) * endDepth + t * startDepth));
    }

    static int side(HumanoidArm mainArm, @Nullable InteractionHand held) {
        HumanoidArm arm = held == InteractionHand.OFF_HAND ? mainArm.getOpposite() : mainArm;
        return arm == HumanoidArm.RIGHT ? 1 : -1;
    }
}

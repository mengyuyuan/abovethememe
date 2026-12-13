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

    void clear() { tips.clear(); }

    void drawn(UUID caster, Vec3 tip) { tips.put(caster, tip); }

    @Nullable Vec3 tip(UUID caster) { return tips.get(caster); }

    boolean replaces(UUID caster, @Nullable InteractionHand held, InteractionHand rendering) {
        return held == rendering && tips.containsKey(caster);
    }

    static int side(HumanoidArm mainArm, @Nullable InteractionHand held) {
        HumanoidArm arm = held == InteractionHand.OFF_HAND ? mainArm.getOpposite() : mainArm;
        return arm == HumanoidArm.RIGHT ? 1 : -1;
    }
}

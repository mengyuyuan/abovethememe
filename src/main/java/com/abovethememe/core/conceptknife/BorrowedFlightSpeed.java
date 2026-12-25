package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.ISeveredCapability;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Player flight reads Abilities, even if an equipment modifier normally targets an entity attribute. */
final class BorrowedFlightSpeed {
    private static final String BASE = "abovethememe:flight_speed_base";
    private static final String APPLIED = "abovethememe:flight_speed_applied";
    private static final String LEGACY = "minecraft:generic.flying_speed";
    private static final String CURRENT = "minecraft:flying_speed";

    private BorrowedFlightSpeed() {}

    static void refresh(LivingEntity entity, ISeveredCapability cap) {
        if (!(entity instanceof ServerPlayer player) || cap == null) return;
        CompoundTag data = player.getPersistentData();
        var values = cap.getBorrowedCustomAttributes();
        boolean active = data.contains(APPLIED);
        if (!active && values.isEmpty()) return;
        double add = values.getOrDefault(LEGACY, 0d) + values.getOrDefault(CURRENT, 0d);
        double baseFactor = values.getOrDefault("op1|" + LEGACY, 0d) + values.getOrDefault("op1|" + CURRENT, 0d);
        double totalFactor = values.getOrDefault("op2|" + LEGACY, 0d) + values.getOrDefault("op2|" + CURRENT, 0d);
        float current = player.getAbilities().getFlyingSpeed();
        // If another mod changed flight speed, keep its new baseline instead of compounding our bonus.
        boolean unchanged = active && current == data.getFloat(APPLIED);
        float base = unchanged ? data.getFloat(BASE) : current;
        float speed = (float) ((base + add) * (1d + baseFactor) * (1d + totalFactor));
        if ((add == 0 && baseFactor == 0 && totalFactor == 0) || !Float.isFinite(speed)) {
            if (!active) return;
            data.remove(BASE);
            data.remove(APPLIED);
            speed = base;
        } else {
            speed = Math.max(0f, speed);
            if (unchanged && current == speed) return;
            data.putFloat(BASE, base);
            data.putFloat(APPLIED, speed);
        }
        if (current != speed) {
            player.getAbilities().setFlyingSpeed(speed);
            player.onUpdateAbilities();
        }
    }
}

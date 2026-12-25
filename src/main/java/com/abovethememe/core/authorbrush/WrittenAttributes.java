package com.abovethememe.core.authorbrush;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/** Keep the last authored base, never a snapshot of equipment, temporary modifiers or damage. */
public final class WrittenAttributes {
    private static final String KEY = "abovethememe:written_attributes";
    private WrittenAttributes() {}

    static void write(LivingEntity body, AttributeInstance attr, double value) {
        QuillPort.writeBase(attr, value);
        if (!(body instanceof Player player)) return;
        var key = QuillPort.attributeKey(attr);
        if (key == null) return;
        var root = player.getPersistentData();
        var changes = root.getCompound(KEY);
        changes.putDouble(key.toString(), value);
        root.put(KEY, changes);
        if (attr == player.getAttribute(Attributes.MOVEMENT_SPEED)) {
            // Vanilla copies this ability back onto the attribute every tick.
            player.getAbilities().setWalkingSpeed((float)value);
            if (player instanceof ServerPlayer sp && sp.connection != null) sp.onUpdateAbilities();
        }
    }

    /** Called before borrowed modifiers and before filling the new health bar. */
    public static void copy(Player original, Player fresh) {
        if (fresh.level().isClientSide) return;
        CompoundTag changes = original.getPersistentData().getCompound(KEY).copy();
        // Older saves only marked values which exceeded the vanilla range.
        for (var attr : original.getAttributes().getSyncableAttributes()) {
            if (!QuillPort.written(attr)) continue;
            var key = QuillPort.attributeKey(attr);
            if (key != null && !changes.contains(key.toString())) changes.putDouble(key.toString(), attr.getBaseValue());
        }
        if (changes.isEmpty()) return;
        for (String name : changes.getAllKeys()) {
            var id = ResourceLocation.tryParse(name);
            if (id == null || !changes.contains(name, Tag.TAG_ANY_NUMERIC)) continue;
            var type = BuiltInRegistries.ATTRIBUTE.getOptional(id).orElse(null);
            var attr = type == null ? null : QuillPort.attribute(fresh, type);
            double value = changes.getDouble(name);
            if (attr == null || !Double.isFinite(value)) continue;
            QuillPort.writeBase(attr, value);
            if (attr == fresh.getAttribute(Attributes.MOVEMENT_SPEED)) fresh.getAbilities().setWalkingSpeed((float)value);
        }
        fresh.getPersistentData().put(KEY, changes);
    }
}

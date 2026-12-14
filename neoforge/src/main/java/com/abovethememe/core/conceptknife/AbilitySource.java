package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * The origin of a callback, never the entire inventory. No stack, owner or world
 * escapes the call. Avoid guessing from the other hand or a previous hotbar slot.
 */
public final class AbilitySource implements AutoCloseable {
    private static final ThreadLocal<AbilitySource> ACTIVE = new ThreadLocal<>();
    private final AbilitySource previous;
    private final LivingEntity owner;
    private final ItemStack stack;
    private final ResourceLocation item;
    private final int remaining;

    private AbilitySource(LivingEntity owner, ItemStack stack, int remaining) {
        this.previous = ACTIVE.get();
        this.owner = owner;
        this.stack = stack;
        this.item = stack.isEmpty() ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        this.remaining = remaining;
        ACTIVE.set(this);
    }

    public static AbilitySource enter(LivingEntity owner, ItemStack stack, int remaining) {
        return new AbilitySource(owner, stack, remaining);
    }

    @Override public void close() {
        if (previous == null) ACTIVE.remove();
        else ACTIVE.set(previous);
    }

    static AbilitySource current(LivingEntity owner) {
        AbilitySource source = ACTIVE.get();
        return source != null && source.owner == owner && source.item != null ? source : null;
    }

    static LivingEntity ownerOf(ItemStack stack) {
        AbilitySource source = ACTIVE.get();
        return source != null && source.item != null && source.stack == stack ? source.owner : null;
    }

    ResourceLocation item() { return item; }

    int heldTicks(ItemStack requested) {
        if (requested!=stack || remaining<0) return -1;
        try { return stack.getUseDuration(owner)-remaining; }
        catch (RuntimeException | LinkageError unavailable) { return -1; }
    }
    CompoundTag fields() { return ShotSignature.discriminators(StackData.getTag(stack)); }

    // The tick countdown is compared to elapsed world time. Never join shots
    // merely because a player used the same weapon twice in quick succession.
    long channelEnd() {
        return remaining < 0 || owner.getUseItem() != stack ? -1 : owner.level().getGameTime() + remaining;
    }
}

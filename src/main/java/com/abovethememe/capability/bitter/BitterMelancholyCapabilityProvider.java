package com.abovethememe.capability.bitter;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

public class BitterMelancholyCapabilityProvider implements ICapabilitySerializable<CompoundTag> {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "bitter_melancholy");
    public static final Capability<IBitterMelancholyCapability> CAPABILITY = CapabilityManager.get(new CapabilityToken<>() {});
    public static final String TAG_MIRROR = "abovethememe:bitter_melancholy";

    private final BitterMelancholyCapabilityImpl backend = new BitterMelancholyCapabilityImpl();
    private LazyOptional<IBitterMelancholyCapability> optional = LazyOptional.of(() -> backend);

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        return CAPABILITY.orEmpty(cap, optional);
    }

    public void invalidate() {
        // Forge revives the same provider after a dimension transfer. Keep the data
        // but retire every cached handle from the old level.
        var previous = optional;
        optional = LazyOptional.of(() -> backend);
        previous.invalidate();
    }

    @Override
    public CompoundTag serializeNBT() {
        return backend.serializeNBT();
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        backend.deserializeNBT(nbt);
    }

    public static Optional<IBitterMelancholyCapability> get(LivingEntity entity) {
        return entity.getCapability(CAPABILITY).resolve();
    }

    public static void syncToPersistentData(LivingEntity entity, IBitterMelancholyCapability cap) {
        entity.getPersistentData().put(TAG_MIRROR, cap.serializeNBT());
    }
}

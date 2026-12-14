package com.abovethememe.capability.madubiao;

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

public class MadubiaoCapabilityProvider implements ICapabilitySerializable<CompoundTag> {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "madubiao");
    public static final Capability<IMadubiaoCapability> CAPABILITY = CapabilityManager.get(new CapabilityToken<>() {});
    public static final String TAG_MIRROR = "abovethememe:madubiao";

    private final MadubiaoCapabilityImpl backend = new MadubiaoCapabilityImpl();
    private LazyOptional<IMadubiaoCapability> optional = LazyOptional.of(() -> backend);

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

    public static Optional<IMadubiaoCapability> get(LivingEntity entity) {
        return entity.getCapability(CAPABILITY).resolve();
    }

    public static void syncToPersistentData(LivingEntity entity, IMadubiaoCapability cap) {
        entity.getPersistentData().put(TAG_MIRROR, cap.serializeNBT());
    }
}

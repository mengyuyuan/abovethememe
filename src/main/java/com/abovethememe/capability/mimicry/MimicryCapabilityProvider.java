package com.abovethememe.capability.mimicry;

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

public class MimicryCapabilityProvider implements ICapabilitySerializable<CompoundTag> {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "mimicry");
    public static final Capability<IMimicryCapability> CAPABILITY = CapabilityManager.get(new CapabilityToken<>() {});
    public static final String TAG_MIRROR = "abovethememe:mimicry_mirror";

    private final MimicryCapabilityImpl backend = new MimicryCapabilityImpl();
    private LazyOptional<IMimicryCapability> optional = LazyOptional.of(() -> backend);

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

    public static Optional<IMimicryCapability> get(@Nullable LivingEntity entity) {
        if (entity == null) {
            return Optional.empty();
        }
        return entity.getCapability(CAPABILITY).resolve();
    }

    public static void syncToPersistentData(LivingEntity entity, IMimicryCapability cap) {
        entity.getPersistentData().put(TAG_MIRROR, cap.serializeNBT());
    }
}

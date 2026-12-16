package com.abovethememe.capability.flat2d;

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

public class Flat2dCapabilityProvider implements ICapabilitySerializable<CompoundTag> {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "flat2d");
    public static final Capability<IFlat2dCapability> CAPABILITY = CapabilityManager.get(new CapabilityToken<>() {});
    public static final String TAG_MIRROR = "abovethememe:flat2d_mirror";

    private final Flat2dCapabilityImpl backend = new Flat2dCapabilityImpl();
    private LazyOptional<IFlat2dCapability> optional = LazyOptional.of(() -> backend);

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

    public static IFlat2dCapability existing(LivingEntity entity) {
        return get(entity).orElse(null);
    }

    public static Optional<IFlat2dCapability> get(@Nullable LivingEntity entity) {
        if (entity == null) {
            return Optional.empty();
        }
        return entity.getCapability(CAPABILITY).resolve();
    }

    public static void syncToPersistentData(LivingEntity entity, IFlat2dCapability cap) {
        entity.getPersistentData().put(TAG_MIRROR, cap.serializeNBT());
    }
}

package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

/** Resolve a fresh sided capability. Do not retain handlers past the current event. */
final class EnergyPort {
    private EnergyPort() {}

    static IEnergyStorage find(ServerLevel level,BlockPos pos,Direction face) {
        if (level==null || !level.isLoaded(pos)) return null;
        var machine=level.getBlockEntity(pos);
        if (machine==null || machine.isRemoved()) return null;
        return machine.getCapability(ForgeCapabilities.ENERGY,face).resolve().orElse(null);
    }
}

package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.capabilities.Capabilities;

/** Resolve a fresh sided capability. Do not retain handlers past the current event. */
final class EnergyPort {
    private EnergyPort() {}

    static IEnergyStorage find(ServerLevel level,BlockPos pos,Direction face) {
        if (level==null || !level.isLoaded(pos)) return null;
        var machine=level.getBlockEntity(pos);
        if (machine==null || machine.isRemoved()) return null;
        return level.getCapability(Capabilities.EnergyStorage.BLOCK,pos,face);
    }
}

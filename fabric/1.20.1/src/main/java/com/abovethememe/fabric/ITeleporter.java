package com.abovethememe.fabric;

import java.util.function.Function;
import net.fabricmc.fabric.api.dimension.v1.FabricDimensions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.PortalInfo;

/** A precise portal exit (prison recoil, deep ocean, severed portal) bypasses the portal search. */
public interface ITeleporter {
    PortalInfo getPortalInfo(Entity entity,ServerLevel dest,Function<ServerLevel,PortalInfo> vanilla);
    default Entity placeEntity(Entity entity,ServerLevel source,ServerLevel dest,float yaw,Function<Boolean,Entity> move) {
        return move.apply(false);
    }
    default boolean isVanilla() { return false; }
    default boolean playTeleportSound(ServerPlayer player,ServerLevel source,ServerLevel dest) { return true; }
    static Entity change(Entity entity,ServerLevel target,ITeleporter gate) {
        if (!(entity.level() instanceof ServerLevel source)) return null;
        var exit=gate.getPortalInfo(entity,target,level -> null);
        if (exit==null) return null;
        return gate.placeEntity(entity,source,target,entity.getYRot(),
            portal->FabricDimensions.teleport(entity,target,exit));
    }
}

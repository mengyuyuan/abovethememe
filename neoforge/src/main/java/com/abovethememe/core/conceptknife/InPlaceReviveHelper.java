package com.abovethememe.core.conceptknife;

import com.abovethememe.core.authorbrush.AuthorRollbackManager;
import com.abovethememe.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * Shared server-side helper for true in-place player revival (Concept Knife, Author Brush, Calligraphy Death Ledger)
 * that preserves the player's real bed/respawn anchor while avoiding a spawn/bed round-trip.
 */
public final class InPlaceReviveHelper {

    public record DeathOrigin(ServerLevel level, double x, double y, double z, float yRot, float xRot) {}

    private static final ThreadLocal<Vec3> PENDING_IN_PLACE_POS = new ThreadLocal<>();

    private InPlaceReviveHelper() {
    }

    @Nullable
    public static Vec3 getPendingInPlacePos() {
        return PENDING_IN_PLACE_POS.get();
    }

    public static DeathOrigin resolveDeathOrigin(ServerPlayer deadPlayer) {
        MinecraftServer server = deadPlayer.getServer();
        ServerLevel destLevel = null;
        double dx;
        double dy;
        double dz;
        float yRot = deadPlayer.getYRot();
        float xRot = deadPlayer.getXRot();

        CompoundTag pd = deadPlayer.getPersistentData();
        if (pd.contains("abovethememe:death_x")) {
            String dimStr = pd.getString("abovethememe:death_dim");
            ResourceLocation parsedDim = dimStr.isEmpty() ? null : ResourceLocation.tryParse(dimStr);
            if (parsedDim != null && server != null) {
                ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, parsedDim);
                destLevel = server.getLevel(key);
            }
            dx = pd.getDouble("abovethememe:death_x");
            dy = pd.getDouble("abovethememe:death_y");
            dz = pd.getDouble("abovethememe:death_z");
        } else if (deadPlayer.getLastDeathLocation().isPresent()) {
            GlobalPos gp = deadPlayer.getLastDeathLocation().get();
            if (server != null) {
                destLevel = server.getLevel(gp.dimension());
            }
            BlockPos bp = gp.pos();
            dx = bp.getX() + 0.5;
            dy = bp.getY();
            dz = bp.getZ() + 0.5;
        } else {
            destLevel = deadPlayer.serverLevel();
            dx = deadPlayer.getX();
            dy = deadPlayer.getY();
            dz = deadPlayer.getZ();
        }

        if (destLevel == null) {
            destLevel = deadPlayer.serverLevel() != null
                    ? deadPlayer.serverLevel()
                    : (server != null ? server.overworld() : null);
        }
        if (!Double.isFinite(dx) || !Double.isFinite(dy) || !Double.isFinite(dz)) {
            dx = deadPlayer.getX();
            dy = deadPlayer.getY();
            dz = deadPlayer.getZ();
        }
        if (destLevel != null) {
            dy = ensureSafeReviveAltitude(destLevel, dx, dy, dz);
        }
        return new DeathOrigin(destLevel, dx, dy, dz, yRot, xRot);
    }

    private static double ensureSafeReviveAltitude(ServerLevel destLevel, double x, double y, double z) {
        if (y < destLevel.getMinBuildHeight() + 1.0) {
            double safeY = destLevel.getMinBuildHeight() + 2.0;
            BlockPos platformPos = BlockPos.containing(x, safeY - 1.0, z);
            if (destLevel.getBlockState(platformPos).isAir() || !destLevel.getFluidState(platformPos).isEmpty()) {
                destLevel.setBlock(platformPos, Blocks.OBSIDIAN.defaultBlockState(), 3);
            }
            return safeY;
        }
        return y;
    }

    public static ServerPlayer respawnInPlace(ServerPlayer deadPlayer, @Nullable DeathOrigin origin, boolean neutralizeHazards) {
        DeathOrigin resolved = origin != null && origin.level() != null ? origin : resolveDeathOrigin(deadPlayer);
        ServerLevel destLevel = resolved.level();
        double safeY = ensureSafeReviveAltitude(destLevel, resolved.x(), resolved.y(), resolved.z());

        if (neutralizeHazards) {
            AuthorRollbackManager.neutralizeHazardsAround(destLevel, BlockPos.containing(resolved.x(), safeY, resolved.z()));
        }

        ResourceKey<Level> savedRespawnDim = deadPlayer.getRespawnDimension();
        BlockPos savedRespawnPos = deadPlayer.getRespawnPosition();
        float savedRespawnAngle = deadPlayer.getRespawnAngle();
        boolean savedRespawnForced = deadPlayer.isRespawnForced();

        deadPlayer.setRespawnPosition(
                destLevel.dimension(),
                BlockPos.containing(resolved.x(), safeY, resolved.z()),
                resolved.yRot(),
                true,
                false
        );

        Vec3 prevPending = PENDING_IN_PLACE_POS.get();
        PENDING_IN_PLACE_POS.set(new Vec3(resolved.x(), safeY, resolved.z()));
        EntityConceptRulesHandler.markSkipLivingAnchorOnce(deadPlayer.getUUID());
        ServerPlayer revived;
        try {
            revived = deadPlayer.server.getPlayerList().respawn(deadPlayer, false,net.minecraft.world.entity.Entity.RemovalReason.KILLED);
        } finally {
            if (prevPending == null) {
                PENDING_IN_PLACE_POS.remove();
            } else {
                PENDING_IN_PLACE_POS.set(prevPending);
            }
            EntityConceptRulesHandler.clearSkipLivingAnchorOnce(deadPlayer.getUUID());
        }

        deadPlayer.setRespawnPosition(savedRespawnDim, savedRespawnPos, savedRespawnAngle, savedRespawnForced, false);
        revived.setRespawnPosition(savedRespawnDim, savedRespawnPos, savedRespawnAngle, savedRespawnForced, false);
        if (deadPlayer.connection != null) {
            deadPlayer.connection.player = revived;
        }

        revived.setYRot(resolved.yRot());
        revived.setXRot(resolved.xRot());
        revived.setYHeadRot(resolved.yRot());
        revived.setYBodyRot(resolved.yRot());
        if (!revived.serverLevel().equals(destLevel)
                || revived.position().distanceToSqr(resolved.x(), safeY, resolved.z()) > 0.01) {
            ModNetwork.safeTeleport(revived, destLevel, resolved.x(), safeY, resolved.z(), resolved.yRot(), resolved.xRot());
        }
        revived.setDeltaMovement(Vec3.ZERO);
        revived.fallDistance = 0.0f;
        if (revived.connection != null) {
            revived.connection.resetPosition();
        }
        return revived;
    }
}

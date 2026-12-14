package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockMechanicManager;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import com.abovethememe.core.conceptknife.GateLedger;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.feature.configurations.EndGatewayConfiguration;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TheEndGatewayBlockEntity.class)
public abstract class TheEndGatewayBlockEntityMixin implements GateLedger.GatewayExit {
    @Shadow private BlockPos exitPortal;
    @Shadow private boolean exactTeleport;
    @Shadow private static BlockPos findOrCreateValidTeleportPos(ServerLevel level, BlockPos pos) { throw new AssertionError(); }
    @Shadow private static BlockPos findExitPosition(Level level, BlockPos pos) { throw new AssertionError(); }
    @Shadow private static void spawnGatewayPortal(ServerLevel level, BlockPos pos, EndGatewayConfiguration config) { throw new AssertionError(); }

    // Expose the same exit selection as the 1.21 getPortalPosition method, without requiring
    // the original block to be installed or teleporting the traveller twice.
    @Override public Vec3 abovethememe$exit(ServerLevel level, BlockPos pos) {
        if (exitPortal == null && level.dimension()==Level.END) {
            exitPortal = findOrCreateValidTeleportPos(level,pos).above(10);
            spawnGatewayPortal(level,exitPortal,EndGatewayConfiguration.knownExit(pos,false));
        }
        if (exitPortal==null) return null;
        return Vec3.atBottomCenterOf(exactTeleport ? exitPortal : findExitPosition(level,exitPortal));
    }


    @Inject(method = "teleportEntity", at = @At("HEAD"), cancellable = true)
    private static void abovethememe$severEndGatewayPortal(Level level, BlockPos pos, BlockState state,
                                                             Entity entity, TheEndGatewayBlockEntity gateway,
                                                             CallbackInfo ci) {
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_PORTAL)) {
            ci.cancel();
        }
    }
}

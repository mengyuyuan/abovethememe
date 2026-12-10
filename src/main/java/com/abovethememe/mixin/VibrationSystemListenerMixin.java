package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockMechanicManager;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.vibrations.VibrationSystem;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(VibrationSystem.Listener.class)
public abstract class VibrationSystemListenerMixin {

    @Inject(
            method = "isOccluded(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void abovethememe$checkSeveredSilenceOcclusion(Level level, Vec3 from, Vec3 to,
                                                                   CallbackInfoReturnable<Boolean> cir) {
        if (!BlockMechanicManager.hasAnySeveredSilence(level)) {
            return;
        }
        Vec3 start = new Vec3(Mth.floor(from.x) + 0.5, Mth.floor(from.y) + 0.5, Mth.floor(from.z) + 0.5);
        Vec3 end = new Vec3(Mth.floor(to.x) + 0.5, Mth.floor(to.y) + 0.5, Mth.floor(to.z) + 0.5);
        boolean occluded = BlockGetter.traverseBlocks(start, end, null, (ctx, pos) -> {
            if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_SILENCE)) {
                return null;
            }
            return level.getBlockState(pos).is(BlockTags.OCCLUDES_VIBRATION_SIGNALS) ? Boolean.TRUE : null;
        }, ctx -> Boolean.FALSE);
        cir.setReturnValue(occluded);
    }
}

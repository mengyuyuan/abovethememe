package com.abovethememe.mixin;

import com.abovethememe.core.authorbrush.BlastDrops;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Explosion.class)
abstract class BrushBlastMixin {
    @WrapMethod(method="finalizeExplosion")
    private void above$collect(boolean particles,Operation<Void> original) {
        BlastDrops.during(this,()->original.call(particles));
    }

    @Inject(method="addBlockDrops",at=@At("HEAD"))
    private static void above$fragment(it.unimi.dsi.fastutil.objects.ObjectArrayList<?> drops,ItemStack stack,BlockPos pos,CallbackInfo ci) {
        BlastDrops.source(stack,pos);
    }

    @WrapOperation(method="finalizeExplosion",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/block/Block;popResource(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V"))
    private void above$drop(Level level,BlockPos pos,ItemStack stack,Operation<Void> original) {
        BlastDrops.emit(pos,stack,()->original.call(level,pos,stack));
    }
}

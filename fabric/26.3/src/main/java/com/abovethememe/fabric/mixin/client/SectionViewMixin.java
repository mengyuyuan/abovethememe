package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.BlockView;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(net.minecraft.client.renderer.chunk.SectionCompiler.class)
abstract class SectionViewMixin {
    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="compile",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/block/state/BlockState;isSolidRender()Z"))
    private boolean above$solid(boolean solid, net.minecraft.core.SectionPos section,
            net.minecraft.client.renderer.chunk.RenderSectionRegion world,
            @com.llamalad7.mixinextras.sugar.Local(ordinal=2) BlockPos pos) {
        int override=BlockView.opacity(world,pos);
        return override==BlockView.NORMAL ? solid : override==BlockView.OPAQUE;
    }
}

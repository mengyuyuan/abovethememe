package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.ExplosionEvent;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerExplosion.class)
abstract class BlastMixin {
    @Unique private List<BlockPos> oob$positions;

    @Inject(method="explode",at=@At("HEAD"),cancellable=true)
    private void oob$start(CallbackInfoReturnable<Integer> ci) {
        ServerExplosion blast=(ServerExplosion)(Object)this;
        if (Platform.EVENT_BUS.post(new ExplosionEvent.Start(blast.level(),blast))) ci.setReturnValue(0);
    }

    @ModifyExpressionValue(method="explode", at=@At(value="INVOKE",
        target="Lnet/minecraft/world/level/ServerExplosion;calculateExplodedPositions()Ljava/util/List;"))
    private List<BlockPos> oob$blocks(List<BlockPos> blocks) {
        return oob$positions=blocks;
    }

    @ModifyExpressionValue(method="hurtEntities",at=@At(value="INVOKE",
        target="Lnet/minecraft/server/level/ServerLevel;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<Entity> oob$targets(List<Entity> targets) {
        ServerExplosion blast=(ServerExplosion)(Object)this;
        Platform.EVENT_BUS.post(new ExplosionEvent.Detonate(blast.level(), blast, targets, oob$positions));
        oob$positions=null;
        return targets;
    }
}

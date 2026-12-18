package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Unique;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.injection.callback.*;
import java.util.List;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.entity.Entity;

@Mixin(Explosion.class)
abstract class BlastMixin {
    @Shadow @Final private Level level;
    @Unique private boolean oob$cancelled;

    @Inject(method="explode",at=@At("HEAD"),cancellable=true)
    private void oob$start(CallbackInfo ci) {
        oob$cancelled=Platform.EVENT_BUS.post(new ExplosionEvent.Start(level,(Explosion)(Object)this));
        if(oob$cancelled) ci.cancel();
    }

    @ModifyExpressionValue(method="explode",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<Entity> oob$targets(List<Entity> targets) {
        Platform.EVENT_BUS.post(new ExplosionEvent.Detonate(level,(Explosion)(Object)this,targets));
        return targets;
    }

    @Inject(method="finalizeExplosion",at=@At("HEAD"),cancellable=true)
    private void oob$finish(boolean particles,CallbackInfo ci) {
        if(oob$cancelled) ci.cancel();
    }
}

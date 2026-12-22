package com.abovethememe.mixin;

import com.abovethememe.core.authorbrush.RealityLogLedger;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;

/** Observe hearts after armor, shields and all damage modifiers have actually run. */
@Mixin({LivingEntity.class,Player.class})
abstract class BrushWoundMixin {
    @WrapMethod(method="actuallyHurt")
    private void above$measureWound(DamageSource source,float amount,Operation<Void> next) {
        var victim=(LivingEntity)(Object)this;
        float before=victim.getHealth(), gold=victim.getAbsorptionAmount();
        next.call(source,amount);
        if (victim.level() instanceof ServerLevel sl && before>victim.getHealth())
            RealityLogLedger.wound(sl,victim,source,before,Math.max(0,gold-victim.getAbsorptionAmount()));
    }
}

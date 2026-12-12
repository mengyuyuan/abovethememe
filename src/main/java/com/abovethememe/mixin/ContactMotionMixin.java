package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.ContactBehavior;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class ContactMotionMixin {
    @Unique private boolean abovethememe$pendingSnow;

    @Inject(method = "makeStuckInBlock", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/world/entity/Entity;stuckSpeedMultiplier:Lnet/minecraft/world/phys/Vec3;"))
    private void abovethememe$captureFriction(BlockState state, Vec3 scale, CallbackInfo ci) {
        ContactBehavior.recordStuck((Entity)(Object)this,state,scale);
    }

    @Inject(method = "setIsInPowderSnow", at = @At("RETURN"))
    private void abovethememe$latchSnow(boolean active, CallbackInfo ci) {
        if (active && ContactBehavior.borrowedSnow((Entity)(Object)this)) abovethememe$pendingSnow = true;
    }

    // Forge fires LivingTickEvent immediately before Entity.baseTick clears the
    // flag. Carry just this one contact through the reset for vanilla aiStep.
    @Inject(method = "baseTick", at = @At("RETURN"))
    private void abovethememe$restoreSnow(CallbackInfo ci) {
        if (!abovethememe$pendingSnow) return;
        abovethememe$pendingSnow = false;
        ((Entity)(Object)this).setIsInPowderSnow(true);
    }
}

package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockPhysicsTraitHandler;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EndCrystal.class)
public abstract class EndCrystalMixin {

    @Shadow
    protected abstract void onDestroyedBy(DamageSource source);

    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severEndCrystalExplosive(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        EndCrystal self = (EndCrystal) (Object) this;
        if (self.level().isClientSide || !self.getPersistentData().getBoolean(BlockPhysicsTraitHandler.TAG_SEVERED_EXPLOSIVE)) {
            return;
        }
        if (source.getEntity() instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) {
            cir.setReturnValue(false);
            return;
        }
        if (self.isInvulnerableTo(source)) {
            cir.setReturnValue(false);
            return;
        }
        if (!self.isRemoved()) {
            self.remove(Entity.RemovalReason.KILLED);
            this.onDestroyedBy(source);
            if (self.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.SMOKE, self.getX(), self.getY() + 0.5, self.getZ(), 12, 0.3, 0.3, 0.3, 0.04);
                sl.playSound(null, self.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 1.0f, 1.4f);
            }
        }
        cir.setReturnValue(true);
    }
}

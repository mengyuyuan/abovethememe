package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.NativeEffectInheritance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Legendary Monsters 2.0.6 unconditionally ignites the victim or heals a
 * paladin even when Forge rejects the hit. Skip those calls only for protected
 * occupants of our replay. Ordinary pillars retain all native behaviour.
 */
@Pseudo
@Mixin(targets = {
        "net.miauczel.legendary_monsters.entity.AnimatedMonster.Projectile.FireColumnEntity",
        "net.miauczel.legendary_monsters.entity.AnimatedMonster.Projectile.SoulHandEntity"
}, remap = false)
public abstract class NativePillarProtectionMixin {
    @Inject(method = "damage(Lnet/minecraft/world/entity/LivingEntity;)V", at = @At("HEAD"),
            cancellable = true, require = 0, remap = false)
    private void abovethememe$protectOccupant(LivingEntity victim, CallbackInfo ci) {
        if (NativeEffectInheritance.protectedVictim((Entity)(Object)this, victim)) ci.cancel();
    }
}

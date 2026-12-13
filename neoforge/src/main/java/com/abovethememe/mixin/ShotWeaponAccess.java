package com.abovethememe.mixin;

@org.spongepowered.asm.mixin.Mixin(net.minecraft.world.entity.projectile.AbstractArrow.class)
public interface ShotWeaponAccess {
    @org.spongepowered.asm.mixin.gen.Accessor("firedFromWeapon")
    void abovethememe$setWeapon(net.minecraft.world.item.ItemStack weapon);
}

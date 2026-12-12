package com.abovethememe.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.UUID;

/** Projectile#setOwner(null) is a no-op in 1.20.1. Clear both sides of its cache. */
@Mixin(Projectile.class)
public interface RelationProjectileMixin {
    @Accessor("ownerUUID") void abovethememe$relationOwner(UUID owner);
    @Accessor("cachedOwner") void abovethememe$relationCache(Entity owner);
    @Accessor("leftOwner") void abovethememe$relationLeft(boolean left);
}

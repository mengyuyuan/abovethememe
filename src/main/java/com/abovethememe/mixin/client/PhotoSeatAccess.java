package com.abovethememe.mixin.client;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Only for detached photo doubles. Never touch the passenger list or send a mount event. */
@Mixin(Entity.class)
public interface PhotoSeatAccess {
    @Accessor("vehicle") void abovethememe$photoSeat(Entity vehicle);
}

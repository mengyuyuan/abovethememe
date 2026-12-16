package com.abovethememe.mixin.client;

import com.abovethememe.photo.PhotoSky;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.LevelTimeAccess;
import org.spongepowered.asm.mixin.Mixin;

/** Celestial angles and skylight normally bypass Level.getDayTime(). Override
 * the inherited LevelAccessor default only on the client, leaving ticking alone. */
@Mixin(ClientLevel.class)
abstract class PhotoSunMixin implements LevelTimeAccess {
    @Override public long dayTime() {
        var level=(ClientLevel)(Object)this;
        return PhotoSky.active(level)?PhotoSky.day():level.getLevelData().getDayTime();
    }
}

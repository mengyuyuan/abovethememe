package com.abovethememe.fabric.mixin.client;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.client.ClientEvents.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.abovethememe.fabric.Events.PlayLevelSoundEvent;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

@Mixin(net.minecraft.client.multiplayer.ClientLevel.class)
abstract class SoundClientMixin {
    @Inject(method="playSeededSound(Lnet/minecraft/world/entity/player/Player;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
            at=@At("HEAD"),cancellable=true)
    private void oob$placed(Player except,double x,double y,double z,Holder<SoundEvent> sound,SoundSource category,
            float volume,float pitch,long seed,CallbackInfo ci) {
        if(Platform.EVENT_BUS.post(new PlayLevelSoundEvent.AtPosition((Level)(Object)this,sound,category,volume,pitch,new Vec3(x,y,z)))) ci.cancel();
    }

    @Inject(method="playSeededSound(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
            at=@At("HEAD"),cancellable=true)
    private void oob$actor(Player except,Entity actor,Holder<SoundEvent> sound,SoundSource category,
            float volume,float pitch,long seed,CallbackInfo ci) {
        if(Platform.EVENT_BUS.post(new PlayLevelSoundEvent.AtEntity((Level)(Object)this,sound,category,volume,pitch,actor))) ci.cancel();
    }
}

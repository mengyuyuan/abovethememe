package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.WaveCues;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Intercept only the native strike, including the client-side sound prediction. */
@Pseudo
@Mixin(targets="fuzs.mutantmonsters.world.item.HulkHammerItem",remap=false)
public abstract class HammerStrikeMixin {
    @WrapOperation(method={"useOn","m_6225_"},at={
            @At(value="INVOKE",target="Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"),
            @At(value="INVOKE",target="Lnet/minecraft/world/level/Level;m_5594_(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V")
    },require=0,remap=false)
    private void above$strike(Level level,Player except,BlockPos pos,SoundEvent event,SoundSource channel,
                              float volume,float pitch,Operation<Void> original,@Local(argsOnly=true) UseOnContext use) {
        if (WaveCues.strike(level,pos,use.getItemInHand()))
            original.call(level,WaveCues.listenerException(except),pos,event,channel,volume,pitch);
    }
}

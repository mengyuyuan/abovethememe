package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.RelationCuts;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ExperienceOrb.class)
public abstract class RelationOrbMixin implements com.abovethememe.core.dayun.SurfaceLoot.Attraction {
    @Shadow private Player followingPlayer;

    @Override public Player above$attractedTo() { return followingPlayer; }

    // After vanilla's periodic scan, before it applies acceleration. Pickup,
    // merging, age, XP value and Mending are untouched.
    @Inject(method="tick",at=@At(value="FIELD",
            target="Lnet/minecraft/world/entity/ExperienceOrb;followingPlayer:Lnet/minecraft/world/entity/player/Player;",
            ordinal=0))
    private void abovethememe$chooseXpEnd(CallbackInfo ci) {
        var orb=(ExperienceOrb)(Object)this;
        if (!orb.level().isClientSide) followingPlayer=RelationCuts.orbTarget(orb,followingPlayer);
    }
}

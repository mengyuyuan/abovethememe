package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Creeper.class)
public abstract class CreeperMixin implements com.abovethememe.core.authorbrush.SuspendedInk.Fuse {
    @org.spongepowered.asm.mixin.Shadow private int swell;
    @org.spongepowered.asm.mixin.Shadow private int oldSwell;
    @org.spongepowered.asm.mixin.Shadow @org.spongepowered.asm.mixin.Final
    private static net.minecraft.network.syncher.EntityDataAccessor<Boolean> DATA_IS_IGNITED;

    @Override public void above$extinguish() {
        var mob=(Creeper)(Object)this;
        swell=oldSwell=0;
        mob.getEntityData().set(DATA_IS_IGNITED,false);
        mob.setSwellDir(-1);
    }

    @Inject(method="getSwellDir",at=@At("HEAD"),cancellable=true)
    private void above$holdFuse(CallbackInfoReturnable<Integer> cir) {
        if (com.abovethememe.core.authorbrush.SuspendedInk.held((Creeper)(Object)this)) cir.setReturnValue(0);
    }


    private boolean above$boxing() {
        return com.abovethememe.core.longji.SpineDuel.engaged((Creeper)(Object)this);
    }

    @Inject(method = "explodeCreeper()V", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severCreeperExplode(CallbackInfo ci) {
        if (com.abovethememe.core.authorbrush.InkFuture.sneeze((Creeper)(Object)this)) {
            ci.cancel();
            return;
        }
        if (above$boxing() || NativeMobMechanicEngine.hasSeveredActiveSkillPrefix((Creeper) (Object) this, "creeper_blast")) {
            ci.cancel();
        }
    }

    @Inject(method = "ignite()V", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severCreeperIgnite(CallbackInfo ci) {
        if (above$boxing() || NativeMobMechanicEngine.hasSeveredActiveSkillPrefix((Creeper) (Object) this, "creeper_blast")) {
            ci.cancel();
        }
    }

    @Inject(method = "setSwellDir(I)V", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severCreeperSwell(int dir, CallbackInfo ci) {
        if (dir > 0 && (above$boxing() || NativeMobMechanicEngine.hasSeveredActiveSkillPrefix((Creeper) (Object) this, "creeper_blast"))) {
            ci.cancel();
        }
    }

    @Inject(
            method = "mobInteract(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void abovethememe$preventIgniterConsumeWhenSevered(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (player.getItemInHand(hand).is(ItemTags.CREEPER_IGNITERS)
                && NativeMobMechanicEngine.hasSeveredActiveSkillPrefix((Creeper) (Object) this, "creeper_blast")) {
            cir.setReturnValue(InteractionResult.CONSUME);
        }
    }
}

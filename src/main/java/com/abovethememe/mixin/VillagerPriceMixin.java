package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.VillagerRelations;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Unique;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Villager.class)
public abstract class VillagerPriceMixin implements VillagerRelations.Trip {
    @Unique private BlockPos above$job;
    @Unique private int above$travel;

    @Override public void above$visit(BlockPos site) {
        above$job=site;
        above$travel=200;
    }

    @Inject(method="customServerAiStep",at=@At("TAIL"))
    private void above$workTrip(CallbackInfo ci) {
        if (above$job==null) return;
        if (--above$travel<=0 || (above$travel%4==0 && !VillagerRelations.walking((Villager)(Object)this,above$job)))
            above$job=null;
    }

    @Inject(method="updateSpecialPrices",at=@At("TAIL"))
    private void above$oneDiscount(Player customer,CallbackInfo ci) {
        VillagerRelations.prices((Villager)(Object)this,customer);
    }
}

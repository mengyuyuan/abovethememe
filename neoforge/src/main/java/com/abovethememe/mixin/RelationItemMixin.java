package com.abovethememe.mixin;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.RelationCuts;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
public abstract class RelationItemMixin {
    @Inject(method="tick",at=@At("TAIL"))
    private void abovethememe$channelXp(CallbackInfo ci) {
        var drop=(ItemEntity)(Object)this;
        if (!drop.level().isClientSide && !drop.isRemoved() && StackData.hasTag(drop.getItem())) {
            RelationCuts.attract(drop,drop.getItem());
        }
    }
}

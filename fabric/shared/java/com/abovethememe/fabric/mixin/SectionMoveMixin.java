package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.Events.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityAccess;

@Mixin(targets="net.minecraft.world.level.entity.PersistentEntitySectionManager$Callback")
abstract class SectionMoveMixin {
    @Shadow @Final private EntityAccess entity;
    @Shadow private long currentSectionKey;

    @Inject(method="onMove",at=@At("HEAD"))
    private void oob$section(CallbackInfo ci) {
        if(!(entity instanceof Entity actor)) return;
        long target=SectionPos.asLong(actor.blockPosition());
        if(target!=currentSectionKey)
            Platform.EVENT_BUS.post(new EntityEvent.EnteringSection(actor,SectionPos.of(currentSectionKey),SectionPos.of(target)));
    }
}

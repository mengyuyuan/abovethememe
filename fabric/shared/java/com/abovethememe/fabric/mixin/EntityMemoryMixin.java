package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.EntityMemory;
import com.abovethememe.fabric.Memory;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class EntityMemoryMixin implements EntityMemory, EntityMemory.Storage {
    @Unique private Memory oob$state;

    @Override public Memory oob$memory() {
        if(oob$state==null) oob$state=new Memory();
        return oob$state;
    }

    @Inject(method="saveWithoutId",at=@At("RETURN"))
    private void oob$save(CompoundTag tag,CallbackInfoReturnable<CompoundTag> ci) {
        if(oob$state!=null) oob$state.save(ci.getReturnValue());
    }

    @Inject(method="load",at=@At("HEAD"))
    private void oob$load(CompoundTag tag,CallbackInfo ci) {
        if(oob$state!=null || tag.contains(Memory.DATA) || tag.contains(Memory.TRAITS) ||
                tag.contains("ForgeData") || tag.contains("ForgeCaps") ||
                tag.contains("NeoForgeData") || tag.contains("neoforge:attachments"))
            oob$state=Memory.load(tag);
    }
}

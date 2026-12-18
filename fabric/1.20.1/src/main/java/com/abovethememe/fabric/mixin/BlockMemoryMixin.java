package com.abovethememe.fabric.mixin;

import com.abovethememe.fabric.EntityMemory;
import com.abovethememe.fabric.Memory;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntity.class)
abstract class BlockMemoryMixin implements EntityMemory, EntityMemory.Storage {
    @Unique private Memory oob$state;
    @Override public Memory oob$memory() {
        if(oob$state==null) oob$state=new Memory();
        return oob$state;
    }

    @Inject(method="saveAdditional",at=@At("TAIL"))
    private void oob$save(CompoundTag tag,CallbackInfo ci) {
        if(oob$state!=null) oob$state.save(tag);
    }

    @Inject(method="load",at=@At("HEAD"))
    private void oob$load(CompoundTag tag,CallbackInfo ci) {
        if(oob$state!=null || tag.contains(Memory.DATA) || tag.contains("ForgeData") || tag.contains("NeoForgeData"))
            oob$state=Memory.load(tag);
    }
}

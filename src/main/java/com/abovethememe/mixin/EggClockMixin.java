package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.TraitParts;
import net.minecraft.world.entity.animal.Chicken;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Chicken.class)
public abstract class EggClockMixin {
    // The first write decrements EggLayTime. Only change the second write after vanilla
    // has admitted an adult non-jockey and generated the actual egg, sound and game event.
    @Inject(method="aiStep",at=@At(value="FIELD",target="Lnet/minecraft/world/entity/animal/Chicken;eggTime:I",
            opcode=Opcodes.PUTFIELD,ordinal=1,shift=At.Shift.AFTER))
    private void abovethememe$afterLaying(CallbackInfo ci) {
        com.abovethememe.core.conceptknife.PistonDrive.laid((Chicken)(Object)this);
        TraitParts.afterEgg((Chicken)(Object)this);
    }
}

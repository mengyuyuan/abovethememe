package com.abovethememe.mixin;

import net.minecraft.world.level.block.TargetBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(TargetBlock.class)
public interface NativeTargetAccess {
    @Invoker("getRedstoneStrength")
    static int abovethememe$score(BlockHitResult hit, Vec3 location) {
        throw new AssertionError("TargetBlock access mixin missing");
    }
}

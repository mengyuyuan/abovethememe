package com.abovethememe.fabric.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.WorldLoader;
import net.minecraft.world.level.dimension.LevelStem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Vanilla GameTestServer bakes the flat preset against an empty LevelStem registry.
 * Include the real mod datapack dimensions from the load context, as a normal save does. */
@Mixin(GameTestServer.class)
abstract class PhotoWorldsMixin {
    @ModifyArg(method="method_40377",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/levelgen/WorldDimensions;bake(Lnet/minecraft/core/Registry;)Lnet/minecraft/world/level/levelgen/WorldDimensions$Complete;"),index=0)
    private static Registry<LevelStem> oob$withPhotoStudio(Registry<LevelStem> empty,
            @Local(argsOnly=true) WorldLoader.DataLoadContext context) {
        return context.datapackDimensions().registryOrThrow(Registries.LEVEL_STEM);
    }
}

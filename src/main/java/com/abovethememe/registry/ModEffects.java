package com.abovethememe.registry;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModEffects {
    private ModEffects() {}

    public static final DeferredRegister<MobEffect> EFFECTS =
            DeferredRegister.create(Registries.MOB_EFFECT, AboveTheMemeMod.MOD_ID);
    public static final RegistryObject<MobEffect> MINDLESS =
            EFFECTS.register("mindless", () -> new MobEffect(MobEffectCategory.HARMFUL,0xb54122) {});
}

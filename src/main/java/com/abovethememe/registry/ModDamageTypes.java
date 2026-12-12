package com.abovethememe.registry;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.level.Level;

public class ModDamageTypes {
    public static final ResourceKey<DamageType> OVER_KINDNESS = ResourceKey.create(
            Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "over_kindness")
    );

    public static final ResourceKey<DamageType> BITTER_MELANCHOLY = ResourceKey.create(
            Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "bitter_melancholy")
    );

    public static final ResourceKey<DamageType> DAYUN_CRASH = ResourceKey.create(
            Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "dayun_crash")
    );

    public static final ResourceKey<DamageType> IMPOSTOR_ASSIMILATION = ResourceKey.create(
            Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "impostor_assimilation")
    );

    public static DamageSource overKindness(Level level) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(OVER_KINDNESS));
    }

    public static DamageSource bitterMelancholy(Level level) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(BITTER_MELANCHOLY));
    }

    public static DamageSource dayunCrash(Level level) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAYUN_CRASH));
    }

    public static DamageSource impostorAssimilation(Level level) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(IMPOSTOR_ASSIMILATION));
    }
}

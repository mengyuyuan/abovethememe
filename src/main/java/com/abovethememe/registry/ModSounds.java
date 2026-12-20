package com.abovethememe.registry;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public final class ModSounds {
    private ModSounds() {}

    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, AboveTheMemeMod.MOD_ID);
    public static final RegistryObject<SoundEvent> PULSE = sound("aimu_pulse");
    public static final RegistryObject<SoundEvent> PEEL = sound("aimu_peel");
    public static final RegistryObject<SoundEvent> DAYUN_TIRES = sound("dayun_tires");
    public static final RegistryObject<SoundEvent> INCH = sound("inch");
    public static final RegistryObject<SoundEvent> INCH_FANG = sound("inch_fang");
    public static final RegistryObject<SoundEvent> INCH_RECALL = sound("inch_recall");
    public static final RegistryObject<SoundEvent> DRAGON_HAUL = sound("dragon_haul");
    public static final RegistryObject<SoundEvent> DRAGON_LAND = sound("dragon_land");

    public static final RegistryObject<SoundEvent> YULONG_GATE = sound("yulong_gate");

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, name)));
    }
}

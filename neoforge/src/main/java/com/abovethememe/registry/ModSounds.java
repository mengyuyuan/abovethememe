package com.abovethememe.registry;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class ModSounds {
    private ModSounds() {}

    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, AboveTheMemeMod.MOD_ID);
    public static final DeferredHolder<SoundEvent, SoundEvent> PULSE = sound("aimu_pulse");
    public static final DeferredHolder<SoundEvent, SoundEvent> PEEL = sound("aimu_peel");
    public static final DeferredHolder<SoundEvent, SoundEvent> DAYUN_TIRES = sound("dayun_tires");
    public static final DeferredHolder<SoundEvent, SoundEvent> INCH = sound("inch");
    public static final DeferredHolder<SoundEvent, SoundEvent> INCH_FANG = sound("inch_fang");
    public static final DeferredHolder<SoundEvent, SoundEvent> INCH_RECALL = sound("inch_recall");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_HAUL = sound("dragon_haul");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_LAND = sound("dragon_land");

    public static final DeferredHolder<SoundEvent, SoundEvent> YULONG_GATE = sound("yulong_gate");

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, name)));
    }
}

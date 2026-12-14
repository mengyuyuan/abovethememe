package com.abovethememe.gametest;

import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class SealLabGameTest {
    @GameTest(template="arena",batch="dawn_clocks",timeoutTicks=140)
    public static void twoCourtyards(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->new DawnScenarioGameTest(h).rules());
    }

    @GameTest(template="arena",batch="dawn_proof",timeoutTicks=100)
    public static void proofBeforeWriting(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->new DawnScenarioGameTest(h).preview());
    }

    public static final class Listener {
        int knocks;
        void begin() { NeoForge.EVENT_BUS.register(this); }
        void end() { NeoForge.EVENT_BUS.unregister(this); }
        @SubscribeEvent public void sound(PlayLevelSoundEvent event) {
            if (event.getSound()!=null && event.getSound().value()==net.minecraft.sounds.SoundEvents.CHAIN_BREAK) knocks++;
        }
    }

    @GameTest(template="arena",batch="care_isolate",timeoutTicks=190)
    public static void isolateCarrier(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->new SealScenarioGameTest(h).isolate());
    }

    static ItemStack waterBottle() {
        return com.abovethememe.port.PotionUtils.setPotion(new ItemStack(net.minecraft.world.item.Items.POTION),
                net.minecraft.world.item.alchemy.Potions.WATER);
    }

    @GameTest(template="arena",batch="care_machines",timeoutTicks=360)
    public static void machineMood(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->new CareScenarioGameTest(h).machines());
    }

    @GameTest(template="arena",batch="care_push",timeoutTicks=120)
    public static void pushedOrRescued(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->new CareScenarioGameTest(h).responsibility());
    }

    static boolean looksLike(ItemStack item,Item model) {
        var tag=com.abovethememe.port.StackData.getTag(item);
        return tag!=null && tag.getInt("abovethememe:borrowed_look")==Item.getId(model);
    }

    @GameTest(template="arena",batch="seal_copyFirst",timeoutTicks=220)
    public static void copyFirst(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->new SealScenarioGameTest(h).copyFirst());
    }

    @GameTest(template="arena",batch="seal_flatFirst",timeoutTicks=220)
    public static void flatFirst(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->new SealScenarioGameTest(h).flatFirst());
    }

    @GameTest(template="arena",batch="seal_beatFirst",timeoutTicks=220)
    public static void beatFirst(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->new SealScenarioGameTest(h).beatFirst());
    }

    @GameTest(template="arena",batch="seal_close",timeoutTicks=360)
    public static void noChargeRefund(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->new SealScenarioGameTest(h).silentClose());
    }

    @GameTest(template="arena",batch="seal_contact",timeoutTicks=155)
    public static void noBrokenContact(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->new SealScenarioGameTest(h).contact());
    }

    @GameTest(template="arena",batch="seal_mirror",timeoutTicks=120)
    public static void faceIsNotGuilt(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->new SealScenarioGameTest(h).mirror());
    }

    @GameTest(template="arena",batch="seal_trail",timeoutTicks=200)
    public static void noJumpOrGap(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->new SealScenarioGameTest(h).trail());
    }

    @GameTest(template="arena",batch="seal_pulse",timeoutTicks=200)
    public static void noDoubleBeats(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->new SealScenarioGameTest(h).pulse());
    }
}

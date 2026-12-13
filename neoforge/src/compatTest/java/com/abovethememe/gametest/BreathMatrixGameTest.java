package com.abovethememe.gametest;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import com.abovethememe.port.StackData;

import java.util.ArrayList;
import java.util.List;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class BreathMatrixGameTest {
    static ItemStack reload(ItemStack stack) {
        return StackData.load(StackData.serializeNBT(stack));
    }

    static void breathe(Mob dragon,Vec3 point) throws ReflectiveOperationException {
        dragon.getClass().getMethod("breathAttack",double.class,double.class,double.class,boolean.class)
                .invoke(dragon,point.x,point.y,point.z,false);
    }

    public static final class Probe {
        private Mob target;
        private long start;
        final List<Integer> hits=new ArrayList<>();
        final List<String> sounds=new ArrayList<>();

        void begin(ServerLevel level,Mob target) {
            this.target=target;
            start=level.getGameTime();
            hits.clear();
            sounds.clear();
            NeoForge.EVENT_BUS.register(this);
        }
        void end() { NeoForge.EVENT_BUS.unregister(this); }

        @SubscribeEvent public void damage(LivingDamageEvent.Pre event) {
            if (event.getEntity()!=target || event.getSource().getEntity()==null) return;
            hits.add((int)(target.level().getGameTime()-start));
        }
        @SubscribeEvent public void sound(PlayLevelSoundEvent event) {
            if (event.getLevel()!=target.level() || event.getSound()==null) return;
            var key=BuiltInRegistries.SOUND_EVENT.getKey(event.getSound().value());
            if (key!=null && key.getNamespace().equals("iceandfire") && key.getPath().contains("breath"))
                sounds.add((target.level().getGameTime()-start)+"/"+key.getPath());
        }
    }

    @GameTest(template="arena",batch="care_dragon",timeoutTicks=150)
    public static void dragonAsMount(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->new BreathScenarioGameTest(h,"mounted").mounted());
    }

    @GameTest(template="arena",batch="breath_interrupt",timeoutTicks=150)
    public static void freezeWallAndLoss(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->new BreathScenarioGameTest(h,"interrupt").interrupt());
    }

    @GameTest(template="arena",batch="breath_transfer",timeoutTicks=150)
    public static void transferCosts(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->new BreathScenarioGameTest(h,"transfer").cost());
    }

    @GameTest(template="arena",batch="breath_fire",timeoutTicks=210)
    public static void fireDragonRoundTrip(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->new BreathScenarioGameTest(h,"fire").start());
    }

    @GameTest(template="arena",batch="breath_ice",timeoutTicks=210)
    public static void iceDragonRoundTrip(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->new BreathScenarioGameTest(h,"ice").start());
    }

    @GameTest(template="arena",batch="breath_lightning",timeoutTicks=210)
    public static void lightningDragonRoundTrip(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->new BreathScenarioGameTest(h,"lightning").start());
    }
}

package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.tool;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ModFlightMediaGameTest {
    private static final String SHOT="legendary_monsters:thrown_annihilation_bottle";
    private static final String FIRE="legendary_monsters:green_fire_strike";

    public static final class Probe implements AutoCloseable {
        private final HitMediaGameTest.HitMediaWitness viewer;
        private final ArrayList<Vec3> sounds=new ArrayList<>();

        Probe(ServerPlayer p) {
            viewer=new HitMediaGameTest.HitMediaWitness(p);
            MinecraftForge.EVENT_BUS.register(this);
        }

        @SubscribeEvent(priority=EventPriority.LOWEST)
        public void sound(PlayLevelSoundEvent e) {
            if (e.isCanceled() || e.getLevel()!=viewer.level || e.getSound()==null
                    || e.getSound().value()!=SoundEvents.SPLASH_POTION_BREAK) return;
            sounds.add(e instanceof PlayLevelSoundEvent.AtEntity at ? at.getEntity().position()
                    : ((PlayLevelSoundEvent.AtPosition)e).getPosition());
        }

        void expect(GameTestHelper h,Cow cow,boolean sound,boolean particles) {
            var bursts=viewer.particles.stream().filter(packet->
                    FIRE.equals(BuiltInRegistries.PARTICLE_TYPE.getKey(packet.getParticle().getType()).toString())).toList();
            var center=cow.getBoundingBox().getCenter();
            h.assertTrue(sounds.size()==(sound ? 1 : 0) && (!sound || sounds.get(0).distanceToSqr(center)<2.25),
                    "Expected break sound="+sound+" near "+center+" got "+sounds);
            h.assertTrue(bursts.size()==(particles ? 1 : 0),"Expected green strike="+particles+" got "+bursts.size());
            if (particles) {
                var packet=bursts.get(0);
                var point=new Vec3(packet.getX(),packet.getY(),packet.getZ());
                h.assertTrue(packet.getCount()==1 && point.distanceToSqr(center.add(0,2,0))<2.25,
                        "Green strike misplaced at "+point+" for "+center+" count="+packet.getCount());
            }
            sounds.clear();
            viewer.particles.clear();
        }

        public void close() {
            MinecraftForge.EVENT_BUS.unregister(this);
            viewer.close();
        }
    }

    private static Cow target(GameTestHelper h,Vec3 center) {
        var cow=EntityType.COW.create(h.getLevel());
        cow.moveTo(center.x,center.y-cow.getBbHeight()/2,center.z,180,0);
        h.assertTrue(h.getLevel().addFreshEntity(cow),"No bottle target");
        return cow;
    }

    private static void toss(GameTestHelper h,Probe probe,ServerPlayer p,ItemStack bottle,boolean sound,boolean particles) {
        p.setItemInHand(MAIN_HAND,bottle);
        p.setXRot(20); // The bottle adds -20 degrees on launch.
        bottle.use(h.getLevel(),p,MAIN_HAND);
        var shots=h.getLevel().getEntitiesOfClass(Projectile.class,p.getBoundingBox().inflate(2),
                shot->!shot.isRemoved() && shot.getOwner()==p
                        && SHOT.equals(BuiltInRegistries.ENTITY_TYPE.getKey(shot.getType()).toString()));
        h.assertTrue(shots.size()==1 && bottle.isEmpty()!=p.getAbilities().instabuild,
                "Unexpected bottle launch "+shots+" remaining="+bottle.getCount());
        var shot=shots.get(0);
        var cow=target(h,shot.position().add(shot.getDeltaMovement().normalize().scale(1.9)));
        try {
            for (int i=0;i<8 && !shot.isRemoved();i++) h.getLevel().tickNonPassenger(shot);
            var damage=cow.getLastDamageSource();
            h.assertTrue(shot.isRemoved() && cow.getMaxHealth()-cow.getHealth()==1 && cow.getRemainingFireTicks()==100
                    && damage!=null && damage.getEntity()==p && damage.getDirectEntity()==p,
                    "Lost bottle impact hp="+cow.getHealth()+" fire="+cow.getRemainingFireTicks()+" source="+damage);
            probe.expect(h,cow,sound,particles);
        } finally {
            cow.discard();
            shot.discard();
        }
    }

    private static ItemStack transfer(GameTestHelper h,Probe probe,ServerPlayer q,ItemStack paper,boolean sound) {
        var stick=new ItemStack(Items.STICK);
        give(h,held(q,stick),reload(paper));
        stick=reload(stick);
        q.setItemInHand(MAIN_HAND,stick);
        var cow=target(h,q.getEyePosition().add(0,0,4));
        try {
            h.assertTrue(ConceptKnifeDispatcher.findAimedLiving(h.getLevel(),q,32)==cow,"Missing stick target");
            stick.use(h.getLevel(),q,MAIN_HAND);
            probe.expect(h,cow,sound,!sound);
            h.assertTrue(cow.getHealth()==cow.getMaxHealth() && !cow.isOnFire()
                    && h.getLevel().getEntitiesOfClass(Projectile.class,q.getBoundingBox().inflate(5),
                    shot->!shot.isRemoved() && shot.getOwner()==q).isEmpty(),"Media replay carried bottle effects");
        } finally { cow.discard(); }
        return take(h,held(q,stick),sound ? "take/shot_sound" : "take/shot_particle","");
    }

    @GameTest(template="arena",batch="mod_flight_media",timeoutTicks=160)
    public static void separateAnnihilationBottleSoundAndStrike(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(4,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(3));
            var bottle=tool("legendary_monsters:bottle_of_annihilation");
            ConceptRules.write(bottle).putString("mode","bottle_media");
            var from=held(p,bottle);
            var suffix=FlightImpact.suffix(bottle,ToolRatings.Part.USE_SHOT,SHOT);
            var sound=BuiltInRegistries.SOUND_EVENT.getKey(SoundEvents.SPLASH_POTION_BREAK).toString();
            try (var probe=new Probe(p)) {
                toss(h,probe,p,bottle.copy(),true,true);
                p.setGameMode(GameType.CREATIVE); // Keep the single cut bottle through all intermediate throws.
                var noise=take(h,from,"shot_sound/item",sound+suffix);
                toss(h,probe,p,bottle,false,true);
                var flash=take(h,from,"shot_particle/item",FIRE+suffix);
                toss(h,probe,p,bottle,false,false);
                give(h,from,transfer(h,probe,q,noise,true));
                toss(h,probe,p,bottle,true,false);
                give(h,from,transfer(h,probe,q,flash,false));
                h.assertTrue(!ToolRatings.altered(bottle),"Bottle still has a cut after both returns");
                p.setGameMode(GameType.SURVIVAL);
                toss(h,probe,p,bottle,true,true);
            }
            System.out.println("MOD_FLIGHT_MEDIA_BOTTLE legendary_monsters:thrown_annihilation_bottle "
                    +"break/green_strike=11/01/00/10/11 damage=1 fire=100 new_wielder_sticks=10/01 restored=both");
            h.succeed();
        });
    }
}

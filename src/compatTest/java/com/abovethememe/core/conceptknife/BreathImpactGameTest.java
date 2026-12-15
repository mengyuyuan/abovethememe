package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class BreathImpactGameTest {
    private static final String BREATH="legendary_monsters:fire_breath";

    // FireBreath starts at world (0,1.75,0) and moves to its caster on its first tick.
    public static final class Launch {
        private Entity breath;
        @SubscribeEvent
        public void added(EntityJoinLevelEvent event) {
            var e=event.getEntity();
            if (BREATH.equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString())) breath=e;
        }
    }

    private static Entity use(ServerPlayer user,ItemStack stack) {
        user.setItemInHand(MAIN_HAND,stack);
        user.getCooldowns().removeCooldown(stack.getItem());
        var launch=new Launch();
        MinecraftForge.EVENT_BUS.register(launch);
        try { stack.use(user.level(),user,MAIN_HAND); }
        finally { MinecraftForge.EVENT_BUS.unregister(launch); }
        return launch.breath;
    }

    private static LivingEntity target(GameTestHelper h,ServerPlayer user,double range) {
        var cow=EntityType.COW.create(h.getLevel());
        cow.moveTo(user.getX(),user.getY()+1-cow.getBbHeight()/2,user.getZ()+range,180,0);
        h.assertTrue(h.getLevel().addFreshEntity(cow),"Missing breath target");
        return cow;
    }

    private static void check(GameTestHelper h,LivingEntity cow,ServerPlayer owner,boolean damage,boolean fire,String stage) {
        var source=cow.getLastDamageSource();
        h.assertTrue(cow.getMaxHealth()-cow.getHealth()==(damage ? 7.5f : 0)
                && (!damage || source!=null && source.is(DamageTypes.MOB_ATTACK)
                && source.getEntity()==owner && source.getDirectEntity()==owner),
                "Wrong breath damage="+damage+" hp="+cow.getHealth()+" source="+source+stage);
        h.assertTrue(Math.max(0,cow.getRemainingFireTicks())==(fire ? 60 : 0),
                "Wrong breath ignition="+fire+" ticks="+cow.getRemainingFireTicks()+stage);
    }

    private static void cast(GameTestHelper h,ServerPlayer p,ItemStack jaw,Part missing) {
        var breath=use(p,jaw);
        boolean borrowed=jaw.is(Items.STICK);
        h.assertTrue(breath!=null && !breath.isRemoved() && (borrowed
                ? KnifeCombatMemory.isReplay(breath) && breath.distanceToSqr(p)<9 && ShotOwner.castBy(breath,p)
                : p.getCooldowns().isOnCooldown(jaw.getItem())),"Missing breath, wrong origin or jaw cooldown");
        var launch=FlightImpact.data(breath);
        h.assertTrue(FlightParticleTypes.referenced(breath).stream().anyMatch(id->
                id.toString().equals("legendary_monsters:flame_static")),"Missing client breath particle reference");
        if (missing!=null) {
            String address=missing==Part.SHOT_DAMAGE ? "target/minecraft:mob_attack" : "target/fire";
            h.assertTrue(launch!=null && launch.getCompound(missing.field).hasUUID(address+launch.getString("suffix")),
                    "Missing "+missing+" on launch borrowed="+borrowed+" tag="+launch);
        }
        // FieryJawEventHandler independently rolls 50% ignition for any damage dealt
        // while this item is held. Switch hands after launch to isolate the breath.
        p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        try {
            // Spawn only after the separate 80-tick ignition and push from the jaw's use callback.
            // A fresh target on pulse two avoids both knockback and vanilla damage immunity.
            for (int pulse=1;pulse<=2;pulse++) {
                var cow=target(h,p,pulse==1 ? 1.7 : 3.6);
                try {
                    for (int i=1;i<=3;i++) {
                        h.getLevel().tickNonPassenger(breath);
                        check(h,cow,p,i==3 && missing!=Part.SHOT_DAMAGE,i==3 && missing!=Part.SHOT_FIRE,
                                " borrowed="+borrowed+" missing="+missing+" pulse="+pulse+" tick="+i);
                    }
                } finally { cow.discard(); }
            }
        } finally {
            breath.discard();
            p.setItemInHand(MAIN_HAND,jaw);
        }
    }

    private static void transfer(GameTestHelper h,ServerPlayer p,ServerPlayer q,ItemStack jaw,Part part) {
        var from=held(p,jaw);
        boolean damage=part==Part.SHOT_DAMAGE;
        String slot=(damage ? "target/minecraft:mob_attack" : "target/fire")+FlightImpact.suffix(jaw,Part.USE_SHOT,BREATH);
        var sheet=take(h,from,part.name+"/item",slot);
        cast(h,p,jaw,part);
        var stick=new ItemStack(Items.STICK);
        give(h,held(p,stick),reload(sheet));
        stick=reload(stick);
        var cow=target(h,q,2);
        try {
            h.assertTrue(use(q,stick)==null,"A single detached effect spawned a breath");
            check(h,cow,q,damage,!damage," single="+part);
        } finally { cow.discard(); }
        give(h,from,take(h,held(p,stick),"take/"+part.name,""));
        h.assertTrue(!ToolRatings.altered(jaw) && MiningGrants.on(stick)==null,"Breath effect did not return");
        cast(h,p,jaw,null);
    }

    @GameTest(template="arena",batch="breath_impact",timeoutTicks=160)
    public static void splitFieryJawBreath(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(3,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(5));
            var jaw=tool("legendary_monsters:fiery_jaw");
            ConceptRules.write(jaw).putString("mode","breath_impact");
            h.getLevel().addNewPlayer(p);
            try {
                cast(h,p,jaw,null);
                transfer(h,p,q,jaw,Part.SHOT_DAMAGE);
                transfer(h,p,q,jaw,Part.SHOT_FIRE);
                var from=held(p,jaw);
                var stick=new ItemStack(Items.STICK);
                give(h,held(p,stick),take(h,from,"use_shot/item",BREATH));
                h.assertTrue(use(p,jaw)==null,"Jaw kept the transferred breath");
                cast(h,q,stick,null);
                var burn=take(h,from,"shot_fire/item","target/fire"+FlightImpact.suffix(jaw,Part.USE_SHOT,BREATH));
                cast(h,q,stick,Part.SHOT_FIRE);
                give(h,from,burn);
                cast(h,q,stick,null);
                give(h,from,take(h,held(p,stick),"take/use_shot",""));
                h.assertTrue(!ToolRatings.altered(jaw) && use(q,stick)==null,"Breath not returned");
                cast(h,p,jaw,null);
            } finally { h.getLevel().removePlayerImmediately(p,Entity.RemovalReason.DISCARDED); }
            System.out.println("BREATH_IMPACT_SPLIT legendary_monsters:fire_breath ticks=3,6 mob_attack=7.5/0/7.5 fire=60/0/60 stick=single owner=new restored=both linked=60/0/60 near_caster=1 after_launch=empty_hand");
            h.succeed();
        });
    }
}

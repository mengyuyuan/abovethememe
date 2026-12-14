package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.HitMediaGameTest.HitMediaWitness;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.HeldPulseGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class HeldPulseGameTestCases {
    private static final String SOUND="minecraft:entity.arrow.shoot";

    private static void start(GameTestHelper h,ServerPlayer p,ItemStack s) {
        p.stopUsingItem();
        p.setItemInHand(MAIN_HAND,s);
        p.getCooldowns().removeCooldown(s.getItem());
        s.use(p.level(),p,MAIN_HAND);
        h.assertTrue(p.getUseItem()==s,"Did not start holding "+s);
    }

    private static void tick(ServerPlayer p,ItemStack s,int elapsed) {
        s.onUseTick(p.level(),p,duration(s,p)-elapsed);
    }

    private static Entity count(GameTestHelper h,Vec3 at,LivingEntity actor,boolean borrowed,int expected) {
        var shots=h.getLevel().getEntitiesOfClass(Entity.class,new AABB(at,at).inflate(3),
                e->!e.isRemoved() && BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().equals(SHOT));
        h.assertTrue(shots.size()==expected,"Expected "+expected+" "+SHOT+" near "+at+", got "+shots.size());
        for (var e:shots) {
            h.assertTrue(KnifeCombatMemory.isReplay(e)==borrowed && (actor==null || ShotOwner.belongs(e,actor.getUUID())),
                    "Wrong replay flag or owner "+e);
            e.discard();
        }
        return shots.isEmpty() ? null : shots.get(0);
    }

    private static String suffix(ItemStack s,Part part) {
        return HeldPulse.suffix(UseEmissions.key(s,part));
    }

    private static Entity one(GameTestHelper h,ServerPlayer p,ItemStack s,boolean present) {
        start(h,p,s);
        for (int i=0;i<=FIRST;i++) tick(p,s,i);
        p.stopUsingItem();
        return count(h,p.position(),p,false,present ? 1 : 0);
    }

    static void modes(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var q=player(h,pos.east(2));
        var s=donor();
        var from=held(p,s);
        variant(s,true);
        var pulse=one(h,p,s,true);
        var mark=modeOf(pulse);
        var sheet=take(h,from,"hold_shot/item",SHOT+suffix(s,Part.HOLD_SHOT));
        one(h,p,s,false);
        variant(s,false);
        one(h,p,s,true);
        h.assertTrue(ConceptRules.entries(from).stream().anyMatch(e->!e.severed()
                && e.keyId().startsWith(ToolRatings.PREFIX+"hold_shot/item/")),"Second mode was also removed");
        variant(s,true);
        one(h,p,s,false);
        var host=new ItemStack(Items.STICK);
        give(h,held(p,host),sheet);
        start(h,q,host);
        if (FIRST>0) tick(q,host,0);
        var replay=count(h,q.position(),q,true,1);
        h.assertTrue(mark.equals(modeOf(replay)),"Changed projectile mode "+mark+" -> "+modeOf(replay));
        q.stopUsingItem();
        give(h,from,take(h,held(p,host),"take/hold_shot",""));
        one(h,p,s,true);
        h.assertTrue(!ToolRatings.altered(s),"Mode marker remained");
        System.out.println("HELD_MODE "+SHOT+" sample="+mark+" selected=1/0/0/1 other=1 borrowed=1");
        h.succeed();
    }

    static void stream(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var q=player(h,pos.east(3));
        var s=donor();
        var from=held(p,s);
        long before=resource(s);
        start(h,p,s);
        int events=0;
        for (int i=0;i<=5;i++) {
            tick(p,s,i);
            int expected=i>=FIRST && (i-FIRST)%EVERY==0 ? 1 : 0;
            count(h,p.position(),p,false,expected);
            events+=expected;
        }
        p.stopUsingItem();
        h.assertTrue(before-resource(s)==events,"Donor cost "+before+" -> "+resource(s));
        var shot=take(h,from,"hold_shot/item",SHOT+suffix(s,Part.HOLD_SHOT));
        start(h,p,s);
        for (int i=0;i<=FIRST;i++) tick(p,s,i);
        p.stopUsingItem();
        count(h,p.position(),null,false,0);
        h.assertTrue(before-resource(s)==events+1,"Cut erased resource use");
        var stick=new ItemStack(Items.STICK);
        give(h,held(p,stick),shot);
        stick=reload(stick);
        q.setYRot(-90);
        start(h,q,stick);
        for (int i=0;i<=5;i++) {
            if (i!=0) tick(q,stick,i-1);
            var e=count(h,q.position(),q,true,i>=FIRST && (i-FIRST)%EVERY==0 ? 1 : 0);
            if (e!=null) h.assertTrue(e.getDeltaMovement().x>0,"Wrong direction "+e.getDeltaMovement());
        }
        q.stopUsingItem();
        for (int i=5;i<9;i++) tick(q,stick,i);
        count(h,q.position(),null,true,0);
        h.assertTrue(HitEffects.slots(h.getLevel(),stick,Part.HOLD_SHOT).isEmpty(),"Host learned its own replay");
        give(h,from,take(h,held(p,stick),"take/hold_shot",""));
        h.assertTrue(duration(stick,q)==0,"Lingering use action");
        start(h,p,s);
        for (int i=0;i<=FIRST;i++) tick(p,s,i);
        count(h,p.position(),p,false,1);
        p.stopUsingItem();
        System.out.println("HELD_STREAM "+SHOT+" first="+FIRST+" period="+EVERY+" counts="+events+"/0/"+events+" release=0 return=1 spent="+(before-resource(s)));
        h.succeed();
    }

    static void hosts(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var q=player(h,pos.east(2));
        var s=donor();
        ConceptRules.write(s).putString("mode","host_test");
        start(h,p,s);
        for (int i=0;i<=FIRST;i++) tick(p,s,i);
        p.stopUsingItem();
        count(h,p.position(),p,false,1);
        var friend=ConceptRules.entity(p,q);
        give(h,friend,take(h,held(p,s),"hold_shot/item",SHOT+suffix(s,Part.HOLD_SHOT)));
        var spec=NativeMobMechanicEngine.collectAllAvailableActiveSkills(q).stream()
                .filter(UseGrants::skill).findFirst().orElseThrow();
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,q,spec),"No held skill");
        count(h,q.position(),q,true,1);
        var hen=EntityType.CHICKEN.create(level);
        hen.moveTo(p.getX(),p.getY(),p.getZ()+1,0,0);
        var bird=ConceptRules.entity(p,hen);
        give(h,bird,take(h,friend,"take/hold_shot",""));
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(level,q,spec),"Stale cast");
        ActionRoutes.natural(hen,false);
        count(h,hen.position(),hen,true,1);
        level.setBlockAndUpdate(pos,Blocks.BRICKS.defaultBlockState());
        var wall=ConceptRules.block(p,pos).on(Direction.EAST);
        give(h,wall,take(h,bird,"take/hold_shot",""));
        level.setBlockAndUpdate(pos.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        ActionSites.power(level,pos);
        ActionSites.power(level,pos);
        var out=count(h,Vec3.atCenterOf(pos),null,true,1);
        h.assertTrue(out.getDeltaMovement().x>0,"Wrong block face "+out.getDeltaMovement());
        var apple=new ItemStack(Items.APPLE);
        give(h,held(p,apple),take(h,wall,"take/hold_shot",""));
        q.getFoodData().setFoodLevel(8);
        start(h,q,apple);
        tick(q,apple,0);
        tick(q,apple,1);
        q.stopUsingItem();
        count(h,q.position(),null,true,0);
        finish(q,apple);
        count(h,q.position(),q,true,1);
        h.assertTrue(apple.isEmpty(),"No cost");
        System.out.println("HELD_HOSTS "+SHOT+" skill=1 stale=0 chicken=1 power=1/0 eat=0/1");
        h.succeed();
    }

    private static void effect(ServerPlayer p,ItemStack stack,int tick,Runnable action) {
        int left=duration(stack,p)-tick;
        try (var scope=AbilitySource.enter(p,stack,left)) {
            UseEmissions.tick(stack,p,left,action);
        }
    }

    static void split(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var q=player(h,pos.east(2));
        var s=donor();
        ConceptRules.write(s).putString("mode","split");
        var from=held(p,s);
        start(h,p,s);
        var other=donor();
        ConceptRules.write(other).putString("mode","split");
        start(h,q,other);
        try (var witness=new HitMediaWitness(p)) {
            Runnable cloud=()->level.sendParticles(ParticleTypes.CLOUD,p.getX(),p.getEyeY(),p.getZ(),0,.25,.15,0,1);
            Runnable sound=()->level.playSound(null,p.getX(),p.getY(),p.getZ(),SoundEvents.ARROW_SHOOT,net.minecraft.sounds.SoundSource.PLAYERS,1,1);
            effect(p,s,1,cloud);
            effect(p,s,2,()->{sound.run();p.push(0,.3,0);});
            effect(q,other,6,cloud);
            effect(p,s,4,cloud);
            effect(p,s,6,()->{sound.run();p.push(0,.3,0);});
            witness.expect(h,3,SOUND,SOUND);
            var smoke=take(h,from,"hold_particle/item","minecraft:cloud"+suffix(s,Part.HOLD_PARTICLE));
            var lift=take(h,from,"hold_motion/item","/user/y"+suffix(s,Part.HOLD_MOTION));
            p.setDeltaMovement(Vec3.ZERO);
            effect(p,s,10,()->{cloud.run();p.push(0,.3,0);sound.run();});
            witness.expect(h,0,SOUND);
            expect(h,p,Vec3.ZERO,"Lift remained");
            var tone=take(h,from,"hold_sound/item",SOUND+suffix(s,Part.HOLD_SOUND));
            effect(p,s,11,sound);
            witness.expect(h,0);
            UseEmissions.invoke(s,p,false,true,()->{cloud.run();return true;});
            UseEmissions.invoke(s,p,true,true,()->{cloud.run();return true;});
            witness.expect(h,2);
            var bone=new ItemStack(Items.BONE);
            var host=held(p,bone);
            give(h,host,smoke);
            give(h,host,lift);
            give(h,host,tone);
            q.setDeltaMovement(Vec3.ZERO);
            start(h,q,bone);
            witness.expect(h,0);
            for (int i=1;i<=7;i++) {
                tick(q,bone,i-1);
                witness.expect(h,i%3==1 ? 1 : 0,i%4==2 ? new String[]{SOUND} : new String[0]);
                expect(h,q,new Vec3(0,i<2 ? 0 : i<6 ? .3 : .6,0),"Held lift "+i);
            }
            give(h,from,take(h,host,"take/hold_particle",""));
            tick(q,bone,7);
            tick(q,bone,8);
            tick(q,bone,9);
            witness.expect(h,0,SOUND);
            give(h,from,take(h,host,"take/hold_sound",""));
            give(h,from,take(h,host,"take/hold_motion",""));
            q.stopUsingItem();
            effect(p,s,12,()->{cloud.run();sound.run();p.push(0,.3,0);});
            witness.expect(h,1,SOUND);
            expect(h,p,new Vec3(0,.3,0),"Lift restore");
            p.stopUsingItem();
        }
        System.out.println("HELD_SPLIT controlled cloud=1,4,7 lift=2,6 sound=2,6,10 press/release=1/1 midcut=ok");
        h.succeed();
    }
}

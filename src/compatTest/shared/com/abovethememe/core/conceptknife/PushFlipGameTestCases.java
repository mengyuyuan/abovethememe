package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.duration;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Controlled item callbacks, real knockback and carrier triggers. A positive
 * horizontal component means away from the caster. The new user faces east. */
final class PushFlipGameTestCases {
    private static final String PUSH="target/push";
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer owner,user;
    private final ItemStack tool=HeldPulseGameTest.donor();
    private final Focus source;

    PushFlipGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        owner=player(h,h.absolutePos(new BlockPos(3,4,2)));
        user=player(h,h.absolutePos(new BlockPos(3,4,6)));
        user.setYRot(-90);
        user.setYHeadRot(-90);
        ConceptRules.write(tool).putString("mode","push_flip_"+owner.getStringUUID());
        owner.setItemInHand(MAIN_HAND,tool);
        source=held(owner,tool);
    }

    private void check(LivingEntity recipient,double x,double z,String stage) {
        var v=recipient.getDeltaMovement();
        h.assertTrue(Math.abs(v.x-x)<.0001 && Math.abs(v.z-z)<.0001,
                stage+" expected x/z "+x+"/"+z+", got "+v);
    }

    private Cow cow() {
        var cow=EntityType.COW.create(level);
        cow.moveTo(owner.getX(),owner.getY(),owner.getZ()+2,0,0);
        return cow;
    }

    private Cow aim() {
        var cow=cow();
        cow.moveTo(user.getX()+3,user.getEyeY()-cow.getEyeHeight(),user.getZ(),0,0);
        h.assertTrue(level.addFreshEntity(cow) && ConceptKnifeDispatcher.findAimedLiving(level,user,32)==cow,
                "Missing aimed cow");
        return cow;
    }

    void stop() {
        for (String kind:new String[]{"motion","knockback"}) {
            for (int bits=0;bits<=1;bits++) {
                var saved=new RoutePattern(kind,bits);
                h.assertTrue(saved.equals(RoutePattern.parse(saved.code())),"Lost force template");
            }
            h.assertTrue(RoutePattern.parse("ATM1/"+kind+"/2")==null,"Invalid direction accepted");
        }

        owner.setDeltaMovement(.3,.4,.5);
        try (var ignored=AbilitySource.enter(owner,tool,-1)) {
            UseEmissions.invoke(tool,owner,false,true,()->{
                owner.setDeltaMovement(Vec3.ZERO);
                return true;
            });
        }
        var paper=take(h,source,"use_motion/item","user/xz");
        h.assertTrue(ConceptRules.entries(held(owner,paper)).stream()
                .noneMatch(row->row.keyId().startsWith(DirectionRules.EDIT+"motion:")),"Offered to reverse a stop");
        var stick=mount(paper);
        user.setDeltaMovement(.4,.3,.2);
        stick.use(level,user,MAIN_HAND);
        UseMotionGameTestCases.expect(h,user,new Vec3(0,.3,0),"Transferred brake");
        give(h,source,take(h,held(owner,stick),"take/use_motion",""));
        h.assertTrue(!ToolRatings.altered(tool),"Brake not returned");

        owner.startUsingItem(MAIN_HAND);
        try {
            for (int tick:new int[]{1,3}) {
                int left=duration(tool,owner)-tick;
                owner.setDeltaMovement(0,.25,0);
                try (var ignored=AbilitySource.enter(owner,tool,left)) {
                    UseEmissions.tick(tool,owner,left,()->owner.setDeltaMovement(0,tick==1 ? 0 : .5,0));
                }
            }
        } finally { owner.stopUsingItem(); }
        String slot="user/y"+HeldPulse.suffix(UseEmissions.key(tool,Part.HOLD_MOTION));
        var stream=take(h,source,"hold_motion/item",slot);
        h.assertTrue(ConceptRules.entries(held(owner,stream)).stream()
                .anyMatch(row->row.keyId().startsWith(DirectionRules.EDIT+"motion:")),"Hidden moving second wave");
        give(h,source,stream);
        System.out.println("PUSH_FLIP_BRAKE controlled xz=stop y=.3 flip=hidden moving_second=visible templates=2");
        h.succeed();
    }

    private void hit(ItemStack sword,double expected) {
        owner.setItemInHand(MAIN_HAND,sword);
        var target=cow();
        sword.hurtEnemy(target,owner);
        check(target,0,expected,"Dragonbone");
        h.assertTrue(target.getRemainingFireTicks()==100,"Changed flame duration with knockback");
    }

    void sword() {
        var sword=UseMotionGameTestCases.tool("iceandfire:dragonbone_sword_fire");
        var from=held(owner,sword);
        hit(sword,1);
        var paper=take(h,from,"hit_push/item","");
        hit(sword,0);
        flip(held(owner,paper),true);
        var stick=mount(paper);
        var target=aim();
        try {
            MiningGrants.hit(user,target);
            check(target,-1,0,"Borrowed reversed force");
            h.assertTrue(!target.isOnFire(),"Borrowed the flame");
        } finally { target.discard(); }
        give(h,from,reload(take(h,held(owner,stick),"take/hit_push","")));
        hit(sword,-1);
        var restored=take(h,from,"hit_push/item","");
        flip(held(owner,restored),false);
        give(h,from,restored);
        hit(sword,1);
        h.assertTrue(!ToolRatings.altered(sword),"Direction left on sword");
        System.out.println("PUSH_FLIP_SWORD iceandfire:dragonbone_sword_fire native=1/0/-1/1 fire=100 stick=-1 fire=0");
        h.succeed();
    }

    private void flip(Focus focus,boolean reverse) {
        String prefix=DirectionRules.EDIT+"push:"+(reverse ? "0:" : "1:")+"direct/";
        var options=ConceptRules.entries(focus).stream().map(row->row.keyId())
                .filter(key->key.startsWith(prefix)).toList();
        h.assertTrue(options.size()==1,"Expected one "+prefix+" on "+focus.mode()+", got "+options);
        String request=options.get(0)+(reverse ? "/1" : "/0");
        h.assertTrue(ActionRoutes.configure(focus,request) && !ActionRoutes.configure(focus,request),
                "Rejected flip or accepted stale choice "+request);
    }

    private void cast(int tick,boolean hold,double strength,double expected) {
        var cow=cow();
        int left=tick<0 ? -1 : duration(tool,owner)-tick;
        Runnable push=()->cow.knockback(strength,0,-1);
        try (var ignored=AbilitySource.enter(owner,tool,left)) {
            if (hold) UseEmissions.tick(tool,owner,left,push);
            else UseEmissions.invoke(tool,owner,tick>=0,true,()->{push.run();return true;});
        }
        check(cow,0,expected,"Native push at "+tick);
    }

    private ItemStack mount(ItemStack paper) {
        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),reload(paper));
        stick=reload(stick);
        user.setItemInHand(MAIN_HAND,stick);
        return stick;
    }

    private ItemStack detach(Focus from,String ticket) {
        var paper=take(h,from,"take/use_push","");
        h.assertTrue(ConceptRules.key(paper).equals(ticket) && MiningGrants.read(from)==null,
                "Left a duplicate or changed the push ticket");
        return reload(paper);
    }

    void carriers() {
        cast(-1,false,.75,.75);
        var paper=take(h,source,"use_push/item",PUSH);
        String ticket=ConceptRules.key(paper);
        cast(-1,false,.75,0);
        flip(held(owner,paper),true);
        var stick=mount(paper);
        var host=held(owner,stick);
        var body=ConceptRules.entity(owner,user);
        var cow=aim();
        String skill;
        try {
            // Retain both vanilla knockback resistance and momentum damping.
            cow.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(.5);
            cow.setDeltaMovement(.2,0,.4);
            stick.use(level,user,MAIN_HAND);
            check(cow,-.275,.2,"Reversed stick with resistance");
            cow.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
            cow.setDeltaMovement(Vec3.ZERO);
            flip(host,false);
            stick.use(level,user,MAIN_HAND);
            check(cow,.75,0,"Restored stick");
            give(h,body,detach(host,ticket));
            flip(body,true);
            cow.setDeltaMovement(Vec3.ZERO);
            stick.use(level,user,MAIN_HAND);
            check(cow,0,0,"Stale stick");
            user.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            skill=NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).stream()
                    .filter(UseGrants::skill).findFirst().orElseThrow();
            h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,user,skill),"Missing body skill");
            check(cow,-.75,0,"Player skill");
            check(user,0,0,"Skill moved its caster");
        } finally { cow.discard(); }

        var hen=h.spawn(EntityType.CHICKEN,new BlockPos(7,4,2));
        var bird=ConceptRules.entity(owner,hen);
        give(h,bird,detach(body,ticket));
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(level,user,skill),"Stale body skill");
        hen.setNoAi(true); // Keep the test heading stable through the egg tick.
        hen.setDeltaMovement(Vec3.ZERO);
        lay(h,hen,hen.blockPosition());
        check(hen,0,-.75,"Egg");

        var at=user.blockPosition().below();
        level.setBlockAndUpdate(at,Blocks.BRICKS.defaultBlockState());
        var floor=ConceptRules.block(owner,at);
        give(h,floor,detach(bird,ticket));
        hen.discard();
        user.setDeltaMovement(Vec3.ZERO);
        user.move(MoverType.SELF,new Vec3(0,-.1,0));
        check(user,-.75,0,"Brick visitor");
        user.setDeltaMovement(Vec3.ZERO);
        ActionSites.stepped(level,at,user);
        check(user,0,0,"Repeated contact");

        var apple=new ItemStack(Items.APPLE);
        give(h,held(owner,apple),detach(floor,ticket));
        user.getFoodData().setFoodLevel(8);
        user.setItemInHand(MAIN_HAND,apple);
        apple.use(level,user,MAIN_HAND);
        user.stopUsingItem();
        check(user,0,0,"Interrupted apple");
        user.setGameMode(GameType.CREATIVE);
        finish(user,apple);
        check(user,-.75,0,"Completed apple");
        give(h,source,detach(held(owner,user.getMainHandItem()),ticket));
        cast(-1,false,.75,-.75);
        var reverse=take(h,source,"use_push/item",PUSH);
        flip(held(owner,reverse),false);
        give(h,source,reload(reverse));
        cast(-1,false,.75,.75);
        h.assertTrue(!ToolRatings.altered(tool),"Native push not restored");
        System.out.println("PUSH_FLIP_ROUTE controlled native=.75/0/-.75/.75 stick=-.275,+.2 resistance=.5 player=-.75 egg=-.75 brick=-.75/0 apple=0/-.75 ticket=1");
        h.succeed();
    }

    private void waves(double middle) {
        owner.startUsingItem(MAIN_HAND);
        h.assertTrue(owner.getUseItem()==tool,"No held callback");
        try {
            cast(1,true,.25,.25);
            cast(4,true,.5,middle);
            cast(8,true,.5,.5);
        } finally { owner.stopUsingItem(); }
    }

    void stages() {
        waves(.5);
        String all=PUSH+HeldPulse.suffix(UseEmissions.key(tool,Part.HOLD_PUSH));
        var middle=take(h,source,"hold_push/item",all+"!4");
        waves(0);
        flip(held(owner,middle),true);
        give(h,source,reload(middle));
        waves(-.5);
        // The middle and final pulses have identical raw samples. Taking
        // the full sequence must keep only the middle pulse reversed.
        var stick=mount(take(h,source,"hold_push/item",all));
        var cow=aim();
        try {
            stick.use(level,user,MAIN_HAND);
            h.assertTrue(user.getUseItem()==stick,"No held stick");
            check(cow,0,0,"Premature push");
            for (int t=1;t<=8;t++) {
                cow.setDeltaMovement(Vec3.ZERO);
                stick.onUseTick(level,user,duration(stick,user)-t+1);
                double expected=switch(t) { case 1 -> .25; case 4 -> -.5; case 8 -> .5; default -> 0; };
                check(cow,expected,0,"Held stick tick "+t);
            }
        } finally {
            user.stopUsingItem();
            cow.discard();
        }
        var host=held(owner,stick);
        var wave=take(h,host,"hold_push","/wave@held!4");
        flip(held(owner,wave),false);
        give(h,host,reload(wave));
        give(h,source,reload(take(h,host,"take/hold_push","")));
        waves(.5);

        cast(5,false,.5,.5);
        cast(9,false,1,1);
        String slot=PUSH+"@5"+ReleaseSamples.mode(UseEmissions.key(tool,Part.RELEASE_PUSH));
        var shortCast=take(h,source,"release_push/item",slot);
        flip(held(owner,shortCast),true);
        give(h,source,reload(shortCast));
        cast(5,false,.5,-.5);
        cast(9,false,1,1);
        cast(-1,false,.75,.75);
        var back=take(h,source,"release_push/item",slot);
        flip(held(owner,back),false);
        give(h,source,reload(back));
        cast(5,false,.5,.5);
        cast(9,false,1,1);
        h.assertTrue(!ToolRatings.altered(tool),"Unrestored stream or charge");
        System.out.println("PUSH_FLIP_STAGES controlled held=.25,-.5,.5 restored=.25,.5,.5 release5=.5/-.5/.5 release9=1 press=.75");
        h.succeed();
    }

    private AbstractArrow launch(boolean spectral) {
        AbstractArrow shot=spectral ? EntityType.SPECTRAL_ARROW.create(level) : EntityType.ARROW.create(level);
        shot.setOwner(owner);
        shot.setPos(owner.getX(),owner.getEyeY(),owner.getZ()+.5);
        shot.setDeltaMovement(0,0,1);
        try (var ignored=AbilitySource.enter(owner,tool,-1)) {
            h.assertTrue(UseEmissions.invoke(tool,owner,false,true,()->level.addFreshEntity(shot)),"Shot not spawned");
        }
        return shot;
    }

    private void impact(AbstractArrow shot,double expected) {
        var victim=cow();
        try {
            FlightImpact.tick(shot,()->{
                FlightImpact.hit(shot,victim);
                victim.hurt(level.damageSources().arrow(shot,owner),2);
                victim.setDeltaMovement(Vec3.ZERO);
                victim.knockback(.75,0,-1);
            });
            check(victim,0,expected,"Arrow");
            h.assertTrue(victim.getMaxHealth()-victim.getHealth()==2 && victim.getLastHurtByMob()==owner,
                    "Changing push altered arrow damage or attribution");
        } finally { shot.discard(); }
    }

    void flight() {
        impact(launch(false),.75);
        String slot=PUSH+FlightImpact.suffix(tool,Part.USE_SHOT,"minecraft:arrow");
        var sent=launch(false);
        var paper=take(h,source,"shot_push/item",slot);
        impact(sent,.75);
        var muted=launch(false);
        var stick=mount(paper);
        flip(held(owner,stick),true);
        var target=aim();
        try {
            stick.use(level,user,MAIN_HAND);
            check(target,-.75,0,"Detached shot push");
            h.assertTrue(target.getLastDamageSource()==null,"Detached push copied arrow damage");
        } finally { target.discard(); }
        give(h,source,reload(take(h,held(owner,stick),"take/shot_push","")));
        impact(muted,0);
        impact(launch(false),-.75);
        impact(launch(true),.75);
        var flipped=launch(false);
        var reverse=take(h,source,"shot_push/item",slot);
        flip(held(owner,reverse),false);
        give(h,source,reload(reverse));
        impact(flipped,-.75);
        impact(launch(false),.75);
        h.assertTrue(!ToolRatings.altered(tool) && MiningGrants.on(stick)==null,"Unrestored arrow push");
        System.out.println("PUSH_FLIP_FLIGHT controlled native=.75/0/-.75/.75 spectral=.75 stick=-.75 damage=2 owner=kept snapshot=1");
        h.succeed();
    }
}

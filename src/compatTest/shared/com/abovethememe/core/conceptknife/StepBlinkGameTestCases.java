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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.finish;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.PearlBlinkGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Controlled callbacks use real teleportTo, with a fresh recipient and
 * heading at each handoff. Both users act on the same server tick. */
final class StepBlinkGameTestCases {
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer owner,user;
    private final ItemStack brush=new ItemStack(Items.BRUSH);
    private final Focus source;
    private final Vec3 start,base;

    StepBlinkGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        for (var at:BlockPos.betweenClosed(h.absolutePos(new BlockPos(1,3,1)),h.absolutePos(new BlockPos(8,3,8))))
            level.setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());
        owner=player(h,h.absolutePos(new BlockPos(2,4,2)));
        user=player(h,h.absolutePos(new BlockPos(3,4,6)));
        start=owner.position();
        base=user.position();
        ConceptRules.write(brush).putString("mode","step_"+owner.getStringUUID());
        owner.setItemInHand(MAIN_HAND,brush);
        source=held(owner,brush);
    }

    private static void place(LivingEntity actor,Vec3 pos,float yaw) {
        actor.moveTo(pos.x,pos.y,pos.z,yaw,0);
        actor.setYHeadRot(yaw);
        actor.yBodyRot=yaw;
        actor.setDeltaMovement(Vec3.ZERO);
    }

    private void check(LivingEntity actor,Vec3 pos,String label) {
        h.assertTrue(actor.position().distanceToSqr(pos)<1e-6,
                label+" expected "+pos+", got "+actor.position());
    }

    private void press(boolean active) {
        place(owner,start,0);
        place(user,base,0);
        try (var ignored=AbilitySource.enter(owner,brush,-1)) {
            UseEmissions.invoke(brush,owner,false,true,()->{
                owner.teleportTo(start.x,start.y,start.z+2);
                user.teleportTo(base.x+1,base.y,base.z);
                return true;
            });
        }
        check(owner,active ? start.add(0,0,2) : start,"Original step");
        check(user,base.add(1,0,0),"Other player during original callback");
    }

    private ItemStack detach(Focus f,String ticket) {
        var paper=take(h,f,"take/use_blink","");
        h.assertTrue(ticket.equals(ConceptRules.key(paper)) && MiningGrants.read(f)==null,
                "Changed or duplicate step ticket");
        return reload(paper);
    }

    void route() {
        press(true);
        var other=new ItemStack(Items.FISHING_ROD);
        ConceptRules.write(other).putString("mode","step_"+user.getStringUUID());
        user.setItemInHand(MAIN_HAND,other);
        try (var ignored=AbilitySource.enter(user,other,-1)) {
            UseEmissions.invoke(other,user,false,true,()->{
                user.teleportTo(user.getX(),user.getY(),user.getZ()-3);
                return true;
            });
        }
        check(user,base.add(1,0,-3),"Second tool");
        for (var stack:new ItemStack[]{brush,other}) {
            var rows=HitEffects.observed(level,stack,Part.USE_BLINK,"user/step");
            h.assertTrue(rows!=null && rows.size()==1,"Mixed step samples on "+stack);
        }
        var paper=take(h,source,"use_blink/item","user/step");
        String ticket=ConceptRules.key(paper);
        press(false);
        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),reload(paper));
        stick=reload(stick);
        var host=held(owner,stick);
        place(user,base,-90);
        user.setItemInHand(MAIN_HAND,stick);
        stick.use(level,user,MAIN_HAND);
        check(user,base.add(2,0,0),"Stick turns east");
        check(owner,start,"Original owner followed the stick");
        h.assertTrue(HitEffects.slots(level,stick,Part.USE_BLINK).isEmpty(),"Replay taught the stick a new step");

        var aim=ConceptRules.entries(host).stream().filter(row->row.keyId().startsWith(
                DirectionRules.EDIT+"recipient:0:direct/host/use_blink/")).findFirst().orElseThrow();
        h.assertTrue(ActionRoutes.configure(host,aim.keyId()+"/3"),"Cannot redirect step");
        var receiver=net.minecraft.world.entity.EntityType.COW.create(level);
        var before=base.add(2,user.getEyeHeight()-receiver.getEyeHeight(),-3);
        place(receiver,before,0);
        place(user,base.add(2,0,0),180);
        h.assertTrue(level.addFreshEntity(receiver),"Missing step recipient");
        try {
            stick.use(level,user,MAIN_HAND);
            check(user,base.add(2,0,0),"Gaze step moved the user");
            check(receiver,before.add(0,0,-2),"Gaze step ignored caster heading");
            System.out.println("RECIPIENT_STEP gaze=1 user=0 caster_heading=north recipient_heading=south movement=2");
        } finally { receiver.discard(); }

        var body=ConceptRules.entity(owner,user);
        give(h,body,detach(host,ticket));
        stick.use(level,user,MAIN_HAND);
        check(user,base.add(2,0,0),"Former stick");
        user.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        place(user,base,180);
        String skill=NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).stream()
                .filter(UseGrants::skill).findFirst().orElseThrow();
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,user,skill),"Missing step skill");
        check(user,base.add(0,0,-2),"Player turns north");

        var hen=h.spawn(EntityType.CHICKEN,new BlockPos(7,4,2));
        hen.setNoAi(true);
        var bird=ConceptRules.entity(owner,hen);
        give(h,bird,detach(body,ticket));
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(level,user,skill),"Former player retained step");
        var nest=hen.position();
        place(hen,nest,0);
        hen.eggTime=1;
        hen.aiStep();
        check(hen,nest.add(0,0,2),"Egg moves hen south");
        h.assertTrue(hen.eggTime>1 && !level.getEntitiesOfClass(ItemEntity.class,hen.getBoundingBox().inflate(3),
                e->e.getItem().is(Items.EGG)).isEmpty(),"Missing egg");

        place(user,base,-90);
        var at=user.blockPosition().below();
        level.setBlockAndUpdate(at,Blocks.BRICKS.defaultBlockState());
        var floor=ConceptRules.block(owner,at);
        give(h,floor,detach(bird,ticket));
        hen.discard();
        user.move(MoverType.SELF,new Vec3(0,-.1,0));
        check(user,base.add(2,0,0),"Brick visitor");
        ActionSites.stepped(level,at,user);
        check(user,base.add(2,0,0),"Duplicate contact");

        var apple=new ItemStack(Items.APPLE);
        give(h,held(owner,apple),detach(floor,ticket));
        place(user,base.add(2,0,0),90);
        user.setItemInHand(MAIN_HAND,apple);
        user.getFoodData().setFoodLevel(8);
        apple.use(level,user,MAIN_HAND);
        user.stopUsingItem();
        check(user,base.add(2,0,0),"Interrupted meal");
        user.setGameMode(GameType.CREATIVE);
        finish(user,apple);
        check(user,base,"Meal turns west");
        give(h,source,detach(held(owner,user.getMainHandItem()),ticket));
        press(true);
        h.assertTrue(!ToolRatings.altered(brush),"Step still missing on source");
        System.out.println("BLINK_STEP_ROUTE controlled native=2/0/2 same_tick=2 bystander=kept stick=east player=north hen=south brick=east apple=0/west ticket=1");
        h.succeed();
    }

    private void target(ItemStack sword,LivingEntity cow,boolean active) {
        place(cow,start.add(0,0,2),0);
        HitEffects.call(sword,owner,cow,true,()->{
            cow.teleportTo(cow.getX(),cow.getY(),cow.getZ()+2);
            return true;
        });
        check(cow,start.add(0,0,active ? 4 : 2),"Native target");
        check(owner,start,"Unexpected caster blink");
    }

    void hit() {
        var sword=UseMotionGameTestCases.tool("iceandfire:hippogryph_sword");
        ConceptRules.write(sword).putString("mode","step_hit_"+owner.getStringUUID());
        owner.setItemInHand(MAIN_HAND,sword);
        place(owner,start,0);
        var from=held(owner,sword);
        var cow=h.spawn(EntityType.COW,new BlockPos(2,4,4));
        cow.setNoAi(true);
        target(sword,cow,true);
        var paper=take(h,from,"hit_blink/item","target/step");
        target(sword,cow,false);
        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),reload(paper));
        user.setItemInHand(MAIN_HAND,stick);
        place(user,base,-90);
        place(cow,base.add(2,0,0),-90);
        MiningGrants.hit(user,cow);
        check(cow,base.add(4,0,0),"Transferred target");
        check(user,base,"Borrower moved instead of target");
        give(h,from,reload(take(h,held(owner,stick),"take/hit_blink","")));
        MiningGrants.hit(user,cow);
        check(cow,base.add(4,0,0),"Former host moved target");
        target(sword,cow,true);
        cow.discard();
        System.out.println("BLINK_STEP_HIT controlled target=2/0/2 attacker=0 stick=2/0 direction=east");
        h.succeed();
    }
}

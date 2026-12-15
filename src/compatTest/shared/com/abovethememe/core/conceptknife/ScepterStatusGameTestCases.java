package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.duration;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class ScepterStatusGameTestCases {
    private static LivingEntity target(GameTestHelper h,ServerPlayer p) {
        var cow=h.spawn(EntityType.COW,h.relativePos(p.blockPosition().south(3)));
        // Ice and Fire checks both ray intersection and eye-to-eye gaze.
        cow.moveTo(p.getX(),p.getEyeY()-cow.getEyeHeight(),p.getZ()+3,180,0);
        return cow;
    }

    private static void start(GameTestHelper h,ServerPlayer user,ItemStack item) {
        user.setItemInHand(MAIN_HAND,item);
        user.setXRot(0);
        user.tickCount=1; // Avoid the scepter's separate damage pulse every 20 ticks.
        item.use(h.getLevel(),user,MAIN_HAND);
        h.assertTrue(user.getUseItem()==item,"Did not start using "+item);
    }

    private static void wither(GameTestHelper h,LivingEntity victim,String stage) {
        var effect=victim.getEffect(MobEffects.WITHER);
        h.assertTrue(effect!=null && effect.getDuration()==40 && effect.getAmplifier()==2,
                stage+" expected Wither III for 40 ticks, got "+effect);
        victim.removeEffect(MobEffects.WITHER);
    }

    private static void nativeBeam(GameTestHelper h,ServerPlayer user,ItemStack scepter,LivingEntity cow,boolean cut) {
        start(h,user,scepter);
        int total=duration(scepter,user);
        for (int i=0;i<2;i++) {
            scepter.onUseTick(h.getLevel(),user,total-i);
            if (cut) h.assertTrue(!cow.hasEffect(MobEffects.WITHER),"Scepter kept wither on tick "+i);
            else wither(h,cow,"Native tick "+i);
        }
        scepter.releaseUsing(h.getLevel(),user,total-2);
        user.stopUsingItem();
    }

    static void transfer(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(4,4,2));
        var p=player(h,pos);
        var q=player(h,pos.east(3));
        var original=target(h,p);
        var other=target(h,q);
        var scepter=tool("iceandfire:cockatrice_scepter");
        var from=held(p,scepter);
        nativeBeam(h,p,scepter,original,false);
        var suffix=HeldPulse.suffix(UseEmissions.key(scepter,Part.HOLD_STATUS));
        var sheet=take(h,from,"hold_status/item","minecraft:wither"+suffix);
        nativeBeam(h,p,scepter,original,true);
        var stick=new ItemStack(Items.STICK);
        give(h,held(p,stick),reload(sheet));
        stick=reload(stick);
        start(h,q,stick);
        wither(h,other,"Stick on new target");
        q.setXRot(-90);
        stick.onUseTick(h.getLevel(),q,duration(stick,q));
        h.assertTrue(!other.hasEffect(MobEffects.WITHER) && !q.hasEffect(MobEffects.WITHER),
                "Empty aim retained a victim or affected the user");
        q.setXRot(0);
        stick.onUseTick(h.getLevel(),q,duration(stick,q)-1);
        wither(h,other,"Stick after re-aiming");
        q.stopUsingItem();
        h.assertTrue(!original.hasEffect(MobEffects.WITHER) && !p.hasEffect(MobEffects.WITHER)
                && !q.hasEffect(MobEffects.WITHER),"Status leaked to a prior participant");
        var level=h.getLevel();
        var player=ConceptRules.entity(p,q);
        give(h,player,take(h,held(p,stick),"take/hold_status",""));
        q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        var skill=NativeMobMechanicEngine.collectAllAvailableActiveSkills(q).stream()
                .filter(UseGrants::skill).findFirst().orElseThrow();
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,q,skill),"Player could not cast");
        wither(h,other,"Aimed player skill");
        var hen=EntityType.CHICKEN.create(level);
        hen.moveTo(p.getX(),p.getY(),p.getZ()+1,0,0);
        var bird=ConceptRules.entity(p,hen);
        give(h,bird,take(h,player,"take/hold_status",""));
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(level,q,skill),"Former player could still cast");
        ActionRoutes.natural(hen,false);
        wither(h,hen,"Natural trigger");
        var brick=q.blockPosition().below();
        level.setBlockAndUpdate(brick,Blocks.BRICKS.defaultBlockState());
        var floor=ConceptRules.block(p,brick);
        give(h,floor,take(h,bird,"take/hold_status",""));
        q.move(MoverType.SELF,new Vec3(0,-.1,0));
        wither(h,q,"Visitor");
        ActionSites.stepped(level,brick,q);
        h.assertTrue(!q.hasEffect(MobEffects.WITHER) && !other.hasEffect(MobEffects.WITHER),"Repeated step or aimed floor");
        var apple=new ItemStack(Items.APPLE);
        give(h,held(p,apple),take(h,floor,"take/hold_status",""));
        q.setItemInHand(MAIN_HAND,apple);
        q.getFoodData().setFoodLevel(8);
        apple.use(level,q,MAIN_HAND);
        q.stopUsingItem();
        h.assertTrue(!q.hasEffect(MobEffects.WITHER) && !other.hasEffect(MobEffects.WITHER),"Interrupted meal fired");
        give(h,from,take(h,held(p,apple),"take/hold_status",""));
        h.assertTrue(!ToolRatings.altered(scepter) && duration(stick,q)==0,"Return left a cut or held action");
        nativeBeam(h,p,scepter,original,false);
        // A completed serving is consumed. Use a fresh cut after proving restoration.
        give(h,held(p,apple),take(h,from,"hold_status/item","minecraft:wither"+suffix));
        ActionRouteGameTest.finish(q,apple);
        wither(h,q,"Eater");
        h.assertTrue(apple.isEmpty() && !other.hasEffect(MobEffects.WITHER),"Meal hit someone else");
        System.out.println("SCEPTER_STATUS_FIVE stick=1 player=1/0 chicken=1 step=1/0 apple=cancel0/finish1 restored=1");
        System.out.println("SCEPTER_STATUS_TRANSFER iceandfire:cockatrice_scepter wither=IIIx40 native=11/00/11 stick=new/miss/new self=0 reload=ok");
        h.succeed();
    }
}

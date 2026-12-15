package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.HealingGameTest.bottle;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Ground impacts are deliberate. The first heal cannot depend on a direct
 * projectile hit, any previous status, or a damage event from another target. */
final class HealingPotionGameTestCases {
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer actor,other;

    HealingPotionGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(4,4,3));
        actor=player(h,pos);
        other=player(h,pos.south(4));
        level.setBlockAndUpdate(pos.below(),Blocks.BRICKS.defaultBlockState());
    }

    private ThrownPotion throwDown(ItemStack stack) {
        actor.setItemInHand(MAIN_HAND,stack);
        actor.setXRot(90);
        stack.use(level,actor,MAIN_HAND);
        var shots=level.getEntitiesOfClass(ThrownPotion.class,actor.getBoundingBox().inflate(2),
                shot->!shot.isRemoved() && shot.getOwner()==actor);
        h.assertTrue(shots.size()==1 && stack.isEmpty()!=actor.getAbilities().instabuild,"Wrong launch or cost");
        var shot=shots.get(0);
        shot.setPos(actor.getX(),actor.getY()+.2,actor.getZ());
        shot.setDeltaMovement(0,-.6,0);
        return shot;
    }

    private void dose(ThrownPotion shot,boolean lingering,float amount) {
        AreaEffectCloud cloud=null;
        if (lingering) {
            level.tickNonPassenger(shot);
            var clouds=level.getEntitiesOfClass(AreaEffectCloud.class,actor.getBoundingBox().inflate(2),
                    a->!a.isRemoved() && a.getOwner()==actor);
            h.assertTrue(shot.isRemoved() && clouds.size()==1,"No cloud after collision");
            cloud=clouds.get(0);
        }
        var cow=EntityType.COW.create(level);
        cow.moveTo(actor.getX(),actor.getY(),actor.getZ(),0,0);
        cow.setHealth(2);
        var undead=EntityType.ZOMBIE.create(level);
        undead.moveTo(actor.getX()+1,actor.getY(),actor.getZ(),0,0);
        h.assertTrue(level.addFreshEntity(cow) && level.addFreshEntity(undead),"Missing recipients");
        try {
            if (cloud==null) level.tickNonPassenger(shot);
            else for (int tick=0;tick<15;tick++) level.tickNonPassenger(cloud);
            h.assertTrue(shot.isRemoved() && cow.getHealth()==2+amount && undead.getHealth()<undead.getMaxHealth(),
                    "Expected +"+amount+" and undead damage, got "+cow.getHealth()+"/"+undead.getHealth());
        } finally {
            cow.discard();
            undead.discard();
            if (cloud!=null) cloud.discard();
            if (!shot.isRemoved()) shot.discard();
        }
    }

    void transfer(boolean lingering) {
        var item=lingering ? Items.LINGERING_POTION : Items.SPLASH_POTION;
        int amount=lingering ? 2 : 4;
        dose(throwDown(bottle(item)),lingering,amount);
        var donor=bottle(item);
        actor.setGameMode(GameType.CREATIVE);
        var slot="target/heal"+FlightImpact.suffix(donor,Part.USE_SHOT,"minecraft:potion");
        h.assertTrue(HitEffects.slots(level,donor,Part.SHOT_HEAL).contains(slot)
                && HitEffects.slots(level,new ItemStack(item),Part.SHOT_HEAL).isEmpty(),"Recipe leaked");
        var inFlight=throwDown(donor);
        var paper=take(h,held(actor,donor),"shot_heal/item",slot);
        dose(inFlight,lingering,amount);
        dose(throwDown(donor),lingering,0);
        var stick=new ItemStack(Items.STICK);
        give(h,held(actor,stick),reload(paper));
        stick=reload(stick);
        other.setItemInHand(MAIN_HAND,stick);
        other.setYRot(-90);
        other.setYHeadRot(-90);
        var test=EntityType.COW.create(level);
        test.moveTo(other.getX()+3,other.getEyeY()-test.getEyeHeight(),other.getZ(),0,0);
        test.setHealth(1);
        h.assertTrue(level.addFreshEntity(test),"Missing stick target");
        try {
            stick.use(level,other,MAIN_HAND);
            h.assertTrue(test.getHealth()==1+amount && test.getActiveEffects().isEmpty()
                    && level.getEntitiesOfClass(AreaEffectCloud.class,test.getBoundingBox().inflate(3)).isEmpty()
                    && level.getEntitiesOfClass(ThrownPotion.class,test.getBoundingBox().inflate(3)).isEmpty(),
                    "Wrong detached dose "+test.getHealth());
        } finally { test.discard(); }
        var muted=throwDown(donor);
        give(h,held(actor,donor),take(h,held(actor,stick),"take/shot_heal",""));
        dose(muted,lingering,0);
        h.assertTrue(!ToolRatings.altered(donor) && MiningGrants.on(stick)==null,"Return left markers");
        actor.setGameMode(GameType.SURVIVAL);
        dose(throwDown(donor),lingering,amount);
        System.out.println("HEALING_POTION_"+(lingering ? "CLOUD" : "SPLASH")+" real dose="+amount+"/0/"+amount
                +" stick="+amount+" undead_damage=kept in_flight=kept other_recipe=isolated consumed=1");
        h.succeed();
    }

    private void sampleMeal(ItemStack stack,float after) {
        actor.setHealth(5);
        actor.setItemInHand(MAIN_HAND,stack);
        try (var context=AbilitySource.enter(actor,stack,0);
             var sample=ObservedItemUse.begin(stack,actor,ObservedItemUse.Trigger.FINISH,null,0,null,null)) {
            HitEffects.finish(stack,actor,()->{
                actor.heal(3);
                return stack;
            });
        }
        h.assertTrue(actor.getHealth()==after,"Unexpected meal "+actor.getHealth());
    }

    void meal() {
        actor.setHealth(5);
        finish(actor,bottle(Items.POTION));
        h.assertTrue(actor.getHealth()==9 && HitEffects.slots(level,bottle(Items.POTION),Part.FINISH_HEAL).isEmpty(),
                "Native potion was offered twice");
        var donor=new ItemStack(Items.BREAD);
        ConceptRules.write(donor).putString("mode","meal_"+actor.getStringUUID());
        sampleMeal(donor,8);
        var paper=take(h,held(actor,donor),"finish_heal/item","user/heal");
        sampleMeal(donor,5);
        var stick=new ItemStack(Items.STICK);
        give(h,held(actor,stick),paper);
        other.setItemInHand(MAIN_HAND,stick);
        other.setHealth(3);
        stick.use(level,other,MAIN_HAND);
        h.assertTrue(other.getHealth()==6 && actor.getHealth()==5,"Healing returned to donor");
        give(h,held(actor,donor),take(h,held(actor,stick),"take/finish_heal",""));
        sampleMeal(donor,8);
        System.out.println("HEALING_FINISH controlled=3/0/3 other_wielder=3 real_drink=4 duplicate=0");
        h.succeed();
    }
}

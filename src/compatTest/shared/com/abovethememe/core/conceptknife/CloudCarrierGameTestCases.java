package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** One cloud status ticket must survive every carrier change and fit the original bottle again. */
final class CloudCarrierGameTestCases {
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer owner,user;
    private final ItemStack bottle=CloudImpactGameTest.poison();
    private final Focus source;
    private int ticks;
    private String ticket;

    CloudCarrierGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        owner=player(h,h.absolutePos(new BlockPos(3,4,2)));
        user=player(h,h.absolutePos(new BlockPos(3,4,6)));
        level.setBlockAndUpdate(owner.blockPosition().below(),Blocks.BRICKS.defaultBlockState());
        owner.setGameMode(GameType.CREATIVE);
        owner.setXRot(90);
        owner.setItemInHand(MAIN_HAND,bottle);
        source=held(owner,bottle);
    }

    private void dose(LivingEntity target,boolean expected,String stage) {
        var effect=target.getEffect(MobEffects.POISON);
        h.assertTrue(expected ? effect!=null && effect.getDuration()==ticks && effect.getAmplifier()==0 : effect==null,
                stage+" expected "+(expected ? ticks : 0)+" ticks, got "+effect);
        if (effect!=null) target.removeEffect(MobEffects.POISON);
    }

    private void nativeCloud(boolean expected) {
        bottle.use(level,owner,MAIN_HAND);
        var shots=level.getEntitiesOfClass(ThrownPotion.class,owner.getBoundingBox().inflate(2),
                s->!s.isRemoved() && s.getOwner()==owner);
        h.assertTrue(shots.size()==1,"Expected one lingering bottle "+shots);
        var shot=shots.get(0);
        for (int i=0;i<10 && !shot.isRemoved();i++) level.tickNonPassenger(shot);
        var clouds=level.getEntitiesOfClass(AreaEffectCloud.class,shot.getBoundingBox().inflate(3),
                c->!c.isRemoved() && c.getOwner()==owner);
        h.assertTrue(shot.isRemoved() && clouds.size()==1 && bottle.getCount()==1,"Lost original cloud or bottle");
        var cloud=clouds.get(0);
        var cow=EntityType.COW.create(level);
        cow.setPos(cloud.position());
        h.assertTrue(level.addFreshEntity(cow),"Missing cloud target");
        try {
            for (int i=0;i<15;i++) level.tickNonPassenger(cloud);
            var effect=cow.getEffect(MobEffects.POISON);
            if (ticks==0 && effect!=null) ticks=effect.getDuration();
            h.assertTrue(ticks>0 && !cloud.isRemoved(),"Missing real cloud dose");
            dose(cow,expected,"Native cloud");
        } finally {
            cow.discard();
            cloud.discard();
        }
    }

    private ItemStack detach() {
        nativeCloud(true);
        String prefix="target/minecraft:poison@shot/use/minecraft:potion";
        var slots=HitEffects.slots(level,bottle,Part.SHOT_STATUS).stream()
                .filter(key->key.equals(prefix) || key.startsWith(prefix+"#")).toList();
        h.assertTrue(slots.size()==1,"Missing cloud status "+slots);
        var paper=take(h,source,"shot_status/item",slots.get(0));
        ticket=ConceptRules.key(paper);
        nativeCloud(false);
        return reload(paper);
    }

    private void move(Focus previous,Focus next) {
        var paper=take(h,previous,"take/shot_status","");
        h.assertTrue(ticket.equals(ConceptRules.key(paper)) && MiningGrants.read(previous)==null,
                "Ticket changed or grant remained on "+previous.mode());
        give(h,next,reload(paper));
    }

    void five() {
        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),detach());
        stick=reload(stick);
        user.setItemInHand(MAIN_HAND,stick);
        user.setYRot(-90);
        user.setYHeadRot(-90);
        var target=h.spawn(EntityType.COW,new BlockPos(6,4,6));
        target.moveTo(user.getX()+3,user.getEyeY()-target.getEyeHeight(),user.getZ(),0,0);
        h.assertTrue(ConceptKnifeDispatcher.findAimedLiving(level,user,32)==target,"No aimed target");
        stick.use(level,user,MAIN_HAND);
        dose(target,true,"Stick");
        dose(user,false,"Stick user");

        var body=ConceptRules.entity(owner,user);
        move(held(owner,stick),body);
        stick.use(level,user,MAIN_HAND);
        dose(target,false,"Old stick");
        user.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        var skill=NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).stream()
                .filter(UseGrants::skill).findFirst().orElseThrow();
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,user,skill),"Player could not cast");
        dose(target,true,"Player skill");
        dose(user,false,"Caster");

        var hen=h.spawn(EntityType.CHICKEN,new BlockPos(7,4,2));
        var yard=hen.blockPosition();
        var bird=ConceptRules.entity(owner,hen);
        move(body,bird);
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(level,user,skill),"Stale player cast");
        dose(target,false,"Old skill");
        lay(h,hen,yard);
        dose(hen,true,"Laying chicken");

        var brick=user.blockPosition().below();
        level.setBlockAndUpdate(brick,Blocks.BRICKS.defaultBlockState());
        var floor=ConceptRules.block(owner,brick);
        move(bird,floor);
        lay(h,hen,yard);
        dose(hen,false,"Old chicken");
        hen.discard();
        var step=new Vec3(0,-.1,0);
        user.move(MoverType.SELF,step);
        dose(user,true,"Visitor");
        ActionSites.stepped(level,brick,user);
        dose(user,false,"Repeated contact");

        var apple=new ItemStack(Items.APPLE);
        move(floor,held(owner,apple));
        var visitor=player(h,brick.above());
        visitor.move(MoverType.SELF,step);
        dose(visitor,false,"Old floor");
        user.setItemInHand(MAIN_HAND,apple);
        user.getFoodData().setFoodLevel(8);
        apple.use(level,user,MAIN_HAND);
        h.assertTrue(user.getUseItem()==apple,"Apple did not begin eating");
        user.stopUsingItem();
        dose(user,false,"Interrupted meal");
        // Compare against the same native dose. MutationCraft 1.2, for
        // example, denies non-command harmful effects in creative mode.
        var control=player(h,brick.above());
        control.setGameMode(GameType.CREATIVE);
        boolean creative=control.addEffect(new MobEffectInstance(MobEffects.POISON,ticks),control);
        user.setGameMode(GameType.CREATIVE);
        finish(user,apple);
        dose(user,creative,"Creative meal versus native effect");
        apple=user.getMainHandItem();
        h.assertTrue(apple.is(Items.APPLE) && apple.getCount()==1,"Creative meal lost the carrier");
        user.setGameMode(GameType.SURVIVAL);
        if (!creative) {
            // Test-only reusable serving. Normal consumption is checked
            // independently below with a stack of five survival apples.
            boolean previous=user.getAbilities().instabuild;
            user.getAbilities().instabuild=true;
            try {
                finish(user,apple);
                dose(user,true,"Survival meal without consumption");
                h.assertTrue(apple.getCount()==1 && !user.isCreative(),"Lost reusable serving");
            } finally { user.getAbilities().instabuild=previous; }
        }
        move(held(owner,apple),source);
        finish(user,apple);
        dose(user,false,"Old food");
        dose(target,false,"Contact or meal used aim");
        target.discard();
        h.assertTrue(apple.isEmpty() && !ToolRatings.altered(bottle),"Return left a cut or uneaten apple");
        nativeCloud(true);
        System.out.println("CLOUD_ROUTE_FIVE real poison="+ticks+" native=1/0/1 stick=1/0 skill=1/0 egg=1/0 step=1/0/0 apple=cancel0/finished1/removed0 same_ticket=1 creative_native="+creative+" reusable_survival="+!creative);
        h.succeed();
    }

    void meal() {
        var paper=detach();
        var stack=new ItemStack(Items.APPLE,5);
        var inventory=user.getInventory();
        var slot=new Slot(inventory,8,0,0);
        slot.set(stack);
        h.assertTrue(ConceptRules.attach(paper,slot,ClickAction.SECONDARY,user) && paper.isEmpty()
                && stack.getCount()==4 && MiningGrants.on(stack)==null,"Meal did not isolate one apple");
        var apple=inventory.items.stream().filter(s->s.is(Items.APPLE) && s.getCount()==1
                && MiningGrants.on(s)!=null).findFirst().orElseThrow();
        inventory.removeItem(apple);
        finish(user,apple);
        dose(user,true,"Survival meal");
        dose(owner,false,"Original thrower");
        h.assertTrue(apple.isEmpty() && user.getMainHandItem().isEmpty(),"Survival apple was not eaten");
        finish(user,inventory.removeItem(8,1));
        dose(user,false,"Plain apple");
        h.assertTrue(stack.getCount()==3,"Wrong number of remaining apples");
        System.out.println("CLOUD_ROUTE_MEAL real poison="+ticks+" split=1+4 consumed=1 plain=0 thrower=0");
        h.succeed();
    }
}

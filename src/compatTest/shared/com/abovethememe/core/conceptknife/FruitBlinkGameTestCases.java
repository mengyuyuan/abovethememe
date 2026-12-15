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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.finish;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class FruitBlinkGameTestCases {
    private final GameTestHelper h;
    private final ServerLevel level;
    private final BlockPos start;
    private final ServerPlayer owner,user;
    private final ItemStack fruit=new ItemStack(Items.CHORUS_FRUIT);
    private final Focus source;
    private String ticket;

    FruitBlinkGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        start=h.absolutePos(new BlockPos(5,4,2)).above(20);
        // Keep the full XZ search square clear. Start eight blocks above the
        // platform so even a downward roll can find its floor on the first try.
        for (var pos:BlockPos.betweenClosed(start.offset(-9,-1,-9),start.offset(9,-1,13)))
            level.setBlock(pos,Blocks.STONE.defaultBlockState(),2);
        owner=PearlBlinkGameTest.player(h,start);
        user=PearlBlinkGameTest.player(h,start.south(4));
        ConceptRules.write(fruit).putString("mode","fruit_blink_"+owner.getStringUUID());
        source=held(owner,fruit);
    }

    private Vec3 reset(LivingEntity who) {
        var p=who==owner ? start : start.south(4);
        who.moveTo(p.getX()+.5,p.getY()+8,p.getZ()+.5,0,0);
        who.getRandom().setSeed(who==owner ? 4L : 6L);
        return who.position();
    }

    private void moved(LivingEntity who,Vec3 from,String stage) {
        var delta=who.position().subtract(from);
        h.assertTrue(Math.abs(delta.x)<=8.00001 && Math.abs(delta.z)<=8.00001
                && delta.x*delta.x+delta.z*delta.z>1e-8 && level.noCollision(who)
                && !level.getBlockState(who.blockPosition().below()).isAir(),
                stage+" did not find a landing near the current user: "+from+" -> "+who.position());
    }

    private Vec3 eatFruit(boolean teleport) {
        var before=reset(owner);
        fruit.grow(1);
        finish(owner,fruit);
        h.assertTrue(fruit.getCount()==1 && owner.getFoodData().getFoodLevel()==12
                && ItemPowerActivation.cooldownTicks(owner,Items.CHORUS_FRUIT)==20,
                "Changed fruit nutrition, cost or cooldown");
        owner.getCooldowns().removeCooldown(Items.CHORUS_FRUIT);
        if (teleport) moved(owner,before,"Chorus fruit");
        else h.assertTrue(owner.position().equals(before),"Cut fruit still teleported");
        return owner.position();
    }

    private ItemStack detach(Focus host) {
        var paper=take(h,host,"take/finish_blink","");
        h.assertTrue(ticket.equals(ConceptRules.key(paper)) && MiningGrants.read(host)==null,
                "Lost or duplicated teleport while transferring");
        return reload(paper);
    }

    void transfer() {
        var destination=eatFruit(true);
        var paper=take(h,source,"finish_blink/item","user/random");
        ticket=ConceptRules.key(paper);
        var original=eatFruit(false);

        var stick=new ItemStack(Items.STICK);
        ConceptRules.write(stick).putString("mode","blink_stick_"+user.getStringUUID());
        give(h,held(owner,stick),reload(paper));
        stick=reload(stick);
        user.setItemInHand(MAIN_HAND,stick);
        user.getFoodData().setFoodLevel(8);
        var before=reset(user);
        stick.use(level,user,MAIN_HAND);
        moved(user,before,"Stick");
        h.assertTrue(!user.position().equals(destination) && user.getFoodData().getFoodLevel()==8
                && ItemPowerActivation.cooldownTicks(user,Items.STICK)==0
                && ItemPowerActivation.cooldownTicks(user,Items.CHORUS_FRUIT)==0
                && HitEffects.slots(level,stick,Part.USE_BLINK).isEmpty(),
                "Stick copied the old landing, nutrition or cooldown, or learned its own graft");

        var body=ConceptRules.entity(owner,user);
        give(h,body,detach(held(owner,stick)));
        before=reset(user);
        stick.use(level,user,MAIN_HAND);
        h.assertTrue(user.position().equals(before),"Detached stick still teleported");
        user.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        var skill=NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).stream()
                .filter(UseGrants::skill).findFirst().orElseThrow();
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,user,skill),"Body skill missing");
        moved(user,before,"Body");

        var hen=h.spawn(EntityType.CHICKEN,new BlockPos(7,4,2));
        hen.setNoAi(true);
        var bird=ConceptRules.entity(owner,hen);
        give(h,bird,detach(body));
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(level,user,skill),"Old owner retained skill");
        before=reset(hen);
        var yard=hen.getBoundingBox().inflate(10);
        hen.eggTime=1;
        hen.aiStep();
        h.assertTrue(hen.eggTime>1 && !level.getEntitiesOfClass(ItemEntity.class,yard,
                e->e.getItem().is(Items.EGG)).isEmpty(),"Teleport suppressed the egg");
        moved(hen,before,"Egg");

        var at=start.south(4).below();
        level.setBlockAndUpdate(at,Blocks.BRICKS.defaultBlockState());
        var floor=ConceptRules.block(owner,at);
        give(h,floor,detach(bird));
        hen.discard();
        user.moveTo(at.getX()+.5,at.getY()+1,at.getZ()+.5,0,0);
        user.getRandom().setSeed(4L);
        before=user.position();
        user.move(MoverType.SELF,new Vec3(0,-.1,0));
        moved(user,before,"Brick");
        var arrival=user.position();
        ActionSites.stepped(level,at,user);
        h.assertTrue(user.position().equals(arrival),"Repeated contact teleported twice");

        var apple=new ItemStack(Items.APPLE);
        ConceptRules.write(apple).putString("mode","blink_apple_"+user.getStringUUID());
        var control=apple.copy();
        var food=held(owner,apple);
        give(h,food,detach(floor));
        before=reset(user);
        user.getFoodData().setFoodLevel(8);
        user.setItemInHand(MAIN_HAND,apple);
        apple.use(level,user,MAIN_HAND);
        h.assertTrue(user.isUsingItem(),"Apple never started");
        user.stopUsingItem();
        h.assertTrue(user.position().equals(before) && apple.getCount()==1
                && owner.position().equals(original),"Interrupted food or original user moved");
        give(h,source,detach(food));
        h.assertTrue(!ToolRatings.altered(fruit),"Teleport did not return to the original fruit");
        eatFruit(true);

        give(h,food,take(h,source,"finish_blink/item","user/random"));
        before=reset(user);
        finish(user,apple);
        moved(user,before,"Apple");
        h.assertTrue(apple.isEmpty() && user.getFoodData().getFoodLevel()==12
                && ItemPowerActivation.cooldownTicks(user,Items.CHORUS_FRUIT)==0
                && ItemPowerActivation.cooldownTicks(user,Items.APPLE)==0
                && HitEffects.slots(level,control,Part.FINISH_BLINK).isEmpty(),
                "Apple gained extra behavior or learned borrowed teleport");
        System.out.println("BLINK_FRUIT_ROUTE native=1/0/1 fruit=3 nutrition=4 cooldown=20 stick=1/0 body=1/0 egg=1 step=1/0 apple=0/1 relearn=0");
        h.succeed();
    }
}

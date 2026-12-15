package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

final class CooldownGameTestCases {
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer owner,friend;

    CooldownGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,4,2));
        owner=player(h,pos);
        friend=player(h,pos.south(6));
    }

    private void check(ServerPlayer who,Item item,int expected) {
        int actual=ItemPowerActivation.cooldownTicks(who,item);
        h.assertTrue(actual==expected,(who==owner ? "Owner " : "Friend ")+item+" cooldown "+actual+" expected "+expected);
    }

    private void throwPearl(ItemStack pearl,int expected) {
        owner.setItemInHand(MAIN_HAND,pearl);
        int before=pearl.getCount();
        pearl.use(level,owner,MAIN_HAND);
        var shots=level.getEntitiesOfClass(Projectile.class,owner.getBoundingBox().inflate(3),
                e->!e.isRemoved() && e.getType()==EntityType.ENDER_PEARL);
        h.assertTrue(before-pearl.getCount()==1 && shots.size()==1,"Pearl cost or projectile changed");
        var shot=shots.get(0);
        h.assertTrue(shot.getOwner()==owner && !KnifeCombatMemory.isReplay(shot)
                && shot.getDeltaMovement().normalize().dot(owner.getLookAngle())>.9,"Wrong pearl launch");
        shot.discard();
        check(owner,Items.ENDER_PEARL,expected);
    }

    private ItemStack retrieve(ItemStack host,String key) {
        return retrieve(held(owner,host),key);
    }

    private ItemStack retrieve(Focus host,String key) {
        var paper=take(h,host,"take/use_cooldown","");
        h.assertTrue(key.equals(ConceptRules.key(paper)) && MiningGrants.read(host)==null,"Changed or duplicate ticket");
        return reload(paper);
    }

    void pearl() {
        // Keep one pearl for inspection after each real survival throw.
        var pearl=new ItemStack(Items.ENDER_PEARL,2);
        throwPearl(pearl,20);
        var source=held(owner,pearl);
        var cut=take(h,source,"use_cooldown/item","minecraft:ender_pearl");
        String ticket=ConceptRules.key(cut);
        check(owner,Items.ENDER_PEARL,20); // The action already happened.
        owner.getCooldowns().removeCooldown(Items.ENDER_PEARL);
        pearl.grow(1);
        throwPearl(pearl,0);
        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),reload(cut));
        stick=reload(stick);
        friend.setItemInHand(MAIN_HAND,stick);
        stick.use(level,friend,MAIN_HAND);
        check(friend,Items.STICK,20);
        check(friend,Items.ENDER_PEARL,0);
        check(owner,Items.STICK,0);
        h.assertTrue(stick.getCount()==1 && HitEffects.slots(level,stick,Part.USE_COOLDOWN).isEmpty()
                && level.getEntitiesOfClass(Projectile.class,friend.getBoundingBox().inflate(3),
                e->!e.isRemoved() && e.getType()==EntityType.ENDER_PEARL).isEmpty(),"Stick copied or learned extra behavior");
        var apple=new ItemStack(Items.APPLE);
        give(h,held(owner,apple),retrieve(stick,ticket));
        friend.getCooldowns().removeCooldown(Items.STICK);
        stick.use(level,friend,MAIN_HAND);
        check(friend,Items.STICK,0);
        friend.getFoodData().setFoodLevel(8);
        friend.setItemInHand(MAIN_HAND,apple);
        apple.use(level,friend,MAIN_HAND);
        h.assertTrue(friend.isUsingItem(),"Apple was not started");
        friend.stopUsingItem();
        check(friend,Items.APPLE,0);
        h.assertTrue(apple.getCount()==1,"Canceled apple spent");
        give(h,source,retrieve(apple,ticket));
        h.assertTrue(!ToolRatings.altered(pearl),"Pearl still altered");
        pearl.grow(1);
        throwPearl(pearl,20);
        give(h,held(owner,apple),take(h,source,"use_cooldown/item","minecraft:ender_pearl"));
        finish(friend,apple);
        h.assertTrue(apple.isEmpty(),"Apple was free");
        check(friend,Items.APPLE,20);
        check(friend,Items.ENDER_PEARL,0);
        check(friend,Items.STICK,0);
        check(owner,Items.APPLE,0);
        System.out.println("COOLDOWN_PEARL native=20/0/20 throws=3 consumed=3 stick=20/0 interrupted=0 restored=1 eaten=20");
        h.succeed();
    }

    private String castCooldown() {
        var spec=NativeMobMechanicEngine.collectAllAvailableActiveSkills(friend).stream()
                .filter(UseGrants::skill).findFirst().orElseThrow();
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,friend,spec),"Missing cooldown skill");
        return spec;
    }

    void carriers() {
        var pearl=new ItemStack(Items.ENDER_PEARL,2);
        throwPearl(pearl,20);
        owner.getCooldowns().removeCooldown(Items.ENDER_PEARL);
        var source=held(owner,pearl);
        var cut=take(h,source,"use_cooldown/item","minecraft:ender_pearl");
        String ticket=ConceptRules.key(cut);
        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),cut);
        friend.setItemInHand(MAIN_HAND,new ItemStack(Items.FEATHER));
        friend.setItemInHand(OFF_HAND,stick);
        stick.use(level,friend,OFF_HAND);
        check(friend,Items.STICK,20);
        check(friend,Items.FEATHER,0);
        friend.getCooldowns().removeCooldown(Items.STICK);
        castCooldown();
        check(friend,Items.STICK,20);
        check(friend,Items.FEATHER,0);
        friend.getCooldowns().removeCooldown(Items.STICK);

        var body=ConceptRules.entity(owner,friend);
        give(h,body,retrieve(stick,ticket));
        castCooldown();
        check(friend,Items.FEATHER,20);
        check(friend,Items.STICK,0);
        check(owner,Items.FEATHER,0);
        friend.getCooldowns().removeCooldown(Items.FEATHER);
        friend.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        String playerKey=NativeMobMechanicEngine.TAG_SKILL_COOLDOWN;
        h.assertTrue(!friend.getPersistentData().contains(playerKey),"Held item also blocked native skills");
        String oldSkill=castCooldown();
        long until=level.getGameTime()+20;
        h.assertTrue(friend.getPersistentData().getLong(playerKey)==until,"Empty main hand did not delay native skills");
        check(friend,Items.STICK,0);

        var yard=owner.blockPosition().south(3);
        var hen=h.spawn(EntityType.CHICKEN,h.relativePos(yard));
        hen.setNoAi(true);
        var bird=ConceptRules.entity(owner,hen);
        give(h,bird,retrieve(body,ticket));
        friend.setItemInHand(MAIN_HAND,new ItemStack(Items.BOOK));
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(level,friend,oldSkill),"Previous holder retained a cast");
        String mobKey=LivingSkillActivation.COOLDOWN;
        lay(h,hen,yard);
        h.assertTrue(hen.getPersistentData().getLong(mobKey)==until,"Egg did not delay the hen's skills");
        check(friend,Items.BOOK,0);
        check(owner,Items.ENDER_PEARL,0);

        var at=friend.blockPosition().below();
        level.setBlockAndUpdate(at,Blocks.BRICKS.defaultBlockState());
        var floor=ConceptRules.block(owner,at);
        give(h,floor,retrieve(bird,ticket));
        hen.getPersistentData().remove(mobKey);
        lay(h,hen,yard);
        h.assertTrue(!hen.getPersistentData().contains(mobKey),"Former hen still triggered");
        friend.move(MoverType.SELF,new Vec3(0,-.1,0));
        check(friend,Items.BOOK,20);
        check(friend,Items.STICK,0);
        check(friend,Items.ENDER_PEARL,0);
        check(owner,Items.BOOK,0);
        friend.getCooldowns().removeCooldown(Items.BOOK);
        ActionSites.stepped(level,at,friend);
        check(friend,Items.BOOK,0);
        give(h,source,retrieve(floor,ticket));
        h.assertTrue(!ToolRatings.altered(pearl),"Carrier route left pearl cut");
        pearl.grow(1);
        throwPearl(pearl,20);
        System.out.println("COOLDOWN_CARRIERS offhand=20 selector=20 body=20 empty=20 egg=20/0 step=20/0 restored=20");
        h.succeed();
    }

    private void invoke(ItemStack tool,Runnable operation) {
        try (var ignored=AbilitySource.enter(owner,tool,-1)) {
            UseEmissions.invoke(tool,owner,false,true,()->{ operation.run(); return true; });
        }
    }

    void meal() {
        var fruit=new ItemStack(Items.CHORUS_FRUIT,2);
        owner.setItemInHand(MAIN_HAND,fruit);
        owner.getFoodData().setFoodLevel(8);
        fruit.finishUsingItem(level,owner);
        check(owner,Items.CHORUS_FRUIT,20);
        owner.getCooldowns().removeCooldown(Items.CHORUS_FRUIT);
        var paper=take(h,held(owner,fruit),"finish_cooldown/item","minecraft:chorus_fruit");
        owner.getFoodData().setFoodLevel(8);
        fruit.finishUsingItem(level,owner);
        h.assertTrue(fruit.isEmpty() && owner.getFoodData().getFoodLevel()>8,"Original meal lost");
        check(owner,Items.CHORUS_FRUIT,0);
        var host=new ItemStack(Items.FEATHER);
        give(h,held(owner,host),reload(paper));
        friend.setItemInHand(MAIN_HAND,host);
        host.use(level,friend,MAIN_HAND);
        check(friend,Items.FEATHER,20);
        check(friend,Items.CHORUS_FRUIT,0);
        System.out.println("COOLDOWN_FRUIT native=20/0 consumed=2 nutrition=1 feather=20");
        h.succeed();
    }

    private void stage(ItemStack tool,boolean held,int expected) {
        stage(tool,held,expected,5);
    }

    private void stage(ItemStack tool,boolean held,int expected,int duration) {
        var item=tool.getItem();
        owner.setItemInHand(MAIN_HAND,tool);
        int remaining=UseMotionGameTest.duration(tool,owner)-duration;
        if (held) owner.startUsingItem(MAIN_HAND);
        try (var context=AbilitySource.enter(owner,tool,remaining)) {
            Runnable action=()->owner.getCooldowns().addCooldown(item,held ? 12 : duration==5 ? 22 : 33);
            if (held) UseEmissions.tick(tool,owner,remaining,action);
            else UseEmissions.invoke(tool,owner,true,true,()->{ action.run(); return true; });
        } finally {
            if (held) owner.stopUsingItem();
        }
        check(owner,item,expected);
        owner.getCooldowns().removeCooldown(item);
    }

    void stages() {
        var tool=HeldPulseGameTest.donor();
        ConceptRules.write(tool).putString("mode","cooldown_stages");
        stage(tool,true,12);
        stage(tool,false,22);
        var source=held(owner,tool);
        var paper=take(h,source,"hold_cooldown/item",HeldPulse.suffix(UseEmissions.key(tool,Part.HOLD_COOLDOWN)));
        stage(tool,true,0);
        stage(tool,false,22);
        // The selector splits by charge length only after two different observations.
        stage(tool,false,33,9);
        var release=take(h,source,"release_cooldown/item","@5"+ReleaseSamples.mode(UseEmissions.key(tool,Part.RELEASE_COOLDOWN)));
        stage(tool,false,0);
        stage(tool,false,33,9);
        give(h,source,reload(paper));
        stage(tool,true,12);
        stage(tool,false,0);
        give(h,source,reload(release));
        stage(tool,false,22);
        var id="iceandfire:dragonbone_sword_fire";
        var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(
                net.minecraft.resources.ResourceLocation.tryParse(id)).orElseThrow();
        var sword=new ItemStack(item);
        ConceptRules.write(sword).putString("mode","cooldown_melee");
        owner.setItemInHand(MAIN_HAND,sword);
        java.util.function.BooleanSupplier hit=()->{ owner.getCooldowns().addCooldown(item,15); return true; };
        HitEffects.call(sword,owner,friend,true,hit);
        check(owner,item,15);
        owner.getCooldowns().removeCooldown(item);
        var slice=take(h,held(owner,sword),"hit_cooldown/item",id);
        HitEffects.call(sword,owner,friend,true,hit);
        check(owner,item,0);
        give(h,held(owner,sword),reload(slice));
        HitEffects.call(sword,owner,friend,true,hit);
        check(owner,item,15);
        System.out.println("COOLDOWN_STAGES controlled hold=12/0/12 release5=22/0/22 release9=33/33 hit=15/0/15");
        h.succeed();
    }

    void isolation() {
        var rod=new ItemStack(Items.BLAZE_ROD);
        ConceptRules.write(rod).putString("mode","cooldown_"+owner.getStringUUID());
        owner.setItemInHand(MAIN_HAND,rod);
        Runnable unrelated=()->{
            friend.getCooldowns().addCooldown(Items.BLAZE_ROD,31);
            owner.getCooldowns().addCooldown(Items.FEATHER,27);
        };
        invoke(rod,unrelated);
        h.assertTrue(HitEffects.slots(level,rod,Part.USE_COOLDOWN).isEmpty(),"Learned bystander or wrong item");
        Runnable action=()->{
            owner.getCooldowns().addCooldown(Items.BLAZE_ROD,17);
            unrelated.run();
        };
        invoke(rod,action);
        check(owner,Items.BLAZE_ROD,17);
        h.assertTrue(HitEffects.slots(level,rod,Part.USE_COOLDOWN).equals(Set.of("minecraft:blaze_rod")),
                "Wrong cooldown entries");
        var cut=take(h,held(owner,rod),"use_cooldown/item","minecraft:blaze_rod");
        owner.getCooldowns().addCooldown(Items.BLAZE_ROD,60);
        friend.getCooldowns().removeCooldown(Items.BLAZE_ROD);
        owner.getCooldowns().removeCooldown(Items.FEATHER);
        invoke(rod,action);
        check(owner,Items.BLAZE_ROD,60);
        check(friend,Items.BLAZE_ROD,31);
        check(owner,Items.FEATHER,27);
        owner.getCooldowns().removeCooldown(Items.BLAZE_ROD);
        UseEmissions.predict(rod,owner,-1,()->{ action.run(); return true; });
        check(owner,Items.BLAZE_ROD,0);
        var book=new ItemStack(Items.BOOK);
        give(h,held(owner,book),reload(cut));
        friend.setItemInHand(MAIN_HAND,book);
        friend.getCooldowns().addCooldown(Items.BOOK,44);
        book.use(level,friend,MAIN_HAND);
        check(friend,Items.BOOK,44);
        friend.getCooldowns().removeCooldown(Items.BOOK);
        book.use(level,friend,MAIN_HAND);
        check(friend,Items.BOOK,17);
        check(friend,Items.BLAZE_ROD,31);
        for (int i=0;i<16;i++) friend.getCooldowns().tick();
        check(friend,Items.BOOK,1);
        friend.getCooldowns().tick();
        check(friend,Items.BOOK,0);
        System.out.println("COOLDOWN_ISOLATION controlled owner=17/60 prediction=0 other_item=27 other_player=31 host=44/17 expires=17");
        h.succeed();
    }
}

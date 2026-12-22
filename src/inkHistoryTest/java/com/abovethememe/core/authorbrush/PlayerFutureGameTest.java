package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.entity.InkFigure;
import com.abovethememe.network.AuthorFeatureActionPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public class PlayerFutureGameTest {
    private static ServerPlayer person(GameTestHelper h,String name) {
        var p=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),name));
        var at=h.absolutePos(new BlockPos(2,2,2));
        p.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
        p.setHealth(20);
        return p;
    }
    private static FutureBook book(GameTestHelper h) {return InkArchive.book(h.getLevel().getServer());}
    private static void jump(ServerPlayer p) {MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingJumpEvent(p));}

    @GameTest(template="arena",batch="future_counts")
    public static void onlyCountThisPlayersMatchingJumps(GameTestHelper h) {
        var writer=person(h,"InkWriter");
        var bob=person(h,"InkBob");
        var jane=person(h,"InkJane");
        String line="第2次他跳跃时，若手持=铁剑，饥饿=11；获得=钻石×3";
        book(h).write(writer,bob,line);
        jump(bob);
        bob.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_SWORD));
        jane.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_SWORD));
        jump(jane); jump(bob);
        h.assertTrue(bob.getFoodData().getFoodLevel()==20 && book(h).lines(writer,bob,999999).get(0).endsWith("1/2"),"A stranger or a missed condition was counted");
        var copy=new FutureBook();
        var tag=new CompoundTag();
        book(h).save(tag); copy.load(tag);
        h.assertTrue(copy.lines(writer,bob,999999).equals(book(h).lines(writer,bob,999999)),"Counter was lost on reload");
        jump(bob); jump(bob);jump(jane);
        h.assertTrue(bob.getFoodData().getFoodLevel()==11 && bob.getInventory().countItem(Items.DIAMOND)==3,"Expected exactly one successful compound stroke");
        h.assertTrue(jane.getFoodData().getFoodLevel()==20 && book(h).lines(writer,bob,999999).isEmpty(),"Unrelated player changed or rule survived");
        h.succeed();
    }

    @GameTest(template="arena",batch="future_revise")
    public static void aFailedEditDoesNotEraseTheOriginal(GameTestHelper h) {
        var pen=person(h,"InkProof");
        pen.getAbilities().instabuild=true;
        pen.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.AUTHOR_BRUSH.get()));
        String dim=h.getLevel().dimension().location().toString();
        var packet=new AuthorFeatureActionPacket(AuthorFeatureActionPacket.Action.WRITE_SCENE,
                801,FutureBook.PAGE,"","",dim,"每当他跳跃时，获得=苹果");
        var note=SceneWriting.receipt(pen,packet);
        h.assertTrue(note.accepted() && note.equals(SceneWriting.receipt(pen,packet)),"Missing receipt: "+note.message());
        var lines=book(h).lines(pen,pen,999999);
        h.assertTrue(lines.size()==1,"Packet was replayed");
        String id=lines.get(0).split("\t")[1];
        try {
            book(h).write(pen,pen,"改写未来="+id+"|下次他下线时，获得=notreal:nothing");
            h.fail("An invalid item was accepted");return;
        } catch (InkSentence.Mistake expected) {}
        jump(pen);jump(pen);
        h.assertTrue(pen.getInventory().countItem(Items.APPLE)==2,"Missing repeat result");
        book(h).write(pen,pen,"改写未来="+id+"|每当他跳跃时，获得=钻石");
        jump(pen);
        var row=book(h).lines(pen,pen,999999).get(0);
        book(h).write(pen,pen,"撤回未来="+row.split("\t")[1]);
        jump(pen);
        h.assertTrue(pen.getInventory().countItem(Items.DIAMOND)==1 && pen.getInventory().countItem(Items.APPLE)==2,"Revision or recall failed");
        h.succeed();
    }

    @GameTest(template="arena",batch="future_either")
    public static void openingAChestKeepsItsContents(GameTestHelper h) {
        var a=person(h,"InkBoxA");var b=person(h,"InkBoxB");
        var container=new SimpleContainer(27);
        container.setItem(0,new ItemStack(Items.DIAMOND,3));
        var menu=ChestMenu.threeRows(1,b.getInventory(),container);
        book(h).write(a,b,"下次他打开箱子时，里面装满了鸡");
        MinecraftForge.EVENT_BUS.post(new PlayerContainerEvent.Open(b,menu));
        h.assertTrue(container.getItem(0).is(Items.DIAMOND) && container.getItem(0).getCount()==3,"The owner's diamonds were overwritten");
        h.assertTrue(container.countItem(ModItems.MINED_ENTITY_BLOCK.get())==26
                && "minecraft:chicken".equals(container.getItem(1).getOrCreateTagElement("BlockEntityTag").getString("entityType"))
                && b.getInventory().countItem(ModItems.MINED_ENTITY_BLOCK.get())==0,"Incorrect side of the menu");
        h.succeed();
    }

    @GameTest(template="arena",batch="future_pair")
    public static void attackMeAndNotSomeoneElse(GameTestHelper h) {
        var a=person(h,"InkDefender");var b=person(h,"InkAttacker");var c=person(h,"InkOther");
        var damage=h.getLevel().damageSources().playerAttack(b);
        book(h).write(a,b,"每当他攻击我时，他也会受到同样的伤害");
        MinecraftForge.EVENT_BUS.post(new LivingDamageEvent(c,damage,3));
        h.assertTrue(b.getHealth()==20,"Wrong target triggered retaliation");
        MinecraftForge.EVENT_BUS.post(new LivingDamageEvent(a,damage,3));
        h.assertTrue(b.getHealth()==17,"Expected exactly three points back");
        book(h).write(a,b,"下次他受伤时，伤害倍率=0.5");
        var half=new LivingDamageEvent(b,h.getLevel().damageSources().fall(),6);
        MinecraftForge.EVENT_BUS.post(half);
        h.assertTrue(half.getAmount()==3,"Did not change the hit in progress");
        h.succeed();
    }

    @GameTest(template="arena",batch="future_substitute")
    public static void deathTakesANearbySubstitute(GameTestHelper h) {
        var owner=person(h,"InkLife");var target=person(h,"InkMortal");
        book(h).write(owner,target,"下次他死亡时，死去的是另一只生物");
        var cow=h.spawnWithNoFreeWill(EntityType.COW,3,2,2);
        var event=new LivingDeathEvent(target,h.getLevel().damageSources().fall());
        MinecraftForge.EVENT_BUS.post(event);
        h.assertTrue(event.isCanceled() && !cow.isAlive() && target.isAlive(),"A life for a life failed");
        h.assertTrue(book(h).lines(owner,target,999999).isEmpty(),"Substitution repeated");
        h.succeed();
    }

    @GameTest(template="arena",batch="future_exit")
    public static void leaveAStatueForOneAccount(GameTestHelper h) {
        var a=person(h,"InkListener");var b=person(h,"InkAway");var c=person(h,"InkOtherOut");
        book(h).write(a,b,"下次他离开世界时，留下一尊石像");
        book(h).write(a,b,"下次他回来时，获得=苹果");
        // This world is reused between runs. A saved sculpture from an older run
        // must not be counted as an additional result of this stroke.
        var sl=h.getLevel();
        var area=b.getBoundingBox().inflate(2);
        var existing=sl.getEntitiesOfClass(InkFigure.class,area).stream().map(InkFigure::getUUID).toList();
        AboveTheMemeMod.LOGGER.info("Player future test, existing figures {}",existing.size());
        FutureEvents.leave(new PlayerEvent.PlayerLoggedOutEvent(c));
        h.assertTrue(sl.getEntitiesOfClass(InkFigure.class,area).size()==existing.size(),"Other account left a statue");
        FutureEvents.leave(new PlayerEvent.PlayerLoggedOutEvent(b));
        FutureEvents.leave(new PlayerEvent.PlayerLoggedOutEvent(b));
        var statues=sl.getEntitiesOfClass(InkFigure.class,area,figure->!existing.contains(figure.getUUID()));
        AboveTheMemeMod.LOGGER.info("Player future test, new figures {}",statues.size());
        h.assertTrue(statues.size()==1 && statues.get(0).stone() && statues.get(0).portrait().equals(b.getUUID()),"Statue missing, wrong or duplicated");
        statues.forEach(InkFigure::discard);
        FutureEvents.join(new PlayerEvent.PlayerLoggedInEvent(c));
        FutureEvents.join(new PlayerEvent.PlayerLoggedInEvent(b));
        FutureEvents.join(new PlayerEvent.PlayerLoggedInEvent(b));
        h.assertTrue(b.getInventory().countItem(Items.APPLE)==1 && c.getInventory().countItem(Items.APPLE)==0,"Wrong login");
        h.succeed();
    }

    @GameTest(template="arena",batch="future_arrow")
    public static void onlyTheSelectedProjectileChanges(GameTestHelper h) {
        var a=person(h,"InkShooter");var b=person(h,"InkArcher");
        var sl=h.getLevel();
        book(h).write(a,b,"下次他射箭时，改射=鸡蛋");
        var ball=new Snowball(sl,b);
        var wrong=new Arrow(sl,a);
        var first=new Arrow(sl,b);
        var velocity=new Vec3(0,.17,.98);
        first.setDeltaMovement(velocity);
        h.assertTrue(sl.addFreshEntity(ball) && sl.addFreshEntity(wrong),"Wrong person or projectile was changed");
        h.assertTrue(!sl.addFreshEntity(first),"The initial arrow was also added");
        var eggs=sl.getEntitiesOfClass(ThrownEgg.class,b.getBoundingBox().inflate(3));
        h.assertTrue(eggs.size()==1 && eggs.get(0).getOwner()==b && eggs.get(0).getDeltaMovement().distanceTo(velocity)<.001,
                "Projectile duplicated or lost its owner or flight path");
        var next=new Arrow(sl,b);
        h.assertTrue(sl.addFreshEntity(next),"A one-shot also replaced the following arrow");
        eggs.get(0).discard();
        next.discard();
        ball.discard();
        wrong.discard();
        h.succeed();
    }

    @GameTest(template="arena",batch="future_mine")
    public static void changeBlockAndPayWriter(GameTestHelper h) {
        var writer=person(h,"InkMiner");
        var pos=h.absolutePos(new BlockPos(3,2,2));
        var sl=h.getLevel();
        book(h).write(writer,writer,"下次他挖掉钻石矿石时，改成=玻璃；让我 获得=钻石×2");
        sl.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        h.assertTrue(!MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(sl,pos,sl.getBlockState(pos),writer)),"Wrong block intercepted");
        sl.setBlockAndUpdate(pos,Blocks.DIAMOND_ORE.defaultBlockState());
        boolean cancelled=MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(sl,pos,sl.getBlockState(pos),writer));
        h.assertTrue(cancelled && sl.getBlockState(pos).is(Blocks.GLASS) && writer.getInventory().countItem(Items.DIAMOND)==2,
                "The original break was not replaced by the two results");
        h.succeed();
    }

    @GameTest(template="arena",batch="future_mob")
    public static void writeToTheOtherSideOfAnAction(GameTestHelper h) {
        var a=person(h,"InkFlock");var b=person(h,"InkOtherPen");
        var sheep=h.spawnWithNoFreeWill(EntityType.SHEEP,3,2,2);
        sheep.setColor(net.minecraft.world.item.DyeColor.WHITE);
        book(h).write(a,b,"下次他靠近时，若对方=羊，让对方 羊毛=红；让他 获得=苹果");
        new FutureBook.Event(FutureLine.When.MEET,b).with(a).fire();
        h.assertTrue(b.getInventory().countItem(Items.APPLE)==0,"The wrong participant counted");
        new FutureBook.Event(FutureLine.When.MEET,b).with(sheep).fire();
        h.assertTrue(sheep.getColor()==net.minecraft.world.item.DyeColor.RED && b.getInventory().countItem(Items.APPLE)==1,
                "Could not address both participants");
        h.succeed();
    }
}

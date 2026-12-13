package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider;
import com.abovethememe.core.bitter.BitterPotatoManager;
import com.abovethememe.core.conceptknife.ConceptRules;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.gametest.KnifeRuleGameTest.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BitterGriefGameTest {
    private static ItemStack cut(GameTestHelper h,ServerPlayer p) {
        p.getAbilities().mayBuild=true;
        var pig=h.spawnWithNoFreeWill(EntityType.PIG,5,2,4);
        h.assertTrue(BitterPotatoManager.afflictEntity(h.getLevel(),pig,28),"Failed to initialise donor");
        var cap=BitterMelancholyCapabilityProvider.get(pig).orElseThrow(AssertionError::new);
        var focus=ConceptRules.entity(p,pig);
        var paper=take(h,focus,"grief:heart");
        h.assertTrue(cap.getProgress()==0 && !cap.isAfflicted(),"Donor retained the burden");
        cap.setAfflicted(true);
        cap.setProgress(100);
        h.assertFalse(ConceptRules.entries(focus).stream().anyMatch(e->"grief:heart".equals(e.keyId())),
                "Terminal burden was transferable");
        pig.discard();
        return paper;
    }

    @GameTest(template="arena",batch="grief_cut")
    public static void recoverFromShadowAndFoodWithoutDuplicatingTheTuber(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var p=actor(h);
            var paper=cut(h,p);
            var cow=h.spawnWithNoFreeWill(EntityType.COW,6,2,4);
            var cap=BitterMelancholyCapabilityProvider.get(cow).orElseThrow(AssertionError::new);
            var target=ConceptRules.entity(p,cow);
            h.assertTrue(ConceptRules.apply(target,paper) && cap.getShadow()==28 && !cap.isAfflicted(),"Shadow infected its host");
            var returned=take(h,target,"grief:shadow");
            h.assertTrue(cap.getShadow()==0,"Shadow remained");
            var potato=new ItemStack(Items.POTATO);
            p.setItemInHand(InteractionHand.OFF_HAND,potato);
            var meal=ConceptRules.item(p,MODE_OFFHAND_ITEM,potato);
            h.assertTrue(ConceptRules.apply(meal,returned),"Plain potato refused burden");
            var second=take(h,meal,"grief:food");
            h.assertFalse(StackData.hasTag(potato),"Potato retained burden");
            h.assertTrue(ConceptRules.apply(meal,second),"Second attachment failed");
            Port.post(NeoForge.EVENT_BUS, new LivingEntityUseItemEvent.Finish(cow,potato.copy(),0,ItemStack.EMPTY));
            h.assertTrue(cap.isAfflicted() && cap.getProgress()==28,"Eating lost or altered the original dose");
            cow.discard();
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="grief_cut")
    public static void campfireLosesContactDamageUntilTheRuleIsTakenBack(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var p=actor(h);
            var level=h.getLevel();
            var fire=h.absolutePos(new BlockPos(6,2,4));
            level.setBlockAndUpdate(fire,Blocks.CAMPFIRE.defaultBlockState());
            var hearth=ConceptRules.block(p,fire);
            h.assertTrue(ConceptRules.apply(hearth,cut(h,p)),"Campfire refused grief");
            var victim=h.spawnWithNoFreeWill(EntityType.PIG,6,2,4);
            victim.setPos(fire.getX()+.5,fire.getY()+.4375,fire.getZ()+.5);
            float hp=victim.getHealth();
            victim.hurt(level.damageSources().inFire(),2);
            h.assertTrue(victim.getHealth()==hp,"Cold fire hurt the occupant");
            var returned=take(h,hearth,"grief:site");
            victim.invulnerableTime=0;
            victim.hurt(level.damageSources().inFire(),2);
            h.assertTrue(victim.getHealth()<hp,"Warm fire still suppressed");
            victim.discard();
            level.setBlockAndUpdate(fire,Blocks.BARREL.defaultBlockState());
            h.assertTrue(ConceptRules.apply(hearth,returned),"Reclaimed burden failed on barrel");
            var ordinary=ChestMenu.threeRows(41,p.getInventory(),new SimpleContainer(27));
            Port.post(NeoForge.EVENT_BUS, new PlayerContainerEvent.Open(p,ordinary));
            final String key="abovethememe:grief_rest_until";
            h.assertFalse(p.getPersistentData().contains(key),"Unrelated menu triggered rest");
            var marked=ChestMenu.threeRows(42,p.getInventory(),(Container)level.getBlockEntity(fire));
            Port.post(NeoForge.EVENT_BUS, new PlayerContainerEvent.Open(p,marked));
            h.assertTrue(p.getPersistentData().getLong(key)==level.getGameTime()+240,"Opening a marked barrel did not grant rest");
            p.getPersistentData().remove(key);
            take(h,hearth,"grief:site");
            Port.post(NeoForge.EVENT_BUS, new PlayerContainerEvent.Open(p,marked));
            h.assertFalse(p.getPersistentData().contains(key),"Recovered barrel still granted rest");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="grief_cut")
    public static void unhappyBellSuspendsAndRestoresTrade(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var p=actor(h);
            var at=h.absolutePos(new BlockPos(6,2,4));
            h.getLevel().setBlockAndUpdate(at.below(),Blocks.STONE.defaultBlockState());
            h.getLevel().setBlockAndUpdate(at,Blocks.BELL.defaultBlockState());
            var bell=ConceptRules.block(p,at);
            h.assertTrue(ConceptRules.apply(bell,cut(h,p)),"Bell refused grief");
            var villager=h.spawnWithNoFreeWill(EntityType.VILLAGER,6,2,6);
            var check=new PlayerInteractEvent.EntityInteract(p,InteractionHand.OFF_HAND,villager);
            h.assertTrue(Port.post(NeoForge.EVENT_BUS, check),"Villager traded beneath sad bell");
            take(h,bell,"grief:site");
            var retry=new PlayerInteractEvent.EntityInteract(p,InteractionHand.OFF_HAND,villager);
            h.assertFalse(Port.post(NeoForge.EVENT_BUS, retry),"Villager still refused after bell recovered");
            villager.discard();
            h.succeed();
        });
    }
}

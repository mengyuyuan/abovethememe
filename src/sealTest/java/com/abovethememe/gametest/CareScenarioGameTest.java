package com.abovethememe.gametest;

import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.core.bitter.BitterPotatoManager;
import com.abovethememe.core.bitter.MachineCare;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.core.conceptknife.FurnaceCycle;
import com.abovethememe.mixin.BrewingStandProgressMixin;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.phys.Vec3;

final class CareScenarioGameTest {
    private final GameTestHelper h;
    private final ServerLevel sl;
    private final BlockPos at;
    private final ServerPlayer cutter;

    CareScenarioGameTest(GameTestHelper helper) {
        h=helper;
        sl=h.getLevel();
        at=h.absolutePos(new BlockPos(5,2,5)).atY(158);
        cutter=KnifeRuleGameTest.actor(h);
        cutter.getAbilities().mayBuild=true;
        cutter.moveTo(Vec3.atBottomCenterOf(at.south(3)));
    }

    private Mob mob(EntityType<? extends Mob> type,double x,double z) {
        Mob m=type.create(sl);
        m.setNoAi(true);
        m.setPersistenceRequired();
        m.moveTo(at.getX()+x,at.getY(),at.getZ()+z);
        m.setOnGround(true);
        h.assertTrue(sl.addFreshEntity(m),"Spawn");
        return m;
    }

    private void afflict(BlockPos pos) {
        var source=mob(EntityType.COW,1,2);
        h.assertTrue(BitterPotatoManager.afflictEntity(sl,source,42),"Grief source");
        var paper=KnifeRuleGameTest.take(h,ConceptRules.entity(cutter,source),"grief:heart");
        h.assertTrue(ConceptRules.apply(ConceptRules.block(cutter,pos),paper),"Machine rejected grief "+pos);
        source.discard();
    }

    void machines() {
        var brewer=at.east(2);
        var hopper=at.west(2);
        sl.setBlockAndUpdate(at,Blocks.FURNACE.defaultBlockState());
        sl.setBlockAndUpdate(brewer,Blocks.BREWING_STAND.defaultBlockState());
        sl.setBlockAndUpdate(hopper.below(),Blocks.BARREL.defaultBlockState());
        sl.setBlockAndUpdate(hopper,Blocks.HOPPER.defaultBlockState());
        var oven=(AbstractFurnaceBlockEntity)sl.getBlockEntity(at);
        var clock=((FurnaceCycle.Host)oven).abovethememe$timer();
        var stand=(BrewingStandBlockEntity)sl.getBlockEntity(brewer);
        var brew=(BrewingStandProgressMixin)stand;
        var pipe=(HopperBlockEntity)sl.getBlockEntity(hopper);
        var barrel=(BarrelBlockEntity)sl.getBlockEntity(hopper.below());
        oven.setItem(0,new ItemStack(Items.RAW_IRON,2));
        oven.setItem(1,new ItemStack(Items.COAL,2));
        stand.setItem(0,SealLabGameTest.waterBottle());
        stand.setItem(3,new ItemStack(Items.NETHER_WART,2));
        stand.setItem(4,new ItemStack(Items.BLAZE_POWDER,2));
        afflict(at);
        afflict(hopper);
        afflict(brewer);
        int[] progress=new int[6];
        for(int i=0;i<3;i++) {
            int slot=i;
            h.runAfterDelay(40*(slot+1),()->progress[slot]=clock.get(2));
        }
        h.runAfterDelay(125,()->{
            h.assertTrue(Math.abs(progress[0]-40)<=2 && Math.abs(progress[1]-progress[0]-20)<=2
                    && Math.abs(progress[2]-progress[1]-10)<=2,"Bad steps "+java.util.Arrays.toString(progress));
            progress[3]=clock.get(0);
            progress[4]=brew.above$time();
            progress[5]=clock.get(2);
            h.assertTrue(progress[3]>0 && progress[4]>0 && progress[5]>0,"No live work");
            pipe.setItem(0,new ItemStack(Items.APPLE,3));
            sl.setBlockAndUpdate(at.south(),Blocks.STONE.defaultBlockState());
            sl.setBlockAndUpdate(at.south().above(),Blocks.STONE.defaultBlockState());
            h.assertFalse(MachineCare.attend(cutter,oven),"Wall did not block care");
        });
        h.runAfterDelay(153,()->{
            h.assertTrue(clock.get(0)==progress[3] && brew.above$time()==progress[4] && clock.get(2)==progress[5]
                    && pipe.getItem(0).getCount()==3 && barrel.isEmpty(),"Paused process consumed resources");
            sl.removeBlock(at.south(),false);
            sl.removeBlock(at.south().above(),false);
            h.assertTrue(MachineCare.attend(cutter,oven),"Unobstructed care failed");
            KnifeRuleGameTest.take(h,ConceptRules.block(cutter,brewer),"grief:site");
            KnifeRuleGameTest.take(h,ConceptRules.block(cutter,hopper),"grief:site");
        });
        h.runAfterDelay(164,()->{
            h.assertTrue(clock.get(2)==progress[5]+11 && clock.get(0)==progress[3]-11
                    && brew.above$time()==progress[4]-11,"Did not resume exact progress");
            h.assertTrue(pipe.getItem(0).getCount()+barrel.getItem(0).getCount()==3 && !barrel.isEmpty(),"Hopper lost items");
            KnifeRuleGameTest.take(h,ConceptRules.block(cutter,at),"grief:site");
        });
        h.runAfterDelay(295,()->{
            h.assertTrue(oven.getItem(0).getCount()==1 && oven.getItem(1).getCount()==1
                    && oven.getItem(2).is(Items.IRON_INGOT) && oven.getItem(2).getCount()==1
                    && stand.getItem(3).getCount()==2 && stand.getItem(4).getCount()==1
                    && pipe.isEmpty() && barrel.getItem(0).getCount()==3,"Output or inputs changed");
            System.out.println("CARE_MACHINE samples="+java.util.Arrays.toString(progress)+" blocked=0 frozen=28 resumed=11 iron=1 apples=3");
            for (var pos:new BlockPos[]{at,brewer,hopper,hopper.below()}) sl.removeBlock(pos,false);
            h.succeed();
        });
    }

    private Mob[] push(int row,boolean rescue,boolean dispute) {
        var start=at.south(row);
        sl.setBlockAndUpdate(start.below(),(rescue?Blocks.MAGMA_BLOCK:Blocks.STONE).defaultBlockState());
        sl.setBlockAndUpdate(start.east().below(),(rescue?Blocks.STONE:Blocks.MAGMA_BLOCK).defaultBlockState());
        var source=mob(EntityType.COW,.25,row+.5);
        var victim=mob(EntityType.PIG,.98,row+.5);
        source.setDeltaMovement(.18,0,0);
        source.push(victim);
        if (dispute) {
            var second=mob(EntityType.COW,.31,row+.5);
            second.setDeltaMovement(.2,0,0);
            second.push(victim);
            second.discard();
        }
        victim.move(MoverType.SELF,victim.getDeltaMovement());
        h.assertTrue(victim.blockPosition().equals(start.east()),"Missing physical push");
        victim.setDeltaMovement(Vec3.ZERO);
        victim.setOnGround(true);
        source.moveTo(Vec3.atBottomCenterOf(start.west(3)));
        source.setNoGravity(true);
        source.setDeltaMovement(Vec3.ZERO);
        if (!rescue) for (int i=0;i<3;i++) {
            victim.invulnerableTime=0;
            victim.hurt(sl.damageSources().hotFloor(),1);
        }
        return new Mob[]{source,victim};
    }

    void responsibility() {
        var good=push(-3,true,false);
        var bad=push(0,false,false);
        var unclear=push(3,false,true);
        h.runAfterDelay(9,()->{
            var saved=KindnessCapabilityProvider.get(good[0]).orElseThrow();
            var pushed=KindnessCapabilityProvider.get(bad[0]).orElseThrow();
            var contested=KindnessCapabilityProvider.get(unclear[0]).orElseThrow();
            h.assertTrue(saved.getRedemptionScore()==10 && saved.getSinScoreBonus()==0,"Rescue "+saved.getRedemptionScore());
            h.assertTrue(pushed.getSinScoreBonus()==10 && pushed.getRedemptionScore()==0,"Hot floor "+pushed.getSinScoreBonus());
            h.assertTrue(contested.getSinScoreBonus()==0,"Ambiguous contact");
            for (var pair:new Mob[][]{good,bad,unclear}) {
                var rows=pair[0].getPersistentData().getList("abovethememe:kindness_history",Tag.TAG_COMPOUND);
                h.assertTrue(rows.size()==(pair==unclear?0:1),"Duplicate record");
                pair[0].discard(); pair[1].discard();
            }
            for(int z=-3;z<=3;z+=3) for(int x=0;x<2;x++) sl.removeBlock(at.offset(x,-1,z),false);
            System.out.println("CARE_PUSH rescue=10 harm=10 hits=3 contested=0");
            h.succeed();
        });
    }
}

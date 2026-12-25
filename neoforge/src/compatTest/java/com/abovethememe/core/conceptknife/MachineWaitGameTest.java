package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.mixin.BrewingStandProgressMixin;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.abovethememe.port.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MachineWaitGameTest {
    private static final MachineWait RULE=new MachineWait();
    private static final class Rig {
        final GameTestHelper h;
        final ServerLevel level;
        final BlockPos pos;
        final HopperBlockEntity hopper;
        final Container barrel;
        final FakePlayer user;
        final RuleLayer.Focus focus;

        Rig(GameTestHelper h,BlockPos base) {
            this.h=h;
            pos=base;
            level=h.getLevel();
            user=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"WaitQA"));
            user.setGameMode(GameType.SURVIVAL);
            user.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+2.5,180,0);
            user.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            level.setBlock(pos.below(),Blocks.BARREL.defaultBlockState(),18);
            level.setBlock(pos,Blocks.HOPPER.defaultBlockState(),18);
            hopper=(HopperBlockEntity)level.getBlockEntity(pos);
            barrel=(Container)level.getBlockEntity(pos.below());
            hopper.setItem(0,new ItemStack(Items.COBBLESTONE,32));
            hopper.setItem(4,new ItemStack(Items.APPLE,7));
            focus=ConceptRules.block(user,pos);
        }

        ItemStack cut() {
            var entry=ConceptRules.entries(focus).stream().filter(e->e.keyId().equals("wait:interval")).findFirst().orElseThrow();
            var msg=new SeverTraitRequestPacket(MODE_BLOCK,0,pos,entry.kind(),entry.traitBit(),entry.keyId(),0);
            h.assertTrue(ConceptRules.cut(focus,msg),"Menu cut refused");
            h.assertTrue(!ConceptRules.cut(focus,msg),"Stale cut minted another ticket");
            for (int i=0;i<user.getInventory().getContainerSize();i++)
                if (ConceptRules.key(user.getInventory().getItem(i)).startsWith("wait:"))
                    return user.getInventory().removeItemNoUpdate(i);
            throw new AssertionError("No wait paper");
        }

        RuleLayer.Focus stack(ItemStack item) { return ConceptRules.item(user,MODE_OFFHAND_ITEM,item); }
        ItemStack split(ItemStack original) {
            var result=RULE.cut(stack(original),"after");
            h.assertTrue(!result.isEmpty() && !original.isEmpty(),"Missing child");
            h.assertTrue(RULE.cut(stack(original),"before").isEmpty() && RULE.cut(stack(result),"after").isEmpty(),"Recursive split");
            return result;
        }

        void slots(int count) {
            h.assertTrue(hopper.getItem(0).is(Items.COBBLESTONE) && hopper.getItem(0).getCount()==32-count
                    && hopper.getItem(4).is(Items.APPLE) && hopper.getItem(4).getCount()==7,"Source slots changed at "+count);
            for (int i=1;i<4;i++) h.assertTrue(hopper.getItem(i).isEmpty(),"Moved to another slot");
            h.assertTrue(barrel.getItem(0).getCount()==count && (count==0 || barrel.getItem(0).is(Items.COBBLESTONE)),
                    "Destination count "+barrel.getItem(0).getCount()+" expected "+count);
        }

        void tick() { HopperBlockEntity.pushItemsTick(level,pos,hopper.getBlockState(),hopper); }
    }

    private static BlockPos at(GameTestHelper h) { return h.absolutePos(new BlockPos(5,4,4)); }

    @GameTest(template="arena",batch="hopper_wait")
    public static void blockedThenExactlyOneTransfer(GameTestHelper h) {
        var r=new Rig(h,at(h));
        var paper=r.cut();
        r.slots(0);
        for (int i=0;i<r.barrel.getContainerSize();i++) r.barrel.setItem(i,new ItemStack(Items.STONE,64));
        h.runAfterDelay(11,()->{
            h.assertTrue(r.hopper.getItem(0).getCount()==32,"Charged while blocked");
            r.barrel.setItem(0,ItemStack.EMPTY);
            r.level.setBlock(r.pos.above(),Blocks.BARREL.defaultBlockState(),18);
            var source=(Container)r.level.getBlockEntity(r.pos.above());
            source.setItem(0,new ItemStack(Items.APPLE,23));
            countMoves(r,source,paper,1);
        });
    }

    private static void countMoves(Rig r, Container input, ItemStack paper,int n) {
        for (int i=0;i<3;i++) r.tick();
        r.slots(n);
        r.h.assertTrue(input.getItem(0).getCount()==23,"A push also pulled from above");
        for (int i=1;i<r.barrel.getContainerSize();i++)
            r.h.assertTrue(r.barrel.getItem(i).is(Items.STONE) && r.barrel.getItem(i).getCount()==64,"Blocked slot mutated");
        if (n<9) r.h.runAfterDelay(1,()->countMoves(r,input,paper,n+1));
        else {
            r.h.assertTrue(ConceptRules.apply(r.focus,paper) && !MachineWait.attached(r.hopper),"Did not restore native timer");
            r.h.succeed();
        }
    }

    @GameTest(template="arena",batch="hopper_wait")
    public static void identityProgressAndReassembly(GameTestHelper h) {
        var r=new Rig(h,at(h));
        var other=new Rig(h,r.pos.east(3));
        var timer=(MachineWait.Hopper)r.hopper;
        timer.above$delay(5);
        var first=r.cut();
        var old=first.copy();
        var last=r.split(first);
        var otherFirst=other.cut();
        var otherLast=other.split(otherFirst);
        h.assertTrue(!ConceptRules.apply(r.focus,old) && !ConceptRules.apply(r.stack(first),otherLast),"Stale or unrelated piece accepted");
        var clone=last.copy();
        var copy=first.copy();
        h.assertTrue(ConceptRules.apply(r.focus,first) && !ConceptRules.apply(r.focus,copy),"Copied first half installed");
        var retaken=RULE.cut(r.focus,"before");
        h.assertTrue(!ConceptRules.apply(r.focus,copy) && ConceptRules.apply(r.stack(retaken),last),"Retake replay or merge refused");
        h.assertTrue(!ConceptRules.apply(r.focus,clone),"Orphan last half installed");
        h.assertTrue(ConceptRules.apply(r.focus,retaken) && timer.above$delay()==5,"Same-tick retiming rounded away progress");
        r.slots(0);
        timer.above$delay(1);
        var finalTick=RULE.cut(r.focus,"interval");
        h.assertTrue(!finalTick.isEmpty() && RULE.cut(r.stack(finalTick),"after").isEmpty(),"Split the last tick");
        h.assertTrue(ConceptRules.apply(r.focus,finalTick) && timer.above$delay()==1,"Lost final tick");
        h.assertTrue(ConceptRules.apply(other.stack(otherFirst),otherLast) && ConceptRules.apply(other.focus,otherFirst),"Second hopper restore");
        h.succeed();
    }

    @GameTest(template="arena",batch="hopper_wait")
    public static void fourTickStartThenNativeEight(GameTestHelper h) {
        var r=new Rig(h,at(h));
        var normal=new Rig(h,r.pos.east(3));
        var front=r.cut();
        var end=r.split(front);
        h.assertTrue(ConceptRules.apply(r.focus,front),"Start segment refused");
        r.tick();
        normal.tick();
        r.slots(0);
        normal.slots(1);
        h.runAfterDelay(9,()->{
            r.slots(2);
            normal.slots(2);
            var entry=ConceptRules.entries(r.focus).stream().filter(e->e.keyId().equals("wait:before")).findFirst().orElseThrow();
            var returned=RULE.cut(r.focus,"before");
            h.assertTrue(ConceptRules.apply(r.stack(returned),end) && ConceptRules.apply(r.focus,returned),"Reassembly failed");
            int left=((MachineWait.Hopper)r.hopper).above$delay();
            h.assertTrue((left==6 || left==8) && entry.detail().contains(" "+(left/2)+" 刻"),"Four-to-eight conversion "+left);
            System.out.println("WAIT_QA phase front="+(left/2)+" native="+left+" at9=2/2");
            h.runAfterDelay(17,()->{
                r.slots(4);
                normal.slots(4);
                h.succeed();
            });
        });
    }

    @GameTest(template="arena",batch="hopper_wait")
    public static void pauseAfterRealBrewThenReclaim(GameTestHelper h) {
        var r=new Rig(h,at(h));
        var a=r.pos.east(2);
        var b=r.pos.east(4);
        for (var p : new BlockPos[]{a,b}) {
            r.level.setBlock(p.below(),Blocks.STONE.defaultBlockState(),18);
            r.level.setBlock(p,Blocks.BREWING_STAND.defaultBlockState(),18);
        }
        var stand=(BrewingStandBlockEntity)r.level.getBlockEntity(a);
        var timer=(BrewingStandProgressMixin)stand;
        var first=r.cut();
        var last=r.split(first);
        var stale=last.copy();
        var dest=ConceptRules.block(r.user,a);
        var rejected=ConceptRules.block(r.user,b);
        h.assertTrue(!ConceptRules.apply(dest,first) && !first.isEmpty(),"Consumed wrong part");
        h.assertTrue(ConceptRules.apply(dest,last) && !ConceptRules.apply(rejected,stale),"Duplicate brewer install");
        stand.setItem(0,PotionUtils.setPotion(new ItemStack(Items.POTION),Potions.WATER));
        stand.setItem(3,new ItemStack(Items.NETHER_WART,2));
        stand.setItem(4,new ItemStack(Items.BLAZE_POWDER,2));
        Runnable tick=()->BrewingStandBlockEntity.serverTick(r.level,a,stand.getBlockState(),stand);
        for (int i=0;i<=400;i++) tick.run();
        h.assertTrue(PotionUtils.getPotion(stand.getItem(0))==Potions.AWKWARD.value() && stand.getItem(3).getCount()==1
                && stand.getItem(4).getCount()==1 && timer.above$fuel()==19,"Recipe, ingredient or fuel changed");
        stand.setItem(0,PotionUtils.setPotion(new ItemStack(Items.POTION),Potions.WATER));
        for (int i=0;i<4;i++) {
            tick.run();
            h.assertTrue(timer.above$time()==0 && timer.above$fuel()==19,"New brew started during pause");
        }
        tick.run();
        h.assertTrue(timer.above$time()==400 && timer.above$fuel()==18,"Paused longer than four ticks");
        var second=RULE.cut(dest,"after");
        h.assertTrue(!second.isEmpty() && !ConceptRules.apply(rejected,stale) && !stale.isEmpty(),"Stale ticket survived retake");
        h.assertTrue(ConceptRules.apply(r.stack(first),second) && ConceptRules.apply(r.focus,first),"Return after brewing");
        tick.run();
        h.assertTrue(timer.above$time()==399 && timer.above$fuel()==18,"Retake changed active recipe");
        h.succeed();
    }

    @GameTest(template="arena",batch="hopper_wait")
    public static void recoveryAndSourceBreak(GameTestHelper h) {
        var r=new Rig(h,at(h));
        var old=r.cut();
        var replacement=RULE.cut(r.focus,"recall");
        h.assertTrue(!ConceptRules.apply(r.focus,old),"Recalled interval replayed");
        var after=r.split(replacement);
        var clone=after.copy();
        var pos=r.pos.east(2);
        r.level.setBlock(pos,Blocks.BREWING_STAND.defaultBlockState(),18);
        var brewer=ConceptRules.block(r.user,pos);
        h.assertTrue(ConceptRules.apply(brewer,after),"Attach for recall");
        var whole=RULE.cut(r.focus,"recall");
        h.assertTrue(!MachineWait.attached(r.level.getBlockEntity(pos)) && !ConceptRules.apply(brewer,clone),"Guest not released");
        r.level.setBlock(r.pos,Blocks.AIR.defaultBlockState(),18);
        r.level.setBlock(r.pos,Blocks.HOPPER.defaultBlockState(),18);
        h.assertTrue(!ConceptRules.apply(r.focus,whole) && RULE.cut(r.stack(whole),"before").isEmpty(),"Broken site left a live interval");
        h.succeed();
    }

    @GameTest(template="arena",batch="wait_chunk",timeoutTicks=480)
    public static void realChunkReload(GameTestHelper h) {
        var origin=at(h);
        // Full access without a ticking ticket, away from the arena and forced spawn.
        int x=(origin.getX()>>4)+(origin.getX()>0 ? -96 : 96);
        // Forge lays out earlier batches along X and keeps their chunks forced.
        int z=(origin.getZ()>>4)+(origin.getZ()>0 ? -128 : 128);
        var pos=new BlockPos(x*16+6,200,z*16+6);
        var r=new Rig(h,pos);
        var timer=(MachineWait.Hopper)r.hopper;
        timer.above$delay(5);
        var first=r.cut();
        var second=r.split(first);
        var used=first.copy();
        h.assertTrue(ConceptRules.apply(r.focus,first),"Reload setup");
        var saved=WaitLedger.get(r.level.getServer()).write(new CompoundTag());
        var copy=WaitLedger.load(saved).book;
        h.assertTrue(copy.write(new CompoundTag()).getList("Clocks",10).size()==saved.getList("Clocks",10).size(),"Lost ledger entry");
        waitForUnload(r,used,second,0);
    }

    private static void waitForUnload(Rig r, ItemStack stale, ItemStack second, int elapsed) {
        var pos=r.pos;
        if (r.level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)!=null || !r.hopper.isRemoved()) {
            r.h.assertTrue(elapsed<430,"Remote chunk stayed loaded");
            r.h.runAfterDelay(5,()->waitForUnload(r,stale,second,elapsed+5));
            return;
        }
        var loaded=(HopperBlockEntity)r.level.getChunkAt(pos).getBlockEntity(pos);
        r.h.assertTrue(loaded!=null && loaded!=r.hopper && MachineWait.attached(loaded),"Reload lost the original machine");
        r.h.assertTrue(loaded.getItem(0).is(Items.COBBLESTONE) && loaded.getItem(0).getCount()==32
                && loaded.getItem(4).is(Items.APPLE) && loaded.getItem(4).getCount()==7,"Reload changed stacks");
        for (int i=1;i<4;i++) r.h.assertTrue(loaded.getItem(i).isEmpty(),"New stack on reload");
        var dest=(Container)r.level.getBlockEntity(pos.below());
        r.h.assertTrue(dest.isEmpty(),"Output while unloaded");
        var left=RULE.cut(r.focus,"before");
        r.h.assertTrue(!ConceptRules.apply(r.focus,stale) && !stale.isEmpty(),"Old ticket reactivated after unload");
        r.h.assertTrue(ConceptRules.apply(r.stack(left),second) && ConceptRules.apply(r.focus,left),"Return after actual unload");
        var delay=((MachineWait.Hopper)loaded).above$delay();
        r.h.assertTrue(delay==5,"Lost remaining progress on reload "+delay);
        System.out.println("WAIT_QA chunk unloaded "+elapsed+" ticks, reload slots=[32,0,0,0,7] output=0 left="+delay);
        loaded.clearContent();
        r.level.setBlock(pos,Blocks.AIR.defaultBlockState(),18);
        r.level.setBlock(pos.below(),Blocks.AIR.defaultBlockState(),18);
        r.h.succeed();
    }

    @GameTest(template="arena",batch="hopper_wait")
    public static void brewerDropIsUnique(GameTestHelper h) {
        var r=new Rig(h,at(h));
        var front=r.cut();
        var after=r.split(front);
        var old=after.copy();
        var pos=r.pos.east(2);
        r.level.setBlock(pos,Blocks.BREWING_STAND.defaultBlockState(),18);
        var dest=ConceptRules.block(r.user,pos);
        h.assertTrue(ConceptRules.apply(dest,after),"Brewer did not accept");
        r.level.setBlock(pos,Blocks.AIR.defaultBlockState(),18);
        var drops=r.level.getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(.55),
                e -> ConceptRules.key(e.getItem()).startsWith("wait:"));
        h.assertTrue(drops.size()==1,"Expected one loose return from broken brewer, got "+drops.size());
        var replacement=drops.get(0).getItem();
        var backup=replacement.copy();
        h.assertTrue(!ConceptRules.apply(r.focus,old) && ConceptRules.apply(r.stack(front),replacement),"Broken brewer replay or merge");
        drops.get(0).discard();
        h.assertTrue(ConceptRules.apply(r.focus,front) && !ConceptRules.apply(r.focus,backup),"Restored clock accepted a duplicate");
        h.succeed();
    }

    @GameTest(template="arena",batch="hopper_wait")
    public static void lockDirectionAndTransferGuard(GameTestHelper h) {
        var r=new Rig(h,at(h));
        var pos=r.pos.east();
        r.level.setBlock(pos,Blocks.BARREL.defaultBlockState(),18);
        var side=(Container)r.level.getBlockEntity(pos);
        var state=r.hopper.getBlockState().setValue(net.minecraft.world.level.block.HopperBlock.FACING,
                net.minecraft.core.Direction.EAST);
        r.level.setBlock(r.pos,state,18);
        r.level.setBlockAndUpdate(r.pos.west(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        var paper=r.cut();
        h.assertTrue(MachineTransfer.cut(r.level,r.pos,r.hopper.getBlockState(),"hopper",0).isEmpty(),"UI stole a linked hopper");
        h.assertTrue(BlockMechanicManager.collectBlockEntries(r.level,r.pos).stream()
                .anyMatch(row -> row.keyId().equals("ui_graft") && row.severed()),"UI still advertised transfer");
        h.runAfterDelay(6,()->{
            r.slots(0);
            h.assertTrue(side.isEmpty(),"Ignored redstone lock");
            r.level.setBlockAndUpdate(r.pos.west(),Blocks.AIR.defaultBlockState());
            r.tick();
            h.assertTrue(side.getItem(0).is(Items.COBBLESTONE) && side.getItem(0).getCount()==1 && r.barrel.isEmpty(),
                    "Wrong output direction");
            h.assertTrue(ConceptRules.apply(r.focus,paper) && ((MachineWait.Hopper)r.hopper).above$delay()==8,
                    "Restored without cooldown in transfer tick");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="hopper_wait")
    public static void emptyFrontCanReceiveThenWait(GameTestHelper h) {
        var r=new Rig(h,at(h));
        r.hopper.clearContent();
        r.hopper.setItem(0,new ItemStack(Items.APPLE,1));
        var first=r.cut();
        var second=r.split(first);
        h.assertTrue(ConceptRules.apply(r.focus,first),"Missing front");
        r.tick();
        watchInput(r,second,r.level.getGameTime());
    }

    private static void watchInput(Rig r,ItemStack second,long start) {
        int time=(int)(r.level.getGameTime()-start);
        r.tick();
        int expected=time<4 ? 0 : time<9 ? 1 : 2;
        r.h.assertTrue(r.barrel.getItem(0).getCount()==expected,"Unexpected output at "+time);
        if (time==4) {
            r.h.assertTrue(r.hopper.isEmpty(),"Did not finish the last item");
            r.level.setBlock(r.pos.above(),Blocks.BARREL.defaultBlockState(),18);
            ((Container)r.level.getBlockEntity(r.pos.above())).setItem(0,new ItemStack(Items.APPLE,1));
        }
        if (time>=5 && time<9)
            r.h.assertTrue(r.hopper.getItem(0).getCount()==1,"Front segment blocked intake or skipped start delay at "+time);
        if (time<9) r.h.runAfterDelay(1,()->watchInput(r,second,start));
        else {
            r.h.assertTrue(r.hopper.isEmpty() && ConceptRules.apply(r.focus,second),"Did not return second half");
            System.out.println("WAIT_QA empty-front output=4 input=5 nextOutput=9 secondReturned=true");
            r.h.succeed();
        }
    }
}

package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.mixin.BrewingStandProgressMixin;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LiveProcessGameTest {
    private static final String GROUP="live_process";
    private static final String FALL="process:fall/";

    private static class Lab {
        final GameTestHelper h;
        final ServerLevel level;
        final BlockPos at;
        final FakePlayer p;
        Lab(GameTestHelper helper) {
            h=helper;
            level=h.getLevel();
            at=h.absolutePos(new BlockPos(4,4,4));
            p=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"ProcessQA"));
            p.setGameMode(GameType.SURVIVAL);
            p.getAbilities().mayBuild=true;
            p.moveTo(at.getX()+.5,at.getY(),at.getZ()+2.5,180,0);
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        }

        BrewingStandBlockEntity open(int offset,int ticks) {
            var pos=at.east(offset);
            level.setBlock(pos.below(),Blocks.STONE.defaultBlockState(),18);
            level.setBlock(pos,Blocks.BREWING_STAND.defaultBlockState(),18);
            var be=(BrewingStandBlockEntity)level.getBlockEntity(pos);
            be.setItem(0,PotionUtils.setPotion(new ItemStack(Items.POTION),Potions.WATER));
            be.setItem(3,new ItemStack(Items.NETHER_WART,offset+1));
            be.setItem(4,new ItemStack(Items.BLAZE_POWDER,2));
            tick(be,ticks);
            return be;
        }

        void tick(BrewingStandBlockEntity be,int ticks) {
            for(int i=0;i<ticks;i++) BrewingStandBlockEntity.serverTick(level,be.getBlockPos(),be.getBlockState(),be);
        }

        void slots(BrewingStandBlockEntity be,int left,int wart,int fuel,boolean done) {
            var timer=(BrewingStandProgressMixin)be;
            h.assertTrue(timer.above$time()==left && timer.above$fuel()==fuel,
                    "Timer/fuel "+timer.above$time()+"/"+timer.above$fuel()+" expected "+left+"/"+fuel);
            h.assertTrue(PotionUtils.getPotion(be.getItem(0))==(done?Potions.AWKWARD:Potions.WATER)
                    && be.getItem(1).isEmpty() && be.getItem(2).isEmpty() && be.getItem(3).getCount()==wart
                    && be.getItem(4).getCount()==1,"Slot loss or second product");
        }

        RuleLayer.Focus focus(BrewingStandBlockEntity be) { return ConceptRules.block(p,be.getBlockPos()); }
        SeverTraitRequestPacket menu(RuleLayer.Focus f,String prefix) {
            var row=ConceptRules.entries(f).stream().filter(r->r.keyId().startsWith(prefix)).findFirst()
                    .orElseThrow(()->new IllegalStateException("Missing "+prefix));
            return new SeverTraitRequestPacket(f.mode(),f.target()!=null?f.target().getId():0,f.pos(),row.kind(),0,row.keyId(),0);
        }

        ItemStack grab(String prefix) {
            var inv=p.getInventory();
            for(int i=0;i<inv.getContainerSize();i++) {
                if (ConceptRules.key(inv.getItem(i)).startsWith(prefix)) return inv.removeItemNoUpdate(i);
            }
            throw new AssertionError("Missing paper "+prefix);
        }

        ItemStack cut(RuleLayer.Focus f,String prefix) {
            var req=menu(f,prefix);
            h.assertTrue(ConceptRules.cut(f,req) && !ConceptRules.cut(f,req),"Replayed "+prefix);
            return grab(prefix.startsWith("brew:")?"brew:":"process:landing");
        }

        LivingEntity falling(double height) {
            level.setBlock(at.below(),Blocks.STONE.defaultBlockState(),18);
            var pig=h.spawnWithNoFreeWill(EntityType.PIG,4,4,4);
            pig.setPos(at.getX()+.5,at.getY()+height,at.getZ()+.5);
            pig.setOnGround(false);
            pig.fallDistance=5;
            pig.setDeltaMovement(0,-.8,0);
            return pig;
        }

        boolean held(LivingEntity target) {
            var tick=new LivingEvent.LivingTickEvent(target);
            ProcessCuts.tick(tick);
            return tick.isCanceled();
        }
    }

    @GameTest(template="arena",batch=GROUP)
    public static void onlyOneStandCanFinish(GameTestHelper h) {
        var l=new Lab(h);
        var a=l.open(0,394);
        var b=l.open(2,1);
        var c=l.open(4,1);
        l.slots(a,7,1,19,false);
        var cut=l.cut(l.focus(a),"brew:take");
        var dupe=cut.copy();
        l.tick(a,12);
        l.slots(a,0,1,19,false);
        h.assertTrue(ConceptRules.apply(l.focus(b),cut) && cut.isEmpty(),"Valid destination refused");
        h.assertTrue(!ConceptRules.apply(l.focus(c),dupe) && dupe.getCount()==1,"Time spent twice");
        l.tick(a,6);
        l.tick(b,6);
        l.slots(a,0,1,19,false);
        l.slots(b,1,3,19,false);
        l.slots(c,400,5,19,false);
        l.tick(b,1);
        l.slots(b,0,2,19,true);
        l.tick(a,1);
        l.slots(a,400,1,18,false);
        h.assertTrue(!ConceptRules.apply(l.focus(c),dupe),"Finished time resurrected");
        System.out.println("PROCESS_QA A=paused7 B=oneProduct C=refused A_next=400 fuelA=18 fuelB=19");
        h.succeed();
    }

    @GameTest(template="arena",batch=GROUP)
    public static void recipeChangeAndNewTicket(GameTestHelper h) {
        var l=new Lab(h);
        var a=l.open(0,356);
        var b=l.open(2,14);
        var cut=l.cut(l.focus(a),"brew:take");
        var copy=cut.copy();
        h.assertTrue(ConceptRules.apply(l.focus(b),cut),"Transfer failed");
        l.tick(b,13);
        l.slots(b,32,3,19,false);
        var bottle=b.removeItemNoUpdate(0);
        b.setItem(0,PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION),Potions.WATER));
        l.tick(b,48);
        h.assertTrue(b.getItem(3).getCount()==3 && b.getItem(0).is(Items.SPLASH_POTION)
                && PotionUtils.getPotion(b.getItem(0))==Potions.WATER,"Different valid recipe inherited time");
        var recovered=l.cut(l.focus(b),"brew:recover/");
        h.assertTrue(!ConceptRules.apply(l.focus(b),recovered) && !ConceptRules.apply(l.focus(a),copy),"Wrong recipe or stale ticket");
        b.setItem(0,bottle);
        h.assertTrue(ConceptRules.apply(l.focus(a),recovered),"Could not restore original");
        l.slots(a,32,1,19,false);
        l.tick(a,32);
        l.slots(a,0,0,19,true);
        l.tick(b,1);
        l.slots(b,400,3,18,false);
        System.out.println("PROCESS_QA transfer=45 spent=13 swap=blocked48 recovered=32 originalFinished=true oldTicket=false");
        h.succeed();
    }

    @GameTest(template="arena",batch=GROUP)
    public static void noFuelOrFasterBatch(GameTestHelper h) {
        var l=new Lab(h);
        var a=l.open(0,21);
        var b=l.open(2,0);
        var paper=l.cut(l.focus(a),"brew:take");
        b.setItem(4,ItemStack.EMPTY);
        l.tick(b,3);
        h.assertTrue(!ConceptRules.apply(l.focus(b),paper),"Free fuel");
        b.setItem(4,new ItemStack(Items.BLAZE_POWDER,2));
        l.tick(b,31);
        h.assertTrue(!ConceptRules.apply(l.focus(b),paper),"Overwrote faster batch");
        var stale=paper.copy();
        var fresh=l.cut(ConceptRules.self(l.p),"brew:recover/");
        h.assertTrue(!ConceptRules.apply(l.focus(a),stale) && fresh.getCount()==1,"Lost paper recovery duplicated time");
        l.p.setShiftKeyDown(true);
        h.assertTrue(ConceptRules.apply(ConceptRules.self(l.p),fresh),"Cancel failed");
        l.tick(a,1);
        l.slots(a,400,1,18,false);
        l.slots(b,370,3,19,false);
        h.succeed();
    }

    @GameTest(template="arena",batch=GROUP)
    public static void staleCycleAndBottleOrder(GameTestHelper h) {
        var l=new Lab(h);
        var a=l.open(0,400);
        var b=l.open(2,1);
        var old=l.menu(l.focus(a),"brew:take");
        l.tick(a,1);
        a.setItem(0,PotionUtils.setPotion(new ItemStack(Items.POTION),Potions.WATER));
        a.setItem(3,new ItemStack(Items.NETHER_WART));
        l.tick(a,391);
        h.assertTrue(!ConceptRules.cut(l.focus(a),old),"Previous batch was allowed to cut the new one");
        var paper=l.cut(l.focus(a),"brew:take");
        b.setItem(2,b.removeItemNoUpdate(0));
        b.setItem(1,PotionUtils.setPotion(new ItemStack(Items.POTION),Potions.WATER));
        h.assertTrue(!ConceptRules.apply(l.focus(b),paper),"Extra bottle received free progress");
        b.setItem(1,ItemStack.EMPTY);
        h.assertTrue(ConceptRules.apply(l.focus(b),paper),"Reordered bottle refused");
        l.tick(b,10);
        h.assertTrue(PotionUtils.getPotion(b.getItem(2))==Potions.AWKWARD && b.getItem(3).getCount()==2,"Output at wrong slot");
        h.succeed();
    }

    @GameTest(template="arena",batch=GROUP)
    public static void lateClickAndNewFall(GameTestHelper h) {
        var l=new Lab(h);
        var pig=l.falling(.7);
        var f=ConceptRules.entity(l.p,pig);
        var old=l.menu(f,FALL);
        pig.setOnGround(true);
        pig.fallDistance=0;
        l.held(pig);
        h.assertTrue(!ConceptRules.cut(f,old),"Landed click armed next fall");
        pig.setOnGround(false);
        pig.fallDistance=4;
        h.assertTrue(!ConceptRules.cut(f,old),"Menu from old fall applied to a new fall");
        var active=l.cut(f,FALL);
        var copy=active.copy();
        h.assertTrue(l.held(pig) && Math.abs(pig.getY()-l.at.getY()-.12)<.01,"No hold");
        h.assertTrue(ConceptRules.apply(f,active) && !l.held(pig) && !ConceptRules.apply(f,copy),"Landing continuation replayed");
        System.out.println("PROCESS_QA afterImpact=refused nextFall=refused heldY=0.12 resumed=once");
        pig.discard();
        h.succeed();
    }

    @GameTest(template="arena",batch=GROUP)
    public static void actualShortcutAndInterruptedFall(GameTestHelper h) {
        var l=new Lab(h);
        var pig=l.falling(2.6);
        var f=ConceptRules.entity(l.p,pig);
        l.p.setShiftKeyDown(true);
        var event=new PlayerInteractEvent.EntityInteractSpecific(l.p,InteractionHand.MAIN_HAND,pig,Vec3.ZERO);
        ConceptKnifeDispatcher.onEntityInteractSpecific(event);
        h.assertTrue(event.isCanceled() && !l.held(pig),"Shortcut was ignored or teleported");
        var paper=l.grab("process:landing");
        pig.setDeltaMovement(0,.4,0);
        h.assertTrue(!l.held(pig) && !ConceptRules.apply(f,paper),"Interrupted fall did not expire");
        pig.setDeltaMovement(0,-.8,0);
        var again=l.cut(f,FALL);
        pig.setPos(pig.getX(),l.at.getY()+.6,pig.getZ());
        h.assertTrue(l.held(pig) && ConceptRules.apply(f,again),"No surface capture after descent");
        pig.discard();
        h.succeed();
    }

    @GameTest(template="arena",batch=GROUP)
    public static void playerCanExitAndCannotPrecutDeath(GameTestHelper h) {
        var l=new Lab(h);
        var p=l.p;
        l.level.setBlock(l.at.below(),Blocks.STONE.defaultBlockState(),18);
        p.setPos(l.at.getX()+.5,l.at.getY()+.6,l.at.getZ()+.5);
        p.setOnGround(false);
        p.setDeltaMovement(0,-.8,0);
        p.fallDistance=6;
        var f=ConceptRules.self(p);
        h.assertTrue(ConceptRules.entries(f).stream().noneMatch(r->r.keyId().equals("process:death")),"Player death offered");
        var paper=l.cut(f,FALL);
        l.held(p);
        h.assertTrue(p.fallDistance==0 && p.getDeltaMovement().equals(Vec3.ZERO),"Player hold failed");
        p.setShiftKeyDown(true);
        l.held(p);
        h.assertTrue(!ConceptRules.apply(f,paper),"Crouch did not invalidate continuation");
        System.out.println("PROCESS_QA self=held crouch=free oldPaper=refused playerDeath=absent");
        h.succeed();
    }

    @GameTest(template="arena",batch=GROUP)
    public static void prisonOverridesLanding(GameTestHelper h) {
        var l=new Lab(h);
        var pig=l.falling(.5);
        var f=ConceptRules.entity(l.p,pig);
        var paper=l.cut(f,FALL);
        h.assertTrue(l.held(pig) && VoidPrisonManager.imprison(l.level,null,pig,345L),"Prison not established");
        try {
            h.assertTrue(!l.held(pig) && !ConceptRules.apply(f, paper),"Landing survived confinement");
            h.assertTrue(ConceptRules.entries(f).stream().noneMatch(r->r.keyId().startsWith(FALL)
                    || r.keyId().equals("process:landing")),"Offered an escape");
        } finally {
            VoidPrisonManager.release(l.level.getServer(),pig.getUUID());
            pig.discard();
        }
        h.succeed();
    }
}

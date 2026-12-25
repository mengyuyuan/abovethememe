package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_UI_BE_NBT;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class CookingTimeGameTest {
    private static final String TICKS="abovethememe:cycle_ticks";
    private static final TraitParts RULE=new TraitParts();

    private static int ticks(ItemStack stack) {
        return ConceptRules.data(stack).getInt(TICKS);
    }

    private static ItemStack take(GameTestHelper h,Focus f,String suffix,int expected) {
        String key="time"+suffix;
        h.assertTrue(ConceptRules.entries(f).stream().anyMatch(r->r.keyId().equals("part:"+key)),
                "Missing "+key);
        var piece=RULE.cut(f,key);
        h.assertTrue(ConceptRules.key(piece).equals("part:"+key) && ticks(piece)==expected
                && !ConceptRules.data(piece).contains(TAG_UI_BE_NBT) && RULE.cut(f,key).isEmpty(),
                "Wrong duration, inventory copy or replay "+key+" expected "+expected);
        return piece;
    }

    private static void put(GameTestHelper h,Focus f,ItemStack paper) {
        String key=ConceptRules.key(paper);
        h.assertTrue(ConceptRules.apply(f,paper) && paper.isEmpty(),"Cannot install "+key);
    }

    private static ItemStack roundTrip(ItemStack item) {
        return com.abovethememe.port.StackData.load(com.abovethememe.port.StackData.serializeNBT(item));
    }

    private static void reload(AbstractFurnaceBlockEntity furnace) {
        var saved=furnace.saveWithFullMetadata(com.abovethememe.port.Port.registries());
        furnace.loadWithComponents(saved,com.abovethememe.port.Port.registries());
    }

    private static void cook(Focus f,int count) {
        var machine=oven(f);
        for (int i=0;i<count;i++) AbstractFurnaceBlockEntity.serverTick(f.level(),f.pos(),machine.getBlockState(),machine);
    }

    private static AbstractFurnaceBlockEntity oven(Focus f) {
        return (AbstractFurnaceBlockEntity)f.level().getBlockEntity(f.pos());
    }

    private static FurnaceCycle.Host control(Focus f) { return (FurnaceCycle.Host)oven(f); }

    private record Pair(ServerPlayer player,Focus slow,Focus fast,ItemStack slowEnd,ItemStack fastStart,ItemStack mix) {}

    private static Pair mixed(GameTestHelper h) {
        var level=h.getLevel();
        var a=h.absolutePos(new BlockPos(4,4,4));
        var b=a.east(3);
        var p=player(h,a.south(2));
        level.setBlockAndUpdate(a,Blocks.FURNACE.defaultBlockState());
        level.setBlockAndUpdate(b,Blocks.BLAST_FURNACE.defaultBlockState());
        var regular=ConceptRules.block(p,a);
        var blast=ConceptRules.block(p,b);
        var slow=take(h,regular,"",200);
        var fast=take(h,blast,"",100);
        var first=take(h,held(p,slow),"/1",100);
        var second=take(h,held(p,fast),"/1",50);
        put(h,held(p,fast),first);
        var merged=roundTrip(fast);
        h.assertTrue(ticks(merged)==150 && ticks(slow)==100 && ticks(second)==50,"Cross-origin sum changed");
        return new Pair(p,regular,blast,slow,second,merged);
    }

    private static void restore(GameTestHelper h,Pair pair,ItemStack warm,ItemStack hold) {
        put(h,pair.slow,warm);
        put(h,pair.slow,pair.slowEnd);
        put(h,pair.fast,pair.fastStart);
        put(h,pair.fast,hold);
        for (var machine:new Focus[]{pair.slow,pair.fast}) {
            h.assertTrue(control(machine).abovethememe$schedule()==null && control(machine).abovethememe$missing()==0,
                    "Original ancestry did not come home");
        }
    }

    @GameTest(template="arena",batch="cooking_time",timeoutTicks=90)
    public static void chickenKeepsTheSeamThroughReload(GameTestHelper h) {
        ready(h,()->{
            var pair=mixed(h);
            var level=h.getLevel();
            var pos=pair.slow.pos().south(2);
            var hen=EntityType.CHICKEN.create(level);
            hen.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
            hen.setNoAi(true);
            hen.setNoGravity(true);
            hen.eggTime=7200;
            put(h,ConceptRules.entity(pair.player,hen),pair.mix);
            for (int i=0;i<37;i++) hen.aiStep();
            var loaded=EntityType.CHICKEN.create(level);
            loaded.load(hen.saveWithoutId(new CompoundTag()));
            for (int i=37;i<149;i++) loaded.aiStep();
            var area=new AABB(pos).inflate(2);
            h.assertTrue(loaded.eggTime==1 && level.getEntitiesOfClass(ItemEntity.class,area).isEmpty(),"Early egg");
            loaded.aiStep();
            var eggs=level.getEntitiesOfClass(ItemEntity.class,area,ActionRouteGameTest::laidEgg);
            h.assertTrue(loaded.eggTime==150 && eggs.size()==1 && eggs.get(0).getItem().getCount()==1,"Wrong egg/batch");
            var carried=take(h,ConceptRules.entity(pair.player,loaded),"",150);
            h.assertTrue(loaded.eggTime==7200,"Original bird countdown missing");
            var warm=take(h,held(pair.player,carried),"/1",100);
            h.assertTrue(ticks(carried)==50,"Equal split destroyed foreign half");
            restore(h,pair,warm,carried);
            System.out.println("COOK_CHICKEN_OK 200+100=100+50+150 reload@37 eggs@149=0 @150=1 repeat=150 restored=7200");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="cooking_time",timeoutTicks=90)
    public static void actualBlastFurnaceUsesBothOriginsAndReturnsToNative(GameTestHelper h) {
        var pair=mixed(h);
        var f=pair.fast;
        var oven=oven(f);
        var timer=control(f).abovethememe$timer();
        put(h,f,pair.mix);
        oven.setItem(0,new ItemStack(Items.RAW_IRON,3));
        oven.setItem(1,new ItemStack(Items.COAL,2));
        cook(f,93);
        h.assertTrue(timer.get(2)==93 && timer.get(3)==150,"Wrong progress or denominator");
        int heat=timer.get(0);
        reload(oven);
        cook(f,56);
        h.assertTrue(oven.getItem(2).isEmpty() && timer.get(2)==149 && timer.get(0)==heat-56,"Reload skipped time");
        cook(f,1);
        h.assertTrue(oven.getItem(2).is(Items.IRON_INGOT) && oven.getItem(2).getCount()==1
                && oven.getItem(0).getCount()==2 && oven.getItem(1).getCount()==1,"Wrong mixed cost");
        cook(f,110);
        int paid=timer.get(0);
        var warm=take(h,f,"/1",100);
        h.assertTrue(control(f).abovethememe$schedule().ticks()==50,"Other stage disappeared");
        var hold=take(h,f,"/2",50);
        restore(h,pair,warm,hold);
        h.assertTrue(timer.get(2)==99 && timer.get(3)==100 && timer.get(0)==paid,"Overdue batch stuck or heat refunded");
        cook(f,1);
        cook(f,99);
        h.assertTrue(oven.getItem(2).getCount()==2,"Native cycle did not resume");
        cook(f,1);
        h.assertTrue(oven.getItem(2).getCount()==3 && oven.getItem(0).isEmpty()
                && oven.getItem(1).getCount()==1 && timer.get(0)==paid-101,"Lost material after repair");
        System.out.println("COOK_MACHINE_OK 100+50=150 reload@93 first@150 native=100 raw=3->0 ingots=0->3 coal=2->1 heat="+paid+"->"+timer.get(0));
        h.succeed();
    }

    @GameTest(template="arena",batch="cooking_time",timeoutTicks=90)
    public static void deepOddClockAndLegacyPaper(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(4,3,4));
        var p=player(h,pos.south());
        var f=ConceptRules.block(p,pos);
        h.getLevel().setBlockAndUpdate(pos,Blocks.FURNACE.defaultBlockState());
        oven(f).setItem(0,new ItemStack(Items.RAW_IRON));
        control(f).abovethememe$timer().set(3,201);
        var current=take(h,f,"",201);
        var others=new ArrayList<ItemStack>();
        String path="";
        int sum=0;
        while (ticks(current)>1) {
            int expected=(ticks(current)+1)/2;
            path+="/1";
            var front=take(h,held(p,current),path,expected);
            others.add(current);
            sum+=ticks(current);
            current=roundTrip(front);
        }
        h.assertTrue(ticks(current)==1 && sum==200 && RULE.cut(held(p,current),"time"+path+"/1").isEmpty(),"Split last tick");
        for (int i=others.size()-1;i>=0;i--) put(h,held(p,current),others.get(i));
        h.assertTrue(ticks(current)==201 && ConceptRules.key(current).equals("part:time"),"Deep reassembly drifted");
        put(h,f,current);
        h.assertTrue(control(f).abovethememe$schedule()==null,"Native path not restored");
        var older=ConceptRules.paper("part:time/2","旧保温","旧纸");
        ConceptRules.write(older).putInt(TICKS,50);
        var front=take(h,held(p,older),"/2/1",25);
        put(h,held(p,older),front);
        h.assertTrue(ticks(older)==50 && ConceptRules.key(older).equals("part:time/2"),"Lost legacy half");
        System.out.println("COOK_DEEP_OK 201=1+200 depth="+others.size()+" rejoined=201 legacy=25+25");
        h.succeed();
    }

    @GameTest(template="arena",batch="cooking_time",timeoutTicks=90)
    public static void nestedCrossSourcePaperAndMachineCore(GameTestHelper h) {
        var pair=mixed(h);
        var p=pair.player;
        var left=take(h,held(p,pair.mix),"/1",100);
        var regular=take(h,held(p,left),"/1/1",50);
        var fast=take(h,held(p,pair.fastStart),"/1/1",25);
        var rejected=fast.copy();
        h.assertTrue(!ConceptRules.apply(held(p,regular),rejected) && ticks(rejected)==25,"Overlapping halves accepted");
        put(h,held(p,left),fast);
        put(h,held(p,pair.mix),left);
        h.assertTrue(ticks(pair.mix)==125,"Wrong nested total");
        put(h,pair.slow,pair.mix);
        var oven=oven(pair.slow);
        oven.setItem(0,new ItemStack(Items.RAW_IRON,3));
        oven.setItem(1,new ItemStack(Items.COAL,2));
        cook(pair.slow,31);
        h.assertTrue(BlockMechanicManager.severBlockTrait(h.getLevel(),pair.slow.pos(),BlockMechanicManager.BLOCK_UI,"ui_graft",p),
                "Unable to take edited furnace");
        var core=roundTrip(p.getInventory().removeItemNoUpdate(1));
        var source=held(p,core);
        h.assertTrue(oven.isEmpty(),"Core left copies behind");
        var original=ConceptRules.data(core).getCompound(TAG_UI_BE_NBT).copy();
        var sheet=take(h,source,"",125);
        var half=take(h,held(p,sheet),"/1",75);
        var quarter=take(h,held(p,half),"/1/1",25);
        h.assertTrue(ticks(half)==50 && ticks(sheet)==50,"Quarter lost");
        put(h,held(p,half),quarter);
        put(h,held(p,sheet),half);
        put(h,source,sheet);
        h.assertTrue(ConceptRules.data(core).getCompound(TAG_UI_BE_NBT).equals(original),"Core inventory, progress or ancestry changed");
        BlockMechanicManager.clearBlockMask(h.getLevel(),pair.slow.pos());
        System.out.println("COOK_CORE_OK (25+50)+50=125 split=25,50,50 other=50,25,100 reload@31 core=exact");
        h.succeed();
    }

    @GameTest(template="arena",batch="cooking_time",timeoutTicks=90)
    public static void mixedClockSurvivesHarvest(GameTestHelper h) {
        ready(h,()->{
            var pair=mixed(h);
            var f=pair.slow;
            var p=pair.player;
            var pos=f.pos();
            put(h,f,pair.mix);
            p.setItemInHand(MAIN_HAND,new ItemStack(Items.DIAMOND_PICKAXE));
            h.assertTrue(p.gameMode.destroyBlock(pos),"Mining failed");
            var drop=h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(1),
                    e->e.getItem().is(Items.FURNACE)).stream().findFirst().orElseThrow();
            var carried=roundTrip(drop.getItem());
            drop.discard();
            h.getLevel().setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
            p.setItemInHand(MAIN_HAND,carried);
            var hit=new BlockHitResult(Vec3.atBottomCenterOf(pos),Direction.UP,pos.below(),false);
            h.assertTrue(carried.useOn(new UseOnContext(p,MAIN_HAND,hit)).consumesAction() && carried.isEmpty(),"Place failed");
            var recovered=take(h,f,"",150);
            var warm=take(h,held(p,recovered),"/1",100);
            restore(h,pair,warm,recovered);
            System.out.println("COOK_DROP_OK mined placed=150 returned=200,100");
            h.succeed();
        });
    }
}

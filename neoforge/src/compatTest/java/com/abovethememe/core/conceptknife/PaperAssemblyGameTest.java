package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class PaperAssemblyGameTest {

    private static final String SPREAD="fluid_flow_fire", BLUE="item_power:minecraft:blue_dye";
    private static ItemStack take(ServerPlayer p,String key) {
        var inv=p.getInventory();
        for (int i=0;i<inv.getContainerSize();i++)
            if (key.equals(ConceptRules.key(inv.getItem(i)))) return inv.removeItemNoUpdate(i);
        throw new AssertionError("Missing "+key);
    }
    private static ItemStack source(GameTestHelper h,ServerPlayer p,BlockPos at,String key) {
        var level=h.getLevel();
        var block=switch(key) { case "ice" -> Blocks.ICE; case SPREAD -> Blocks.FIRE; default -> Blocks.TNT; };
        level.setBlock(at.below(),Blocks.NETHERRACK.defaultBlockState(),2);
        level.setBlock(at,block.defaultBlockState(),2);
        var row=BlockMechanicManager.collectBlockEntries(level,at).stream()
                .filter(r->key.equals(r.keyId()) && !r.severed()).findFirst().orElseThrow();
        h.assertTrue(BlockMechanicManager.severBlockTrait(level,at,row.traitBit(),key,p),"No "+key);
        return take(p,key);
    }
    private static ItemStack dye(ServerPlayer p) {
        var item=new ItemStack(Items.BLUE_DYE);
        var row=ItemMechanicInspector.collectItemEntries(item).stream().filter(r->BLUE.equals(r.keyId())).findFirst().orElseThrow();
        return ItemMechanicInspector.severItemTrait(p,item,row.kind(),row.traitBit(),BLUE);
    }
    private static ItemStack join(GameTestHelper h,ServerPlayer p,ItemStack base,ItemStack next) {
        var slot=new Slot(p.getInventory(),8,0,0);
        slot.set(base);
        h.assertTrue(next.getItem().overrideStackedOnOther(next,slot,ClickAction.SECONDARY,p)
                && next.isEmpty() && ActionRoutes.routed(slot.getItem()),"Paper click failed");
        return p.getInventory().removeItemNoUpdate(8);
    }
    private static ItemStack part(GameTestHelper h,Focus f,int index) {
        var row=ConceptRules.entries(f).stream().filter(r->r.keyId().startsWith("assembly:") && r.keyId().endsWith("/"+index))
                .findFirst().orElseThrow();
        var cut=new PaperAssembly();
        var key=row.keyId().substring(cut.prefix().length());
        var result=cut.cut(f,key);
        h.assertTrue(!result.isEmpty() && cut.cut(f,key).isEmpty(),"Repeated component cut");
        return result;
    }
    private static void water(GameTestHelper h,BlockPos at) {
        h.getLevel().setBlock(at.below(),Blocks.WHITE_WOOL.defaultBlockState(),2);
        h.getLevel().setBlock(at,Blocks.WATER.defaultBlockState(),2);
    }
    private static void flush(GameTestHelper h) {
        for (int i=0;i<10;i++) ActionSites.flush(h.getLevel());
    }

    @GameTest(template="arena",batch="paper_egg",timeoutTicks=100)
    public static void composeLayReCutAndDye(GameTestHelper h) {
        ready(h,()->{
            var level=h.getLevel();
            var start=h.absolutePos(new BlockPos(4,4,5));
            var p=player(h,start.north(2));
            var flow=source(h,p,start.west(2),SPREAD);
            var cold=source(h,p,start.east(2),"ice");
            var original=ConceptRules.snapshot(flow);
            var combined=join(h,p,cold,flow);
            var hen=h.spawn(EntityType.CHICKEN,h.relativePos(start.above()));
            hen.setNoAi(true);
            var view=ConceptRules.entity(p,hen);
            var stale=combined.copy();
            p.setItemInHand(InteractionHand.MAIN_HAND,combined);
            combined.getItem().interactLivingEntity(combined,p,hen,InteractionHand.MAIN_HAND);
            h.assertTrue(combined.isEmpty() && !ConceptRules.apply(held(p,new ItemStack(Items.BOOK)),stale),"Transfer replay");
            var id=ActionRoutes.ticket(view);
            var snapshot=ActionRoutes.book(level).write(new CompoundTag());
            var copy=new ActionBook(()->{});
            copy.read(snapshot);
            h.assertTrue(PaperAssembly.parts(copy.get(id,ActionBook.LIVING)).size()==2,"Lost part on reload");
            water(h,start);
            water(h,start.south());
            lay(h,hen,start.above());
            flush(h);
            h.assertTrue(level.getBlockState(start.south()).is(Blocks.FROSTED_ICE),"No frost from egg");
            var spread=part(h,view,1);
            h.assertTrue(original.equals(ConceptRules.data(spread)),"Lost origin");
            water(h,start);
            water(h,start.south());
            lay(h,hen,start.above());
            flush(h);
            h.assertTrue(level.getBlockState(start).is(Blocks.FROSTED_ICE)
                    && level.getBlockState(start.south()).is(Blocks.WATER),"Missing point-only action");
            var ice=part(h,view,0);
            h.assertTrue(ConceptRules.key(ice).equals("ice") && ActionRoutes.ticket(view)==null,"Left a cast behind");
            p.setItemInHand(InteractionHand.OFF_HAND,spread);
            var blue=dye(p);
            p.setItemInHand(InteractionHand.MAIN_HAND,blue);
            blue.use(level,p,InteractionHand.MAIN_HAND);
            h.assertTrue(blue.isEmpty() && ActionRoutes.routed(spread),"Two-hand join failed");
            p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
            var both=join(h,p,spread,ice);
            var old=both.copy();
            var restored=part(h,held(p,both),2);
            h.assertTrue("ice".equals(ConceptRules.key(restored)) && !ConceptRules.apply(held(p,new ItemStack(Items.STICK)),old),
                    "Old assembly still valid");
            attach(h,view,both);
            water(h,start);
            lay(h,hen,start.above());
            flush(h);
            h.assertTrue(level.getBlockState(start.south().below()).is(Blocks.BLUE_WOOL)
                    && level.getBlockState(start).is(Blocks.WATER),"Missing dye after replacing payload");
            System.out.println("ASSEMBLY_EGG_OK slot+hands layers=3 reload=true relay=ice>point>dye stale=blocked");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="paper_cast",timeoutTicks=100)
    public static void healingBurstAndApple(GameTestHelper h) {
        ready(h,()->{
            var level=h.getLevel();
            var start=h.absolutePos(new BlockPos(3,4,3));
            var p=player(h,start);
            var tnt=source(h,p,start.west(),"block_explosive");
            var heal=JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.tryParse("minecraft:instant_health"),0,1,"test");
            var roll=join(h,p,tnt,heal);
            var cow=h.spawnWithNoFreeWill(EntityType.COW,5,4,3);
            var far=h.spawnWithNoFreeWill(EntityType.COW,9,4,3);
            cow.setHealth(2);
            far.setHealth(2);
            var serving=split(h,p,roll);
            h.assertTrue(cow.getHealth()==2,"Triggered on graft");
            finish(p,serving);
            h.assertTrue(cow.getHealth()==6 && far.getHealth()==2 && ActionRoutes.ticket(ConceptRules.self(p))!=null,
                    "Burst applied wrong effect, radius or ownership "+cow.getHealth()+"/"+far.getHealth());
            var sheet=cut(h,ConceptRules.self(p));
            var menu=held(p,sheet);
            edit(h,menu,ActionSettings.RESTORE);
            h.assertTrue("block_explosive".equals(ConceptRules.key(sheet))
                    && p.getInventory().items.stream().anyMatch(s->ConceptRules.data(s)!=null
                    && "minecraft:instant_health".equals(ConceptRules.data(s).getString(JsonTraitPaperItem.TAG_EFFECT_ID))),
                    "Missing original after unpack");
            System.out.println("ASSEMBLY_HEAL_OK apple=1 near=2>6 far=2>2 inherit+unpack=ok");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="paper_lightning",timeoutTicks=100)
    public static void channelingFollowsHost(GameTestHelper h) {
        ready(h,()->{
            var start=h.absolutePos(new BlockPos(4,4,5));
            var p=player(h,start.east());
            var hen=h.spawn(EntityType.CHICKEN,h.relativePos(start));
            var paper=JsonTraitPaperItem.createItemEnchantPaper("minecraft:channeling",1,"trident");
            p.setItemInHand(InteractionHand.MAIN_HAND,paper);
            paper.getItem().interactLivingEntity(paper,p,hen,InteractionHand.MAIN_HAND);
            h.assertTrue(paper.isEmpty(),"Did not accept channeling");
            lay(h,hen,start);
            var box=hen.getBoundingBox().inflate(2);
            var bolts=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.LightningBolt.class,box);
            h.assertTrue(bolts.size()==1,"Expected real bolt on egg");
            var returned=part(h,ConceptRules.entity(p,hen),0);
            h.assertTrue("minecraft:channeling".equals(ConceptRules.data(returned).getString(JsonTraitPaperItem.TAG_ITEM_ENCH_ID)),
                    "Lost enchantment");
            System.out.println("ASSEMBLY_STORM_OK egg=1 bolt=1 returned=channeling");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="paper_chain",timeoutTicks=100)
    public static void oneCapturedDeathThroughButton(GameTestHelper h) {
        ready(h,()->{
            var level=h.getLevel();
            var at=h.absolutePos(new BlockPos(3,4,3));
            var p=player(h,at.west());
            var donor=h.spawnWithNoFreeWill(EntityType.PIG,3,4,10);
            var death=new ProcessCuts().cut(ConceptRules.entity(p,donor),"death");
            var flow=source(h,p,at.west(2),SPREAD);
            h.assertTrue(!PaperAssembly.join(p,flow,death) && !flow.isEmpty() && !death.isEmpty(),"Premature death");
            donor.hurt(p.damageSources().playerAttack(p),100);
            h.assertTrue(donor.isAlive() && donor.getHealth()==1,"Missing held death");
            var paper=join(h,p,flow,death);
            var state=Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE,AttachFace.FLOOR);
            level.setBlock(at.below(),Blocks.STONE.defaultBlockState(),2);
            level.setBlock(at,state,2);
            var button=ConceptRules.block(p,at).on(Direction.EAST);
            attach(h,button,paper);
            var first=h.spawnWithNoFreeWill(EntityType.COW,5,4,3);
            var next=h.spawnWithNoFreeWill(EntityType.COW,7,4,3);
            ((ButtonBlock)Blocks.STONE_BUTTON).press(state,level,at,p);
            flush(h);
            h.assertTrue(!first.isAlive() && !next.isAlive() && donor.isAlive(),"Chain or gap failed");
            var third=h.spawnWithNoFreeWill(EntityType.COW,5,4,3);
            level.setBlock(at,state,2);
            ((ButtonBlock)Blocks.STONE_BUTTON).press(state,level,at,p);
            flush(h);
            h.assertTrue(third.isAlive() && SPREAD.equals(ConceptRules.key(part(h,button,0))),"Death was copied");
            System.out.println("ASSEMBLY_DEATH_OK held=1 chain=2 gap=1 second=0 returned=spread");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="assembly_link",timeoutTicks=100)
    public static void existingDoorConnectionAndSupply(GameTestHelper h) {
        ready(h,()->{
            var level=h.getLevel();
            var base=h.absolutePos(new BlockPos(4,4,3));
            var exit=base.south().below();
            var yard=base.east(4);
            level.setBlock(base.below(),Blocks.STONE.defaultBlockState(),2);
            door(h,base);
            var p=player(h,base.east());
            var frame=ConceptRules.block(p,base).on(Direction.SOUTH);
            var assembly=join(h,p,source(h,p,base.north(),SPREAD),source(h,p,base.west(),"ice"));
            attach(h,frame,assembly);
            var cell=PowerLinksGameTest.cube()==null ? null : PowerLinksGameTest.device(h,ConceptRules.block(p,base.east(2)),60);
            if (cell!=null) attach(h,cell.output(),PowerLinksGameTest.power(h,frame,ActionRoutes.ticket(frame)));
            var hen=h.spawn(EntityType.CHICKEN,h.relativePos(yard));
            var trigger=ConceptRules.entity(p,hen);
            attach(h,trigger,connection(h,frame));
            water(h,exit);
            water(h,exit.south());
            openClose(h,base);
            flush(h);
            h.assertTrue(level.getBlockState(exit).is(Blocks.WATER),"Detached door still fired");
            lay(h,hen,yard);
            flush(h);
            h.assertTrue(level.getBlockState(exit.south()).is(Blocks.FROSTED_ICE),"Did not use remote origin");
            if (cell!=null) h.assertTrue(cell.stored()==40,"Shared energy debit");
            attach(h,frame,connection(h,trigger));
            water(h,exit);
            openClose(h,base);
            flush(h);
            h.assertTrue(level.getBlockState(exit).is(Blocks.FROSTED_ICE),"Door did not resume");
            if (cell!=null) h.assertTrue(cell.stored()==20,"Old credit returned");
            var settings=new ActionSettings(0).with(ActionSettings.LIVING,1).with(ActionSettings.CUSTODY,ActionSettings.PARASITE);
            var code=new RoutePattern("mix",settings.bits()).code();
            h.assertTrue(RoutePattern.parse(code).bits()==settings.bits() && RoutePattern.parse(code+"/door")==null
                    && RoutePattern.parse("ATM1/mix/256")==null,"Pattern must only carry valid choices");
            System.out.println("ASSEMBLY_LINK_OK open=quiet egg=outside reconnect=door FE="+(cell==null?"absent":"60>40>20")+" pattern="+code);
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="path_plan",timeoutTicks=100)
    public static void wetForkLoopGapAndSingle(GameTestHelper h) {
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(4,4,4));
        for (var p:new BlockPos[]{at,at.east(),at.east().south(),at.south(),at.west(),at.west(3)}) water(h,p);
        level.setBlock(at.west(2),Blocks.STONE.defaultBlockState(),2);
        for (boolean cold:new boolean[]{true,false}) {
            var wave=new WetPath(at,true,cold,cold ? null : DyeColor.BLUE,false);
            for (int i=0;i<10 && wave.more();i++) wave.advance(level);
            h.assertTrue(!wave.more() && wave.count()==5,"Expected five distinct wet cells, got "+wave.count());
            var end=at.west(3);
            h.assertTrue(level.getBlockState(end).is(Blocks.WATER) && level.getBlockState(end.below()).is(Blocks.WHITE_WOOL),
                    "Crossed dry gap");
            if (cold) {
                h.assertTrue(level.getBlockState(at.east().south()).is(Blocks.FROSTED_ICE),"Missing ice on branch");
                for (var p:new BlockPos[]{at,at.east(),at.east().south(),at.south(),at.west()}) water(h,p);
            } else h.assertTrue(level.getBlockState(at.east().south().below()).is(Blocks.BLUE_WOOL),"Missing dye on branch");
        }
        water(h,at.west(2));
        var both=new WetPath(at,true,true,DyeColor.BLUE,true);
        while (both.more()) both.advance(level);
        h.assertTrue(both.count()==7 && level.getBlockState(at.west(3)).is(Blocks.FROSTED_ICE)
                && level.getBlockState(at.west(3).below()).is(Blocks.BLUE_WOOL),"Reconnected road failed");
        water(h,at);
        water(h,at.south());
        var point=new WetPath(at,false,true,DyeColor.BLUE,false);
        point.advance(level);
        h.assertTrue(!point.more() && point.count()==1 && level.getBlockState(at.below()).is(Blocks.BLUE_WOOL)
                && level.getBlockState(at.south()).is(Blocks.WATER)
                && level.getBlockState(at.south().below()).is(Blocks.WHITE_WOOL),"Detached spread leaked");
        var id=net.minecraft.resources.ResourceLocation.tryParse("iceandfire:dread_stone_stairs");
        var stairs=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
        if (stairs!=null) {
            var logged=net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED;
            var middle=at.south(4);
            for (var p:new BlockPos[]{middle.west(),middle,middle.east()}) water(h,p);
            level.setBlock(middle,stairs.defaultBlockState().setValue(logged,true),2);
            var freeze=new WetPath(middle.west(),true,true,null,false);
            while (freeze.more()) freeze.advance(level);
            h.assertTrue(freeze.count()==3 && level.getBlockState(middle.east()).is(Blocks.FROSTED_ICE)
                    && level.getBlockState(middle).is(stairs),"Did not preserve wet modded stairs");
            var color=new WetPath(middle.west(),true,false,DyeColor.BLUE,false);
            while (color.more()) color.advance(level);
            h.assertTrue(color.count()==3 && level.getBlockState(middle.east().below()).is(Blocks.BLUE_WOOL)
                    && level.getBlockState(middle).getValue(logged),"Modded wet bridge failed to relay dye");
            level.setBlock(middle,stairs.defaultBlockState().setValue(logged,false),2);
            var stop=new WetPath(middle.west(),true,true,null,false);
            while (stop.more()) stop.advance(level);
            h.assertTrue(stop.count()==1,"Dry modded surface conducted");
            System.out.println("PATH_MATERIAL_OK "+id+" freeze=3 dye=3 dry=1 intact=true");
        }
        System.out.println("PATH_FORK_OK loop=5 dry=blocked rewet=7 point=1 orders=both");
        h.succeed();
    }

}

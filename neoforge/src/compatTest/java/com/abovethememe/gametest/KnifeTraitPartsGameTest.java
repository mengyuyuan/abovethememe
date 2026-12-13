package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.TraitParts;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static com.abovethememe.item.JsonTraitPaperItem.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeTraitPartsGameTest {
    private static final TraitParts LAYER = new TraitParts();

    private record Site(ServerLevel level, BlockPos pos, ServerPlayer player, AbstractFurnaceBlockEntity oven) {
        Focus block() { return ConceptRules.block(player,pos); }
        Focus paper(ItemStack stack) { return ConceptRules.item(player,MODE_OFFHAND_ITEM,stack); }
        void tick(int n) {
            for (int i=0; i<n; i++)
                AbstractFurnaceBlockEntity.serverTick(level,pos,oven.getBlockState(),oven);
        }
        boolean lit() { return level.getBlockState(pos).getValue(BlockStateProperties.LIT); }
    }

    private static Site site(GameTestHelper h, Block type) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5,4,5));
        var p = FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"PartsQA"));
        p.setGameMode(GameType.SURVIVAL);
        p.getAbilities().mayBuild = true;
        p.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+1.5,0,0);
        p.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        level.setBlockAndUpdate(pos,type.defaultBlockState());
        return new Site(level,pos,p,(AbstractFurnaceBlockEntity)level.getBlockEntity(pos));
    }

    private static ItemStack take(GameTestHelper h, Focus f, String id) {
        h.assertTrue(ConceptRules.entries(f).stream().anyMatch(r -> r.kind()==KIND_RULE && r.keyId().equals("part:"+id)),
                "Missing part in dissection " + id);
        var paper = LAYER.cut(f,id);
        h.assertTrue(ConceptRules.key(paper).equals("part:"+id) && paper.getCount()==1
                && !StackData.getTag(paper).contains(TAG_UI_BE_NBT) && LAYER.cut(f,id).isEmpty(), "Stale or duplicate extraction " + id);
        return paper;
    }

    private static ItemStack machinePaper(GameTestHelper h, Site s) {
        h.assertTrue(BlockMechanicManager.severBlockTrait(s.level,s.pos,BlockMechanicManager.BLOCK_UI,"ui_graft",s.player),
                "Unable to sever real machine");
        var machine = s.player.getInventory().removeItemNoUpdate(1);
        h.assertTrue(StackData.hasTag(machine) && StackData.getTag(machine).getBoolean(TAG_UI_HAS_BE) && s.oven.isEmpty(),
                "Inventory wasn't moved to the UI paper");
        return machine;
    }

    @GameTest(template="arena",batch="trait_parts",timeoutTicks=80)
    public static void disassembleAndRejoinAllSixPairsOnActualMachinePaper(GameTestHelper h) {
        Site s = site(h,Blocks.FURNACE);
        s.oven.setItem(0,new ItemStack(Items.RAW_IRON,3));
        s.oven.setItem(1,new ItemStack(Items.COAL,2));
        var machine = machinePaper(h,s);
        var original = StackData.getTag(machine).getCompound(TAG_UI_BE_NBT).copy();
        var focus = s.paper(machine);
        for (String key : new String[]{"fuel","time","input","output","xp","display"}) {
            var part = take(h,focus,key);
            var primary = take(h,s.paper(part),key+"/1");
            h.assertTrue(ConceptRules.key(part).equals("part:"+key+"/2")
                    && LAYER.cut(s.paper(part),key+"/2").isEmpty(), "Parent retained a duplicate child " + key);
            var duplicate = primary.copy();
            h.assertTrue(!ConceptRules.apply(s.paper(primary),duplicate) && !duplicate.isEmpty(),
                    "Identical children merged or consumed");
            h.assertTrue(ConceptRules.apply(s.paper(part),primary) && primary.isEmpty()
                    && ConceptRules.key(part).equals("part:"+key),"Could not reconstruct parent " + key);
            h.assertTrue(ConceptRules.apply(focus,part) && part.isEmpty() && !ConceptRules.apply(focus,duplicate)
                    && !duplicate.isEmpty() && original.equals(StackData.getTag(machine).getCompound(TAG_UI_BE_NBT)),
                    "Machine failed to round trip " + key);
        }
        var bad = machine.copy();
        StackData.getOrCreateTag(bad).putBoolean(TAG_UI_REMOTE_LINK,true);
        h.assertTrue(LAYER.cut(s.paper(bad),"fuel").isEmpty() && LAYER.cut(s.paper(machine.copyWithCount(2)),"fuel").isEmpty(),
                "Remote or stacked machine yielded a duplicate rule");
        BlockMechanicManager.clearBlockMask(s.level,s.pos);
        h.succeed();
    }

    @GameTest(template="arena",batch="trait_parts",timeoutTicks=80)
    public static void offhandPacketFuelFreeMountAndRestoration(GameTestHelper h) {
        CarrierArena.whenTracking(h,() -> {
            Site s = site(h,Blocks.FURNACE);
            s.oven.setItem(0,new ItemStack(Items.RAW_IRON,2));
            var save = s.oven.saveWithFullMetadata(com.abovethememe.port.Port.registries());
            save.putShort("CookTime",(short)198);
            save.putShort("CookTimeTotal",(short)200);
            s.oven.loadWithComponents(save,com.abovethememe.port.Port.registries());
            var paper = machinePaper(h,s);
            s.player.setItemInHand(OFF_HAND,paper);
            var cut = new SeverTraitRequestPacket(MODE_OFFHAND_ITEM,-1,BlockPos.ZERO,KIND_RULE,0,"part:fuel",0);
            ConceptKnifeDispatcher.handleTraitSeverRequest(s.player,cut);
            ConceptKnifeDispatcher.handleTraitSeverRequest(s.player,cut);
            var fuel = s.player.getInventory().removeItemNoUpdate(1);
            h.assertTrue(ConceptRules.key(fuel).equals("part:fuel") && s.player.getInventory().getItem(2).isEmpty(),
                    "Offhand request did not issue exactly one piece");
            var at = s.pos.east(2);
            s.level.setBlockAndUpdate(at,Blocks.BARREL.defaultBlockState());
            var barrel = (Container)s.level.getBlockEntity(at);
            barrel.setItem(0,new ItemStack(Items.EMERALD,4));
            s.player.setItemInHand(OFF_HAND,ItemStack.EMPTY);
            var reloaded = StackData.load(StackData.save(paper, new CompoundTag()));
            s.player.setItemInHand(MAIN_HAND,reloaded);
            s.player.setShiftKeyDown(true);
            var hit = new BlockHitResult(Vec3.atCenterOf(at),Direction.UP,at,false);
            h.assertTrue(reloaded.getItem().useOn(new UseOnContext(s.player,MAIN_HAND,hit)).consumesAction()
                    && reloaded.isEmpty(), "Installation didn't spend the edited sheet");
            s.player.setShiftKeyDown(false);
            h.runAfterDelay(6,() -> {
                var mounted = (AbstractFurnaceBlockEntity)BlockUiGraftManager.getVirtualBlockEntity(s.level,at);
                h.assertTrue(mounted.getItem(2).is(Items.IRON_INGOT) && mounted.getItem(2).getCount()==1
                        && mounted.getItem(0).getCount()==1 && mounted.getItem(1).isEmpty()
                        && s.level.getBlockEntity(at)==barrel && barrel.getItem(0).getCount()==4,
                        "Mounted machine lost progress, used fuel or changed the barrel");
                var target = ConceptRules.block(s.player,at);
                h.assertTrue(ConceptRules.apply(target,fuel) && fuel.isEmpty() && !mounted.getBlockState().getValue(BlockStateProperties.LIT),
                        "Could not repair live mounted furnace");
                var rec = BlockUiGraftManager.getServerGraft(s.level,at);
                h.assertTrue(BlockUiGraftManager.recoverMachine(s.level,at,"machine:"+rec.mountId,s.player),
                        "Could not recover repaired machine");
                var back = s.player.getInventory().removeItemNoUpdate(0);
                h.assertTrue(!take(h,s.paper(back),"fuel").isEmpty() && s.level.getBlockEntity(at)==barrel,
                        "Recovered machine lost a repaired component");
                BlockMechanicManager.clearBlockMask(s.level,s.pos);
                h.succeed();
            });
        });
    }

    @GameTest(template="arena",batch="trait_parts",timeoutTicks=80)
    public static void physicalFuelCycleXpAndOutputGates(GameTestHelper h) {
        Site s = site(h,Blocks.FURNACE);
        s.oven.setItem(0,new ItemStack(Items.RAW_IRON,4));
        var fuel = take(h,s.block(),"fuel");
        s.tick(199);
        h.assertTrue(s.lit() && s.oven.getItem(2).isEmpty() && s.oven.getItem(1).isEmpty()
                && s.oven.saveWithId(com.abovethememe.port.Port.registries()).getShort("CookTime")==199, "Free heat skipped time or required fuel");
        var reload = s.oven.saveWithFullMetadata(com.abovethememe.port.Port.registries());
        s.oven.loadWithComponents(reload.copy(),com.abovethememe.port.Port.registries());
        s.tick(1);
        h.assertTrue(s.oven.getItem(2).is(Items.IRON_INGOT) && s.oven.getItem(0).getCount()==3, "Wrong completion tick");
        var ledger = s.oven.saveWithId(com.abovethememe.port.Port.registries()).getCompound("RecipesUsed");
        h.assertTrue(!ledger.isEmpty(),"No recipe credit");
        take(h,s.block(),"xp");
        take(h,s.block(),"time");
        var output = take(h,s.block(),"output");
        s.tick(3);
        h.assertTrue(s.oven.getItem(2).getCount()==1 && s.oven.getItem(0).getCount()==3,"Missing output destroyed inputs");
        h.assertTrue(ConceptRules.apply(s.block(),output),"Could not restore product generation");
        s.tick(1);
        h.assertTrue(s.oven.getItem(2).getCount()==2 && s.oven.getItem(0).getCount()==2
                && s.oven.saveWithId(com.abovethememe.port.Port.registries()).getCompound("RecipesUsed").equals(ledger),"Instant recipe duplicated items or XP");
        var display = take(h,s.block(),"display");
        s.oven.setItem(1,new ItemStack(Items.COAL,3));
        s.tick(1);
        h.assertTrue(!s.lit() && s.oven.getItem(2).getCount()==3 && s.oven.getItem(1).getCount()==3,
                "Silent furnace stopped or debited optional fuel");
        h.assertTrue(ConceptRules.apply(s.block(),fuel) && ConceptRules.apply(s.block(),display),"Failed to restore fuel/display");
        s.tick(1);
        h.assertTrue(s.lit() && s.oven.getItem(2).getCount()==4 && s.oven.getItem(1).getCount()==2,
                "Repaired furnace did not consume exactly one fuel");
        h.succeed();
    }

    @GameTest(template="arena",batch="trait_parts",timeoutTicks=80)
    public static void inputFamiliesPassThroughAndRejectUnsafeMerges(GameTestHelper h) {
        Site s = site(h,Blocks.SMOKER);
        take(h,s.block(),"fuel");
        take(h,s.block(),"time");
        s.oven.setItem(0,new ItemStack(Items.RAW_IRON));
        s.tick(1);
        h.assertTrue(s.oven.getItem(2).isEmpty(),"A smoker normally accepts raw iron");
        var input = take(h,s.block(),"input");
        var family = take(h,s.paper(input),"input/1");
        h.assertTrue(ConceptRules.apply(s.block(),input),"Could not restore recipe condition separately");
        s.tick(1);
        h.assertTrue(s.oven.getItem(2).is(Items.IRON_INGOT),"Borrowed smelting recipe not accepted");
        s.oven.setItem(0,new ItemStack(Items.DIAMOND,2));
        s.oven.setItem(2,ItemStack.EMPTY);
        s.tick(1);
        h.assertTrue(s.oven.getItem(2).isEmpty(),"Recipe condition did not return");
        take(h,s.block(),"input/2");
        h.assertTrue(ConceptRules.apply(s.block(),family),"Could not restore just the furnace type");
        var named = new ItemStack(Items.DIAMOND);
        StackData.setHoverName(named, net.minecraft.network.chat.Component.literal("QA"));
        s.oven.setItem(2,named);
        s.tick(1);
        h.assertTrue(s.oven.getItem(0).getCount()==2 && named.getCount()==1,"Replaced or merged incompatible NBT");
        s.oven.setItem(2,ItemStack.EMPTY);
        s.tick(1);
        h.assertTrue(s.oven.getItem(0).getCount()==1 && s.oven.getItem(2).is(Items.DIAMOND)
                && s.oven.getItem(2).getCount()==1,"Pass-through duplicated or deleted materials");
        h.succeed();
    }

    @GameTest(template="arena",batch="trait_parts",timeoutTicks=80)
    public static void actualHarvestKeepsMissingPartsWithoutMovingContentsTwice(GameTestHelper h) {
        CarrierArena.whenTracking(h,() -> {
            Site s = site(h,Blocks.BLAST_FURNACE);
            var fuel = take(h,s.block(),"fuel");
            take(h,s.block(),"time");
            s.oven.setItem(0,new ItemStack(Items.RAW_IRON,3));
            s.oven.setItem(1,new ItemStack(Items.COAL,2));
            s.player.setItemInHand(MAIN_HAND,new ItemStack(Items.DIAMOND_PICKAXE));
            h.assertTrue(s.player.gameMode.destroyBlock(s.pos) && s.level.isEmptyBlock(s.pos),"Harvest was denied");
            var drops = s.level.getEntitiesOfClass(ItemEntity.class,new AABB(s.pos).inflate(1),e -> !e.isRemoved());
            h.assertTrue(drops.stream().filter(e -> e.getItem().is(Items.RAW_IRON)).mapToInt(e -> e.getItem().getCount()).sum()==3
                            && drops.stream().filter(e -> e.getItem().is(Items.COAL)).mapToInt(e -> e.getItem().getCount()).sum()==2,
                    "Harvest did not release exactly one physical inventory");
            var drop = drops.stream().filter(e -> e.getItem().is(Items.BLAST_FURNACE)).findFirst().orElseThrow();
            var stack = StackData.load(StackData.save(drop.getItem(), new CompoundTag()));
            drops.forEach(ItemEntity::discard);
            s.level.setBlockAndUpdate(s.pos.below(),Blocks.STONE.defaultBlockState());
            s.player.setItemInHand(MAIN_HAND,stack);
            var hit = new BlockHitResult(Vec3.atBottomCenterOf(s.pos),Direction.UP,s.pos.below(),false);
            h.assertTrue(stack.useOn(new UseOnContext(s.player,MAIN_HAND,hit)).consumesAction()
                    && stack.isEmpty() && s.level.getBlockState(s.pos).is(Blocks.BLAST_FURNACE),"Furnace did not place");
            var placed = (AbstractFurnaceBlockEntity)s.level.getBlockEntity(s.pos);
            h.assertTrue(placed.isEmpty() && LAYER.cut(s.block(),"fuel").isEmpty() && LAYER.cut(s.block(),"time").isEmpty(),
                    "Placement recreated inventory or missing parts");
            placed.setItem(0,new ItemStack(Items.RAW_IRON));
            AbstractFurnaceBlockEntity.serverTick(s.level,s.pos,placed.getBlockState(),placed);
            h.assertTrue(placed.getItem(2).is(Items.IRON_INGOT) && !s.lit() && ConceptRules.apply(s.block(),fuel),
                    "Lost free cycle on placement or left the last cycle burning");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="trait_parts",timeoutTicks=80)
    public static void incompleteFuelAndOutputPartsRemainIndependent(GameTestHelper h) {
        Site s = site(h,Blocks.FURNACE);
        var fuel = take(h,s.block(),"fuel");
        var require = take(h,s.paper(fuel),"fuel/1");
        take(h,s.block(),"time");
        var output = take(h,s.block(),"output");
        var emptySlot = take(h,s.paper(output),"output/1");
        h.assertTrue(ConceptRules.apply(s.block(),require) && ConceptRules.apply(s.block(),emptySlot),
                "Independent half-install failed");
        s.oven.setItem(0,new ItemStack(Items.RAW_IRON,3));
        s.tick(1);
        h.assertTrue(s.oven.getItem(2).isEmpty(),"An ignition requirement no longer checked for fuel");
        s.oven.setItem(1,new ItemStack(Items.COAL,4));
        s.tick(3);
        h.assertTrue(s.oven.getItem(0).getCount()==2 && s.oven.getItem(1).getCount()==4
                && s.oven.getItem(2).getCount()==1 && !s.lit(),"Stacking or fuel debit was still attached");
        h.assertTrue(ConceptRules.apply(s.block(),output) && ConceptRules.apply(s.block(),fuel),"Half repair failed");
        s.tick(1);
        h.assertTrue(s.oven.getItem(2).getCount()==2 && s.oven.getItem(1).getCount()==3 && s.lit(),
                "Output stacking or native fuel logic failed to return");
        h.succeed();
    }

    @GameTest(template="arena",batch="trait_parts",timeoutTicks=80)
    public static void splitTimeActuallyDrivesChickenAcrossReload(GameTestHelper h) {
        CarrierArena.whenTracking(h,() -> {
            Site s = site(h,Blocks.FURNACE);
            var time = take(h,s.block(),"time");
            var warmup = take(h,s.paper(time),"time/1");
            var initial = EntityType.CHICKEN.create(s.level);
            var at = s.pos.west(2);
            initial.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
            initial.setNoAi(true);
            initial.setNoGravity(true);
            initial.eggTime = 7200;
            s.player.setItemInHand(MAIN_HAND,warmup);
            warmup.getItem().interactLivingEntity(warmup,s.player,initial,MAIN_HAND);
            h.assertTrue(warmup.isEmpty() && initial.eggTime==100
                    && !ConceptRules.apply(ConceptRules.entity(s.player,initial),time) && !time.isEmpty(),
                    "Egg cycle was not installed exactly once");
            for (int i=0;i<37;i++) initial.aiStep();
            var chicken = EntityType.CHICKEN.create(s.level);
            chicken.load(initial.saveWithoutId(new CompoundTag()));
            for (int i=37;i<99;i++) chicken.aiStep();
            h.assertTrue(chicken.eggTime==1 && eggs(s.level,at)==0,"Premature egg or save reset");
            chicken.aiStep();
            h.assertTrue(chicken.eggTime==100 && eggs(s.level,at)==1,"Actual chicken did not lay once and repeat");
            var recovered = take(h,ConceptRules.entity(s.player,chicken),"time/1");
            h.assertTrue(chicken.eggTime==7200 && ConceptRules.apply(s.paper(time),recovered)
                    && ConceptRules.key(time).equals("part:time"),"Lost prior cooldown or could not reunite the halves");
            h.assertTrue(ConceptRules.apply(ConceptRules.entity(s.player,chicken),time)
                    && chicken.eggTime==200,"Recombined period did not equal its two halves");
            var whole = take(h,ConceptRules.entity(s.player,chicken),"time");
            h.assertTrue(ConceptRules.apply(s.block(),whole) && whole.isEmpty() && chicken.eggTime==7200,
                    "Could not return the intact time from the chicken to the original furnace");
            h.succeed();
        });
    }

    private static int eggs(ServerLevel level, BlockPos pos) {
        return level.getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(2),
                e -> e.isAlive() && e.getItem().is(Items.EGG)).stream().mapToInt(e -> e.getItem().getCount()).sum();
    }
}

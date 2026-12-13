package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockSkillGrafts;
import com.abovethememe.core.conceptknife.BlockEssence;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.UUID;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;

/** Registration coverage and actual use are deliberately measured separately. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeBlockEssenceGameTest {
    private static ServerPlayer player(GameTestHelper h, BlockPos pos) {
        ServerPlayer player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "CarrierQA"));
        player.getAbilities().instabuild = false;
        player.getAbilities().mayBuild = true;
        player.getInventory().clearContent();
        player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        return player;
    }

    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos).add(0, .5, 0), Direction.UP, pos, false);
    }

    private static void install(GameTestHelper h, ServerPlayer p, BlockPos pos, ItemStack paper) {
        p.setShiftKeyDown(true);
        p.setItemInHand(InteractionHand.MAIN_HAND, paper);
        h.assertTrue(paper.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, hit(pos))).consumesAction()
                && paper.isEmpty() && hasGraftFlag(h.getLevel(), pos, GRAFT_ABILITY), "install " + pos);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    @GameTest(template = "arena", batch = "knife_block_essence", timeoutTicks = 100)
    public static void cutCactusAndReinstallAfterRecovery(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            var pos = h.absolutePos(new BlockPos(7, 2, 5));
            var from = pos.south(3);
            var user = player(h, pos.above().west(5));
            user.moveTo(user.getX(),user.getY(),user.getZ(),-90,9);
            user.setYHeadRot(-90);
            level.setBlockAndUpdate(from.below(),Blocks.SAND.defaultBlockState());
            level.setBlockAndUpdate(from,Blocks.CACTUS.defaultBlockState());
            level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
            var before = h.spawnWithNoFreeWill(EntityType.COW, 7,3,8);
            var after = h.spawnWithNoFreeWill(EntityType.COW, 7,3,5);
            try {
                level.getBlockState(from).entityInside(level,from,before);
                h.assertTrue(before.getHealth() == before.getMaxHealth()-1, "No control damage");
                var cut = collectBlockEntries(level, from).stream().filter(e -> e.traitBit() == BlockEssence.CONTACT)
                        .findFirst().orElseThrow();
                h.assertTrue(!cut.severed() && severBlockTrait(level,from,cut.traitBit(),cut.keyId(),user)
                        && !severBlockTrait(level,from,cut.traitBit(),cut.keyId(),user), "Source not cut once");
                level.getBlockState(from).entityInside(level,from,after);
                h.assertTrue(after.getHealth()==after.getMaxHealth() && level.getBlockState(from).is(Blocks.CACTUS),
                        "Severed source still damages or disappeared");
                before.discard();
                var sheet = user.getInventory().getItem(0);
                h.assertTrue(BlockEssence.source(StackData.getTag(sheet)).is(Blocks.CACTUS), "Lost source");
                install(h,user,pos,sheet);
                after.setPos(Vec3.atBottomCenterOf(pos.above()));
                BlockSkillGrafts.contact(new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(after));
                h.assertTrue(after.getHealth()==after.getMaxHealth()-1 && level.getBlockState(pos).is(Blocks.STONE),
                        "Stone did not inherit contact");
                var row = collectBlockEntries(level, pos).stream().filter(e -> e.traitBit()==BLOCK_RECOVER_ABILITY)
                        .findFirst().orElseThrow();
                h.assertTrue(severBlockTrait(level,pos,row.traitBit(),row.keyId(),user)
                        && !hasGraftFlag(level,pos,GRAFT_ABILITY), "Cannot recover from stone");
                var diamond = new ItemStack(Items.DIAMOND);
                h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(diamond,user.getInventory().getItem(0)), "Diamond rejected sheet");
                user.setItemInHand(InteractionHand.MAIN_HAND,StackData.load(StackData.save(diamond, new CompoundTag())));
                user.setShiftKeyDown(false);
                after.invulnerableTime=0;
                NativeMobMechanicEngine.castActiveSkill(user,false);
                h.assertTrue(after.getHealth()==after.getMaxHealth()-2 && user.getMainHandItem().is(Items.DIAMOND),
                        "Diamond failed to activate after recovery");
                AboveTheMemeMod.LOGGER.info("NATIVE_BLOCK_CYCLE cactus=1 cut=0 stone=1 diamond=1");
                h.succeed();
            } finally {
                before.discard();
                after.discard();
                user.getInventory().clearContent();
                clearBlockMask(level,from);
                level.removeBlock(from,false);
                level.removeBlock(from.below(),false);
                level.removeBlock(pos,false);
            }
        });
    }

    @GameTest(template = "arena", batch = "knife_block_essence", timeoutTicks = 80)
    public static void severMagmaBeforePlacing(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(4,3,4));
        var p = player(h,pos.north(2));
        level.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
        level.removeBlock(pos,false);
        var item = new ItemStack(Items.MAGMA_BLOCK);
        var row = ItemMechanicInspector.collectItemEntries(item).stream()
                .filter(e -> e.keyId().startsWith("native_block:contact:")).findFirst().orElseThrow();
        var paper = ItemMechanicInspector.severItemTrait(item,row.kind(),row.traitBit(),row.keyId());
        h.assertTrue(BlockEssence.source(StackData.getTag(paper)).is(Blocks.MAGMA_BLOCK)
                && ItemMechanicInspector.severItemTrait(item,row.kind(),row.traitBit(),row.keyId()).isEmpty(),
                "Magma item duplicated or dropped its behavior");
        var reloaded = StackData.load(StackData.save(item, new CompoundTag()));
        p.setItemInHand(InteractionHand.MAIN_HAND,reloaded);
        Port.post(NeoForge.EVENT_BUS, new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND,pos.below(),hit(pos.below())));
        h.assertTrue(reloaded.useOn(new UseOnContext(p,InteractionHand.MAIN_HAND,hit(pos.below()))).consumesAction()
                && reloaded.isEmpty() && level.getBlockState(pos).is(Blocks.MAGMA_BLOCK)
                && BlockEssence.severed(level,pos,BlockEssence.CONTACT), "Placing restored original magma");
        AboveTheMemeMod.LOGGER.info("NATIVE_BLOCK_ITEM magmaLostOnPlace=true noDuplicate=true");
        clearBlockMask(level,pos);
        level.removeBlock(pos,false);
        level.removeBlock(pos.below(),false);
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_block_essence_learn", timeoutTicks = 100)
    public static void playerThenMobThenItem(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            var pos = h.absolutePos(new BlockPos(7,3,5));
            var user = player(h,pos.west(5));
            user.moveTo(user.getX(),user.getY(),user.getZ(),-90,9);
            user.setYHeadRot(-90);
            var victim = h.spawnWithNoFreeWill(EntityType.COW,7,3,5);
            victim.setPos(Vec3.atBottomCenterOf(pos));
            var cactus = Blocks.CACTUS.defaultBlockState();
            var paper = BlockEssence.paper(cactus);
            user.setItemInHand(InteractionHand.MAIN_HAND,paper);
            h.assertTrue(paper.use(level,user,InteractionHand.MAIN_HAND).getResult().consumesAction() && paper.isEmpty(),
                    "Self teaching failed");
            var spec = NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).stream()
                    .filter(s -> s.startsWith(BlockEssence.LEARNED + "|")).findFirst().orElseThrow();
            var duplicate = BlockEssence.paper(cactus);
            user.setItemInHand(InteractionHand.MAIN_HAND,duplicate);
            duplicate.use(level,user,InteractionHand.MAIN_HAND);
            h.assertTrue(duplicate.getCount()==1, "Duplicate consumed");
            user.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            NativeMobMechanicEngine.castActiveSkill(user,false);
            h.assertTrue(victim.getHealth()==victim.getMaxHealth()-1,"Empty-handed player lost cactus");
            ConceptKnifeDispatcher.severBorrowedTrait(level,user,user,"active_skill:"+spec);
            var back = user.getMainHandItem();
            h.assertTrue(BlockEssence.source(StackData.getTag(back))==cactus
                    && !NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).contains(spec),
                    "Player did not return a native sheet");
            var host = h.spawnWithNoFreeWill(EntityType.ZOMBIE,3,3,5);
            host.setPos(Vec3.atBottomCenterOf(pos.west(4)));
            var lever = BlockEssence.paper(Blocks.LEVER.defaultBlockState());
            h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level,host,lever)==null,
                    "Non-player received redstone privileges");
            h.assertTrue(back.getItem().interactLivingEntity(back,user,host,InteractionHand.MAIN_HAND).consumesAction()
                    && back.isEmpty() && NativeMobMechanicEngine.collectAllAvailableActiveSkills(host).contains(spec),
                    "Zombie rejected native paper");
            victim.invulnerableTime=0;
            h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,host,victim,spec)
                    && victim.getHealth()==victim.getMaxHealth()-2,"Zombie did not apply the same callback");
            ConceptKnifeDispatcher.severBorrowedTrait(level,user,host,"active_skill:"+spec);
            var apple = new ItemStack(Items.APPLE);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(apple,user.getMainHandItem())
                    && BlockEssence.source(StackData.getTag(ConceptItemGrafting.ungraftAt(apple,0,"apple")))==cactus
                    && !NativeMobMechanicEngine.collectAllAvailableActiveSkills(host).contains(spec), "Native round trip failed");
            user.getInventory().clearContent();
            victim.discard();
            host.discard();
            AboveTheMemeMod.LOGGER.info("NATIVE_BLOCK_LEARN player=1 zombie=1 recovery=apple duplicateRejected=true");
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_block_essence_learn", timeoutTicks = 80)
    public static void learnedBlockKeepsDistinctProperties(GameTestHelper h) {
        var level = h.getLevel();
        var user = player(h,h.absolutePos(new BlockPos(4,3,4)));
        for (int key : new int[]{2,21}) {
            var state = Blocks.NOTE_BLOCK.defaultBlockState().setValue(net.minecraft.world.level.block.NoteBlock.NOTE,key);
            h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level,user,BlockEssence.paper(state))!=null,
                    "Second note was merged");
        }
        var skills = NativeMobMechanicEngine.collectAllAvailableActiveSkills(user);
        h.assertTrue(skills.size()==2, "Missing pitch");
        for (int i=0;i<2;i++) {
            ConceptKnifeDispatcher.severBorrowedTrait(level,user,user,"active_skill:"+skills.get(i));
            var state = BlockEssence.source(StackData.getTag(user.getMainHandItem()));
            h.assertTrue(state.is(Blocks.NOTE_BLOCK) && state.getValue(net.minecraft.world.level.block.NoteBlock.NOTE)==(i==0?2:21),
                    "Note changed after extraction");
            user.getInventory().clearContent();
        }
        h.assertTrue(NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).isEmpty(),"Notes not removed");
        AboveTheMemeMod.LOGGER.info("NATIVE_BLOCK_CHORD distinctPitches=2,21");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_independent_ambience", timeoutTicks = 100)
    public static void fireAndAmbienceCanTravelIndependently(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5,2,5));
        var barrel = pos.east(2);
        var user = player(h,pos.north(3));
        level.setBlockAndUpdate(pos,Blocks.CAMPFIRE.defaultBlockState());
        level.setBlockAndUpdate(barrel,Blocks.BARREL.defaultBlockState());
        var state = level.getBlockState(pos);
        try {
            for (int bit : new int[]{BlockEssence.AMBIENT,BlockEssence.CONTACT}) {
                var row = collectBlockEntries(level,pos).stream().filter(e -> e.traitBit()==bit).findFirst().orElseThrow();
                h.assertTrue(!row.severed() && severBlockTrait(level,pos,bit,row.keyId(),user)
                        && !severBlockTrait(level,pos,bit,row.keyId(),user), "Layer already cut or duplicated");
                var sheet = user.getMainHandItem();
                h.assertTrue(BlockEssence.family(StackData.getTag(sheet))==bit && BlockEssence.source(StackData.getTag(sheet))==state,
                        "Layer changed on paper");
                if (bit==BlockEssence.AMBIENT) {
                    h.assertTrue(!BlockEssence.severed(level,pos,BlockEssence.CONTACT), "Ambience removed contact");
                    var cow = h.spawnWithNoFreeWill(EntityType.COW,7,3,5);
                    state.entityInside(level,pos,cow);
                    h.assertTrue(cow.getHealth()<cow.getMaxHealth(), "Cutting visuals removed actual fire damage");
                    cow.discard();
                }
                install(h,user,barrel,sheet);
            }
            int[] visuals = BlockSkillGrafts.ambienceAt(level,barrel);
            h.assertTrue(visuals.length==1 && net.minecraft.world.level.block.Block.stateById(visuals[0])==state,
                    "Client sync did not isolate the captured animation");
            var cow = h.spawnWithNoFreeWill(EntityType.COW,7,3,5);
            state.entityInside(level,pos,cow);
            h.assertTrue(cow.getHealth()==cow.getMaxHealth(), "Contact remained after second cut");
            cow.setPos(Vec3.atBottomCenterOf(barrel.above()));
            BlockSkillGrafts.contact(new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(cow));
            h.assertTrue(cow.getHealth()<cow.getMaxHealth(), "Grafted campfire did not damage visitor");
            cow.discard();
            var back = collectBlockEntries(level,barrel).stream().filter(e -> e.traitBit()==BLOCK_RECOVER_ABILITY)
                    .findFirst().orElseThrow();
            h.assertTrue(severBlockTrait(level,barrel,back.traitBit(),back.keyId(),user)
                    && BlockEssence.family(StackData.getTag(user.getMainHandItem()))==BlockEssence.AMBIENT
                    && BlockSkillGrafts.ambienceAt(level,barrel).length==0
                    && hasGraftFlag(level,barrel,GRAFT_ABILITY), "Recovery removed both layers or retained stale display");
            AboveTheMemeMod.LOGGER.info("NATIVE_AMBIENCE split=true fireIndependent=true barrel=true detached=true");
            h.succeed();
        } finally {
            user.getInventory().clearContent();
            clearBlockMask(level,pos);
            clearBlockMask(level,barrel);
            level.removeBlock(pos,false);
            level.removeBlock(barrel,false);
        }
    }

    @GameTest(template = "arena", batch = "knife_block_essence_registry", timeoutTicks = 500)
    public static void nativeBlockRegistryCrossProduct(GameTestHelper h) {
        var sources = new java.util.ArrayList<ItemStack>();
        var ids = new java.util.HashSet<String>();
        int mods = 0, contact = 0, music = 0, switches = 0, ambient = 0;
        for (var entry : net.minecraft.core.registries.BuiltInRegistries.BLOCK.entrySet()) {
            var state = entry.getValue().defaultBlockState();
            for (int bit : new int[]{BlockEssence.CONTACT,BlockEssence.MUSIC,BlockEssence.SWITCH,BlockEssence.AMBIENT}) {
            var paper = BlockEssence.paper(state,bit);
            if (paper.isEmpty()) continue;
            sources.add(paper);
            ids.add(entry.getKey().location().toString());
            AboveTheMemeMod.LOGGER.info("NATIVE_BLOCK_ENTRY {} {}",StackData.getTag(paper).getString(JsonTraitPaperItem.TAG_KEY_ID),
                    StackData.getTag(paper).getString(JsonTraitPaperItem.TAG_DISPLAY_LABEL));
            if (!entry.getKey().location().getNamespace().equals("minecraft")) mods++;
            switch (BlockEssence.family(StackData.getTag(paper))) {
                case BlockEssence.CONTACT -> contact++;
                case BlockEssence.AMBIENT -> ambient++;
                case BlockEssence.SWITCH -> switches++;
                case BlockEssence.MUSIC -> music++;
                default -> h.fail("unknown behavior family");
            }
        }
        }
        h.assertTrue(ambient>10 && music>=2 && switches>=5 && contact>=5,"incomplete behavior discovery");
        AboveTheMemeMod.LOGGER.info("NATIVE_BLOCK_SOURCES total={} mods={} music={} switches={} contacts={} ambient={} uniqueBlocks={}",
                sources.size(),mods,music,switches,contact,ambient,ids.size());
        var user = player(h,h.absolutePos(new BlockPos(4,3,4)));
        for (var source : sources) {
            var paper = source.copy();
            var state = BlockEssence.source(StackData.getTag(paper));
            user.getInventory().setItem(10,new ItemStack(Items.DIAMOND,3));
            var slot = new net.minecraft.world.inventory.Slot(user.getInventory(),10,0,0);
            h.assertTrue(paper.getItem().overrideStackedOnOther(paper,slot,net.minecraft.world.inventory.ClickAction.SECONDARY,user)
                    && paper.isEmpty() && slot.getItem().getCount()==2 && !ConceptItemGrafting.hasAnyGraft(slot.getItem()),
                    "Inventory split failed on " + state);
            var back = ConceptItemGrafting.ungraftAt(user.getMainHandItem(),0,"diamond");
            h.assertTrue(BlockEssence.source(StackData.getTag(back))==state, "Wrong source after inventory split " + state);
            user.getInventory().clearContent();
            h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(h.getLevel(),user,back)!=null,
                    "Could not learn " + state);
            var spec = NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).get(0);
            ConceptKnifeDispatcher.severBorrowedTrait(h.getLevel(),user,user,"active_skill:" + spec);
            h.assertTrue(BlockEssence.source(StackData.getTag(user.getMainHandItem()))==state
                    && BlockEssence.family(StackData.getTag(user.getMainHandItem()))==BlockEssence.family(StackData.getTag(source))
                    && NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).isEmpty(), "Player recovery failed " + state);
            user.getInventory().clearContent();
        }
        AboveTheMemeMod.LOGGER.info("NATIVE_BLOCK_ROUNDTRIP inventoryAndPlayer={}",sources.size());
        verifyBatch(h,sources,0,0,0);
    }

    private static void verifyBatch(GameTestHelper h, java.util.List<ItemStack> sources,
                                    int index, int items, int blocks) {
        if (index == sources.size()) {
            AboveTheMemeMod.LOGGER.info("NATIVE_BLOCK_GRID sources={} itemAttachments={} admittedBlocks={}",index,items,blocks);
            h.succeed();
            return;
        }
        var paper = sources.get(index);
        var state = BlockEssence.source(StackData.getTag(paper));
        var clean = BlockSkillGrafts.sanitize(StackData.getTag(paper));
        h.assertTrue(BlockSkillGrafts.supports(clean) && BlockEssence.source(clean)==state, "Invalid native paper " + state);
        for (var item : net.minecraft.core.registries.BuiltInRegistries.ITEM.stream().toList()) {
            if (item==Items.AIR) continue;
            var host = new ItemStack(item);
            if (!ConceptItemGrafting.graftTraitOntoItem(host,paper)
                    || BlockEssence.source(ConceptItemGrafting.getGraftedTraitsTag(host).getCompound(0)
                    .getCompound("paperTag"))!=state) h.fail("Cannot attach " + state + " to " + item);
            items++;
        }
        for (var block : net.minecraft.core.registries.BuiltInRegistries.BLOCK.stream().toList()) {
            if (block.defaultBlockState().isAir()) continue;
            if (!BlockSkillGrafts.canHost(block.defaultBlockState(),clean)) h.fail("Cannot install " + state + " on " + block);
            blocks++;
        }
        int totalItems=items, totalBlocks=blocks;
        h.runAfterDelay(1, () -> verifyBatch(h,sources,index+1,totalItems,totalBlocks));
    }
}

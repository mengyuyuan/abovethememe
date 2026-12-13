package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.core.conceptknife.MachineAutomation;
import com.abovethememe.core.conceptknife.VirtualMachineScope;
import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.VanillaInventoryCodeHooks;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeMachineAutomationGameTest {
    private static FakePlayer operator(ServerLevel level, BlockPos at) {
        var user = new FakePlayer(level,new GameProfile(UUID.randomUUID(),"MachineOwner"));
        user.getAbilities().instabuild = false;
        user.getAbilities().mayBuild = true;
        user.setShiftKeyDown(true);
        user.setPos(Vec3.atCenterOf(at).add(0,1,-2));
        return user;
    }

    private static ItemStack cut(GameTestHelper h, FakePlayer user, BlockPos pos) {
        h.assertTrue(BlockMechanicManager.severBlockTrait(h.getLevel(),pos,BlockMechanicManager.BLOCK_UI,
                "ui_graft",user),"Cannot extract original inventory");
        return user.getInventory().items.stream().filter(s -> s.getItem() instanceof JsonTraitPaperItem
                && StackData.hasTag(s) && JsonTraitPaperItem.KIND_BLOCK_UI.equals(StackData.getTag(s).getString(JsonTraitPaperItem.TAG_PAPER_KIND)))
                .findFirst().orElseThrow();
    }

    private static BlockEntity mount(GameTestHelper h, FakePlayer player, BlockPos pos, ItemStack paper) {
        player.setItemInHand(InteractionHand.MAIN_HAND,paper);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0,.5,0),Direction.UP,pos,false);
        var result = paper.getItem().useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit));
        h.assertTrue(result.consumesAction() && paper.isEmpty(),"Installation did not consume exactly one paper");
        var machine = BlockUiGraftManager.getVirtualBlockEntity(h.getLevel(),pos);
        h.assertTrue(machine!=null,"Installed machine has no live block entity");
        return machine;
    }

    private static BlockState eastHopper() {
        return Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING,Direction.EAST);
    }

    private static void cleanup(ServerLevel level, BlockPos... positions) {
        for (var p : positions) {
            BlockUiGraftManager.clearGraft(level,p);
            BlockMechanicManager.clearBlockMask(level,p);
            if (level.getBlockEntity(p) instanceof Container c) c.clearContent();
            level.removeBlock(p,false);
        }
    }

    @GameTest(template = "arena", batch = "knife_machine_lock", timeoutTicks = 80)
    public static void transplantedHopperUsesOriginalFaceAndLiveRedstone(GameTestHelper h) {
        var level = h.getLevel();
        var host = h.absolutePos(new BlockPos(5,4,5));
        var user = operator(level,host);
        var donor = host.offset(-3,0,0);
        level.setBlockAndUpdate(donor,eastHopper());
        level.setBlockAndUpdate(donor.east(),Blocks.BARREL.defaultBlockState());
        var original = (HopperBlockEntity)level.getBlockEntity(donor);
        original.setItem(0,new ItemStack(Items.IRON_INGOT,2));
            var cached = net.neoforged.neoforge.capabilities.BlockCapabilityCache.create(
                    net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,level,donor,Direction.UP);
            h.assertTrue(cached.getCapability()!=null,"Missing original hopper capability");
        var paper = cut(h,user,donor);
        h.assertTrue(original.isEmpty() && level.getBlockEntity(donor)==original && cached.getCapability()==null
                        && !Port.getCapability(original, net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK).isPresent()
                        && HopperBlockEntity.getContainerAt(level,donor)==null
                        && PortFixtures.handler(level,donor.getX(),donor.getY(),
                                donor.getZ(),Direction.UP).isEmpty(),
                "Cut left an old port live or obscured the saved block entity");
        original.setItem(0,new ItemStack(Items.DIAMOND));
        original.setCooldown(5);
        level.setBlockAndUpdate(host,Blocks.OAK_PLANKS.defaultBlockState());
        level.setBlockAndUpdate(host.above(),Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(host.east(),Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(host.below(),Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(host.north(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        var source = (Container)level.getBlockEntity(host.above());
        var east = (Container)level.getBlockEntity(host.east());
        var down = (Container)level.getBlockEntity(host.below());
        source.setItem(0,new ItemStack(Items.GOLD_INGOT));
        var mounted = (HopperBlockEntity)mount(h,user,host,paper);
        h.runAfterDelay(4,() -> {
            h.assertTrue(!mounted.getBlockState().getValue(HopperBlock.ENABLED)
                    && mounted.getBlockState().getValue(HopperBlock.FACING)==Direction.EAST
                    && mounted.countItem(Items.IRON_INGOT)==2 && source.countItem(Items.GOLD_INGOT)==1
                    && east.isEmpty() && down.isEmpty(),"Powered carrier moved items or lost its orientation");
            level.removeBlock(host.north(),false);
        });
        h.runAfterDelay(11,() -> {
            try {
                h.assertTrue(level.getBlockState(host).is(Blocks.OAK_PLANKS)
                        && mounted.getBlockState().getValue(HopperBlock.ENABLED)
                        && source.isEmpty() && mounted.countItem(Items.GOLD_INGOT)==1
                        && east.countItem(Items.IRON_INGOT)==1 && mounted.countItem(Items.IRON_INGOT)==1
                        && down.isEmpty(),"Unpowered hopper did not perform one eastbound transfer and intake");
                var saved = Port.saveWithFullMetadata(original);
                h.assertTrue(saved.getInt("TransferCooldown")==5 && saved.contains("Items")
                        && original.countItem(Items.DIAMOND)==1
                        && ((Container)level.getBlockEntity(donor.east())).isEmpty(),
                        "Lost machine continued ticking or lost its real inventory");
                AboveTheMemeMod.LOGGER.info("MACHINE_HOPPER sourcePaused=true oldPortInvalidated=true lock=true face=east intake=1 output=1");
                h.succeed();
            } finally {
                cleanup(level,host,host.east(),host.above(),host.below(),host.north(),donor,donor.east());
            }
        });
    }

    @GameTest(template = "arena", batch = "knife_machine_bridge", timeoutTicks = 60)
    public static void realHoppersFeedAndDrainTheSameVirtualInventory(GameTestHelper h) {
        var level = h.getLevel();
        var host = h.absolutePos(new BlockPos(5,4,5));
        var user = operator(level,host);
        level.setBlockAndUpdate(host,Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(host.west(),eastHopper());
        level.setBlockAndUpdate(host.below(),Blocks.HOPPER.defaultBlockState());
        try {
            var state = Blocks.CHEST.defaultBlockState();
            var be = new ChestBlockEntity(host,state);
            var sheet = JsonTraitPaperItem.createBlockUiPaper("minecraft:chest","Chest",NbtUtils.writeBlockState(state),
                    true,be.saveWithFullMetadata(com.abovethememe.port.Port.registries()),level.dimension().location().toString(),host.asLong());
            var mounted = (Container)mount(h,user,host,StackData.load(StackData.save(sheet, new CompoundTag())));
            var insert = (HopperBlockEntity)level.getBlockEntity(host.west());
            var drain = (HopperBlockEntity)level.getBlockEntity(host.below());
            h.assertTrue(HopperBlockEntity.getContainerAt(level,host)==mounted,"Vanilla container lookup missed the graft");
            var forge = PortFixtures.handler(level,host.getX()+.5,host.getY()+.5,
                    host.getZ()+.5,Direction.UP).orElseThrow();
            h.assertTrue(forge.getRight()==mounted && forge.getLeft().getSlots()==27,"Forge resolved a different inventory");
            insert.setItem(0,new ItemStack(Items.EMERALD));
            HopperBlockEntity.pushItemsTick(level,host.west(),insert.getBlockState(),insert);
            h.assertTrue(insert.isEmpty() && mounted.countItem(Items.EMERALD)==1,"Real hopper could not fill a stone host");
            h.assertTrue(HopperBlockEntity.suckInItems(level,drain) && drain.countItem(Items.EMERALD)==1
                            && mounted.isEmpty() && level.getBlockState(host).is(Blocks.STONE),
                    "Real hopper could not drain exactly one item");
            AboveTheMemeMod.LOGGER.info("MACHINE_BRIDGE vanilla=true forge=true slots=27 in=1 out=1 host=stone");
            h.succeed();
        } finally {
            cleanup(level,host,host.west(),host.below());
        }
    }

    @GameTest(template = "arena", batch = "knife_machine_double_chest", timeoutTicks = 60)
    public static void neighborHalfDoesNotExposeASeveredChest(GameTestHelper h) {
        var level = h.getLevel();
        var here = h.absolutePos(new BlockPos(5,4,5));
        var state = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE,ChestType.LEFT);
        var there = here.relative(ChestBlock.getConnectedDirection(state));
        level.setBlock(here,state,18);
        level.setBlock(there,state.setValue(ChestBlock.TYPE,ChestType.RIGHT),18);
        var first = level.getBlockEntity(here);
        var second = level.getBlockEntity(there);
        try {
            var joined = net.neoforged.neoforge.capabilities.BlockCapabilityCache.create(
                    net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,level,there,Direction.UP);
            h.assertTrue(joined.getCapability().getSlots()==54,"Double chest was not joined");
            cut(h,operator(level,here),here);
            ((Container)first).setItem(0,new ItemStack(Items.DIAMOND));
            ((Container)second).setItem(0,new ItemStack(Items.GOLD_INGOT));
            var remaining = Port.getCapability(second, net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,Direction.UP).orElseThrow();
            var vanilla = HopperBlockEntity.getContainerAt(level,there);
            h.assertTrue(joined.getCapability()!=null && joined.getCapability().getSlots()==27 && remaining.getSlots()==27 && remaining.getStackInSlot(0).is(Items.GOLD_INGOT)
                    && vanilla!=null && vanilla.getContainerSize()==27 && vanilla.countItem(Items.DIAMOND)==0
                    && !Port.getCapability(first, net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK).isPresent(),
                    "The other half kept a combined inventory after cutting");
            AboveTheMemeMod.LOGGER.info("MACHINE_DOUBLE_CHEST before=54 accessible=27 severed=0");
            h.succeed();
        } finally {
            cleanup(level,here,there);
        }
    }

    @GameTest(template = "arena", batch = "knife_machine_sides", timeoutTicks = 60)
    public static void sidedFurnacePortsRespectExistingCarrierAndNonInventoryTicks(GameTestHelper h) {
        var level = h.getLevel();
        var plain = h.absolutePos(new BlockPos(3,4,5));
        var barrel = plain.east(2);
        var sound = barrel.east(2);
        var user = operator(level,plain);
        level.setBlockAndUpdate(plain,Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(barrel,Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(sound,Blocks.JUKEBOX.defaultBlockState());
        try {
            var state = Blocks.FURNACE.defaultBlockState();
            var sheet = JsonTraitPaperItem.createBlockUiPaper("minecraft:furnace","Furnace",NbtUtils.writeBlockState(state),
                    true,new FurnaceBlockEntity(plain,state).saveWithFullMetadata(com.abovethememe.port.Port.registries()),
                    level.dimension().location().toString(),plain.asLong());
            var furnace = (FurnaceBlockEntity)mount(h,user,plain,sheet.copy());
            var input = PortFixtures.handler(level,plain.getX(),plain.getY(),plain.getZ(),Direction.UP)
                    .orElseThrow().getLeft();
            var fuel = PortFixtures.handler(level,plain.getX(),plain.getY(),plain.getZ(),Direction.NORTH)
                    .orElseThrow().getLeft();
            h.assertTrue(input.insertItem(0,new ItemStack(Items.IRON_ORE),false).isEmpty()
                    && !fuel.insertItem(0,new ItemStack(Items.IRON_ORE),true).isEmpty()
                    && fuel.insertItem(0,new ItemStack(Items.COAL),false).isEmpty()
                    && furnace.getItem(0).is(Items.IRON_ORE) && furnace.getItem(1).is(Items.COAL),
                    "Virtual furnace exposed the wrong inventory face");
            var physical = level.getBlockEntity(barrel);
            ((Container)physical).setItem(0,new ItemStack(Items.DIAMOND));
            var second = mount(h,user,barrel,sheet);
            var external = PortFixtures.handler(level,barrel.getX(),barrel.getY(),
                    barrel.getZ(),Direction.UP).orElseThrow();
            h.assertTrue(external.getRight()==physical && external.getLeft().getStackInSlot(0).is(Items.DIAMOND)
                    && HopperBlockEntity.getContainerAt(level,barrel)==physical
                    && VirtualMachineScope.call(level,barrel,state,second,() -> level.getBlockEntity(barrel)==second)
                    && level.getBlockEntity(barrel)==physical,"Virtual furnace obscured the barrel's real ports");
            BlockMechanicManager.setBlockFlag(level,sound,BlockMechanicManager.BLOCK_UI);
            h.assertTrue(level.getBlockEntity(sound)!=null && !MachineAutomation.disabled(level.getBlockEntity(sound)),
                    "A music ticker was mistaken for a machine inventory");
            AboveTheMemeMod.LOGGER.info("MACHINE_SIDES input=ore side=coal realBarrel=true jukeboxUnaffected=true");
            h.succeed();
        } finally {
            cleanup(level,plain,barrel,sound);
        }
    }
}

package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.MachineDispenser;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler;
import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeMachineDispenserGameTest {
    private static ServerPlayer player(GameTestHelper h, BlockPos eye) {
        var actor = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "MachineQA"));
        actor.moveTo(eye.getX() + .5, eye.getY() - 1, eye.getZ() + .5, 0, 0);
        actor.getAbilities().instabuild = false;
        actor.getAbilities().mayBuild = true;
        return actor;
    }

    private static ItemStack cut(GameTestHelper h, ServerPlayer actor, BlockPos donor, BlockState state,
                                 ItemStack contents, boolean pending) {
        var level = h.getLevel();
        level.setBlockAndUpdate(donor, state);
        var original = (DispenserBlockEntity) level.getBlockEntity(donor);
        original.setItem(3, contents);
        if (pending) {
            level.setBlockAndUpdate(donor.north(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            h.assertTrue(level.getBlockState(donor).getValue(DispenserBlock.TRIGGERED),
                    "Donor did not schedule the pre-extraction shot");
        }
        var entry = BlockMechanicManager.collectBlockEntries(level, donor).stream()
                .filter(e -> e.traitBit() == BlockMechanicManager.BLOCK_UI).findFirst().orElseThrow();
        h.assertTrue(BlockMechanicManager.severBlockTrait(level, donor, entry.traitBit(), entry.keyId(), actor)
                        && original.isEmpty() && !BlockMechanicManager.severBlockTrait(level, donor,
                        entry.traitBit(), entry.keyId(), actor), "Full UI cut lost or duplicated the donor inventory");
        var paper = actor.getInventory().removeItemNoUpdate(0);
        h.assertTrue(MachineDispenser.supports(paper.getTag()), "Expected a local machine UI paper");
        return paper;
    }

    private static DispenserBlockEntity mount(GameTestHelper h, ServerPlayer actor, BlockPos host, ItemStack paper) {
        actor.setShiftKeyDown(true);
        actor.setItemInHand(InteractionHand.MAIN_HAND, paper);
        var hit = new BlockHitResult(Vec3.atCenterOf(host).add(0, .5, 0), Direction.UP, host, false);
        h.assertTrue(paper.useOn(new UseOnContext(actor, InteractionHand.MAIN_HAND, hit)).consumesAction()
                        && paper.isEmpty(), "Failed to mount the machine through a real UI paper");
        actor.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        actor.setShiftKeyDown(false);
        return (DispenserBlockEntity) BlockUiGraftManager.getVirtualBlockEntity(h.getLevel(), host);
    }

    private static void clear(ServerLevel level, BlockPos... positions) {
        for (var p : positions) {
            if (BlockUiGraftManager.getServerGraft(level, p) != null) BlockUiGraftManager.clearGraft(level, p);
            if (level.getBlockEntity(p) instanceof Container c) c.clearContent();
            BlockMechanicManager.clearBlockMask(level, p);
            level.removeBlock(p, false);
        }
    }

    private static int count(CompoundTag be) {
        int sum = 0;
        var contents = be.getList("Items", Tag.TAG_COMPOUND);
        for (int i = 0; i < contents.size(); ++i) sum += ItemStack.of(contents.getCompound(i)).getCount();
        return sum;
    }

    private static void cast(GameTestHelper h, ServerPlayer actor, String kind) {
        var skills = NativeMobMechanicEngine.collectAllAvailableActiveSkills(actor);
        int index = -1;
        for (int i = 0; i < skills.size(); ++i) if (skills.get(i).startsWith(kind + "|")) index = i;
        h.assertTrue(index >= 0, "Missing portable action " + kind + " in " + skills);
        SeveredCapabilityProvider.get(actor).orElseThrow().setActiveSkillIndex(index);
        NativeMobMechanicEngine.castActiveSkill(actor, false);
    }

    @GameTest(template = "arena", batch = "knife_machine_dispenser", timeoutTicks = 100)
    public static void dropperKeepsFrontDelayAndSingleRisingEdge(GameTestHelper h) {
        var level = h.getLevel();
        var host = h.absolutePos(new BlockPos(5, 3, 5));
        var donor = host.west(3);
        if (!level.shouldTickBlocksAt(ChunkPos.asLong(host)) || !level.shouldTickBlocksAt(ChunkPos.asLong(donor))) {
            if (h.getTick() >= 60) h.fail("Dropper arena did not enter block ticking");
            else h.runAfterDelay(1, () -> dropperKeepsFrontDelayAndSingleRisingEdge(h));
            return;
        }
        var actor = player(h, host.south(2));
        var paper = cut(h, actor, donor, Blocks.DROPPER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST),
                new ItemStack(Items.ARROW, 4), true);
        var original = (DispenserBlockEntity) level.getBlockEntity(donor);
        original.setItem(0, new ItemStack(Items.IRON_INGOT, 3));
        level.setBlockAndUpdate(host, Blocks.GLASS.defaultBlockState());
        level.setBlockAndUpdate(host.east(), Blocks.BARREL.defaultBlockState());
        var barrel = (Container) level.getBlockEntity(host.east());
        var machine = mount(h, actor, host, paper);
        var record = BlockUiGraftManager.getServerGraft(level, host);
        h.assertTrue(machine != null && machine.getItem(3).getCount() == 4 && !record.machineData.contains("dispenserDue"),
                "The source inventory or source trigger was copied incorrectly");
        // Pulse, fall and rise again in a single tick. The scheduled tick must stay unique.
        level.setBlockAndUpdate(host.north(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.removeBlock(host.north(), false);
        level.setBlockAndUpdate(host.north(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        var saved = BlockUiGraftManager.UiGraftRecord.fromTag(record.toTag());
        h.assertTrue(saved.machineData.getLong("dispenserDue") == level.getGameTime() + 4,
                "Queued activation did not survive a save with the correct four-tick deadline");
        h.runAfterDelay(3, () -> h.assertTrue(barrel.isEmpty() && machine.getItem(3).getCount() == 4,
                "The graft dispensed before four ticks"));
        h.runAfterDelay(6, () -> {
            h.assertTrue(barrel.countItem(Items.ARROW) == 1 && machine.getItem(3).getCount() == 3
                            && count(record.blockEntityNbt) == 3 && original.getItem(0).getCount() == 3,
                    "The first pulse did not transfer exactly one item or a cut donor still fired");
            level.removeBlock(donor.north(), false);
        });
        h.runAfterDelay(11, () -> {
            h.assertTrue(barrel.countItem(Items.ARROW) == 1, "Constant input repeated the shot");
            level.setBlockAndUpdate(donor.north(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            level.removeBlock(host.north(), false);
            // Match vanilla's quasi-connectivity check on a real neighbor notification.
            level.setBlockAndUpdate(host.above(2), Blocks.REDSTONE_BLOCK.defaultBlockState());
            level.neighborChanged(host, Blocks.STONE, host.west());
            level.removeBlock(host.above(2), false);
            level.neighborChanged(host, Blocks.STONE, host.west());
        });
        h.runAfterDelay(17, () -> {
            h.assertTrue(barrel.countItem(Items.ARROW) == 2 && machine.getItem(3).getCount() == 2
                            && original.getItem(0).getCount() == 3 && level.getBlockState(host).is(Blocks.GLASS),
                    "A short quasi-connected pulse was lost or donor/host behavior was corrupted");
            for (int i = 0; i < barrel.getContainerSize(); i++) barrel.setItem(i, new ItemStack(Items.STONE, 64));
            level.setBlockAndUpdate(host.north(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        });
        h.runAfterDelay(23, () -> {
            h.assertTrue(machine.getItem(3).getCount() == 2 && count(record.blockEntityNbt) == 2,
                    "Full output container discarded the input item");
            AboveTheMemeMod.LOGGER.info("KNIFE_MACHINE dropper=4t east=2 retained=2 sourceDisabled=true shortPulse=true");
            clear(level, host, host.east(), host.north(), donor, donor.north());
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_machine_dispenser", timeoutTicks = 100)
    public static void mountedDispenserUsesAlexsMobsRegisteredBehavior(GameTestHelper h) {
        var level = h.getLevel();
        var host = h.absolutePos(new BlockPos(4, 3, 5));
        if (!level.isPositionEntityTicking(host) || !level.isPositionEntityTicking(host.east(2))) {
            if (h.getTick() >= 60) h.fail("Dispenser test arena did not enter entity tracking");
            else h.runAfterDelay(1, () -> mountedDispenserUsesAlexsMobsRegisteredBehavior(h));
            return;
        }
        var donor = host.west(2);
        var actor = player(h, host.south(2));
        var id = ResourceLocation.tryParse("alexsmobs:shark_tooth_arrow");
        var item = ForgeRegistries.ITEMS.getValue(id);
        h.assertTrue(item != null && item != Items.AIR, "Missing Alex's Mobs dispenser fixture");
        var paper = cut(h, actor, donor, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST),
                new ItemStack(item, 2), false);
        level.setBlockAndUpdate(host, Blocks.STONE.defaultBlockState());
        var machine = mount(h, actor, host, paper);
        level.setBlockAndUpdate(host.north(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.removeBlock(host.north(), false);
        h.runAfterDelay(5, () -> {
            var shots = level.getEntitiesOfClass(AbstractArrow.class, new AABB(host).inflate(4),
                    arrow -> id.equals(ForgeRegistries.ENTITY_TYPES.getKey(arrow.getType())));
            h.assertTrue(shots.size() == 1 && shots.get(0).getX() > host.getX() + 1
                            && shots.get(0).getDeltaMovement().x > .6 && machine.getItem(3).getCount() == 1
                            && level.getBlockState(host).is(Blocks.STONE),
                    "Expected exactly one eastbound Alex's Mobs arrow from the real behavior, observed " + shots.size());
            shots.get(0).discard();
            AboveTheMemeMod.LOGGER.info("KNIFE_MACHINE realRegisteredBehavior=alexsmobs:shark_tooth_arrow east=true consumed=1");
            clear(level, host, donor);
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_machine_dispenser", timeoutTicks = 100)
    public static void heldDroppingMachineUsesGAndWritesBackItsInventory(GameTestHelper h) {
        var level = h.getLevel();
        var eye = h.absolutePos(new BlockPos(5, 3, 5));
        var actor = player(h, eye);
        var donor = eye.west(3);
        var paper = cut(h, actor, donor, Blocks.DROPPER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.NORTH),
                new ItemStack(Items.EMERALD, 2), false);
        var apple = new ItemStack(Items.APPLE);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(apple, paper), "Cannot graft the portable dropper");
        actor.setItemInHand(InteractionHand.MAIN_HAND, apple);
        level.setBlockAndUpdate(eye.south(), Blocks.BARREL.defaultBlockState());
        var barrel = (Container) level.getBlockEntity(eye.south());
        cast(h, actor, "equipped_machine");
        var ui = ConceptItemGrafting.getGraftedBlockUiPaperTag(apple);
        h.assertTrue(apple.getCount() == 1 && barrel.countItem(Items.EMERALD) == 1
                        && count(ui.getCompound(JsonTraitPaperItem.TAG_UI_BE_NBT)) == 1
                        && level.getBlockEntity(eye) == null && level.getBlockState(eye).isAir(),
                "Portable dropper ignored the player's look or failed to persist the remainder");
        cast(h, actor, "equipped_machine");
        h.assertTrue(barrel.countItem(Items.EMERALD) == 1, "The portable machine bypassed the G cooldown");
        h.runAfterDelay(22, () -> {
            cast(h, actor, "equipped_machine");
            h.assertTrue(barrel.countItem(Items.EMERALD) == 2
                            && count(ConceptItemGrafting.getGraftedBlockUiPaperTag(apple)
                            .getCompound(JsonTraitPaperItem.TAG_UI_BE_NBT)) == 0,
                    "Reactivating a portable dropper duplicated the old inventory");
            AboveTheMemeMod.LOGGER.info("KNIFE_MACHINE equipped=apple look=south writes=2 cooldown=true");
            actor.getInventory().clearContent();
            clear(level, eye.south(), donor);
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_machine_dispenser", timeoutTicks = 100)
    public static void personalDispenserUsesGAndConsumesRealContents(GameTestHelper h) {
        var level = h.getLevel();
        var eye = h.absolutePos(new BlockPos(5, 3, 5));
        if (!level.isPositionEntityTicking(eye) || !level.isPositionEntityTicking(eye.south())) {
            if (h.getTick() >= 60) h.fail("Personal machine arena did not enter entity tracking");
            else h.runAfterDelay(1, () -> personalDispenserUsesGAndConsumesRealContents(h));
            return;
        }
        var actor = player(h, eye);
        var donor = eye.west(3);
        var paper = cut(h, actor, donor, Blocks.DISPENSER.defaultBlockState(), new ItemStack(Items.SNOWBALL), false);
        actor.setItemInHand(InteractionHand.MAIN_HAND, paper);
        h.assertTrue(paper.use(level, actor, InteractionHand.MAIN_HAND).getResult().consumesAction() && paper.isEmpty(),
                "Using the real UI paper did not graft it to the player");
        cast(h, actor, "personal_machine");
        var shots = level.getEntitiesOfClass(Snowball.class, new AABB(eye).inflate(2));
        var ui = actor.getPersistentData().getCompound(PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI);
        h.assertTrue(shots.size() == 1 && shots.get(0).getDeltaMovement().z > .6
                        && count(ui.getCompound(JsonTraitPaperItem.TAG_UI_BE_NBT)) == 0
                        && level.getBlockState(eye).isAir() && level.getBlockEntity(eye) == null,
                "Player machine did not dispatch and consume exactly one real snowball");
        shots.get(0).discard();
        h.runAfterDelay(23, () -> {
            cast(h, actor, "personal_machine");
            h.assertTrue(level.getEntitiesOfClass(Snowball.class, new AABB(eye).inflate(2)).isEmpty(),
                    "An empty personal inventory generated extra ammunition");
            AboveTheMemeMod.LOGGER.info("KNIFE_MACHINE personal=snowball consumed=1 emptyRetry=0");
            actor.getPersistentData().remove(PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI);
            clear(level, donor);
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_machine_dispenser", timeoutTicks = 80)
    public static void cutPendingMachinePreservesBothInventoriesAndCancelsOldTick(GameTestHelper h) {
        var level = h.getLevel();
        var host = h.absolutePos(new BlockPos(4, 3, 5));
        var donor = host.west(2);
        var next = host.east(3);
        if (!level.shouldTickBlocksAt(ChunkPos.asLong(host)) || !level.shouldTickBlocksAt(ChunkPos.asLong(next))) {
            if (h.getTick() >= 50) h.fail("Machine recovery arena did not enter block ticking");
            else h.runAfterDelay(1, () -> cutPendingMachinePreservesBothInventoriesAndCancelsOldTick(h));
            return;
        }
        var actor = player(h, host.south(2));
        var paper = cut(h, actor, donor, Blocks.DROPPER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.NORTH),
                new ItemStack(Items.LAPIS_LAZULI, 5), false);
        level.setBlockAndUpdate(host, Blocks.BARREL.defaultBlockState());
        var barrel = (Container) level.getBlockEntity(host);
        barrel.setItem(0, new ItemStack(Items.GOLD_INGOT, 7));
        level.setBlockAndUpdate(host.north(), Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(next.north(), Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(next, Blocks.OAK_PLANKS.defaultBlockState());
        var first = (Container) level.getBlockEntity(host.north());
        var second = (Container) level.getBlockEntity(next.north());
        var be = mount(h, actor, host, paper);
        level.setBlockAndUpdate(host.south(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        var record = BlockUiGraftManager.getServerGraft(level, host);
        h.assertTrue(record.machineData.contains("dispenserDue") && be.getItem(3).getCount() == 5,
                "Expected a pending machine before recovery");
        var entry = BlockMechanicManager.collectBlockEntries(level, host).stream()
                .filter(e -> e.traitBit() == BlockMechanicManager.BLOCK_RECOVER_ABILITY
                        && e.keyId().equals("machine:" + record.mountId)).findFirst().orElseThrow();
        h.assertTrue(BlockMechanicManager.severBlockTrait(level, host, entry.traitBit(), entry.keyId(), actor)
                        && !BlockMechanicManager.severBlockTrait(level, host, entry.traitBit(), entry.keyId(), actor)
                        && BlockUiGraftManager.getServerGraft(level, host) == null && level.getBlockEntity(host) == barrel
                        && barrel.countItem(Items.GOLD_INGOT) == 7,
                "Recovery changed the original host, or the old menu key recovered the machine twice");
        var returned = actor.getInventory().removeItemNoUpdate(0);
        h.assertTrue(MachineDispenser.supports(returned.getTag()) && actor.getInventory().isEmpty()
                        && count(returned.getTag().getCompound(JsonTraitPaperItem.TAG_UI_BE_NBT)) == 5,
                "Recovery did not preserve exactly one paper and the remaining machine contents");
        var mounted = mount(h, actor, next, returned);
        h.runAfterDelay(7, () -> {
            h.assertTrue(first.isEmpty() && second.isEmpty() && mounted.getItem(3).getCount() == 5,
                    "The old pending shot migrated or ran against a detached machine");
            level.setBlockAndUpdate(next.south(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        });
        h.runAfterDelay(13, () -> {
            h.assertTrue(first.isEmpty() && second.countItem(Items.LAPIS_LAZULI) == 1
                            && mounted.getItem(3).getCount() == 4 && barrel.countItem(Items.GOLD_INGOT) == 7,
                    "Recovered machine did not resume independently at its new host");
            AboveTheMemeMod.LOGGER.info("KNIFE_MACHINE recoverPending=true originalBarrel=7 recovered=5 newPulse=1");
            clear(level, host, host.south(), host.north(), donor, next, next.south(), next.north());
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_machine_dispenser", timeoutTicks = 100)
    public static void placingOrdinaryBlockItemTransfersLoadedMachineAndFacing(GameTestHelper h) {
        var level = h.getLevel();
        var host = h.absolutePos(new BlockPos(5, 3, 5));
        if (!level.shouldTickBlocksAt(ChunkPos.asLong(host))) {
            if (h.getTick() >= 60) h.fail("Placement arena did not enter block ticking");
            else h.runAfterDelay(1, () -> placingOrdinaryBlockItemTransfersLoadedMachineAndFacing(h));
            return;
        }
        var donor = host.west(3);
        var actor = player(h, host.south(2));
        var paper = cut(h, actor, donor, Blocks.DROPPER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.UP),
                new ItemStack(Items.AMETHYST_SHARD, 3), false);
        var planks = new ItemStack(Items.OAK_PLANKS);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(planks, paper), "Cannot graft dropper to a block item");
        level.setBlockAndUpdate(host.below(), Blocks.STONE.defaultBlockState());
        actor.setItemInHand(InteractionHand.MAIN_HAND, planks);
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(host), Direction.UP, host.below(), false);
        var result = actor.gameMode.useItemOn(actor, level, planks, InteractionHand.MAIN_HAND, hit);
        h.assertTrue(result.consumesAction() && planks.isEmpty() && level.getBlockState(host).is(Blocks.OAK_PLANKS)
                        && actor.getInventory().isEmpty(), "Real placement failed or refunded an extra machine");
        var be = (DispenserBlockEntity) BlockUiGraftManager.getVirtualBlockEntity(level, host);
        h.assertTrue(be != null && be.getItem(3).getCount() == 3 && be.getBlockState().getValue(DispenserBlock.FACING) == Direction.UP,
                "Placement lost the machine, inventory or vertical orientation");
        level.setBlockAndUpdate(host.above(), Blocks.BARREL.defaultBlockState());
        var barrel = (Container) level.getBlockEntity(host.above());
        level.setBlockAndUpdate(host.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.runAfterDelay(6, () -> {
            h.assertTrue(barrel.countItem(Items.AMETHYST_SHARD) == 1 && be.getItem(3).getCount() == 2
                            && count(BlockUiGraftManager.getServerGraft(level, host).blockEntityNbt) == 2
                            && level.getBlockState(host).is(Blocks.OAK_PLANKS),
                    "The placed item did not transfer exactly one amethyst through the original upper face");
            AboveTheMemeMod.LOGGER.info("KNIFE_MACHINE placed=oak_planks directPlacement=true upwardTransfer=1 retained=2");
            clear(level, host, host.below(), host.above(), host.east(), donor);
            h.succeed();
        });
    }
}

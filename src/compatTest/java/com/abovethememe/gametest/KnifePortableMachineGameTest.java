package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler;
import com.abovethememe.core.conceptknife.PortableMachineTicker;
import com.abovethememe.core.conceptknife.VirtualMachineScope;
import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

import java.util.UUID;

import static com.abovethememe.item.JsonTraitPaperItem.*;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifePortableMachineGameTest {
    private static FakePlayer player(ServerLevel level, BlockPos pos) {
        var user = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "MachineCarrier"));
        user.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        user.getAbilities().instabuild = false;
        return user;
    }

    private static ItemStack sheet(BlockEntity machine) {
        var state = machine.getBlockState();
        var id = ForgeRegistries.BLOCKS.getKey(state.getBlock()).toString();
        return JsonTraitPaperItem.createBlockUiPaper(id, id, NbtUtils.writeBlockState(state), true,
                machine.saveWithId(), "", 0);
    }

    private static ItemStack furnace(ServerLevel level, BlockPos pos, Block block, Item raw) {
        var machine = VirtualMachineScope.create(level, pos, block.defaultBlockState(), null);
        var slots = (Container) machine;
        VirtualMachineScope.call(level, pos, machine.getBlockState(), machine, () -> {
            slots.setItem(0, new ItemStack(raw, 2));
            slots.setItem(1, new ItemStack(Items.COAL, 2));
            return null;
        });
        return sheet(machine);
    }

    private static ItemStack graft(GameTestHelper h, Item item, ItemStack paper) {
        var host = new ItemStack(item);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(host, paper), "Failed to attach machine to " + item);
        return ItemStack.of(host.save(new CompoundTag()));
    }

    private static CompoundTag ui(ItemStack item) {
        var data = ConceptItemGrafting.getGraftedBlockUiPaperTag(item);
        if (data == null) throw new AssertionError("No UI tag on " + item);
        return data;
    }

    private static CompoundTag ui(LivingEntity entity) {
        return entity.getPersistentData().getCompound(PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI);
    }

    private static BlockEntity machine(ServerLevel level, BlockPos pos, CompoundTag tag) {
        var state = NbtUtils.readBlockState(net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup(),
                tag.getCompound(TAG_UI_STATE_NBT));
        return VirtualMachineScope.create(level, pos, state, tag.getCompound(TAG_UI_BE_NBT));
    }

    private static void assertOutput(GameTestHelper h, BlockPos pos, CompoundTag ui, Item output, int count) {
        var machine = machine(h.getLevel(), pos, ui);
        var slots = (Container) machine;
        h.assertTrue(slots.getItem(0).getCount() == 2 - count && slots.getItem(1).getCount() == 1
                && slots.getItem(2).is(output) && slots.getItem(2).getCount() == count
                && machine.getBlockState().getValue(BlockStateProperties.LIT),
                "Wrong portable fuel, inventory, burn state or yield for " + output + " " + ui);
    }

    @GameTest(template = "arena", batch = "knife_portable_smelting", timeoutTicks = 280)
    public static void menuClosedMachinesTickOnceAcrossEquipmentPlayersAndMobs(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5, 3, 6));
        var first = player(level, pos);
        var second = player(level, pos);
        level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        var real = level.getBlockEntity(pos);
        ((Container) real).setItem(0, new ItemStack(Items.EMERALD, 4));
        var sentinel = real.saveWithId();
        var cow = h.spawnWithNoFreeWill(EntityType.COW, 8, 3, 6);
        cow.setNoGravity(true);
        var held = graft(h, Items.DIAMOND, furnace(level, pos, Blocks.FURNACE, Items.COBBLESTONE));
        first.setItemSlot(EquipmentSlot.MAINHAND, held);
        h.assertTrue(BlockUiGraftManager.openPortableItemUi(level, first, held, ui(held))
                && first.containerMenu instanceof AbstractFurnaceMenu, "Portable menu did not open");
        first.closeContainer();
        h.assertTrue(!BlockUiGraftManager.isPlayerInProxiedMenu(first), "Closed menu still owns machine");
        var wearable = graft(h, Items.IRON_HELMET, furnace(level, pos, Blocks.SMOKER, Items.BEEF));
        second.setItemSlot(EquipmentSlot.HEAD, wearable);
        var remote = graft(h, Items.STICK, furnace(level, pos, Blocks.FURNACE, Items.COBBLESTONE));
        ui(remote).putBoolean(TAG_UI_REMOTE_LINK, true);
        var remoteBefore = remote.save(new CompoundTag());
        second.getInventory().setItem(19, remote);
        var stacked = graft(h, Items.STICK, furnace(level, pos, Blocks.FURNACE, Items.COBBLESTONE));
        stacked.setCount(2);
        var stackedBefore = stacked.save(new CompoundTag());
        second.getInventory().setItem(20, stacked);
        h.assertTrue(PlayerUniversalTraitHandler.applyBlockUiToEntity(level, first,
                furnace(level, pos, Blocks.BLAST_FURNACE, Items.RAW_IRON)) != null
                && PlayerUniversalTraitHandler.applyBlockUiToEntity(level, cow,
                furnace(level, pos, Blocks.FURNACE, Items.RAW_GOLD)) != null, "Could not attach entity machines");
        // Forge FakePlayer.tick is empty. Observe them on each real server tick, deliberately twice for the first.
        h.onEachTick(() -> {
            PortableMachineTicker.observe(new LivingEvent.LivingTickEvent(first));
            PortableMachineTicker.observe(new LivingEvent.LivingTickEvent(first));
            PortableMachineTicker.observe(new LivingEvent.LivingTickEvent(second));
        });
        h.runAfterDelay(42, () -> {
            var tag = ui(first.getMainHandItem());
            int progress = tag.getCompound(TAG_UI_BE_NBT).getInt("CookTime");
            h.assertTrue(progress >= 35 && progress <= 44, "Advancing faster or slower than real game time " + tag);
            ItemStack moved = first.getInventory().removeItemNoUpdate(first.getInventory().selected);
            second.getInventory().setItem(18, ItemStack.of(moved.save(new CompoundTag())));
        });
        h.runAfterDelay(126, () -> {
            assertOutput(h, pos, ui(first), Items.IRON_INGOT, 1);
            assertOutput(h, pos, ui(second.getItemBySlot(EquipmentSlot.HEAD)), Items.COOKED_BEEF, 1);
            var tag = ui(second.getInventory().getItem(18));
            int progress = tag.getCompound(TAG_UI_BE_NBT).getInt("CookTime");
            h.assertTrue(progress >= 117 && progress <= 128, "Lost progress when switching players " + tag);
        });
        h.runAfterDelay(223, () -> {
            try {
                assertOutput(h, pos, ui(second.getInventory().getItem(18)), Items.STONE, 1);
                assertOutput(h, pos, ui(cow), Items.GOLD_INGOT, 1);
                assertOutput(h, pos, ui(first), Items.IRON_INGOT, 2);
                assertOutput(h, pos, ui(second.getItemBySlot(EquipmentSlot.HEAD)), Items.COOKED_BEEF, 2);
                h.assertTrue(first.getMainHandItem().isEmpty() && level.getBlockEntity(pos) == real
                        && level.getBlockState(pos).is(Blocks.CHEST) && real.saveWithId().equals(sentinel),
                        "Cloned the source or changed the real chest");
                h.assertTrue(remoteBefore.equals(remote.save(new CompoundTag()))
                        && stackedBefore.equals(stacked.save(new CompoundTag())), "Remote or stacked item ran locally");
            } finally {
                ((Container) real).clearContent();
                level.removeBlock(pos, false);
                first.getInventory().clearContent();
                second.getInventory().clearContent();
                cow.discard();
            }
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_portable_brewing", timeoutTicks = 460)
    public static void droppedBrewingStandRetainsIngredientAndSingleFuelDebit(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5, 4, 6));
        var stand = VirtualMachineScope.create(level, pos, Blocks.BREWING_STAND.defaultBlockState(), null);
        var slots = (Container) stand;
        slots.setItem(0, PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.WATER));
        slots.setItem(3, new ItemStack(Items.NETHER_WART));
        slots.setItem(4, new ItemStack(Items.BLAZE_POWDER, 2));
        var item = graft(h, Items.IRON_INGOT, sheet(stand));
        var dropped = new ItemEntity(level, pos.getX() + .5, pos.getY(), pos.getZ() + .5, item);
        dropped.setNeverPickUp();
        dropped.setNoGravity(true);
        dropped.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        h.assertTrue(level.addFreshEntity(dropped), "Could not drop portable brewer");
        h.runAfterDelay(55, () -> {
            var data = ui(dropped.getItem()).getCompound(TAG_UI_BE_NBT);
            h.assertTrue(data.getInt("BrewTime") >= 340 && data.getInt("BrewTime") <= 355 && data.getInt("Fuel") == 19,
                    "Reconstructing the brewing stand reset progress or consumed fuel twice " + data);
            // Exercise a full serialization boundary while already brewing.
            dropped.setItem(ItemStack.of(dropped.getItem().save(new CompoundTag())));
        });
        h.runAfterDelay(421, () -> {
            try {
                var tag = ui(dropped.getItem());
                var result = (Container) machine(level, pos, tag);
                h.assertTrue(result.getItem(3).isEmpty() && result.getItem(4).getCount() == 1
                        && PotionUtils.getPotion(result.getItem(0)) == Potions.AWKWARD
                        && tag.getCompound(TAG_UI_BE_NBT).getInt("Fuel") == 19 && level.getBlockState(pos).isAir(),
                        "Dropped brewer failed to produce the real potion " + tag);
            } finally {
                dropped.discard();
            }
            h.succeed();
        });
    }

    private static ItemStack collectorOutput(BlockEntity machine) {
        return machine.getCapability(ForgeCapabilities.ITEM_HANDLER).resolve().orElseThrow().getStackInSlot(0);
    }

    private static ItemStack cutMachine(GameTestHelper h, FakePlayer user, BlockPos pos, int bit) {
        var level = h.getLevel();
        var row = BlockMechanicManager.collectBlockEntries(level, pos).stream()
                .filter(e -> e.traitBit() == bit).findFirst().orElseThrow();
        h.assertTrue(BlockMechanicManager.severBlockTrait(level, pos, bit, row.keyId(), user)
                        && !BlockMechanicManager.severBlockTrait(level, pos, bit, row.keyId(), user),
                "Machine menu must extract a single paper");
        var inventory = user.getInventory();
        var results = inventory.items.stream().filter(s -> s.getItem() instanceof JsonTraitPaperItem
                && s.hasTag() && KIND_BLOCK_UI.equals(s.getTag().getString(TAG_PAPER_KIND))).toList();
        h.assertTrue(results.size() == 1 && results.get(0).getCount() == 1, "Duplicated or missing machine paper");
        return inventory.removeItemNoUpdate(inventory.items.indexOf(results.get(0)));
    }

    @GameTest(template = "arena", batch = "knife_machine_avaritia_world", timeoutTicks = 120)
    public static void cutActualAvaritiaCollectorAndContinueOnlyOnStone(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            var donor = h.absolutePos(new BlockPos(5, 3, 5));
            var stone = donor.east(3);
            var control = donor.south(2);
            var actor = player(level, donor.east());
            actor.getAbilities().mayBuild = true;
            actor.setShiftKeyDown(true);
            var collector = ForgeRegistries.BLOCKS.getValue(ResourceLocation.tryParse("avaritia:neutron_collector"));
            h.assertTrue(collector != null && collector != Blocks.AIR, "Missing real Avaritia source");
            level.setBlockAndUpdate(donor, collector.defaultBlockState());
            level.setBlockAndUpdate(control, collector.defaultBlockState());
            level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
            var original = level.getChunkAt(donor).getBlockEntity(donor);
            var running = level.getChunkAt(control).getBlockEntity(control);
            int period = (int) original.getClass().getMethod("getProductionTicks").invoke(original);
            var product = (Item) original.getClass().getMethod("getProduction").invoke(original);
            // Seed only the remaining time. Both products must be generated by the mod's own ticker.
            var firstCycle = original.saveWithFullMetadata();
            firstCycle.putInt("progress", period - 4);
            original.load(firstCycle);
            h.runAfterDelay(10, () -> {
                h.assertTrue(collectorOutput(original).is(product) && collectorOutput(original).getCount() == 1,
                        "Placed Avaritia collector failed to produce a control item");
                var nextCycle = original.saveWithFullMetadata();
                nextCycle.putInt("progress", period - 12);
                original.load(nextCycle);
                var paper = cutMachine(h, actor, donor, BlockMechanicManager.BLOCK_UI);
                var frozen = original.saveWithId();
                var reference = running.saveWithId().getInt("progress");
                h.assertTrue(frozen.getList("Items", net.minecraft.nbt.Tag.TAG_COMPOUND).isEmpty()
                                && level.getChunkAt(donor).getBlockEntity(donor) == original,
                        "Extracting a non-Container machine left an item behind");
                var savedSheet = ItemStack.of(paper.save(new CompoundTag()));
                actor.setItemInHand(InteractionHand.MAIN_HAND, savedSheet);
                var hit = new BlockHitResult(Vec3.atCenterOf(stone), Direction.UP, stone, false);
                h.assertTrue(savedSheet.getItem().useOn(new UseOnContext(actor, InteractionHand.MAIN_HAND, hit))
                                .consumesAction() && savedSheet.isEmpty(), "Actual machine paper was not consumed once");
                var mounted = BlockUiGraftManager.getVirtualBlockEntity(level, stone);
                h.assertTrue(mounted != null && mounted.getClass() == original.getClass()
                                && mounted.saveWithId().getInt("progress") == period - 12
                                && collectorOutput(mounted).is(product) && collectorOutput(mounted).getCount() == 1,
                        "Reinstalled machine lost its live item or production timer");
                h.runAfterDelay(26, () -> {
                    try {
                        h.assertTrue(original.saveWithId().equals(frozen)
                                        && running.saveWithId().getInt("progress") > reference
                                        && collectorOutput(mounted).is(product) && collectorOutput(mounted).getCount() == 2
                                        && mounted.saveWithId().getInt("progress") > 0
                                        && level.getBlockState(stone).is(Blocks.STONE),
                                "Expected only the mounted collector to finish the saved cycle. Original "
                                        + original.saveWithId() + " mounted " + mounted.saveWithId());
                        var recovered = cutMachine(h, actor, stone, BlockMechanicManager.BLOCK_RECOVER_ABILITY);
                        var restored = machine(level, stone, recovered.getOrCreateTag());
                        h.assertTrue(collectorOutput(restored).is(product) && collectorOutput(restored).getCount() == 2
                                        && BlockUiGraftManager.getVirtualBlockEntity(level, stone) == null
                                        && level.getEntitiesOfClass(ItemEntity.class, new AABB(donor).inflate(5),
                                        drop -> drop.getItem().is(product)).isEmpty(),
                                "Taking back the collector duplicated or discarded its output");
                        AboveTheMemeMod.LOGGER.info("AVARITIA_WORLD sourcePaused=true physical=1 mounted=2 recovered=2");
                    } finally {
                        BlockUiGraftManager.clearGraft(level, stone);
                        BlockMechanicManager.clearBlockMask(level, donor);
                        level.removeBlock(stone, false);
                        level.removeBlock(donor, false);
                        level.removeBlock(control, false);
                        actor.getInventory().clearContent();
                    }
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template = "arena", batch = "knife_portable_avaritia", timeoutTicks = 80)
    public static void realAvaritiaCollectorRunsItsOwnProductionTicker(GameTestHelper h) throws ReflectiveOperationException {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(6, 3, 6));
        var collector = ForgeRegistries.BLOCKS.getValue(ResourceLocation.tryParse("avaritia:neutron_collector"));
        h.assertTrue(collector != null && collector != Blocks.AIR, "Real mod collector not present");
        var machine = VirtualMachineScope.create(level, pos, collector.defaultBlockState(), null);
        int period = (int) machine.getClass().getMethod("getProductionTicks").invoke(machine);
        var product = (Item) machine.getClass().getMethod("getProduction").invoke(machine);
        var paper = sheet(machine);
        paper.getOrCreateTag().getCompound(TAG_UI_BE_NBT).putInt("progress", period - 15);
        var cow = h.spawnWithNoFreeWill(EntityType.COW, 7, 3, 7);
        cow.setNoGravity(true);
        cow.setItemSlot(EquipmentSlot.MAINHAND, graft(h, Items.STICK, paper));
        h.runAfterDelay(32, () -> {
            try {
                var tag = ui(cow.getMainHandItem());
                var current = machine(level, pos, tag);
                var inventory = current.getCapability(ForgeCapabilities.ITEM_HANDLER).resolve().orElseThrow();
                h.assertTrue(inventory.getStackInSlot(0).is(product) && inventory.getStackInSlot(0).getCount() == 1
                        && tag.getCompound(TAG_UI_BE_NBT).getInt("progress") > 0,
                        "Avaritia's own production cycle failed " + tag);
            } finally {
                cow.discard();
            }
            h.succeed();
        });
    }
}

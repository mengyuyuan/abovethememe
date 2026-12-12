package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.UpgradePart;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Arrays;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;

/** Exercise Iron Furnaces through its server menu, block ticker and Forge energy capability. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeFurnaceUpgradeGameTest {
    private static final int RED = 3, GREEN = 4, BLUE = 5;
    private static final int FIRST_PLAYER_SLOT = 19;

    private enum Part {
        BLASTING(RED, 1, Items.RAW_IRON, "高炉炼铁耗时（刻）"),
        SMOKING(RED, 2, Items.STICK, "熏制牛肉耗时（刻）"),
        SPEED(GREEN, 1, Items.STICK, "加速炼铁耗时（刻）"),
        FUEL(GREEN, 2, Items.RAW_IRON, "每块煤冶炼的铁锭数"),
        FACTORY(BLUE, 1, Items.RAW_IRON, "双路炼铁炼金耗电（FE）"),
        GENERATOR(BLUE, 2, Items.STICK, "燃煤发电量（20 刻，FE）");

        final int slot, mode;
        final Item host;
        final String id, metric;

        Part(int slot, int mode, Item host, String metric) {
            this.slot = slot;
            this.mode = mode;
            this.host = host;
            this.id = "ironfurnaces:augment_" + name().toLowerCase(java.util.Locale.ROOT);
            this.metric = metric;
        }
    }

    private record Result(int ticks, int burn, int energy) {
        String metric(Part part) {
            return String.valueOf(switch (part) {
                case FACTORY, GENERATOR -> energy;
                case FUEL -> burn / ticks;
                default -> ticks;
            });
        }
    }

    private record Run(Result result, ItemStack returned) {}

    @GameTest(template = "arena", batch = "knife_furnace_upgrade", timeoutTicks = 160)
    public static void ironFurnaceAugmentsFollowTheirPhysicalHosts(GameTestHelper h) {
        if (!ModList.get().isLoaded("ironfurnaces")) {
            h.succeed();
            return;
        }
        arena(h, s -> {
            var plain = run(s, Part.SPEED, ItemStack.EMPTY, false).result();
            for (var part : Part.values()) {
                var item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(part.id));
                h.assertTrue(item != null && item != Items.AIR, "Missing " + part.id);
                var donor = new ItemStack(item);
                donor.getOrCreateTag().putInt("test_marker", 48);
                var original = run(s, part, donor, true);
                var spent = original.returned();
                var paper = s.cut(spent, UpgradePart.KEY + part.id);
                h.assertTrue(UpgradePart.cut(spent) && UpgradePart.effective(spent).isEmpty(),
                        part.id + " remained active after extraction");
                var disabled = run(s, part, ItemStack.of(spent.serializeNBT()), false);
                h.assertTrue(disabled.result().equals(plain), part.id + " retained furnace behaviour after cutting");

                var host = graft(s, part, paper, part.host);
                var grafted = run(s, part, host, true);
                var actual = grafted.result();
                h.assertTrue(actual.equals(original.result()), part.id + " native " + original.result() + " graft " + actual);
                if (part == Part.SPEED) h.assertTrue(actual.ticks() < plain.ticks(), "Speed did not shorten smelting");
                if (part == Part.FUEL) h.assertTrue(actual.burn() / actual.ticks() > plain.burn() / plain.ticks(),
                        "Fuel did not raise yield per coal");

                var returned = grafted.returned();
                var recovered = s.cut(returned, "ungraft:0");
                h.assertTrue(returned.is(part.host) && !UpgradePart.has(returned)
                        && UpgradePart.effective(returned).is(part.host), part.id + " remained on host after recovery");
                graft(s, part, recovered, Items.AMETHYST_SHARD);
                UpgradeCheck.passed(part.id, part.metric, original.result().metric(part), actual.metric(part));
                AboveTheMemeMod.LOGGER.info("UPGRADE_FURNACE_{}_PASS native={} graft={} spent={} recovery=1",
                        part.name(), original.result(), actual, disabled.result());
            }
        });
    }

    private static ItemStack graft(Site s, Part part, ItemStack paper, Item host) {
        var player = s.owner();
        var menu = player.inventoryMenu;
        player.getInventory().setItem(11, new ItemStack(host));
        menu.setCarried(paper);
        menu.clicked(11, 1, ClickType.PICKUP, player);
        var result = ItemStack.of(player.getInventory().removeItemNoUpdate(11).serializeNBT());
        var effective = UpgradePart.effective(result);
        s.h().assertTrue(menu.getCarried().isEmpty() && player.getInventory().isEmpty()
                        && result.is(host) && result.getCount() == 1 && UpgradePart.has(result)
                        && effective.is(ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(part.id)))
                        && effective.getCount() == 1 && effective.getOrCreateTag().getInt("test_marker") == 48,
                part.id + " did not transfer exactly one original component to " + host);
        return result;
    }

    private static Run run(Site s, Part part, ItemStack physical, boolean active) {
        var level = s.level();
        var block = ForgeRegistries.BLOCKS.getValue(ResourceLocation.tryParse("ironfurnaces:iron_furnace"));
        level.setBlockAndUpdate(s.target(), block.defaultBlockState());
        var machine = level.getBlockEntity(s.target());
        var inventory = (Container) machine;
        var menu = ((MenuProvider) machine).createMenu(1, s.owner().getInventory(), s.owner());
        var expected = physical.copy();
        try {
            for (int slot = RED; slot <= BLUE; ++slot) {
                s.h().assertTrue(menu.getSlot(slot).mayPlace(physical) == (active && slot == part.slot),
                        part.id + " wrong slot acceptance at " + slot + " for " + physical);
            }
            if (active) {
                // Hosts are also valid fuel or ore. Shift-click must choose the upgrade slot.
                menu.getSlot(FIRST_PLAYER_SLOT).set(physical);
                if (UpgradePart.has(physical)) {
                    var blocker = UpgradePart.effective(physical).copy();
                    inventory.setItem(part.slot, blocker.copy());
                    menu.clicked(FIRST_PLAYER_SLOT, 0, ClickType.QUICK_MOVE, s.owner());
                    s.h().assertTrue(ItemStack.matches(menu.getSlot(FIRST_PLAYER_SLOT).getItem(), expected)
                                    && ItemStack.matches(inventory.removeItemNoUpdate(part.slot), blocker),
                            part.id + " occupied socket consumed the graft or replaced its occupant");
                }
                menu.clicked(FIRST_PLAYER_SLOT, 0, ClickType.QUICK_MOVE, s.owner());
                s.h().assertTrue(s.owner().getInventory().isEmpty() && inventory.getItem(0).isEmpty()
                                && inventory.getItem(1).isEmpty() && ItemStack.matches(inventory.getItem(part.slot), expected),
                        part.id + " shift-click routed to fuel/input or left a duplicate");
            } else if (!physical.isEmpty()) {
                // Bypass menu acceptance to prove a spent donor cannot run even in a restored save.
                inventory.setItem(part.slot, physical);
            }
            var saved = machine.saveWithFullMetadata();
            inventory.clearContent();
            machine.load(saved);
            tick(s, machine);
            int[] modes = new int[3];
            if (active) modes[part.slot - RED] = part.mode;
            s.h().assertTrue(Arrays.equals(machine.saveWithId().getIntArray("Augment"), modes)
                            && ItemStack.matches(inventory.getItem(part.slot), expected),
                    part.id + " changed host or selected the wrong mode after reload");
            Result result = active && part.slot == BLUE
                    ? powered(s, part, machine, inventory)
                    : smelt(s, active ? part : null, machine, menu, inventory);
            menu.clicked(part.slot, 0, ClickType.PICKUP, s.owner());
            var returned = menu.getCarried();
            menu.setCarried(ItemStack.EMPTY);
            tick(s, machine);
            s.h().assertTrue(ItemStack.matches(returned, expected) && inventory.getItem(part.slot).isEmpty()
                            && Arrays.equals(machine.saveWithId().getIntArray("Augment"), new int[3])
                            && !machine.getCapability(ForgeCapabilities.ENERGY).isPresent(),
                    part.id + " lost the physical host or retained a detached upgrade");
            if (UpgradePart.has(returned)) {
                var hit = new BlockHitResult(Vec3.atCenterOf(s.target()), Direction.UP, s.target(), false);
                s.owner().setItemInHand(InteractionHand.MAIN_HAND, returned);
                var used = level.getBlockState(s.target()).use(level, s.owner(), InteractionHand.MAIN_HAND, hit);
                if (part == Part.SPEED) {
                    var builder = s.miner();
                    builder.setGameMode(GameType.CREATIVE);
                    var replacement = UpgradePart.effective(expected).copy();
                    try {
                        builder.setItemInHand(InteractionHand.MAIN_HAND, replacement.copy());
                        level.getBlockState(s.target()).use(level, builder, InteractionHand.MAIN_HAND, hit);
                        s.h().assertTrue(builder.isCreative() && ItemStack.matches(inventory.getItem(part.slot), expected)
                                        && ItemStack.matches(builder.getMainHandItem(), replacement),
                                "Creative replacement destroyed a grafted host or consumed the replacement");
                    } finally {
                        builder.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                        builder.setGameMode(GameType.SURVIVAL);
                    }
                }
                returned = inventory.removeItemNoUpdate(part.slot);
                s.h().assertTrue(used.consumesAction() && s.owner().getMainHandItem().isEmpty()
                                && ItemStack.matches(returned, expected),
                        part.id + " direct right-click failed to transfer one physical host");
            }
            return new Run(result, returned);
        } finally {
            inventory.clearContent();
            level.removeBlock(s.target(), false);
        }
    }

    private static Result smelt(Site s, Part part, BlockEntity machine, AbstractContainerMenu menu, Container inv) {
        boolean smoking = part == Part.SMOKING;
        Item input = smoking ? Items.BEEF : Items.RAW_IRON;
        Item output = smoking ? Items.COOKED_BEEF : Items.IRON_INGOT;
        var slot = menu.getSlot(0);
        s.h().assertTrue(slot.mayPlace(new ItemStack(input))
                        && slot.mayPlace(new ItemStack(Items.RAW_IRON)) == !smoking
                        && slot.mayPlace(new ItemStack(Items.BEEF)) == (part != Part.BLASTING),
                "Incorrect recipe filter for " + part);
        inv.setItem(0, new ItemStack(input, part == Part.FUEL ? 32 : 1));
        inv.setItem(1, new ItemStack(Items.COAL));
        tick(s, machine);
        int burn = machine.saveWithId().getInt("BurnTime");
        int ticks = 1;
        while (inv.getItem(2).isEmpty() && ticks < 600) {
            tick(s, machine);
            ++ticks;
        }
        s.h().assertTrue(burn > 0 && inv.getItem(1).isEmpty() && ItemStack.matches(inv.getItem(2), new ItemStack(output)),
                "No cooked output for " + part + " " + machine.saveWithId());
        if (part == Part.FUEL) {
            s.h().assertTrue(burn < 12000, "Unexpected burn duration " + burn);
            for (int i = ticks; i <= burn; ++i) tick(s, machine);
            int made = inv.getItem(2).getCount();
            s.h().assertTrue(made == burn / ticks && inv.getItem(0).getCount() + made == 32
                            && machine.saveWithId().getInt("BurnTime") == 0,
                    "One coal produced " + made + " ingots in " + burn + " ticks");
        }
        return new Result(ticks, burn, 0);
    }

    private static Result powered(Site s, Part part, BlockEntity machine, Container inv) {
        var energy = machine.getCapability(ForgeCapabilities.ENERGY).resolve()
                .orElseThrow(() -> new AssertionError(part.id + " has no Forge energy capability"));
        if (part == Part.GENERATOR) {
            inv.setItem(6, new ItemStack(Items.COAL));
            int initial = energy.getEnergyStored();
            for (int i = 0; i < 20; ++i) tick(s, machine);
            int produced = energy.getEnergyStored() - initial;
            s.h().assertTrue(produced > 0 && inv.getItem(6).isEmpty(), "No electricity from coal");
            return new Result(20, 0, produced);
        }

        // Lanes 2 and 3 are present on every furnace tier. Each output is six slots above its input.
        energy.receiveEnergy(100000, false);
        int initial = energy.getEnergyStored();
        inv.setItem(9, new ItemStack(Items.RAW_IRON));
        inv.setItem(10, new ItemStack(Items.RAW_GOLD));
        int ticks = 0;
        while ((inv.getItem(15).isEmpty() || inv.getItem(16).isEmpty()) && ticks < 600) {
            tick(s, machine);
            ++ticks;
        }
        int cost = initial - energy.getEnergyStored();
        s.h().assertTrue(cost > 0 && inv.getItem(9).isEmpty() && inv.getItem(10).isEmpty()
                        && ItemStack.matches(inv.getItem(15), new ItemStack(Items.IRON_INGOT))
                        && ItemStack.matches(inv.getItem(16), new ItemStack(Items.GOLD_INGOT)),
                "Factory did not process both lanes " + machine.saveWithId());
        return new Result(ticks, 0, cost);
    }

    @SuppressWarnings("unchecked")
    private static void tick(Site s, BlockEntity machine) {
        var state = machine.getBlockState();
        var ticker = state.getTicker(s.level(), (BlockEntityType<BlockEntity>) machine.getType());
        s.h().assertTrue(ticker != null && !machine.isRemoved(), "Lost native furnace ticker");
        ticker.tick(s.level(), s.target(), state, machine);
    }
}

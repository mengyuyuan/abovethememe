package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.entity.player.PlayerDestroyItemEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.function.Consumer;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Interrupt actual Forge placement on both sides of its snapshot handoff. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifePlacementRecoveryGameTest {
    private static void setup(GameTestHelper h, Consumer<Site> exercise) {
        arena(h, s -> {
            var world = s.level();
            var target = s.target();
            world.setBlockAndUpdate(target.below(), Blocks.STONE.defaultBlockState());
            world.removeBlock(target.above(), false);
            world.removeBlock(target, false);
            var original = world.capturedBlockSnapshots;
            h.assertTrue(original.isEmpty() && !world.captureBlockSnapshots && !world.restoringBlockSnapshots,
                    "Placement recovery test inherited an active transaction");
            try {
                exercise.accept(s);
                h.assertTrue(world.capturedBlockSnapshots == original && original.isEmpty()
                        && !world.captureBlockSnapshots && !world.restoringBlockSnapshots, "Retry leaked snapshot state");
            } finally {
                // Never leave a deliberately simulated outer capture in the shared arena.
                world.captureBlockSnapshots = false;
                world.restoringBlockSnapshots = false;
                world.capturedBlockSnapshots = original;
                original.clear();
                world.removeBlock(target.above(), false);
                world.removeBlock(target, false);
                world.removeBlock(target.below(), false);
            }
        });
    }

    private static ItemStack equip(Site s, Item donor, Item carrier) {
        var sheet = s.cut(new ItemStack(donor), "placement:" + ForgeRegistries.ITEMS.getKey(donor));
        var host = new ItemStack(carrier);
        s.h().assertTrue(ConceptItemGrafting.graftTraitOntoItem(host, sheet), "Cannot graft " + donor);
        s.miner().setItemInHand(MAIN_HAND, host);
        return host;
    }

    private static InteractionResult click(Site s) {
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(s.target()), Direction.UP, s.target().below(), false);
        var player = s.miner();
        return player.gameMode.useItemOn(player, s.level(), player.getMainHandItem(), MAIN_HAND, hit);
    }

    private static void unchanged(Site s, ItemStack host, ItemStack before) {
        s.h().assertTrue(s.miner().getMainHandItem() == host && ItemStack.matches(host, before)
                && ConceptItemGrafting.getGraftedTraitsTag(host).size() == 1, "Failed attempt changed the live carrier");
    }

    private static void spent(Site s, ItemStack host, Item carrier) {
        s.h().assertTrue(s.miner().getMainHandItem() == host && host.is(carrier) && host.getCount() == 1
                && ConceptItemGrafting.getGraftedTraitsTag(host).isEmpty(), "Successful retry did not spend exactly one power");
    }

    /** The engine must catch this deliberate failure at its native callback boundary. */
    public static final class EarlyFailure {
        private final Site site;
        int calls;
        boolean captured;

        EarlyFailure(Site site) { this.site = site; }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void destroy(PlayerDestroyItemEvent event) {
            if (event.getEntity() != site.miner() || !event.getOriginal().is(Items.CHEST)) return;
            calls++;
            var level = site.level();
            captured = level.captureBlockSnapshots && !level.capturedBlockSnapshots.isEmpty()
                    && level.getBlockEntity(site.target()) instanceof ChestBlockEntity;
            // Force a second snapshot at the same position. Only reverse order
            // restores the original water instead of an intermediate chest.
            level.setBlockAndUpdate(site.target(), Blocks.STONE.defaultBlockState());
            throw new IllegalStateException("Intentional QA interruption before Forge posts the placement");
        }
    }

    @GameTest(template = "arena", batch = "knife_place_recovery", timeoutTicks = 100)
    public static void earlyExceptionUnwindsRepeatedWritesAndBlockEntity(GameTestHelper h) {
        setup(h, s -> {
            var world = s.level();
            var original = world.capturedBlockSnapshots;
            world.setBlockAndUpdate(s.target(), Blocks.WATER.defaultBlockState());
            var water = world.getBlockState(s.target());
            var host = equip(s, Items.CHEST, Items.STICK);
            var before = host.copy();
            var failure = new EarlyFailure(s);
            MinecraftForge.EVENT_BUS.register(failure);
            try {
                h.assertTrue(click(s) == InteractionResult.FAIL && failure.calls == 1 && failure.captured,
                        "Did not interrupt a captured chest placement");
            } finally {
                MinecraftForge.EVENT_BUS.unregister(failure);
            }
            unchanged(s, host, before);
            h.assertTrue(world.capturedBlockSnapshots == original && original.isEmpty()
                    && !world.captureBlockSnapshots && !world.restoringBlockSnapshots
                    && world.getBlockState(s.target()) == water && world.getBlockEntity(s.target()) == null,
                    "Repeated writes restored the wrong state or leaked a block entity");
            h.assertTrue(click(s).consumesAction() && world.getBlockEntity(s.target()) instanceof ChestBlockEntity,
                    "Could not retry the failed chest");
            spent(s, host, Items.STICK);
            AboveTheMemeMod.LOGGER.info("PLACEMENT_UNWIND_PASS beforeEvent=chest,stone restored=water retry=chest");
        });
    }

    public static final class DoorInterruption {
        private final Site site;
        private final boolean throwing;
        int calls;
        boolean both, handedOff;

        DoorInterruption(Site site, boolean throwing) {
            this.site = site;
            this.throwing = throwing;
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void place(BlockEvent.EntityMultiPlaceEvent event) {
            if (event.getEntity() != site.miner() || event.getLevel() != site.level()) return;
            calls++;
            var changes = event.getReplacedBlockSnapshots();
            both = changes.stream().anyMatch(c -> c.getPos().equals(site.target()))
                    && changes.stream().anyMatch(c -> c.getPos().equals(site.target().above()))
                    && door(site);
            handedOff = !site.level().captureBlockSnapshots && site.level().capturedBlockSnapshots.isEmpty()
                    && site.miner().getMainHandItem().is(Items.OAK_DOOR);
            if (throwing) throw new IllegalStateException("Intentional QA interruption during multi-place notification");
            event.setCanceled(true);
        }
    }

    private static boolean door(Site s) {
        var bottom = s.level().getBlockState(s.target());
        var top = s.level().getBlockState(s.target().above());
        return bottom.is(Blocks.OAK_DOOR) && top.is(Blocks.OAK_DOOR)
                && bottom.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER
                && top.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER
                && bottom.getValue(DoorBlock.FACING) == top.getValue(DoorBlock.FACING);
    }

    private static void retryDoor(GameTestHelper h, boolean throwing) {
        setup(h, s -> {
            var world = s.level();
            var original = world.capturedBlockSnapshots;
            // A placeable carrier would immediately reveal an erroneous PASS fallback.
            var host = equip(s, Items.OAK_DOOR, Items.COBBLESTONE);
            var before = host.copy();
            var interruption = new DoorInterruption(s, throwing);
            MinecraftForge.EVENT_BUS.register(interruption);
            try {
                h.assertTrue(click(s) == InteractionResult.FAIL && interruption.calls == 1
                        && interruption.both && interruption.handedOff, "Missing real two-block placement notification");
            } finally {
                MinecraftForge.EVENT_BUS.unregister(interruption);
            }
            unchanged(s, host, before);
            h.assertTrue(world.capturedBlockSnapshots == original && original.isEmpty()
                    && !world.captureBlockSnapshots && !world.restoringBlockSnapshots
                    && world.isEmptyBlock(s.target()) && world.isEmptyBlock(s.target().above()),
                    "Door rollback left a block, host placement, or active capture");
            h.assertTrue(click(s).consumesAction() && door(s), "Door retry did not commit both halves");
            spent(s, host, Items.COBBLESTONE);
            AboveTheMemeMod.LOGGER.info("PLACEMENT_DOOR_RECOVERY_PASS reason={} rollback=both retry=both",
                    throwing ? "exception" : "cancel");
        });
    }

    @GameTest(template = "arena", batch = "knife_place_recovery", timeoutTicks = 100)
    public static void lateExceptionRestoresBothDoorHalves(GameTestHelper h) {
        retryDoor(h, true);
    }

    @GameTest(template = "arena", batch = "knife_place_recovery", timeoutTicks = 100)
    public static void lateCancellationRestoresBothDoorHalves(GameTestHelper h) {
        retryDoor(h, false);
    }

    @GameTest(template = "arena", batch = "knife_place_recovery", timeoutTicks = 100)
    public static void rejectNestedCaptureWithoutTouchingTheOuterBuffer(GameTestHelper h) {
        setup(h, s -> {
            var level = s.level();
            var outer = level.capturedBlockSnapshots;
            var host = equip(s, Items.OAK_PLANKS, Items.STICK);
            var before = host.copy();
            var marker = BlockSnapshot.create(level.dimension(), level, s.floor());
            for (int mode = 0; mode < 4; mode++) {
                boolean capturing = mode == 0 || mode == 1;
                boolean restoring = mode == 2;
                boolean occupied = mode == 1 || mode == 3;
                if (occupied) outer.add(marker);
                level.captureBlockSnapshots = capturing;
                level.restoringBlockSnapshots = restoring;
                try {
                    h.assertTrue(click(s) == InteractionResult.FAIL && level.isEmptyBlock(s.target())
                            && level.captureBlockSnapshots == capturing && level.restoringBlockSnapshots == restoring
                            && level.capturedBlockSnapshots == outer && outer.size() == (occupied ? 1 : 0)
                            && (!occupied || outer.get(0) == marker), "Outer transaction changed in mode " + mode);
                    unchanged(s, host, before);
                } finally {
                    level.captureBlockSnapshots = false;
                    level.restoringBlockSnapshots = false;
                    outer.clear();
                }
            }
            h.assertTrue(click(s).consumesAction() && level.getBlockState(s.target()).is(Blocks.OAK_PLANKS),
                    "Placement remained blocked after releasing the outer transaction");
            spent(s, host, Items.STICK);
            AboveTheMemeMod.LOGGER.info("PLACEMENT_NESTED_PASS guarded=4 buffer=preserved retry=once");
        });
    }
}

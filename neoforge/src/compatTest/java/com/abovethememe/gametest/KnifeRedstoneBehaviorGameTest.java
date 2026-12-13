package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockEssence;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeRedstoneBehaviorGameTest {
    private static ServerPlayer player(GameTestHelper h, BlockPos p) {
        var actor = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "SwitchQA"));
        actor.moveTo(p.getX() + .5, p.getY(), p.getZ() - 2.5, 0, 20);
        actor.getAbilities().instabuild = false;
        actor.getAbilities().mayBuild = true;
        return actor;
    }

    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos).add(0, .5, 0), Direction.UP, pos, false);
    }

    private static boolean click(ServerPlayer player, BlockPos pos, boolean sneak) {
        player.setShiftKeyDown(sneak);
        var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit(pos));
        Port.post(NeoForge.EVENT_BUS, event);
        return event.isCanceled();
    }

    private static void paste(GameTestHelper h, ServerPlayer player, BlockPos pos, ItemStack paper) {
        h.assertTrue(paper.getItem() instanceof JsonTraitPaperItem, "Expected a real block behavior paper");
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, paper);
        h.assertTrue(paper.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit(pos))).consumesAction()
                && paper.isEmpty() && BlockEssence.switchPaper(h.getLevel(), pos) != null, "Failed to install the switch");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    }

    private static int power(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getSignal(level, pos, Direction.WEST);
    }

    private static void clear(ServerLevel level, BlockPos... positions) {
        for (BlockPos pos : positions) {
            BlockMechanicManager.clearBlockMask(level, pos);
            level.removeBlock(pos, false);
        }
    }

    private static ItemStack cut(GameTestHelper h, ServerPlayer actor, BlockPos pos, BlockState state) {
        var level = h.getLevel();
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, state);
        var entry = BlockMechanicManager.collectBlockEntries(level, pos).stream()
                .filter(e -> e.traitBit() == BlockEssence.SWITCH).findFirst().orElseThrow();
        h.assertTrue(BlockMechanicManager.severBlockTrait(level, pos, entry.traitBit(), entry.keyId(), actor)
                        && !BlockMechanicManager.severBlockTrait(level, pos, entry.traitBit(), entry.keyId(), actor),
                "An original switch must be removable once");
        return actor.getInventory().removeItemNoUpdate(0);
    }

    @GameTest(template = "arena", batch = "knife_switch", timeoutTicks = 100)
    public static void cutLeverControlsChestAndRealLamp(GameTestHelper h) {
        var level = h.getLevel();
        var host = h.absolutePos(new BlockPos(5, 3, 5));
        var donor = host.west(3);
        var lamp = host.east();
        var actor = player(h, host);
        var paper = cut(h, actor, donor, Blocks.LEVER.defaultBlockState()
                .setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR).setValue(BlockStateProperties.POWERED, true));
        com.abovethememe.port.Port.use(level.getBlockState(donor),level, actor, InteractionHand.MAIN_HAND, hit(donor));
        h.assertTrue(power(level, donor) == 0 && !level.getBlockState(donor).getValue(BlockStateProperties.POWERED),
                "Severed lever still operates");
        level.setBlockAndUpdate(host, Blocks.CHEST.defaultBlockState());
        var chest = (ChestBlockEntity)level.getBlockEntity(host);
        chest.setItem(0, new ItemStack(Items.EMERALD, 4));
        level.setBlockAndUpdate(lamp, Blocks.REDSTONE_LAMP.defaultBlockState());
        paste(h, actor, host, paper);
        h.assertTrue(!click(actor, host, false) && power(level, host) == 0, "Ordinary chest interaction intercepted");
        h.assertTrue(click(actor, host, true) && level.getBlockState(lamp).getValue(BlockStateProperties.LIT)
                        && level.getDirectSignal(host, Direction.UP) == 15 && level.getDirectSignal(host, Direction.WEST) == 0,
                "The graft did not drive a lamp with the lever's attachment direction");
        h.runAfterDelay(22, () -> {
            h.assertTrue(power(level, host) == 15 && click(actor, host, true) && power(level, host) == 0,
                    "Lever did not latch or toggle off");
            h.runAfterDelay(6, () -> {
                h.assertTrue(!level.getBlockState(lamp).getValue(BlockStateProperties.LIT) && level.getBlockEntity(host) == chest
                        && chest.getItem(0).getCount() == 4, "Lamp or original chest inventory was not preserved");
                h.assertTrue(click(actor, host, true) && power(level, host) == 15, "Failed to switch on again");
                var entry = BlockMechanicManager.collectBlockEntries(level, host).stream()
                        .filter(e -> e.traitBit() == BlockMechanicManager.BLOCK_RECOVER_ABILITY).findFirst().orElseThrow();
                h.assertTrue(BlockMechanicManager.severBlockTrait(level, host, entry.traitBit(), entry.keyId(), actor)
                                && power(level, host) == 0 && actor.getInventory().getItem(0).getItem() instanceof JsonTraitPaperItem,
                        "Recovering a live switch left a ghost signal");
                AboveTheMemeMod.LOGGER.info("KNIFE_SWITCH lever=true lamp=true chestInventory=4 recovered=true");
                actor.getInventory().clearContent();
                chest.clearContent();
                clear(level, host, lamp, donor, donor.below());
                h.succeed();
            });
        });
    }

    @GameTest(template = "arena", batch = "knife_switch", timeoutTicks = 100)
    public static void buttonsRetainTheirSeparatePulseLengths(GameTestHelper h) {
        var level = h.getLevel();
        var stone = h.absolutePos(new BlockPos(3, 3, 5));
        var wood = stone.east(3);
        if (!level.isPositionEntityTicking(stone) || !level.isPositionEntityTicking(wood)) {
            if (h.getTick() >= 25) h.fail("Button arena not tracking projectiles");
            else h.runAfterDelay(1, () -> buttonsRetainTheirSeparatePulseLengths(h));
            return;
        }
        var actor = player(h, stone);
        level.setBlockAndUpdate(stone, Blocks.GLASS.defaultBlockState());
        level.setBlockAndUpdate(wood, Blocks.OAK_PLANKS.defaultBlockState());
        paste(h, actor, stone, BlockEssence.paper(Blocks.STONE_BUTTON.defaultBlockState()));
        paste(h, actor, wood, BlockEssence.paper(Blocks.OAK_BUTTON.defaultBlockState()));
        h.assertTrue(click(actor, stone, true) && click(actor, wood, true)
                        && power(level, stone) == 15 && power(level, wood) == 15, "Button press was not relayed");
        h.runAfterDelay(18, () -> h.assertTrue(power(level, stone) == 15 && power(level, wood) == 15, "Pulse ended early"));
        h.runAfterDelay(22, () -> h.assertTrue(power(level, stone) == 0 && power(level, wood) == 15,
                "Stone and wooden buttons should have distinct native timings"));
        h.runAfterDelay(32, () -> {
            h.assertTrue(power(level, wood) == 0, "Wood button stuck on");
            var a = new Arrow(level, stone.getX()+.5, stone.getY()+1.04, stone.getZ()+.5,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW),null);
            var b = new Arrow(level, wood.getX()+.5, wood.getY()+1.04, wood.getZ()+.5,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW),null);
            a.setNoGravity(true);
            b.setNoGravity(true);
            h.assertTrue(level.addFreshEntity(a) && level.addFreshEntity(b), "Cannot place projectiles");
            h.runAfterDelay(4, () -> {
                h.assertTrue(power(level, stone) == 0 && power(level, wood) == 15, "Only wood should respond to arrows");
                a.discard();
                b.discard();
                h.runAfterDelay(31, () -> {
                    h.assertTrue(power(level, wood) == 0, "Wood button stayed on after the arrow was removed");
                    AboveTheMemeMod.LOGGER.info("KNIFE_SWITCH stoneButton=20 oakButton=30 woodArrow=true");
                    clear(level, stone, wood);
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template = "arena", batch = "knife_switch", timeoutTicks = 120)
    public static void weightedPlateMeasuresItemsOnSlabAndStonePlateIgnoresThem(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 3, 5));
        var stone = pos.east(3);
        if (!level.isPositionEntityTicking(pos) || !level.isPositionEntityTicking(stone)) {
            if (h.getTick() >= 60) h.fail("Switch arena did not enter entity tracking");
            else h.runAfterDelay(1, () -> weightedPlateMeasuresItemsOnSlabAndStonePlateIgnoresThem(h));
            return;
        }
        var actor = player(h, pos);
        level.setBlockAndUpdate(pos, Blocks.OAK_SLAB.defaultBlockState());
        level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        paste(h, actor, pos, BlockEssence.paper(Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState()));
        paste(h, actor, stone, BlockEssence.paper(Blocks.STONE_PRESSURE_PLATE.defaultBlockState()));
        var first = new ItemEntity(level, pos.getX()+.5, pos.getY()+.5, pos.getZ()+.5, new ItemStack(Items.IRON_INGOT));
        var second = new ItemEntity(level, pos.getX()+.5, pos.getY()+.5, pos.getZ()+.5, new ItemStack(Items.GOLD_INGOT));
        var third = new ItemEntity(level, stone.getX()+.5, stone.getY()+1, stone.getZ()+.5, new ItemStack(Items.DIAMOND));
        for (ItemEntity drop : new ItemEntity[]{first, second, third}) {
            drop.setNoGravity(true);
            drop.setDeltaMovement(Vec3.ZERO);
            h.assertTrue(level.addFreshEntity(drop), "Cannot place plate test weight");
        }
        h.runAfterDelay(4, () -> {
            h.assertTrue(power(level, pos) == 2 && power(level, stone) == 0,
                    "Expected analog power 2 from two item entities, while stone ignores both");
            first.discard();
        });
        h.runAfterDelay(14, () -> {
            h.assertTrue(power(level, pos) == 1, "Did not re-measure the remaining item");
            second.discard();
        });
        h.runAfterDelay(26, () -> {
            h.assertTrue(power(level, pos) == 0 && power(level, stone) == 0, "Plate did not release");
            AboveTheMemeMod.LOGGER.info("KNIFE_SWITCH slabWeighted=2,1,0 stoneIgnoresItems=true");
            third.discard();
            clear(level, pos, stone);
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_switch", timeoutTicks = 80)
    public static void ordinaryItemTogglesAnAimedBlockWithoutReplacingIt(GameTestHelper h) {
        var level = h.getLevel();
        var host = h.absolutePos(new BlockPos(5, 3, 5));
        var actor = player(h, host);
        level.setBlockAndUpdate(host, Blocks.BARREL.defaultBlockState());
        var blockEntity = level.getBlockEntity(host);
        var paper = BlockEssence.paper(Blocks.LEVER.defaultBlockState());
        var apple = new ItemStack(Items.APPLE);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(apple, paper), "Ordinary item rejected the switch");
        actor.setItemInHand(InteractionHand.MAIN_HAND, apple);
        NativeMobMechanicEngine.castActiveSkill(actor, false);
        h.assertTrue(power(level, host) == 15 && BlockEssence.switchPaper(level, host) == null,
                "Aimed item should temporarily supply the target, not install a free switch");
        h.runAfterDelay(22, () -> {
            NativeMobMechanicEngine.castActiveSkill(actor, false);
            h.assertTrue(power(level, host) == 0 && level.getBlockEntity(host) == blockEntity && apple.getCount() == 1,
                    "Toggling off lost the host or consumed the item");
            AboveTheMemeMod.LOGGER.info("KNIFE_SWITCH held=apple aimed=barrel toggle=true");
            actor.getInventory().clearContent();
            clear(level, host);
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_switch", timeoutTicks = 80)
    public static void originalPowerSurvivesButtonPulseAndRemoval(GameTestHelper h) {
        var level = h.getLevel();
        var host = h.absolutePos(new BlockPos(5, 3, 5));
        var donor = host.west(2);
        var actor = player(h, host);
        var paper = cut(h, actor, donor, Blocks.STONE_BUTTON.defaultBlockState()
                .setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR));
        com.abovethememe.port.Port.use(level.getBlockState(donor),level, actor, InteractionHand.MAIN_HAND, hit(donor));
        h.assertTrue(!level.getBlockState(donor).getValue(BlockStateProperties.POWERED), "Severed source can still press");
        level.setBlockAndUpdate(host, Blocks.REDSTONE_BLOCK.defaultBlockState());
        paste(h, actor, host, paper);
        h.assertTrue(click(actor, host, true) && power(level, host) == 15,
                "Existing power was interrupted on press");
        h.runAfterDelay(23, () -> {
            var mounted = BlockEssence.switchPaper(level, host);
            h.assertTrue(mounted != null && mounted.contains("switchData")
                            && mounted.getCompound("switchData").getByte("power") == 0 && power(level, host) == 15,
                    "Pulse release suppressed the host's independent output");
            var entry = BlockMechanicManager.collectBlockEntries(level, host).stream()
                    .filter(e -> e.traitBit() == BlockMechanicManager.BLOCK_RECOVER_ABILITY).findFirst().orElseThrow();
            h.assertTrue(BlockMechanicManager.severBlockTrait(level, host, entry.traitBit(), entry.keyId(), actor)
                            && power(level, host) == 15 && BlockEssence.switchPaper(level, host) == null,
                    "Removing a switch must keep original power");
            actor.getInventory().clearContent();
            clear(level, host, donor, donor.below());
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_switch", timeoutTicks = 80)
    public static void daylightMatchesRealSensorAndKeepsNewModeAfterRecovery(GameTestHelper h) {
        var level = h.getLevel();
        var host = h.absolutePos(new BlockPos(5, 3, 5));
        var donor = host.west(3);
        var reference = host.above();
        var actor = player(h, host);
        var paper = cut(h, actor, donor, Blocks.DAYLIGHT_DETECTOR.defaultBlockState()
                .setValue(BlockStateProperties.INVERTED, true).setValue(BlockStateProperties.POWER, 9));
        com.abovethememe.port.Port.use(level.getBlockState(donor),level, actor, InteractionHand.MAIN_HAND, hit(donor));
        h.assertTrue(level.getBlockState(donor).getValue(BlockStateProperties.INVERTED)
                        && level.getBlockState(donor).getValue(BlockStateProperties.POWER) == 0,
                "The cut detector can still invert or power its circuit");
        level.setBlockAndUpdate(host, Blocks.STONE.defaultBlockState());
        // A vanilla detector atop the host samples exactly the same sky and weather.
        level.setBlockAndUpdate(reference, Blocks.DAYLIGHT_DETECTOR.defaultBlockState());
        com.abovethememe.port.Port.use(level.getBlockState(reference),level, actor, InteractionHand.MAIN_HAND, hit(reference));
        paste(h, actor, host, paper);
        var mounted = BlockEssence.switchPaper(level, host);
        h.assertTrue(mounted.getCompound("switchData").getBoolean("inverted")
                        && power(level, host) == power(level, reference), "The graft lost the original inverted mode");
        com.abovethememe.port.Port.use(level.getBlockState(reference),level, actor, InteractionHand.MAIN_HAND, hit(reference));
        h.assertTrue(click(actor, host, true) && !BlockEssence.source(mounted).getValue(BlockStateProperties.INVERTED)
                        && power(level, host) == power(level, reference) && level.getDirectSignal(host, Direction.UP) == 0,
                "Daylight inversion did not track the native detector");
        h.runAfterDelay(25, () -> {
            h.assertTrue(power(level, host) == power(level, reference)
                            && level.getBlockState(donor).getValue(BlockStateProperties.POWER) == 0,
                    "A detector tick restored the cut signal or ignored the mode change");
            var entry = BlockMechanicManager.collectBlockEntries(level, host).stream()
                    .filter(e -> e.traitBit() == BlockMechanicManager.BLOCK_RECOVER_ABILITY).findFirst().orElseThrow();
            h.assertTrue(BlockMechanicManager.severBlockTrait(level, host, entry.traitBit(), entry.keyId(), actor)
                            && !BlockEssence.source(StackData.getTag(actor.getInventory().getItem(0))).getValue(BlockStateProperties.INVERTED)
                            && power(level, host) == 0, "The recovered paper retained the stale mode or left a live signal");
            AboveTheMemeMod.LOGGER.info("KNIFE_SWITCH daylight=matchedNative inversion=true recovered=true");
            actor.getInventory().clearContent();
            clear(level, reference, host, donor, donor.below());
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_switch", timeoutTicks = 80)
    public static void observerDetectsOnlyFrontAndPulsesThroughBack(GameTestHelper h) {
        var level = h.getLevel();
        var host = h.absolutePos(new BlockPos(5, 3, 5));
        var donor = host.west(3);
        var actor = player(h, host);
        var paper = cut(h, actor, donor, Blocks.OBSERVER.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST));
        level.setBlockAndUpdate(host, Blocks.GLASS.defaultBlockState());
        level.setBlockAndUpdate(host.west(), Blocks.REDSTONE_LAMP.defaultBlockState());
        paste(h, actor, host, paper);
        level.setBlockAndUpdate(donor.east(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(host.north(), Blocks.STONE.defaultBlockState());
        int[] ticks = {0};
        h.onEachTick(() -> {
            if (h.getTick() >= 17) return;
            h.assertTrue(!level.getBlockState(donor).getValue(BlockStateProperties.POWERED),
                    "Original observer still registers front changes");
            if (level.getDirectSignal(host, Direction.EAST) == 0) return;
            ++ticks[0];
            h.assertTrue(h.getTick() >= 8 && h.getTick() <= 10
                            && level.getDirectSignal(host, Direction.EAST) == 15
                            && level.getBlockState(host).getSignal(level,host,Direction.EAST) == 15
                            && power(level, host) == 0 && level.getDirectSignal(host, Direction.NORTH) == 0
                            && level.getBlockState(host.west()).getValue(BlockStateProperties.LIT),
                    "Observer reacted early, used the wrong side or failed to light its output lamp");
        });
        h.runAfterDelay(6, () -> {
            // A transient change still counts, even if there is no different block on the next tick.
            level.setBlockAndUpdate(host.east(), Blocks.STONE.defaultBlockState());
            level.removeBlock(host.east(), false);
            var data = BlockEssence.switchPaper(level, host).getCompound("switchData");
            h.assertTrue(data.getLong("next") == level.getGameTime() + 2 && level.getDirectSignal(host, Direction.EAST) == 0,
                    "Front-side change did not schedule a delayed observer pulse");
        });
        h.runAfterDelay(17, () -> {
            h.assertTrue(ticks[0] == 2 && !level.getBlockState(host.west()).getValue(BlockStateProperties.LIT),
                    "Expected a single two-tick observer pulse and lamp release, measured " + ticks[0]);
            AboveTheMemeMod.LOGGER.info("KNIFE_SWITCH observerFront=east output=west duration=2");
            clear(level, host, host.north(), host.west(), donor, donor.below(), donor.east());
            h.succeed();
        });
    }

    private static void shoot(ServerLevel level, BlockPos pos, boolean arrow, double x) {
        double y = pos.getY() + 1.5, z = pos.getZ() + .5;
        var projectile = arrow ? new Arrow(level, pos.getX() + x, y, z,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW),null) : new Snowball(level, pos.getX() + x, y, z);
        projectile.setDeltaMovement(0, -1, 0);
        projectile.tick();
        projectile.discard();
    }

    @GameTest(template = "arena", batch = "knife_switch", timeoutTicks = 80)
    public static void targetUsesActualImpactPointAndProjectileTiming(GameTestHelper h) {
        var level = h.getLevel();
        var host = h.absolutePos(new BlockPos(5, 3, 5));
        var donor = host.west(3);
        var actor = player(h, host);
        var paper = cut(h, actor, donor, Blocks.TARGET.defaultBlockState());
        shoot(level, donor, true, .5);
        h.assertTrue(level.getBlockState(donor).getValue(BlockStateProperties.POWER) == 0,
                "The original target still reacted to an arrow");
        level.setBlockAndUpdate(host, Blocks.GLASS.defaultBlockState());
        paste(h, actor, host, paper);
        shoot(level, host, true, .5);
        h.assertTrue(power(level, host) == 15 && level.getDirectSignal(host, Direction.UP) == 0,
                "Center arrow did not produce a full weak signal");
        h.runAfterDelay(15, () -> {
            shoot(level, host, false, .875);
            h.assertTrue(power(level, host) == 15, "Second hit overrode an arrow pulse");
        });
        h.runAfterDelay(22, () -> {
            h.assertTrue(power(level, host) == 0, "Arrow pulse was extended by a second hit");
            shoot(level, host, false, .875);
            h.assertTrue(power(level, host) == 4, "Off-center snowball must give signal 4");
        });
        h.runAfterDelay(28, () -> h.assertTrue(power(level, host) == 4, "Short projectile pulse ended too early"));
        h.runAfterDelay(32, () -> {
            h.assertTrue(power(level, host) == 0, "Non-arrow pulse did not reset");
            AboveTheMemeMod.LOGGER.info("KNIFE_SWITCH targetArrow=15/20t snowball=4/8t");
            clear(level, host, donor, donor.below());
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_switch", timeoutTicks = 80)
    public static void heldTargetProjectsAndDetachesWithoutLeavingPower(GameTestHelper h) {
        var level = h.getLevel();
        var host = h.absolutePos(new BlockPos(5, 3, 5));
        var actor = player(h, host);
        level.setBlockAndUpdate(host, Blocks.BARREL.defaultBlockState());
        var barrel = level.getBlockEntity(host);
        var apple = new ItemStack(Items.APPLE);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(apple, BlockEssence.paper(Blocks.TARGET.defaultBlockState())),
                "Target trait was rejected by an ordinary item");
        actor.setItemInHand(InteractionHand.MAIN_HAND, apple);
        NativeMobMechanicEngine.castActiveSkill(actor, false);
        h.assertTrue(power(level, host) == 0 && BlockEssence.switchPaper(level, host) == null,
                "G should arm an aimed target without a free mount or power");
        h.runAfterDelay(23, () -> {
            shoot(level, host, true, .5);
            h.assertTrue(power(level, host) == 15, "Projected target did not detect an arrow");
            NativeMobMechanicEngine.castActiveSkill(actor, false);
            shoot(level, host, true, .5);
            h.assertTrue(power(level, host) == 0 && level.getBlockEntity(host) == barrel && apple.getCount() == 1
                            && BlockEssence.switchPaper(level, host) == null, "Detaching lost the barrel or left a target");
            AboveTheMemeMod.LOGGER.info("KNIFE_SWITCH heldTarget=apple aim=barrel detached=true");
            actor.getInventory().clearContent();
            clear(level, host);
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_switch", timeoutTicks = 80)
    public static void projectedSensorsCanBeInvertedAndRemovedWithPlainCasts(GameTestHelper h) {
        var level = h.getLevel();
        var sky = h.absolutePos(new BlockPos(3, 3, 5));
        var eye = sky.east(3);
        var reference = sky.above();
        var sunUser = player(h, sky);
        var observerUser = player(h, eye);
        level.setBlockAndUpdate(sky, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(eye, Blocks.GLASS.defaultBlockState());
        level.setBlockAndUpdate(reference, Blocks.DAYLIGHT_DETECTOR.defaultBlockState());
        var apple = new ItemStack(Items.APPLE);
        var stick = new ItemStack(Items.STICK);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(apple, BlockEssence.paper(Blocks.DAYLIGHT_DETECTOR.defaultBlockState()))
                        && ConceptItemGrafting.graftTraitOntoItem(stick, BlockEssence.paper(Blocks.OBSERVER.defaultBlockState()
                        .setValue(BlockStateProperties.FACING, Direction.EAST))), "Cannot mount sensors on held items");
        sunUser.setItemInHand(InteractionHand.MAIN_HAND, apple);
        observerUser.setItemInHand(InteractionHand.MAIN_HAND, stick);
        NativeMobMechanicEngine.castActiveSkill(sunUser, false);
        NativeMobMechanicEngine.castActiveSkill(observerUser, false);
        h.runAfterDelay(23, () -> {
            h.assertTrue(power(level, sky) == power(level, reference), "Projection does not sample daytime light");
            NativeMobMechanicEngine.castActiveSkill(sunUser, false);
            com.abovethememe.port.Port.use(level.getBlockState(reference),level, sunUser, InteractionHand.MAIN_HAND, hit(reference));
            h.assertTrue(power(level, sky) == power(level, reference), "Second plain cast did not invert daylight");
            level.setBlockAndUpdate(eye.east(), Blocks.STONE.defaultBlockState());
        });
        h.runAfterDelay(26, () -> {
            h.assertTrue(level.getDirectSignal(eye, Direction.EAST) == 15, "Projected observer missed the front change");
            NativeMobMechanicEngine.castActiveSkill(observerUser, false);
            h.assertTrue(level.getDirectSignal(eye, Direction.EAST) == 0, "Projected pulse persisted after removal");
        });
        h.runAfterDelay(46, () -> {
            NativeMobMechanicEngine.castActiveSkill(sunUser, false);
            h.assertTrue(power(level, sky) == 0 && BlockEssence.switchPaper(level, sky) == null
                            && BlockEssence.switchPaper(level, eye) == null, "Projection leaked a signal or recoverable paper");
            AboveTheMemeMod.LOGGER.info("KNIFE_SWITCH projectedDaylight=arm,invert,remove projectedObserver=hit,remove");
            sunUser.getInventory().clearContent();
            observerUser.getInventory().clearContent();
            clear(level, reference, sky, eye, eye.east());
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_switch", timeoutTicks = 80)
    public static void existingDustAndObserversReactToGraftedSwitch(GameTestHelper h) {
        var level = h.getLevel();
        var host = h.absolutePos(new BlockPos(5, 3, 5));
        var wire = host.west();
        var actor = player(h, host);
        level.setBlockAndUpdate(host, Blocks.GLASS.defaultBlockState());
        for (var p : new BlockPos[]{wire, wire.north(), wire.south()}) {
            level.setBlockAndUpdate(p.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(p, Blocks.REDSTONE_WIRE.defaultBlockState());
        }
        h.assertTrue(!level.getBlockState(wire).getValue(RedStoneWireBlock.EAST).isConnected()
                        && level.getBlockState(wire).getValue(RedStoneWireBlock.NORTH).isConnected(),
                "Expected a pre-existing north-south dust line");
        level.setBlockAndUpdate(host.north(), Blocks.OBSERVER.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.SOUTH));
        level.setBlockAndUpdate(host.east(), Blocks.GLASS.defaultBlockState());
        paste(h, actor, host.east(), BlockEssence.paper(Blocks.OBSERVER.defaultBlockState()
                .setValue(BlockStateProperties.FACING, Direction.WEST)));
        paste(h, actor, host, BlockEssence.paper(Blocks.LEVER.defaultBlockState()));
        h.assertTrue(level.getBlockState(wire).getValue(RedStoneWireBlock.EAST).isConnected(),
                "Installing a switch did not connect existing dust");
        h.runAfterDelay(6, () -> h.assertTrue(click(actor, host, true) &&
                        level.getBlockState(wire).getValue(RedStoneWireBlock.POWER) == 15,
                "Attached dust never received the switched input"));
        h.runAfterDelay(9, () -> h.assertTrue(level.getBlockState(host.north()).getValue(BlockStateProperties.POWERED)
                        && level.getDirectSignal(host.east(), Direction.WEST) == 15,
                "A virtual lever transition must reach both native and grafted observers"));
        h.runAfterDelay(13, () -> {
            var entry = BlockMechanicManager.collectBlockEntries(level, host).stream()
                    .filter(e -> e.traitBit() == BlockMechanicManager.BLOCK_RECOVER_ABILITY).findFirst().orElseThrow();
            h.assertTrue(BlockMechanicManager.severBlockTrait(level, host, entry.traitBit(), entry.keyId(), actor)
                            && !level.getBlockState(wire).getValue(RedStoneWireBlock.EAST).isConnected()
                            && level.getBlockState(wire).getValue(RedStoneWireBlock.POWER) == 0,
                    "Recovering a live switch must disconnect and unpower the dust");
            AboveTheMemeMod.LOGGER.info("KNIFE_SWITCH dustJunction=true nativeAndGraftedObserver=true");
            actor.getInventory().clearContent();
            clear(level, host, host.east(), host.north(), wire, wire.north(), wire.south(),
                    wire.below(), wire.north().below(), wire.south().below());
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_switch", timeoutTicks = 80)
    public static void severedPowerBlockStillAcceptsDirectionalLever(GameTestHelper h) {
        var level = h.getLevel();
        var host = h.absolutePos(new BlockPos(5, 3, 5));
        var actor = player(h, host);
        level.setBlockAndUpdate(host, Blocks.REDSTONE_BLOCK.defaultBlockState());
        var powerEntry = BlockMechanicManager.collectBlockEntries(level, host).stream()
                .filter(e -> e.traitBit() == BlockMechanicManager.BLOCK_SPECIAL && e.keyId().equals("redstone"))
                .findFirst().orElseThrow();
        h.assertTrue(power(level, host) == 15 && BlockMechanicManager.severBlockTrait(level, host,
                        powerEntry.traitBit(), powerEntry.keyId(), actor) && power(level, host) == 0,
                "Original constant power was not cut");
        actor.getInventory().clearContent();
        paste(h, actor, host, BlockEssence.paper(Blocks.LEVER.defaultBlockState()
                .setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR)));
        h.assertTrue(power(level, host) == 0 && click(actor, host, true)
                        && power(level, host) == 15 && level.getDirectSignal(host, Direction.UP) == 15
                        && level.getDirectSignal(host, Direction.NORTH) == 0,
                "A severed host suppressed the replacement switch or lost its direction");
        var sheet = BlockMechanicManager.collectBlockEntries(level, host).stream()
                .filter(e -> e.traitBit() == BlockMechanicManager.BLOCK_RECOVER_ABILITY).findFirst().orElseThrow();
        h.assertTrue(BlockMechanicManager.severBlockTrait(level, host, sheet.traitBit(), sheet.keyId(), actor)
                        && power(level, host) == 0 && level.getDirectSignal(host, Direction.UP) == 0
                        && BlockMechanicManager.hasFlag(level, host, BlockMechanicManager.BLOCK_SPECIAL),
                "Removing the overlay brought back the original constant power");
        AboveTheMemeMod.LOGGER.info("KNIFE_SWITCH severedPowerBlock=15,0,15,0");
        actor.getInventory().clearContent();
        clear(level, host);
        h.succeed();
    }
}

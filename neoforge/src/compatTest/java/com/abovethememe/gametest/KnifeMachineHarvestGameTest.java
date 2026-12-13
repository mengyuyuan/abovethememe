package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockAmbience;
import com.abovethememe.core.conceptknife.BlockEssence;
import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.item.JsonTraitPaperItem.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeMachineHarvestGameTest {
    private static ServerPlayer player(ServerLevel level, BlockPos pos) {
        var player = PortFixtures.rider(level, new GameProfile(UUID.randomUUID(), "HarvestQA"));
        player.setGameMode(GameType.SURVIVAL);
        player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + 1.5, 0, 0);
        return player;
    }

    private static void paste(GameTestHelper h, ServerPlayer actor, BlockPos pos, ItemStack paper) {
        actor.setShiftKeyDown(true);
        actor.setItemInHand(MAIN_HAND, paper);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        h.assertTrue(paper.getItem().useOn(new UseOnContext(actor, MAIN_HAND, hit)).consumesAction()
                        && paper.getCount() == (actor.isCreative() ? 1 : 0), "Paper installation or cost changed");
        actor.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
        actor.setShiftKeyDown(false);
    }

    private record Setup(ServerLevel level, BlockPos pos, ServerPlayer actor, FurnaceBlockEntity machine) {
        List<ItemEntity> drops() {
            return level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1), e -> !e.isRemoved());
        }

        List<ItemStack> collect() {
            var entities = drops();
            var stacks = entities.stream().map(e -> StackData.load(StackData.save(e.getItem(), new CompoundTag()))).toList();
            entities.forEach(ItemEntity::discard);
            return stacks;
        }

        void intact(GameTestHelper h) {
            h.assertTrue(drops().isEmpty() && actor.getInventory().isEmpty()
                            && BlockUiGraftManager.getVirtualBlockEntity(level, pos) == machine
                            && !machine.isRemoved() && machine.getItem(0).is(Items.RAW_IRON)
                            && machine.saveWithId(com.abovethememe.port.Port.registries()).getShort("CookTime") == 198 && hasGraftFlag(level, pos, GRAFT_ABILITY),
                    "Failed harvest changed inventory, detached abilities or dropped a paper");
        }

        void detached(GameTestHelper h) {
            h.assertTrue(BlockUiGraftManager.getServerGraft(level, pos) == null
                            && BlockUiGraftManager.getVirtualBlockEntity(level, pos) == null
                            && !hasGraftFlag(level, pos, GRAFT_ABILITY) && actor.getInventory().isEmpty(),
                    "Stale mount, skill or second delivery in inventory");
        }
    }

    private static Setup setup(GameTestHelper h, Block host, boolean creativeInstall) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5, 4, 5));
        var source = pos.west(3);
        var actor = player(level, pos);
        level.setBlockAndUpdate(pos, host.defaultBlockState());
        if (host == Blocks.BARREL) ((Container)level.getBlockEntity(pos)).setItem(0, new ItemStack(Items.EMERALD, 5));
        level.setBlockAndUpdate(source, Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.LIT, true));
        var flame = collectBlockEntries(level, source).stream().filter(e -> e.traitBit() == BlockEssence.AMBIENT)
                .findFirst().orElseThrow();
        h.assertTrue(severBlockTrait(level, source, flame.traitBit(), flame.keyId(), actor), "Could not separate flame");
        actor.getInventory().clearContent();
        h.assertTrue(severBlockTrait(level, source, BLOCK_UI, "ui_graft", actor), "Could not cut furnace");
        var paper = actor.getInventory().removeItemNoUpdate(0);
        clearBlockMask(level, source);
        level.removeBlock(source, false);
        if (creativeInstall) actor.setGameMode(GameType.CREATIVE);
        paste(h, actor, pos, paper);
        paste(h, actor, pos, createEffectTraitPaper(ResourceLocation.tryParse("minecraft:speed"), 1, 347, "Harvest"));
        var mount = BlockUiGraftManager.getServerGraft(level, pos);
        var data = mount.toTag();
        h.assertTrue(mount.returnable == !creativeInstall
                        && BlockUiGraftManager.UiGraftRecord.fromTag(data).returnable == !creativeInstall,
                "Saved machine forgot whether installation spent a paper");
        data.remove("returnable");
        h.assertTrue(BlockUiGraftManager.UiGraftRecord.fromTag(data).returnable, "Legacy mount became unrecoverable");
        // Populate the live machine *after* installation. A stale copy of the original paper cannot pass.
        var machine = (FurnaceBlockEntity)BlockUiGraftManager.getVirtualBlockEntity(level, pos);
        machine.setItem(0, new ItemStack(Items.RAW_IRON));
        var state = machine.saveWithFullMetadata(com.abovethememe.port.Port.registries());
        state.putShort("BurnTime", (short)13);
        state.putShort("CookTime", (short)198);
        state.putShort("CookTimeTotal", (short)200);
        machine.loadWithComponents(state,com.abovethememe.port.Port.registries());
        var setup = new Setup(level, pos, actor, machine);
        setup.intact(h);
        return setup;
    }

    private static int count(List<ItemStack> drops, Item item) {
        return drops.stream().filter(st -> st.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private static ItemStack sheet(GameTestHelper h, List<ItemStack> drops, String kind) {
        var matches = drops.stream().filter(st -> st.getItem() instanceof JsonTraitPaperItem && StackData.hasTag(st)
                && kind.equals(StackData.getTag(st).getString(TAG_PAPER_KIND))).toList();
        h.assertTrue(matches.size() == 1 && matches.get(0).getCount() == 1, "Expected one " + kind + " in " + drops);
        return matches.get(0);
    }

    private static List<ItemStack> harvest(GameTestHelper h, Setup s) {
        h.assertTrue(s.actor.gameMode.destroyBlock(s.pos) && s.level.isEmptyBlock(s.pos), "Barrel removal failed");
        s.detached(h);
        var drops = s.collect();
        h.assertTrue(count(drops, Items.BARREL) == 1 && count(drops, Items.EMERALD) == 5
                        && count(drops, Items.RAW_IRON) == 0 && drops.stream().mapToInt(ItemStack::getCount).sum() == 8,
                "Expected barrel, five emeralds and two papers without loose furnace inputs, got " + drops);
        sheet(h, drops, KIND_BLOCK_UI);
        sheet(h, drops, KIND_EFFECT);
        return drops;
    }

    @GameTest(template="arena", batch="machine_harvest", timeoutTicks=100)
    public static void liveMachineAndPowerSurviveRealHarvest(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var s = setup(h, Blocks.BARREL, false);
            var drops = harvest(h, s);
            var paper = sheet(h, drops, KIND_BLOCK_UI);
            h.assertTrue(StackData.getTag(paper).getBoolean(BlockUiGraftManager.MUTED)
                            && BlockAmbience.carriedMachine(StackData.getTag(paper)) == null, "Harvest duplicated the severed flame");
            var at = s.pos.east(2);
            s.level.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
            paste(h, s.actor, at, paper);
            paste(h, s.actor, at, sheet(h, drops, KIND_EFFECT));
            var furnace = (FurnaceBlockEntity)BlockUiGraftManager.getVirtualBlockEntity(s.level, at);
            var save = furnace.saveWithId(com.abovethememe.port.Port.registries());
            h.assertTrue(furnace != s.machine && furnace.getItem(0).is(Items.RAW_IRON)
                            && furnace.getItem(0).getCount() == 1 && save.getShort("BurnTime") == 13
                            && save.getShort("CookTime") == 198 && furnace.getBlockState().getValue(BlockStateProperties.LIT),
                    "Live contents, fuel, lit state or progress lost on remount");
            s.actor.setShiftKeyDown(true);
            var hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.NORTH, at, false);
            Port.post(NeoForge.EVENT_BUS, new PlayerInteractEvent.RightClickBlock(s.actor, MAIN_HAND, at, hit));
            var effect = s.actor.getEffect(MobEffects.MOVEMENT_SPEED);
            h.assertTrue(effect != null && effect.getDuration() == 347 && effect.getAmplifier() == 1,
                    "Returned skill no longer executes with its original strength and duration");
            h.runAfterDelay(7, () -> {
                h.assertTrue(furnace.getItem(0).isEmpty() && furnace.getItem(2).is(Items.IRON_INGOT)
                                && furnace.getItem(2).getCount() == 1 && s.drops().isEmpty(),
                        "Remounted smelting did not finish exactly once or late refund appeared");
                BlockUiGraftManager.clearGraft(s.level, at);
                clearBlockMask(s.level, at);
                s.level.removeBlock(at, false);
                s.actor.removeEffect(MobEffects.MOVEMENT_SPEED);
                AboveTheMemeMod.LOGGER.info("MACHINE_HARVEST_PASS barrel=1 emeralds=5 papers=2 cooked=1 speed=347");
                h.succeed();
            });
        });
    }

    public static final class BreakProbe {
        private final Setup setup;
        private final boolean deny;
        private int calls;
        BreakProbe(Setup setup, boolean deny) { this.setup = setup; this.deny = deny; }

        @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
        public void onBreak(BlockEvent.BreakEvent event) {
            if (event.getPlayer() != setup.actor || !event.getPos().equals(setup.pos)) return;
            calls++;
            if (deny) event.setCanceled(true);
        }
    }

    @GameTest(template="arena", batch="machine_harvest", timeoutTicks=80)
    public static void lateCancellationAndVanillaVetoDoNotAuthorizeSameTickReplacement(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            for (boolean deny : new boolean[]{true, false}) {
                // GameMasterBlock rejects survival removal *after* Forge has accepted the break event.
                var host = deny ? Blocks.BARREL : Blocks.COMMAND_BLOCK;
                var s = setup(h, host, false);
                var probe = new BreakProbe(s, deny);
                NeoForge.EVENT_BUS.register(probe);
                try {
                    h.assertTrue(!s.actor.gameMode.destroyBlock(s.pos) && probe.calls == 1 && s.level.getBlockState(s.pos).is(host),
                            "Expected exactly one NeoForge event and no removal, cancel=" + deny);
                } finally {
                    NeoForge.EVENT_BUS.unregister(probe);
                }
                s.intact(h);
                s.level.setBlockAndUpdate(s.pos, Blocks.STONE.defaultBlockState());
                s.detached(h);
                var replaced = s.collect();
                h.assertTrue(replaced.stream().noneMatch(st -> st.getItem() instanceof JsonTraitPaperItem)
                                && count(replaced, Items.RAW_IRON) == 1 && count(replaced, Items.EMERALD) == (deny ? 5 : 0),
                        "Replacement reused a failed harvest or lost loose contents " + replaced);
                s.level.removeBlock(s.pos, false);
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="machine_harvest", timeoutTicks=80)
    public static void otherViewerPreventsHarvestUntilMenuCloses(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var s = setup(h, Blocks.BARREL, false);
            var viewer = player(s.level, s.pos);
            try {
                BlockUiGraftManager.openGraftedUi(s.level, viewer, s.pos, MAIN_HAND, null);
                h.assertTrue(viewer.containerMenu instanceof FurnaceMenu, "Wrong mounted menu " + viewer.containerMenu);
                h.assertTrue(BlockUiGraftManager.isMountedOpen(s.level, s.pos), "Missing active menu");
                h.assertTrue(!BlockUiGraftManager.canHarvest(s.level, s.pos, s.actor), "Open menu permitted harvest");
                h.assertTrue(!s.actor.gameMode.destroyBlock(s.pos)
                                && viewer.containerMenu instanceof FurnaceMenu && s.level.getBlockState(s.pos).is(Blocks.BARREL),
                        "Open furnace did not protect its mount");
                s.intact(h);
            } finally {
                viewer.closeContainer();
            }
            harvest(h, s);
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="machine_harvest", timeoutTicks=80)
    public static void creativeInstallationOrCreativeRemovalDoesNotMintPapers(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            for (boolean installed : new boolean[]{true, false}) {
                var s = setup(h, Blocks.BARREL, installed);
                s.actor.setGameMode(installed ? GameType.SURVIVAL : GameType.CREATIVE);
                h.assertTrue(s.actor.gameMode.destroyBlock(s.pos) && s.level.isEmptyBlock(s.pos), "Creative case did not remove barrel");
                s.detached(h);
                var drops = s.collect();
                h.assertTrue(drops.stream().noneMatch(st -> st.getItem() instanceof JsonTraitPaperItem)
                                && count(drops, Items.RAW_IRON) == 1 && count(drops, Items.EMERALD) == 5
                                && count(drops, Items.BARREL) == (installed ? 1 : 0),
                        "Creative installation=" + installed + " duplicated a paper or lost contents " + drops);
            }
            h.succeed();
        });
    }
}

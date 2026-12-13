package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.BladeRules;
import com.abovethememe.core.conceptknife.ConceptBladeAttachment;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** Use vanilla server interaction paths, including creative count restoration, instead of invoking apply(). */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeCreativeRulesGameTest {
    private static final int KNIFE = 11;
    private static final int DONOR = 12;

    private static final class Tester extends FakePlayer {
        String feedback = "";
        Tester(GameTestHelper h) {
            super(h.getLevel(), new GameProfile(UUID.randomUUID(), "RuleHands"));
        }
        @Override public void displayClientMessage(Component message, boolean overlay) {
            if (overlay) feedback = message.getString();
        }
    }

    private static Tester player(GameTestHelper h, GameType mode) {
        var user = new Tester(h);
        user.setGameMode(mode);
        user.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5, 3, 5))));
        user.getInventory().setItem(KNIFE, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        h.assertTrue(user.gameMode.getGameModeForPlayer() == mode && user.isCreative() == (mode == GameType.CREATIVE),
                "Fixture did not enter " + mode);
        return user;
    }

    private static ItemStack cut(GameTestHelper h, ServerPlayer user, int mode, int slot, BlockPos pos,
                                 String key, String resultKey) {
        int id = mode == MODE_CONTAINER_SLOT ? 100000 + slot : mode == MODE_SELF ? user.getId() : -1;
        var request = new SeverTraitRequestPacket(mode, id, pos, KIND_RULE, 0, key, 0);
        ConceptKnifeDispatcher.handleTraitSeverRequest(user, request);
        ConceptKnifeDispatcher.handleTraitSeverRequest(user, request);
        var inventory = user.getInventory();
        int count = 0;
        for (int i = 0; i < 36; i++) {
            var stack = inventory.getItem(i);
            if (resultKey.equals(ConceptRules.key(stack))) count += stack.getCount();
        }
        h.assertTrue(count == 1,
                "Expected exactly one response for " + key + " after replay");
        for (int i = 0; i < 36; i++) {
            if (ConceptRules.key(inventory.getItem(i)).equals(resultKey))
                return StackData.load(StackData.serializeNBT(inventory.removeItemNoUpdate(i)));
        }
        throw new AssertionError("Missing " + resultKey);
    }

    private static ItemStack fromSlot(GameTestHelper h, ServerPlayer user, int slot, String key) {
        return cut(h, user, MODE_CONTAINER_SLOT, slot, BlockPos.ZERO, key, key);
    }

    private static void attach(GameTestHelper h, ServerPlayer player, int slot, ItemStack sheet) {
        var menu = player.inventoryMenu;
        h.assertTrue(menu.getCarried().isEmpty(), "Cursor already held an item");
        menu.setCarried(sheet);
        menu.clicked(slot, 1, ClickType.PICKUP, player);
        h.assertTrue(menu.getCarried().isEmpty() && sheet.isEmpty(), "Right-click left an extra paper on the cursor");
    }

    private static void exhausted(GameTestHelper h, ServerPlayer user) {
        h.assertTrue(user.getMainHandItem().isEmpty() && user.inventoryMenu.getCarried().isEmpty()
                        && user.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get()) == 0,
                user.gameMode.getGameModeForPlayer() + " restored the consumed rule paper");
    }

    private static void eyesAndPigment(GameTestHelper h, GameType mode) {
        CarrierArena.whenTracking(h, () -> {
            var user = player(h, mode);
            var level = h.getLevel();
            var knife = user.getInventory().getItem(KNIFE);
            var sheet = fromSlot(h, user, KNIFE, "blade:read");
            h.assertTrue(BladeRules.lacks(knife, "read"), "Cutting in a player inventory left the knife intact");
            var byName = new AnvilUpdateEvent(new ItemStack(Items.STICK), ItemStack.EMPTY, "Blade", 0, user);
            var direct = new AnvilUpdateEvent(new ItemStack(Items.STICK), knife, "", 0, user);
            Port.post(NeoForge.EVENT_BUS, byName);
            Port.post(NeoForge.EVENT_BUS, direct);
            h.assertTrue(!ConceptBladeAttachment.isAttached(byName.getOutput())
                            && !ConceptBladeAttachment.isAttached(direct.getOutput()),
                    "Anvil laundered a missing blade rule");
            user.setItemInHand(MAIN_HAND, sheet);
            h.assertTrue(user.gameMode.useItem(user, level, sheet, MAIN_HAND).consumesAction()
                            && ConceptRules.entries(ConceptRules.self(user)).stream().anyMatch(e -> e.keyId().equals("blade:eyes")),
                    "Using the read sheet in air did not enable the gaze");
            exhausted(h, user);
            var back = cut(h, user, MODE_SELF, 0, BlockPos.ZERO, "blade:eyes", "blade:read");
            attach(h, user, KNIFE, back);
            h.assertTrue(!BladeRules.altered(knife) && knife.is(ModItems.CONCEPT_KNIFE.get()), "Could not repair the original knife");
            user.getInventory().setItem(DONOR, new ItemStack(Items.BLUE_DYE));
            var row = ConceptRules.entries(ConceptRules.item(user, MODE_CONTAINER_SLOT, user.getInventory().getItem(DONOR)))
                    .stream().filter(e -> e.keyId().startsWith("reaction:pigment:")).findFirst().orElseThrow();
            var dye = fromSlot(h, user, DONOR, row.keyId());
            h.assertTrue(user.getInventory().countItem(Items.BLUE_DYE) == 0, "Pigment donor was retained");
            user.setItemInHand(MAIN_HAND, dye);
            var pig = h.spawnWithNoFreeWill(EntityType.PIG, 5, 3, 6);
            try {
                h.assertTrue(user.interactOn(pig, MAIN_HAND).consumesAction()
                                && SeveredCapabilityProvider.get(pig).orElseThrow().getPigment() >= 0,
                        "Vanilla entity interaction lost the graft");
                exhausted(h, user);
            } finally { pig.discard(); }
            h.succeed();
        });
    }

    private static void rainAndKnife(GameTestHelper h, GameType mode) {
        CarrierArena.whenTracking(h, () -> {
            var user = player(h, mode);
            var level = h.getLevel();
            var base = h.absolutePos(new BlockPos(6, 3, 5));
            var knife = user.getInventory().getItem(KNIFE);
            var edge = fromSlot(h, user, KNIFE, "blade:edge");
            var rain = ConceptRules.paper("process:rain", "Rain", "Rain");
            StackData.getOrCreateTag(rain).putInt("time", 120);
            user.getInventory().setItem(DONOR, rain);
            attach(h, user, DONOR, edge);
            h.assertTrue(StackData.getTag(rain).getBoolean("blade") && BladeRules.lacks(knife, "edge"),
                    "Attaching the blade to a process in a slot failed");
            // One knife only. The missing edge must not lock its own recovery, even before rain starts.
            var again = cut(h, user, MODE_CONTAINER_SLOT, DONOR, BlockPos.ZERO, "blade:drops", "blade:edge");
            h.assertFalse(StackData.getTag(rain).getBoolean("blade"), "Remaining rain still has a duplicated edge");
            attach(h, user, DONOR, again);
            user.setItemInHand(MAIN_HAND, user.getInventory().removeItemNoUpdate(DONOR));
            var hit = new BlockHitResult(Vec3.atBottomCenterOf(base).add(0, 1, 0), Direction.UP, base, false);
            level.setBlockAndUpdate(base, Blocks.STONE.defaultBlockState());
            try {
                h.assertTrue(user.gameMode.useItemOn(user, level, user.getMainHandItem(), MAIN_HAND, hit).consumesAction(),
                        "Vanilla useItemOn rejected a rain paper");
                exhausted(h, user);
                h.assertTrue(ConceptRules.entries(ConceptRules.block(user, base)).stream()
                        .anyMatch(e -> e.keyId().equals("blade:drops")), "Rain in the world lost its edge");
                var recovered = cut(h, user, MODE_BLOCK, 0, base, "blade:drops", "blade:edge");
                attach(h, user, KNIFE, recovered);
                h.assertTrue(!BladeRules.altered(knife) && user.getInventory().countItem(ModItems.CONCEPT_KNIFE.get()) == 1,
                        "Recovery changed knife count or did not restore the edge");
                var remainder = cut(h, user, MODE_BLOCK, 0, base, "process:rain", "process:rain");
                h.assertTrue(StackData.getTag(remainder).getInt("time") == 120 && !StackData.getTag(remainder).getBoolean("blade"),
                        "Returning rain duplicated its edge or consumed unelapsed time");
            } finally { level.removeBlock(base, false); }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="knife_real_rules", timeoutTicks=120)
    public static void movingKnifeToCursorAndCloningPlayerPreserveMissingParts(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var user = player(h, GameType.SURVIVAL);
            var sheet = fromSlot(h, user, KNIFE, "blade:read");
            user.getInventory().setItem(DONOR, new ItemStack(Items.PAPER));
            user.inventoryMenu.clicked(KNIFE, 0, ClickType.PICKUP, user);
            h.assertTrue(user.getInventory().getItem(KNIFE).isEmpty() && BladeRules.blind(user),
                    "Moving the only knife to the cursor restored its missing read ability");
            ConceptKnifeDispatcher.handleTraitSeverRequest(user, new SeverTraitRequestPacket(MODE_CONTAINER_SLOT,
                    100000 + DONOR, BlockPos.ZERO, KIND_RULE, 0, "reaction:fibre", 0));
            h.assertTrue(user.getInventory().getItem(DONOR).is(Items.PAPER), "A cursor knife bypassed its missing part");
            user.inventoryMenu.clicked(KNIFE, 0, ClickType.PICKUP, user);
            user.setItemInHand(MAIN_HAND, sheet);
            user.gameMode.useItem(user, h.getLevel(), sheet, MAIN_HAND);
            exhausted(h, user);

            var next = new FakePlayer(h.getLevel(), user.getGameProfile());
            next.setGameMode(GameType.SURVIVAL);
            next.moveTo(user.position());
            var original = user.getInventory().removeItemNoUpdate(KNIFE);
            Port.post(NeoForge.EVENT_BUS, new PlayerEvent.Clone(next, user, true));
            next.getInventory().setItem(KNIFE, original);
            var returned = cut(h, next, MODE_SELF, 0, BlockPos.ZERO, "blade:eyes", "blade:read");
            attach(h, next, KNIFE, returned);
            h.assertTrue(!BladeRules.altered(original), "The eye token no longer fit its original knife after cloning");
            h.succeed();
        });
    }

    private static void offhandRepair(GameTestHelper h, GameType mode) {
        CarrierArena.whenTracking(h, () -> {
            var user = player(h, mode);
            var level = h.getLevel();
            var read = fromSlot(h, user, KNIFE, "blade:read");
            user.setItemInHand(MAIN_HAND, read);
            user.setShiftKeyDown(true);
            for (int count : new int[]{1, 2}) {
                var wrong = new ItemStack(Items.STICK, count);
                user.setItemInHand(OFF_HAND, wrong);
                user.feedback = "";
                user.gameMode.useItem(user, level, read, MAIN_HAND);
                h.assertTrue(!user.feedback.isEmpty() && read.getCount()==1 && user.getMainHandItem()==read
                                && user.getOffhandItem()==wrong && wrong.getCount()==count && !StackData.hasTag(wrong)
                                && ConceptRules.entries(ConceptRules.self(user)).stream().noneMatch(e -> e.keyId().equals("blade:eyes")),
                        "Invalid " + count + "-item target silently consumed a sheet or fell through to self");
            }
            var knife = user.getInventory().removeItemNoUpdate(KNIFE);
            user.setItemInHand(OFF_HAND, knife);
            user.gameMode.useItem(user, level, read, MAIN_HAND);
            exhausted(h, user);
            h.assertTrue(!BladeRules.altered(knife) && user.getOffhandItem()==knife, "Offhand knife did not recover");
            user.getInventory().setItem(KNIFE, knife);
            user.setItemInHand(OFF_HAND, ItemStack.EMPTY);
            var edge = fromSlot(h, user, KNIFE, "blade:edge");
            var rain = ConceptRules.paper("process:rain", "Rain", "Rain");
            StackData.getOrCreateTag(rain).putInt("time", 120);
            user.setItemInHand(OFF_HAND, rain);
            user.setItemInHand(MAIN_HAND, edge);
            user.gameMode.useItem(user, level, edge, MAIN_HAND);
            h.assertTrue(user.getMainHandItem().isEmpty() && StackData.getTag(rain).getBoolean("blade"),
                    "Offhand rain did not receive the edge");
            user.setShiftKeyDown(false);
            user.setItemInHand(OFF_HAND, ItemStack.EMPTY);
            user.getInventory().setItem(DONOR, rain);
            ConceptKnifeDispatcher.handleTraitSeverRequest(user, new SeverTraitRequestPacket(MODE_CONTAINER_SLOT,
                    DONOR, BlockPos.ZERO, SeverTraitRequestPacket.ACTION_OPEN_CONTAINER_SLOT, 1, "", 0));
            var recovered = cut(h, user, MODE_CONTAINER_SLOT, DONOR, BlockPos.ZERO, "blade:drops", "blade:edge");
            h.assertTrue(!StackData.getTag(rain).getBoolean("blade") && recovered.getCount()==1,
                    "Inventory paper dissection did not transfer exactly one edge");
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="knife_real_rules", timeoutTicks=120)
    public static void creativeOffhandRepairWithoutClientSlotClicks(GameTestHelper h) { offhandRepair(h, GameType.CREATIVE); }

    @GameTest(template="arena", batch="knife_real_rules", timeoutTicks=120)
    public static void survivalOffhandRepairWithoutClientSlotClicks(GameTestHelper h) { offhandRepair(h, GameType.SURVIVAL); }

    @GameTest(template="arena", batch="knife_real_rules", timeoutTicks=120)
    public static void creativeAirAndEntityConsumeOnePaper(GameTestHelper h) { eyesAndPigment(h, GameType.CREATIVE); }

    @GameTest(template="arena", batch="knife_real_rules", timeoutTicks=120)
    public static void survivalAirAndEntityConsumeOnePaper(GameTestHelper h) { eyesAndPigment(h, GameType.SURVIVAL); }

    @GameTest(template="arena", batch="knife_real_rules", timeoutTicks=120)
    public static void creativeRainReturnsTheOnlyKnifeEdge(GameTestHelper h) { rainAndKnife(h, GameType.CREATIVE); }

    @GameTest(template="arena", batch="knife_real_rules", timeoutTicks=120)
    public static void survivalRainReturnsTheOnlyKnifeEdge(GameTestHelper h) { rainAndKnife(h, GameType.SURVIVAL); }
}

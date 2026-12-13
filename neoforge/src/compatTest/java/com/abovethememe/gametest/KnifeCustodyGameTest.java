package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import com.abovethememe.core.authorbrush.AuthorBrushEvents;
import com.abovethememe.core.conceptknife.*;
import com.abovethememe.core.kindness.KindnessManager;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.world.KindnessWorldData;
import com.abovethememe.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

import static com.abovethememe.gametest.KnifeRuleGameTest.actor;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeCustodyGameTest {
    private static final String BATCH = "knife_custody";

    private static ItemStack knife() {
        var knife = StackData.setHoverName(new ItemStack(ModItems.CONCEPT_KNIFE.get()), Component.literal("Original"));
        StackData.getOrCreateTag(knife).putString("custody_marker", "preserve");
        return knife;
    }

    private static ItemStack host(Item item) {
        var stack = new ItemStack(item);
        ConceptBladeAttachment.attach(stack, knife());
        return stack;
    }

    private static ItemStack poison() {
        return JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.tryParse("minecraft:poison"), 0, 100, "test");
    }

    private static void die(GameTestHelper h, ServerPlayer p, boolean canCut) {
        h.assertFalse(h.getLevel().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY), "Expected world keepInventory off");
        p.setHealth(0);
        var damage = p.level().damageSources().generic();
        var death = new LivingDeathEvent(p, damage);
        Port.post(NeoForge.EVENT_BUS, death);
        h.assertFalse(death.isCanceled(), "Death was canceled");
        var drops = new ArrayList<ItemEntity>();
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            var stack = p.getInventory().removeItemNoUpdate(i);
            if (!stack.isEmpty()) drops.add(new ItemEntity(p.level(), p.getX(), p.getY(), p.getZ(), stack));
        }
        Port.post(NeoForge.EVENT_BUS, new LivingDropsEvent(p, damage, drops,true));
        h.assertTrue(drops.isEmpty(), "A retained item also dropped");
        h.assertTrue(p.getPersistentData().getBoolean(ConceptKnifeDispatcher.TAG_KEEP_KNIFE_ON_RESPAWN) == canCut,
                "Wrong death-screen cut flag");
        h.assertTrue(ConceptKnifeDispatcher.canSeverDeath(p) == canCut, "Wrong server cut permission");
    }

    private static ServerPlayer respawn(GameTestHelper h, ServerPlayer original) {
        var next = new FakePlayer(h.getLevel(), original.getGameProfile());
        next.setGameMode(GameType.SURVIVAL);
        next.moveTo(original.position());
        h.assertTrue(next.getUUID().equals(original.getUUID()), "Respawn must share the same vault");
        Port.post(NeoForge.EVENT_BUS, new PlayerEvent.Clone(next, original, true));
        Port.post(NeoForge.EVENT_BUS, new PlayerEvent.PlayerRespawnEvent(next, false));
        h.assertFalse(next.getPersistentData().getBoolean(ConceptKnifeDispatcher.TAG_KEEP_KNIFE_ON_RESPAWN),
                "Stale death flag");
        return next;
    }

    @GameTest(template="arena", batch=BATCH, timeoutTicks=100)
    public static void personalKeepAndSoulboundReturnExactlyOneOriginal(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            for (int mask = 0; mask < 4; mask++) {
                var p = actor(h);
                var stack = knife();
                if ((mask & 1) != 0) AuthorAnnotationManager.applyExtendedAnnotation(stack, "归位防毁", "", p.getUUID());
                p.setItemInHand(MAIN_HAND, stack);
                if ((mask & 2) != 0) SeveredCapabilityProvider.get(p).orElseThrow()
                        .addBorrowedBioPassive(EntityConceptRulesHandler.BIO_KEEP_INVENTORY);
                var expected = stack.copy();
                die(h, p, true);
                h.assertTrue(EntityConceptRulesHandler.keepsInventoryOnDeath(p) == ((mask & 2) != 0), "Missing keep control");
                h.assertTrue(p.getPersistentData().contains(AuthorAnnotationManager.TAG_SOULBOUND_VAULT) == (mask == 1),
                        "Vault and snapshot both claimed one item, case " + mask);
                var next = respawn(h, p);
                h.assertTrue(next.getInventory().countItem(ModItems.CONCEPT_KNIFE.get()) == 1
                        && ItemStack.matches(next.getMainHandItem(), expected), "Lost or copied original, case " + mask);
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch=BATCH, timeoutTicks=100)
    public static void fullBackpackAndOffhandKeepAllOriginals(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var p = actor(h);
            for (int i = 0; i < 37; i++) {
                var stack = knife();
                StackData.getOrCreateTag(stack).putInt("ordinal", i);
                p.getInventory().setItem(i == 36 ? Inventory.SLOT_OFFHAND : i, stack);
            }
            die(h, p, true);
            var next = respawn(h, p);
            h.assertTrue(next.getInventory().countItem(ModItems.CONCEPT_KNIFE.get()) == 37
                    && next.getOffhandItem().is(ModItems.CONCEPT_KNIFE.get()), "Missing the 37th item");
            for (int i = 0; i < 37; i++) {
                var expected = knife();
                StackData.getOrCreateTag(expected).putInt("ordinal", i);
                h.assertTrue(ItemStack.matches(expected, next.getInventory().getItem(i == 36 ? Inventory.SLOT_OFFHAND : i)),
                        "Original item lost or changed at " + i);
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch=BATCH, timeoutTicks=100)
    public static void partialCreativeMergeAndFullOffhandDoNotVoidOverflow(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var p = actor(h);
            p.setGameMode(GameType.CREATIVE);
            for (int i = 0; i < 36; i++) p.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
            p.setItemInHand(MAIN_HAND, new ItemStack(Items.OAK_PLANKS, 63));
            ConceptBladeAttachment.returnKeptItem(p, new ItemStack(Items.OAK_PLANKS, 8));
            h.assertTrue(p.getMainHandItem().getCount() == 64
                    && ItemStack.matches(p.getOffhandItem(), new ItemStack(Items.OAK_PLANKS, 7)), "Creative merge ate overflow");
            var expected = StackData.setHoverName(knife(), Component.literal("overflow-" + p.getUUID()));
            ConceptBladeAttachment.returnKeptItem(p, expected.copy());
            var dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(3),
                    e -> ItemStack.matches(e.getItem(), expected));
            h.assertTrue(dropped.size() == 1, "Full inventory did not drop exactly one original");
            dropped.get(0).discard();
            h.succeed();
        });
    }

    @GameTest(template="arena", batch=BATCH, timeoutTicks=100)
    public static void bladeCustodyDoesNotGrantMissingEdge(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            for (int mask = 0; mask < 4; mask++) {
                var p = actor(h);
                KnifeRuleGameTest.take(h, ConceptRules.self(p), "blade:edge");
                var blade = p.getMainHandItem();
                h.assertTrue(BladeRules.lacks(blade, "edge"), "Edge removal failed");
                if ((mask & 1) != 0) AuthorAnnotationManager.applyExtendedAnnotation(blade, "归位防毁", "", p.getUUID());
                if ((mask & 2) != 0) SeveredCapabilityProvider.get(p).orElseThrow()
                        .addBorrowedBioPassive(EntityConceptRulesHandler.BIO_KEEP_INVENTORY);
                var expected = blade.copy();
                die(h, p, false);
                p.getPersistentData().putBoolean(ConceptKnifeDispatcher.TAG_KEEP_KNIFE_ON_RESPAWN, true);
                h.assertFalse(ConceptKnifeDispatcher.canSeverDeath(p), "An obsolete UI hint bypassed the missing edge");
                var next = respawn(h, p);
                h.assertTrue(next.getInventory().countItem(ModItems.CONCEPT_KNIFE.get()) == 1
                        && ItemStack.matches(expected, next.getMainHandItem()), "Missing edge was repaired or lost");
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch=BATCH, timeoutTicks=100)
    public static void attachedBrushGrantsBothActionsAndReturnsOnce(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            for (int mask = 0; mask < 8; mask++) {
                var p = actor(h);
                var brush = host(ModItems.AUTHOR_BRUSH.get());
                if ((mask & 1) != 0) AuthorAnnotationManager.applyExtendedAnnotation(brush, "归位防毁", "", p.getUUID());
                if ((mask & 2) != 0) SeveredCapabilityProvider.get(p).orElseThrow()
                        .addBorrowedBioPassive(EntityConceptRulesHandler.BIO_KEEP_INVENTORY);
                var expected = brush.copy();
                p.setItemInHand(MAIN_HAND, brush);
                die(h, p, true);
                h.assertTrue(p.getPersistentData().getBoolean(AuthorBrushEvents.TAG_KEEP_BRUSH_ON_RESPAWN)
                        && AuthorBrushEvents.canRewriteDeath(p), "Attached brush lost its own action, case " + mask);
                p.getPersistentData().remove(AuthorBrushEvents.TAG_KEEP_BRUSH_ON_RESPAWN);
                AuthorBrushEvents.onPlayerLoggedIn(new PlayerEvent.PlayerLoggedInEvent(p));
                h.assertTrue(p.getPersistentData().getBoolean(AuthorBrushEvents.TAG_KEEP_BRUSH_ON_RESPAWN),
                        "Reconnecting to the death screen lost the brush action");
                // Match the deferred restoration used by the author's own death rewrite.
                boolean defer = (mask & 4) != 0;
                ServerPlayer next;
                AuthorBrushEvents.setDeferRespawnBrushRestore(defer);
                try {
                    next = respawn(h, p);
                } finally {
                    AuthorBrushEvents.setDeferRespawnBrushRestore(false);
                }
                if (defer) {
                    AuthorAnnotationManager.restoreSoulboundVault(next);
                    AuthorBrushEvents.restoreSavedBrushes(next, next.getPersistentData());
                }
                h.assertTrue(next.getInventory().countItem(ModItems.AUTHOR_BRUSH.get()) == 1
                        && next.getInventory().countItem(ModItems.CONCEPT_KNIFE.get()) == 0
                        && ItemStack.matches(expected, next.getMainHandItem()), "Lost or duplicated attached brush, case " + mask);
            }
            var stale = actor(h);
            stale.getInventory().clearContent();
            stale.setHealth(0);
            stale.getPersistentData().putBoolean(AuthorBrushEvents.TAG_KEEP_BRUSH_ON_RESPAWN, true);
            h.assertFalse(AuthorBrushEvents.canRewriteDeath(stale), "Old brush flag authorized a rewrite");
            AuthorBrushEvents.restoreSavedBrushes(stale, stale.getPersistentData());
            h.assertTrue(stale.getInventory().isEmpty(), "Old flag created a brush");
            h.succeed();
        });
    }

    @GameTest(template="arena", batch=BATCH, timeoutTicks=100)
    public static void nativeCraftingCannotConsumeAnAttachment(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var p = actor(h);
            p.getInventory().clearContent();
            var level = h.getLevel();
            var recipes = level.getRecipeManager();
            for (var item : List.of(Items.OAK_LOG, Items.IRON_BLOCK, Items.BONE, Items.DIAMOND, Items.STICK)) {
                var grid = new TransientCraftingContainer(p.inventoryMenu, 2, 2);
                grid.setItem(0, host(item));
                var result = recipes.getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), level).orElseThrow();
                h.assertTrue(result.value() instanceof ConceptBladeDetachRecipe
                        && ItemStack.matches(knife(), result.value().assemble(grid.asCraftInput(), level.registryAccess()))
                        && ItemStack.matches(new ItemStack(item), result.value().getRemainingItems(grid.asCraftInput()).get(0)),
                        "Native recipe consumed attachment on " + item);
                h.assertTrue(recipes.getRecipesFor(RecipeType.CRAFTING, grid.asCraftInput(), level).equals(List.of(result)),
                        "Unsafe alternative recipe on " + item);
                var cached = recipes.getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), level, ResourceLocation.tryParse("minecraft:oak_planks"));
                h.assertTrue(cached.orElseThrow() == result, "Cached lookup ignored attachment");
            }
            var menu = p.inventoryMenu;
            menu.getSlot(1).set(host(Items.OAK_LOG));
            menu.clicked(0, 0, ClickType.PICKUP, p);
            h.assertTrue(ItemStack.matches(knife(), menu.getCarried()) && ItemStack.matches(new ItemStack(Items.OAK_LOG),
                    menu.getSlot(1).getItem()), "Taking output did not return the clean host and original blade");
            menu.setCarried(ItemStack.EMPTY);
            menu.getSlot(1).set(host(Items.OAK_PLANKS));
            menu.getSlot(3).set(new ItemStack(Items.OAK_PLANKS));
            h.assertTrue(menu.getSlot(0).getItem().isEmpty(), "Offered sticks using an attached plank");
            menu.clicked(0, 0, ClickType.PICKUP, p);
            h.assertTrue(menu.getCarried().isEmpty() && ItemStack.matches(host(Items.OAK_PLANKS), menu.getSlot(1).getItem())
                    && menu.getSlot(3).getItem().is(Items.OAK_PLANKS), "Multi-input recipe swallowed a blade");
            menu.getSlot(1).set(new ItemStack(Items.OAK_PLANKS));
            h.assertTrue(ItemStack.matches(new ItemStack(Items.STICK, 4), menu.getSlot(0).getItem()), "Ordinary craft broken");
            h.succeed();
        });
    }

    @GameTest(template="arena", batch=BATCH, timeoutTicks=100)
    public static void attachingInGridInvalidatesEarlierPreview(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var p = actor(h);
            p.getInventory().clearContent();
            var menu = p.inventoryMenu;
            menu.getSlot(1).set(knife());
            menu.getSlot(2).set(new ItemStack(Items.STICK));
            h.assertTrue(ItemStack.matches(host(Items.STICK), menu.getSlot(0).getItem()), "Missing original preview");
            var second = StackData.setHoverName(knife(), Component.literal("Second"));
            menu.setCarried(second.copy());
            menu.clicked(2, 1, ClickType.PICKUP, p);
            h.assertTrue(menu.getSlot(0).getItem().isEmpty() && menu.getCarried().isEmpty(), "Stale preview survived attachment");
            menu.clicked(0, 0, ClickType.PICKUP, p);
            h.assertTrue(menu.getCarried().isEmpty() && ItemStack.matches(knife(), menu.getSlot(1).getItem())
                    && ItemStack.matches(second, ConceptBladeAttachment.storedBlade(menu.getSlot(2).getItem())),
                    "Stale pickup lost one of the two knives");
            h.succeed();
        });
    }

    @GameTest(template="arena", batch=BATCH, timeoutTicks=100)
    public static void paperGraftsOntoKnifeAndLegacyAttachmentsCanDetach(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var p = actor(h);
            p.getInventory().clearContent();
            var menu = p.inventoryMenu;
            var grid = new TransientCraftingContainer(menu, 2, 2);
            var level = h.getLevel();
            grid.setItem(0, poison());
            grid.setItem(1, knife());
            var options = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, grid.asCraftInput(), level);
            h.assertTrue(options.size() == 1 && options.get(0).value() instanceof ConceptTraitGraftRecipe, "Ambiguous paper + knife");
            menu.getSlot(11).set(poison());
            menu.setCarried(knife());
            menu.clicked(11, 1, ClickType.PICKUP, p);
            var grafted = menu.getSlot(11).getItem();
            h.assertTrue(menu.getCarried().isEmpty() && grafted.is(ModItems.CONCEPT_KNIFE.get())
                    && ConceptItemGrafting.hasAnyGraft(grafted), "Paper swallowed the knife instead of grafting");
            var legacy = poison();
            ConceptBladeAttachment.attach(legacy, knife());
            menu.setCarried(legacy.copy());
            menu.getSlot(12).set(new ItemStack(Items.APPLE));
            menu.clicked(12, 1, ClickType.PICKUP, p);
            h.assertFalse(ConceptItemGrafting.hasAnyGraft(menu.getSlot(12).getItem()), "Legacy paper consumed before detaching");
            h.assertTrue(ItemStack.matches(legacy, menu.getCarried()) || ItemStack.matches(legacy, menu.getSlot(12).getItem()),
                    "Lost legacy attachment on cursor");
            grid.setItem(0, legacy);
            grid.setItem(1, ItemStack.EMPTY);
            var detach = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), level).orElseThrow();
            h.assertTrue(ItemStack.matches(knife(), detach.value().assemble(grid.asCraftInput(), level.registryAccess()))
                    && ItemStack.matches(poison(), detach.value().getRemainingItems(grid.asCraftInput()).get(0)), "Legacy paper cannot be recovered");
            grid.setItem(0, poison());
            grid.setItem(1, host(Items.STICK));
            var graft = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid.asCraftInput(), level).orElseThrow();
            var result = graft.value().assemble(grid.asCraftInput(), level.registryAccess());
            h.assertTrue(ConceptItemGrafting.hasAnyGraft(result) && ItemStack.matches(knife(), ConceptBladeAttachment.storedBlade(result)),
                    "A legal graft changed the embedded knife");
            h.succeed();
        });
    }

    @GameTest(template="arena", batch=BATCH, timeoutTicks=100)
    public static void curingKindnessReturnsBoundBladeInPlace(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var p = actor(h);
            var cap = KindnessCapabilityProvider.get(p).orElseThrow();
            cap.setInfected(true);
            cap.setKindnessProgress(10.0f);
            var original = knife();
            AuthorAnnotationManager.applyExtendedAnnotation(original, "归位防毁", "", p.getUUID());
            var sword = new ItemStack(ModItems.KINDNESS_SWORD.get());
            ConceptBladeAttachment.attach(sword, original);
            p.setItemInHand(MAIN_HAND, sword);
            p.inventoryMenu.setCarried(host(ModItems.KINDNESS_SWORD.get()));
            h.assertTrue(KindnessManager.cureKindness(h.getLevel(), p) && !cap.isInfected(), "Cure did not take effect");
            h.assertTrue(p.getInventory().countItem(ModItems.KINDNESS_SWORD.get()) == 0
                    && p.getInventory().countItem(ModItems.CONCEPT_KNIFE.get()) == 1
                    && ItemStack.matches(original, p.getMainHandItem())
                    && ItemStack.matches(knife(), p.inventoryMenu.getCarried()), "Cure destroyed a carried or bound blade");
            h.succeed();
        });
    }

    @GameTest(template="arena", batch=BATCH, timeoutTicks=100)
    public static void sealingKindnessReturnsKnifeOnCursorInSlotAndOnGround(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var p = actor(h);
            p.getInventory().clearContent();
            var world = KindnessWorldData.get(h.getLevel().getServer());
            var menu = p.inventoryMenu;
            var sword = host(ModItems.KINDNESS_SWORD.get());
            var box = new ItemStack(ModItems.CONTAINMENT_BOX.get());
            var pos = p.getEyePosition().add(p.getLookAngle().scale(2));
            var ground = new ItemEntity(h.getLevel(), pos.x, pos.y, pos.z, sword.copy());
            try {
                for (boolean carriedSword : new boolean[]{false, true}) {
                    world.setDormant();
                    menu.getSlot(11).set(carriedSword ? box.copy() : sword.copy());
                    menu.setCarried(carriedSword ? sword.copy() : box.copy());
                    menu.clicked(11, 1, ClickType.PICKUP, p);
                    var returned = carriedSword ? menu.getCarried() : menu.getSlot(11).getItem();
                    var sealed = carriedSword ? menu.getSlot(11).getItem() : menu.getCarried();
                    h.assertTrue(ContainmentBoxItem.isSealed(sealed) && ItemStack.matches(knife(), returned),
                            "Sealing consumed attached knife, carriedSword=" + carriedSword);
                }
                world.setDormant();
                menu.setCarried(ItemStack.EMPTY);
                menu.getSlot(11).set(ItemStack.EMPTY);
                h.assertTrue(h.getLevel().addFreshEntity(ground), "Could not place ground sword");
                p.setItemInHand(MAIN_HAND, box);
                box.use(h.getLevel(), p, MAIN_HAND);
                h.assertTrue(ContainmentBoxItem.isSealed(box) && ground.isAlive()
                        && ItemStack.matches(knife(), ground.getItem()), "Ground sealing consumed the knife");
            } finally {
                ground.discard();
                world.setDormant();
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch=BATCH, timeoutTicks=100)
    public static void actualAnvilClicksTransferOnlyPaidKnife(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            for (var type : List.of(ClickType.PICKUP, ClickType.QUICK_MOVE, ClickType.SWAP)) {
                var p = actor(h);
                p.setItemInHand(MAIN_HAND, knife());
                p.experienceLevel = 30;
                var menu = new AnvilMenu(2, p.getInventory());
                menu.getSlot(0).set(new ItemStack(Items.STICK));
                menu.setItemName("Blade");
                menu.clicked(2, type == ClickType.SWAP ? 2 : 0, type, p);
                var result = menu.getCarried();
                for (int j = 0; j < 36; j++) {
                    if (p.getInventory().getItem(j).is(Items.STICK)) result = p.getInventory().getItem(j);
                }
                h.assertTrue(p.getInventory().countItem(ModItems.CONCEPT_KNIFE.get()) == 0 && result.is(Items.STICK)
                        && ItemStack.matches(knife(), ConceptBladeAttachment.storedBlade(result)), "Anvil transfer failed: " + type);
            }
            h.succeed();
        });
    }
}

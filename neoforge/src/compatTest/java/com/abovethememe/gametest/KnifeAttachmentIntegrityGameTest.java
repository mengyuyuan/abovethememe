package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import com.abovethememe.core.authorbrush.AuthorBrushEvents;
import com.abovethememe.core.conceptknife.*;
import com.abovethememe.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.AnvilRepairEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;

import static com.abovethememe.gametest.KnifeRuleGameTest.actor;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeAttachmentIntegrityGameTest {
    private static final String BATCH = "blade_integrity";

    private static ItemStack blade() {
        var knife = new ItemStack(ModItems.CONCEPT_KNIFE.get());
        StackData.setHoverName(knife, Component.literal("Ink edge"));
        StackData.enchant(knife, Enchantments.UNBREAKING, 3);
        var graft = new CompoundTag();
        graft.putString("keyId", "block_ui");
        graft.putString("label", "portable crafting");
        var rows = new ListTag();
        rows.add(graft);
        StackData.getOrCreateTag(knife).put(ConceptItemGrafting.TAG_GRAFTED_TRAITS, rows);
        return knife;
    }

    private static void check(GameTestHelper h, ServerPlayer p, ItemStack attached, ItemStack host, ItemStack expected) {
        var detach = new ConceptBladeDetachRecipe(CraftingBookCategory.MISC);
        var grid = new TransientCraftingContainer(p.inventoryMenu, 2, 2);
        grid.setItem(2, StackData.load(StackData.serializeNBT(attached)));
        h.assertTrue(detach.matches(grid.asCraftInput(), h.getLevel()), "Saved attachment cannot be detached");
        var recovered = detach.assemble(grid.asCraftInput(), h.getLevel().registryAccess());
        h.assertTrue(ItemStack.matches(expected, recovered), "Knife identity or grafts changed");
        h.assertTrue(ItemStack.matches(host, detach.getRemainingItems(grid.asCraftInput()).get(0)), "Host did not return clean");
    }

    @GameTest(template="arena", batch=BATCH, timeoutTicks=100)
    public static void savedAndLegacyAttachmentsRoundTrip(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var p = actor(h);
            var host = new ItemStack(Items.CRAFTING_TABLE);
            var recipe = new ConceptBladeAttachRecipe(CraftingBookCategory.MISC);
            var grid = new TransientCraftingContainer(p.inventoryMenu, 2, 2);
            grid.setItem(0, host.copy());
            grid.setItem(3, blade());
            h.assertTrue(recipe.matches(grid.asCraftInput(), h.getLevel()), "Host first was rejected");
            var result = recipe.assemble(grid.asCraftInput(), h.getLevel().registryAccess());
            StackData.resetHoverName(grid.getItem(3));
            check(h, p, result, host, blade());
            var drop = new ItemEntity(h.getLevel(), p.getX(), p.getY(), p.getZ(), result);
            h.assertTrue(h.getLevel().addFreshEntity(drop), "Missing test drop");
            try {
                h.assertTrue(!ConceptRecipeSplitter.trySplitItemEntity(h.getLevel(), drop) && drop.isAlive(),
                        "Recipe split consumed an attached blade");
                check(h, p, drop.getItem(), host, blade());
            } finally {
                drop.discard();
            }
            var old = host.copy();
            StackData.getOrCreateTag(old).putBoolean(ConceptBladeAttachment.TAG_CONCEPT_BLADE, true);
            check(h, p, old, host, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            h.succeed();
        });
    }

    @GameTest(template="arena", batch=BATCH, timeoutTicks=100)
    public static void inventoryBothClickDirectionsKeepSource(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var p = actor(h);
            var menu = p.inventoryMenu;
            var host = new ItemStack(Items.STICK);
            for (boolean carriedBlade : new boolean[]{true, false}) {
                menu.getSlot(11).set(carriedBlade ? host.copy() : blade());
                menu.setCarried(carriedBlade ? blade() : host.copy());
                menu.clicked(11, 1, ClickType.PICKUP, p);
                h.assertTrue(menu.getCarried().isEmpty(), "Carried item not consumed");
                check(h, p, menu.getSlot(11).getItem(), host, blade());
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch=BATCH, timeoutTicks=100)
    public static void directAndNamedAnvilKeepActualPaidKnife(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var p = actor(h);
            var host = new ItemStack(Items.STICK);
            var direct = new AnvilUpdateEvent(host, blade(), "", 0, p);
            Port.post(NeoForge.EVENT_BUS, direct);
            check(h, p, direct.getOutput(), host, blade());
            for (boolean quick : new boolean[]{false, true}) {
                p.setItemInHand(MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                var preview = new AnvilUpdateEvent(host, ItemStack.EMPTY, "Blade", 0, p);
                Port.post(NeoForge.EVENT_BUS, preview);
                var out = preview.getOutput();
                p.setItemInHand(MAIN_HAND, blade());
                if (quick) p.getInventory().setItem(12, out.split(1));
                Port.post(NeoForge.EVENT_BUS, new AnvilRepairEvent(p, host, ItemStack.EMPTY, out));
                h.assertTrue(p.getMainHandItem().isEmpty(), "Named transfer failed to consume exactly one blade");
                check(h, p, quick ? p.getInventory().getItem(12) : out,
                        StackData.setHoverName(host.copy(), Component.literal("Blade")), blade());
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch=BATCH, timeoutTicks=100)
    public static void deferredBrushReviveRestoresOnlyThePaidKnife(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var p = actor(h);
            var knife = blade();
            AuthorAnnotationManager.applyExtendedAnnotation(knife, "归位防毁", "", p.getUUID());
            p.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
            var drops = new ArrayList<ItemEntity>();
            drops.add(new ItemEntity(h.getLevel(), p.getX(), p.getY(), p.getZ(), knife));
            Port.post(NeoForge.EVENT_BUS, new LivingDropsEvent(p, h.getLevel().damageSources().generic(), drops,true));
            h.assertTrue(drops.isEmpty() && p.getPersistentData().getBoolean(ConceptKnifeDispatcher.TAG_KEEP_KNIFE_ON_RESPAWN),
                    "A live soulbound knife lost its death cut");
            AuthorBrushEvents.setDeferRespawnBrushRestore(true);
            try {
                Port.post(NeoForge.EVENT_BUS, new PlayerEvent.PlayerRespawnEvent(p, false));
            } finally {
                AuthorBrushEvents.setDeferRespawnBrushRestore(false);
                AuthorAnnotationManager.restoreSoulboundVault(p);
            }
            h.assertTrue(p.getInventory().countItem(ModItems.CONCEPT_KNIFE.get()) == 1
                    && ItemStack.matches(knife, p.getMainHandItem()), "Deferred restoration minted an extra knife");
            h.succeed();
        });
    }

    @GameTest(template="arena", batch=BATCH, timeoutTicks=100)
    public static void soulboundInertKnifeNeverGrantsFallbackBlade(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var p = actor(h);
            var knife = p.getMainHandItem();
            AuthorAnnotationManager.applyExtendedAnnotation(knife, "归位防毁", "", p.getUUID());
            KnifeRuleGameTest.take(h, ConceptRules.self(p), "blade:identity");
            h.assertTrue(BladeRules.lacks(knife, "identity"), "Identity was not removed");
            p.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
            var drops = new ArrayList<ItemEntity>();
            drops.add(new ItemEntity(h.getLevel(), p.getX(), p.getY(), p.getZ(), knife));
            Port.post(NeoForge.EVENT_BUS, new LivingDropsEvent(p, h.getLevel().damageSources().generic(), drops,true));
            h.assertTrue(drops.isEmpty() && !p.getPersistentData().getBoolean(ConceptKnifeDispatcher.TAG_KEEP_KNIFE_ON_RESPAWN),
                    "Inert blade enabled a death cut");
            Port.post(NeoForge.EVENT_BUS, new PlayerEvent.PlayerRespawnEvent(p, false));
            h.assertTrue(p.getInventory().countItem(ModItems.CONCEPT_KNIFE.get()) == 1
                    && ItemStack.matches(knife, p.getMainHandItem()), "Vault created a duplicate or lost the original");
            h.succeed();
        });
    }
}

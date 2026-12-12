package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.LoomPattern;
import com.abovethememe.core.conceptknife.UpgradePart;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.tool;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeWandCoreGameTest {
    private static final String ANGEL = "constructionwand:core_angel";
    private static final String DESTRUCTION = "constructionwand:core_destruction";

    private static ItemStack reload(ItemStack stack) {
        return ItemStack.of(stack.serializeNBT());
    }

    private static ItemStack wand() {
        return tool("constructionwand:diamond_wand", 7);
    }

    private static void insert(Site s, int slot, ItemStack stack) {
        var menu = s.miner().inventoryMenu;
        menu.setCarried(stack);
        menu.clicked(slot, 0, ClickType.PICKUP, s.miner());
        s.h().assertTrue(menu.getCarried().isEmpty(), "Failed to fill crafting slot " + slot);
    }

    private static ItemStack take(Site s, int slot) {
        var menu = s.miner().inventoryMenu;
        menu.clicked(slot, 0, ClickType.PICKUP, s.miner());
        var taken = menu.getCarried();
        menu.setCarried(ItemStack.EMPTY);
        return taken;
    }

    private static void rejected(Site s, ItemStack wand, ItemStack core, String stage) {
        insert(s, 1, wand.copy());
        insert(s, 2, core.copy());
        s.h().assertTrue(!s.miner().inventoryMenu.getSlot(0).hasItem(), stage + " gave an upgrade");
        s.h().assertTrue(ItemStack.matches(take(s, 2), core) && take(s, 1).is(wand.getItem()),
                stage + " changed the input");
    }

    private static ItemStack install(Site s, ItemStack input, ItemStack expectedCarrier, String id) {
        var menu = s.miner().inventoryMenu;
        int slot = ANGEL.equals(id) ? 1 : 2;
        var before = input.copy();
        insert(s, 3 - slot, wand());
        insert(s, slot, input);
        var preview = menu.getSlot(0).getItem().copy();
        s.h().assertTrue(preview.is(wand().getItem()) && ItemStack.matches(before, menu.getSlot(slot).getItem()),
                id + " missing wand preview or consumed a core early " + before.getTag());
        var output = take(s, 0);
        var left = take(s, slot);
        s.h().assertTrue(ItemStack.matches(output, preview) && output.getDamageValue() == 7
                        && ItemStack.matches(left, expectedCarrier) && !UpgradePart.has(left)
                        && !menu.getSlot(0).hasItem() && !menu.getSlot(3 - slot).hasItem()
                        && s.miner().getInventory().isEmpty(),
                id + " wrong crafting cost or remainder " + left + " " + left.getTag());
        if (!left.isEmpty()) rejected(s, wand(), reload(left), id + " spent carrier");
        return reload(output);
    }

    private static ItemStack activate(Site s, ItemStack wand, String id) {
        try {
            var type = Class.forName("thetadev.constructionwand.basics.option.WandOptions");
            var constructor = type.getConstructor(ItemStack.class);
            var field = type.getField("cores");
            var selectable = field.get(constructor.newInstance(wand));
            selectable.getClass().getMethod("next", boolean.class).invoke(selectable, false);
            var restored = reload(wand);
            var active = field.get(constructor.newInstance(restored));
            s.h().assertTrue(id.equals(active.getClass().getMethod("getValueString").invoke(active)),
                    id + " was not selectable after reloading " + restored.getTag());
            return restored;
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError("Cannot select Construction Wand core", ex);
        }
    }

    private static String use(Site s, ItemStack output, String id) {
        var player = s.miner();
        var level = s.level();
        var floor = s.floor();
        var pos = s.target();
        var wand = activate(s, output, id);
        player.moveTo(floor.getX() + .25, floor.getY() + 1, floor.getZ() + .25, 0, 0);
        player.setOnGround(true);
        player.setItemInHand(MAIN_HAND, wand);
        int before = wand.getDamageValue();
        try {
            if (ANGEL.equals(id)) {
                level.removeBlock(pos, false);
                level.removeBlock(pos.above(), false);
                player.setItemInHand(OFF_HAND, new ItemStack(Items.BRICKS, 5));
                var action = player.gameMode.useItem(player, level, wand, MAIN_HAND);
                int spent = 5 - player.getInventory().countItem(Items.BRICKS);
                int wear = player.getMainHandItem().getDamageValue() - before;
                s.h().assertTrue(action.consumesAction() && spent == 1 && wear == 1
                                && level.isEmptyBlock(pos) && level.getBlockState(pos.above()).is(Blocks.BRICKS),
                        id + " air placement " + action + " spent=" + spent + " wear=" + wear
                                + " block=" + level.getBlockState(pos.above()));
                return "placed=" + spent + " wear=" + wear;
            }
            for (int i = -1; i <= 1; ++i) {
                level.removeBlock(pos.east(i).above(), false);
                level.setBlockAndUpdate(pos.east(i), Blocks.BRICKS.defaultBlockState());
            }
            var hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(Direction.UP, .5), Direction.UP, pos, false);
            var action = player.gameMode.useItemOn(player, level, wand, MAIN_HAND, hit);
            int removed = 0;
            for (int i = -1; i <= 1; ++i) if (level.isEmptyBlock(pos.east(i))) ++removed;
            int wear = player.getMainHandItem().getDamageValue() - before;
            s.h().assertTrue(action.consumesAction() && removed == 3 && wear == 3,
                    id + " row removal " + action + " removed=" + removed + " wear=" + wear);
            return "removed=" + removed + " wear=" + wear;
        } finally {
            player.getInventory().clearContent();
            for (int i = -1; i <= 1; ++i) {
                level.removeBlock(pos.east(i).above(), false);
                level.removeBlock(pos.east(i), false);
            }
        }
    }

    private static void compare(Site s, String id, Item carrierItem) {
        var core = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id));
        s.h().assertTrue(core != null && core != Items.AIR, "Missing " + id);
        var original = install(s, new ItemStack(core), ItemStack.EMPTY, id);
        var donor = new ItemStack(core);
        var sheet = s.cut(donor, UpgradePart.KEY + id);
        rejected(s, wand(), reload(donor), id + " severed donor");
        var first = new ItemStack(Items.APPLE);
        s.h().assertTrue(ConceptItemGrafting.graftTraitOntoItem(first, sheet), id + " apple graft");
        first = reload(first);
        var recovered = s.cut(first, "ungraft:0");
        rejected(s, wand(), first, id + " cut back out");
        var host = new ItemStack(carrierItem);
        host.getOrCreateTag().putString("marker", id);
        if (ANGEL.equals(id)) {
            var pattern = s.cut(new ItemStack(Items.CREEPER_BANNER_PATTERN),
                    LoomPattern.KEY + "minecraft:creeper_banner_pattern");
            s.h().assertTrue(ConceptItemGrafting.graftTraitOntoItem(host, pattern), "Secondary graft failed");
        }
        var clean = host.copy();
        s.h().assertTrue(ConceptItemGrafting.graftTraitOntoItem(host, recovered), id + " regraft");
        host = reload(host);
        insert(s, 1, wand());
        insert(s, 2, host.copy());
        insert(s, 3, reload(donor));
        s.h().assertTrue(!s.miner().inventoryMenu.getSlot(0).hasItem(), id + " ignored an extra severed input");
        take(s, 3);
        take(s, 2);
        take(s, 1);
        rejected(s, original, host, id + " duplicate core");
        rejected(s, tool("constructionwand:stone_wand", 1), host, id + " non-upgradeable wand");
        var grafted = install(s, host, clean, id);
        s.h().assertTrue(ItemStack.matches(original, grafted),
                id + " crafted wand differs " + original.getTag() + " vs " + grafted.getTag());
        var nativeUse = use(s, original, id);
        var graftedUse = use(s, grafted, id);
        UpgradeCheck.passed(id, ANGEL.equals(id) ? "天使核心凭空放置与耐久消耗" : "破坏核心连拆与耐久消耗",
                nativeUse, graftedUse);
        AboveTheMemeMod.LOGGER.info("UPGRADE_WAND_{}_PASS native={} grafted={} host={} recovered=1",
                ANGEL.equals(id) ? "ANGEL" : "DESTRUCTION", nativeUse, graftedUse, carrierItem);
    }

    @GameTest(template = "arena", batch = "knife_wand_cores", timeoutTicks = 180)
    public static void craftAndUseBothWandCores(GameTestHelper h) {
        if (!ModList.get().isLoaded("constructionwand")) {
            h.succeed();
            return;
        }
        arena(h, s -> {
            compare(s, ANGEL, Items.WATER_BUCKET);
            compare(s, DESTRUCTION, Items.OAK_PLANKS);
        });
    }
}

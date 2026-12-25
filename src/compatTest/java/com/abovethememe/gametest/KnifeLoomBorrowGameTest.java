package com.abovethememe.gametest;

import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.LoomSession;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.function.Consumer;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_KEY_ID;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_ID;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Keep the same real menu open as each provider appears, moves or loses its pattern. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeLoomBorrowGameTest {
    private static final String MARK = "loom_qa_source";

    private static final class Loom {
        final Site s;
        final GameTestHelper h;
        final LoomMenu menu;
        final ResourceKey<BannerPattern> pattern;
        final String id, key;
        final List<Holder<BannerPattern>> basic;
        final ItemStack control, paper;

        Loom(Site s, Item item, ResourceKey<BannerPattern> pattern) {
            this.s = s;
            this.h = s.h();
            this.pattern = pattern;
            id = ForgeRegistries.ITEMS.getKey(item).toString();
            key = "loom_pattern:" + id;
            s.level().setBlockAndUpdate(s.target(), Blocks.LOOM.defaultBlockState());
            var p = s.miner();
            menu = new LoomMenu(7, p.getInventory(), ContainerLevelAccess.create(s.level(), s.target()));
            p.containerMenu = menu;
            h.assertTrue(menu.stillValid(p), "Player out of reach of the loom");
            supply();
            basic = List.copyOf(menu.getSelectablePatterns());
            h.assertTrue(basic.size() > 1 && index(pattern) < 0, "Invalid empty template control " + id);

            // Weave with the physical item first. Compare the actual result, not just the list of buttons.
            var original = new ItemStack(item);
            original.getOrCreateTag().putString(MARK, id);
            h.assertTrue(menu.getPatternSlot().mayPlace(original), "Physical template refused");
            menu.getPatternSlot().set(original);
            h.assertTrue(menu.getSelectablePatterns().size() == 1, "Invalid native control " + id);
            select(pattern);
            control = takeBanner();
            var donor = menu.getPatternSlot().remove(1);
            h.assertTrue(donor.is(item) && donor.getCount() == 1 && ItemMechanicInspector.collectItemEntries(donor)
                    .stream().anyMatch(e -> !e.severed() && e.kind() == KIND_ITEM_SPECIAL && key.equals(e.keyId())),
                    "Used template missing special trait " + key);
            paper = s.cut(donor, key);
            checkPaper(paper);
            supply();
            absent("before assignment");
        }

        void supply() {
            menu.getBannerSlot().set(new ItemStack(Items.WHITE_BANNER));
            menu.getDyeSlot().set(new ItemStack(Items.RED_DYE));
        }

        int index(ResourceKey<BannerPattern> wanted) {
            var choices = menu.getSelectablePatterns();
            for (int i = 0; i < choices.size(); i++) if (choices.get(i).is(wanted)) return i;
            return -1;
        }

        void available() {
            menu.broadcastChanges();
            var choices = menu.getSelectablePatterns();
            h.assertTrue(menu.stillValid(s.miner()) && !menu.getPatternSlot().hasItem() && index(pattern) >= 0
                            && choices.size() == basic.size() + 1
                            && choices.stream().filter(holder -> !holder.is(pattern)).toList().equals(basic),
                    "Missing pattern, duplicated it or changed the native set " + id + " choices=" + choices.size());
        }

        void absent(String stage) {
            menu.broadcastChanges();
            h.assertTrue(menu.stillValid(s.miner()) && basic.equals(menu.getSelectablePatterns())
                            && menu.getSelectedBannerPatternIndex() == -1 && !menu.getResultSlot().hasItem()
                            && !menu.getPatternSlot().hasItem() && menu.getCarried().isEmpty()
                            && menu.getBannerSlot().getItem().is(Items.WHITE_BANNER)
                            && menu.getDyeSlot().getItem().is(Items.RED_DYE)
                            && s.miner().getInventory().countItem(Items.WHITE_BANNER) == 0,
                    "Stale pattern/output or lost material " + id + " " + stage);
        }

        void select(ResourceKey<BannerPattern> wanted) {
            int i = index(wanted);
            h.assertTrue(i >= 0 && menu.clickMenuButton(s.miner(), i) && menu.getSelectedBannerPatternIndex() == i,
                    "Could not select " + wanted);
            var banner = menu.getResultSlot().getItem();
            var data = BlockItem.getBlockEntityData(banner);
            var layers = data == null ? null : data.getList("Patterns", Tag.TAG_COMPOUND);
            h.assertTrue(banner.is(Items.WHITE_BANNER) && layers != null && layers.size() == 1
                            && layers.getCompound(0).getString("Pattern").equals(menu.getSelectablePatterns()
                            .get(i).value().getHashname()) && layers.getCompound(0).getInt("Color") == DyeColor.RED.getId(),
                    "Wrong woven layer " + wanted + " " + data);
        }

        ItemStack takeBanner() {
            var preview = menu.getResultSlot().getItem().copy();
            var template = menu.getPatternSlot().getItem().copy();
            menu.clicked(menu.getResultSlot().index, 0, ClickType.PICKUP, s.miner());
            var woven = menu.getCarried();
            h.assertTrue(woven.getCount() == 1 && ItemStack.matches(preview, woven)
                            && !menu.getResultSlot().hasItem() && !menu.getBannerSlot().hasItem()
                            && !menu.getDyeSlot().hasItem() && ItemStack.matches(template, menu.getPatternSlot().getItem()),
                    "Wrong material cost or result " + id);
            menu.setCarried(ItemStack.EMPTY);
            return woven;
        }

        void weave() {
            available();
            select(pattern);
            h.assertTrue(ItemStack.matches(control, takeBanner()), "Borrowed banner differs from real template " + id);
            supply();
            available();
            select(pattern);
        }

        void checkPaper(ItemStack sheet) {
            var data = sheet.getTag();
            h.assertTrue(sheet.getItem() instanceof JsonTraitPaperItem && sheet.getCount() == 1 && data != null
                            && key.equals(data.getString(TAG_KEY_ID)) && id.equals(data.getString(TAG_SOURCE_ITEM_ID))
                            && id.equals(data.getCompound(TAG_SOURCE_ITEM_NBT).getString(MARK)),
                    "Lost or changed template paper " + key + " " + data);
        }

        void checkLearned(LivingEntity target, boolean expected) {
            boolean listed = SeveredCapabilityProvider.get(target)
                    .map(cap -> cap.getBorrowedSkillKeys().contains(key)).orElse(false);
            h.assertTrue(listed == expected,
                    "Wrong borrowed-skill state on " + target + " expected=" + expected);
        }

        void grant(LivingEntity target) {
            var owner = s.owner();
            checkLearned(target, false);
            owner.setItemInHand(MAIN_HAND, paper);
            h.assertTrue(paper.interactLivingEntity(owner, target, MAIN_HAND).consumesAction() && paper.isEmpty(),
                    "Right-click did not teach " + id + " to " + target);
            owner.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
            checkLearned(target, true);
        }

        void recover(LivingEntity target) {
            for (int n = 0; n < 2; n++)
                ConceptKnifeDispatcher.severBorrowedTrait(s.level(), s.owner(), target, "skill:" + key);
            checkPaper(s.recovered());
            checkLearned(target, false);
            absent("after cutting back");
        }
    }

    private static void run(GameTestHelper h, Item item, ResourceKey<BannerPattern> pattern, Consumer<Loom> test) {
        arena(h, s -> {
            var p = s.miner();
            var previous = p.containerMenu;
            try {
                test.accept(new Loom(s, item, pattern));
            } finally {
                if (p.containerMenu != previous) p.containerMenu.removed(p);
                p.containerMenu = previous;
            }
        });
    }

    @GameTest(template = "arena", batch = "knife_loom_borrow", timeoutTicks = 140)
    public static void playerLearnsButPhysicalTemplatesWin(GameTestHelper h) {
        run(h, Items.CREEPER_BANNER_PATTERN, BannerPatterns.CREEPER, loom -> {
            loom.grant(loom.s.miner());
            loom.available();
            loom.select(loom.basic.get(0).unwrapKey().orElseThrow());
            loom.takeBanner();
            loom.supply();
            loom.weave();
            var flower = new ItemStack(Items.FLOWER_BANNER_PATTERN);
            loom.menu.getPatternSlot().set(flower);
            h.assertTrue(loom.menu.getSelectablePatterns().size() == 1 && loom.index(loom.pattern) < 0,
                    "Learned pattern overrode a physical template");
            loom.select(BannerPatterns.FLOWER);
            loom.takeBanner();
            h.assertTrue(loom.menu.getPatternSlot().remove(1).is(Items.FLOWER_BANNER_PATTERN), "Lost real template");
            loom.supply();
            loom.weave();
            loom.recover(loom.s.miner());
            AboveTheMemeMod.LOGGER.info("LOOM_PLAYER_PASS learned=creeper physical=flower restored=true recovered=1");
        });
    }

    @GameTest(template = "arena", batch = "knife_loom_borrow", timeoutTicks = 140)
    public static void nearbyCowSharesWithoutTransferringAndCannotLeaveAStaleResult(GameTestHelper h) {
        run(h, Items.SKULL_BANNER_PATTERN, BannerPatterns.SKULL, loom -> {
            var s = loom.s;
            var cow = h.spawnWithNoFreeWill(EntityType.COW, 3, 4, 5);
            try {
                var p = s.miner();
                cow.moveTo(p.getX() - 2, p.getY(), p.getZ(), 0, 0);
                loom.grant(cow);
                loom.weave();
                loom.checkLearned(p, false);
                // Move beyond four blocks without closing the menu or waiting for a broadcast.
                p.moveTo(p.getX() + 3, p.getY(), p.getZ(), 0, 0);
                h.assertTrue(p.distanceTo(cow) > 4 && loom.menu.stillValid(p)
                                && loom.menu.quickMoveStack(p, loom.menu.getResultSlot().index).isEmpty(),
                        "Shift-click extracted a banner after leaving the cow");
                loom.absent("beyond cow range");
                s.stand(s.floor());
                loom.available();
                loom.select(loom.pattern);
                loom.recover(cow);
                AboveTheMemeMod.LOGGER.info("LOOM_MOB_PASS host=cow pattern=skull range=2->5->2 quick_move=denied recovered=1");
            } finally {
                cow.discard();
            }
        });
    }

    @GameTest(template = "arena", batch = "knife_loom_borrow", timeoutTicks = 140)
    public static void boatSharesOnlyWhileMountedAndRetiresThePreviewOnRecovery(GameTestHelper h) {
        run(h, Items.GLOBE_BANNER_PATTERN, BannerPatterns.GLOBE, loom -> {
            var s = loom.s;
            var p = s.miner();
            var owner = s.owner();
            var boat = EntityType.BOAT.create(s.level());
            boat.moveTo(p.getX(), p.getY(), p.getZ() + 1);
            h.assertTrue(s.level().addFreshEntity(boat), "Boat did not spawn");
            try {
                owner.setShiftKeyDown(true);
                owner.setItemInHand(MAIN_HAND, loom.paper);
                h.assertTrue(owner.interactOn(boat, MAIN_HAND).consumesAction() && loom.paper.isEmpty()
                        && !owner.isPassenger(), "Failed to install the pattern on a boat");
                loom.absent("beside boat");
                h.assertTrue(p.startRiding(boat, true), "Cannot board patterned boat");
                loom.weave();
                loom.checkLearned(p, false);
                p.stopRiding();
                // Replay the old selection by registry ID before the next menu update.
                var session = LoomSession.of(loom.menu);
                session.select(p, loom.pattern.location());
                loom.absent("after dismount");
                h.assertTrue(p.startRiding(boat, true), "Cannot reboard patterned boat");
                session.select(p, loom.pattern.location());
                h.assertTrue(ItemStack.matches(loom.control, loom.menu.getResultSlot().getItem()),
                        "Boarding again did not restore the original pattern");
                owner.setItemInHand(MAIN_HAND, new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                owner.interactOn(boat, MAIN_HAND);
                owner.interactOn(boat, MAIN_HAND);
                h.assertTrue(boat.isAlive() && p.getVehicle() == boat && owner.getInventory()
                                .countItem(ModItems.JSON_TRAIT_PAPER.get()) == 1,
                        "Recovered a second pattern or lost the boat");
                loom.checkPaper(owner.getInventory().items.stream().filter(i -> i.is(ModItems.JSON_TRAIT_PAPER.get()))
                        .findFirst().orElseThrow());
                loom.menu.clicked(loom.menu.getResultSlot().index, 0, ClickType.PICKUP, p);
                loom.absent("knife recovery while mounted");
                AboveTheMemeMod.LOGGER.info("LOOM_BOAT_PASS pattern=globe dismounted=denied remounted=true recovered=1");
            } finally {
                if (p.getVehicle() == boat) p.stopRiding();
                boat.discard();
            }
        });
    }

    @GameTest(template = "arena", batch = "knife_loom_borrow", timeoutTicks = 140)
    public static void samePatternFromCowAndPlatformHasOneChoiceAndIndependentLifetimes(GameTestHelper h) {
        run(h, Items.MOJANG_BANNER_PATTERN, BannerPatterns.MOJANG, loom -> {
            var s = loom.s;
            var p = s.miner();
            var cow = h.spawnWithNoFreeWill(EntityType.COW, 3, 4, 5);
            try {
                cow.moveTo(p.getX() - 2, p.getY(), p.getZ(), 0, 0);
                loom.grant(cow);
                var second = new ItemStack(Items.MOJANG_BANNER_PATTERN);
                second.getOrCreateTag().putString(MARK, loom.id);
                second.getOrCreateTag().putBoolean("platform_source", true);
                s.paste(s.cut(second, loom.key));
                loom.available();
                var session = LoomSession.of(loom.menu);
                session.select(s.owner(), loom.pattern.location());
                session.select(p, BannerPatterns.SKULL.location());
                h.assertTrue(!loom.menu.getResultSlot().hasItem(), "Accepted another player or an unoffered pattern");
                session.select(p, loom.pattern.location());
                h.assertTrue(ItemStack.matches(loom.control, loom.menu.getResultSlot().getItem()),
                        "Could not select a pattern shared twice");
                s.stand(s.floor().west(2));
                loom.available();
                h.assertTrue(ItemStack.matches(loom.control, loom.takeBanner()), "Lost cow pattern leaving platform");
                loom.supply();
                s.stand(s.floor());
                loom.weave();
                cow.moveTo(p.getX() + 5, p.getY(), p.getZ(), 0, 0);
                loom.available();
                h.assertTrue(ItemStack.matches(loom.control, loom.takeBanner()), "Lost platform pattern as cow left");
                loom.supply();
                loom.select(loom.pattern);
                var back = s.take(loom.id);
                loom.checkPaper(back);
                h.assertTrue(back.getTag().getCompound(TAG_SOURCE_ITEM_NBT).getBoolean("platform_source"),
                        "Recovered the other provider's paper");
                loom.absent("both providers gone");
                cow.moveTo(p.getX() - 2, p.getY(), p.getZ(), 0, 0);
                loom.available();
                loom.recover(cow);
                AboveTheMemeMod.LOGGER.info("LOOM_SHARED_PASS sources=cow+platform choices=1 independent=true recovered=2");
            } finally {
                cow.discard();
            }
        });
    }

    @GameTest(template = "arena", batch = "knife_loom_borrow", timeoutTicks = 140)
    public static void standingOnPlatformSharesUntilDepartureAndBreakReturnsOnePaper(GameTestHelper h) {
        run(h, Items.PIGLIN_BANNER_PATTERN, BannerPatterns.PIGLIN, loom -> {
            var s = loom.s;
            var p = s.miner();
            s.paste(loom.paper);
            loom.weave();
            loom.checkLearned(p, false);
            p.moveTo(p.getX() - 2, p.getY(), p.getZ(), 0, 0);
            loom.menu.clicked(loom.menu.getResultSlot().index, 0, ClickType.PICKUP, p);
            loom.absent("left platform before pickup");
            s.stand(s.floor());
            loom.available();
            loom.select(loom.pattern);
            p.setItemInHand(MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
            h.assertTrue(p.gameMode.destroyBlock(s.floor()) && s.level().isEmptyBlock(s.floor()), "Mining failed");
            loom.absent("platform destroyed");
            var drops = s.level().getEntitiesOfClass(ItemEntity.class, new AABB(s.floor()).inflate(1), e -> !e.isRemoved());
            var loot = drops.stream().map(e -> ItemStack.of(e.getItem().save(new CompoundTag()))).toList();
            drops.forEach(ItemEntity::discard);
            h.assertTrue(loot.size() == 1 && loot.stream().anyMatch(i -> i.is(Items.POLISHED_BLACKSTONE_BRICKS)
                            && i.getCount() == 1) && p.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get()) == 0
                            && s.owner().getInventory().isEmpty(), "Unexpected platform drops " + loot);
            loom.checkPaper(ConceptItemGrafting.ungraftAt(loot.get(0),0,"loom host"));
            AboveTheMemeMod.LOGGER.info("LOOM_BLOCK_PASS pattern=piglin pickup=denied block_drop=1 paper=0");
        });
    }
}

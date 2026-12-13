package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockSkillGrafts;
import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** Exercise Forge's actual placement, inventory rollback and same-block update paths. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifePlacementCommitGameTest {
    private static ServerPlayer prepare(GameTestHelper h, BlockPos pos) {
        var level = h.getLevel();
        var p = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "PlaceCommitQA"));
        p.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + 2.5, 180, 0);
        p.getAbilities().instabuild = false;
        p.getAbilities().mayBuild = true;
        p.getInventory().clearContent();
        level.removeBlock(pos, false);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        return p;
    }

    private static ItemStack effect(String id, int ticks) {
        return JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.tryParse("minecraft:" + id), 2, ticks, "QA");
    }

    private static ItemStack cut(Item item, String key) {
        return ItemMechanicInspector.severItemTrait(new ItemStack(item),
                OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, key);
    }

    private static ItemStack attach(GameTestHelper h, Item item, ItemStack... papers) {
        var host = new ItemStack(item);
        for (var paper : papers) {
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(host, paper), "Cannot attach " + paper + " to " + item);
        }
        return host;
    }

    private static BlockHitResult top(BlockPos pos) {
        return new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false);
    }

    private static InteractionResult place(ServerPlayer p, ItemStack stack, BlockHitResult hit) {
        p.setItemInHand(MAIN_HAND, stack);
        return p.gameMode.useItemOn(p, p.serverLevel(), stack, MAIN_HAND, hit);
    }

    private static List<String> keys(GameTestHelper h, BlockPos pos) {
        return collectBlockEntries(h.getLevel(), pos).stream()
                .filter(e -> e.traitBit() == BLOCK_RECOVER_ABILITY && e.keyId().startsWith("block_ability:"))
                .map(e -> e.keyId()).toList();
    }

    private static void recover(GameTestHelper h, BlockPos pos, ServerPlayer p, ItemStack... expected) {
        var level = h.getLevel();
        var rows = keys(h, pos);
        h.assertTrue(rows.size() == expected.length, "Wrong number of recoverable effects " + rows);
        for (var key : rows) {
            h.assertTrue(severBlockTrait(level, pos, BLOCK_RECOVER_ABILITY, key, p)
                    && !severBlockTrait(level, pos, BLOCK_RECOVER_ABILITY, key, p), "Effect not recoverable exactly once");
        }
        var inv = p.getInventory();
        h.assertTrue(inv.countItem(ModItems.JSON_TRAIT_PAPER.get()) == expected.length
                && !hasGraftFlag(level, pos, GRAFT_ABILITY), "Lost or duplicate effect paper");
        for (var sheet : expected) {
            var tag = BlockSkillGrafts.sanitize(StackData.getTag(sheet));
            h.assertTrue(inv.items.stream().anyMatch(s -> s.is(sheet.getItem()) && tag.equals(StackData.getTag(s))),
                    "Changed effect payload " + tag);
        }
    }

    @GameTest(template = "arena", batch = "knife_commit_place")
    public static void lastOffhandBlockCannotBorrowMainHandWithoutClickEvent(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(5, 3, 5));
        var p = prepare(h, pos);
        var main = attach(h, Items.OAK_PLANKS, cut(Items.CRAFTING_TABLE, "block_ui"), effect("speed", 311));
        var keep = main.copy();
        var dose = effect("poison", 432);
        var off = attach(h, Items.OAK_PLANKS, dose);
        p.setItemInHand(MAIN_HAND, main);
        p.setItemInHand(OFF_HAND, off);
        // Direct ItemStack use, e.g. a mod call. No preceding PlayerInteractEvent to identify the hand.
        var result = off.useOn(new UseOnContext(p, OFF_HAND, top(pos)));
        h.assertTrue(result.consumesAction() && p.getOffhandItem().isEmpty() && ItemStack.matches(keep, p.getMainHandItem())
                && h.getLevel().getBlockState(pos).is(Blocks.OAK_PLANKS)
                && BlockUiGraftManager.getServerGraft(h.getLevel(), pos) == null, "Copied the unrelated main-hand machine");
        recover(h, pos, p, dose);
        h.succeed();
    }

    public static final class LateDenial {
        final ServerPlayer actor;
        final BlockPos pos;
        int seen;
        boolean premature;
        LateDenial(ServerPlayer actor, BlockPos pos) {
            this.actor = actor;
            this.pos = pos;
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void onPlace(BlockEvent.EntityPlaceEvent event) {
            if (event.getEntity() != actor || !pos.equals(event.getPos())) return;
            seen++;
            premature = getGraftMask(actor.serverLevel(), pos) != 0
                    || BlockUiGraftManager.getServerGraft(actor.serverLevel(), pos) != null
                    || actor.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get()) != 0;
            event.setCanceled(true);
        }
    }

    @GameTest(template = "arena", batch = "knife_commit_place")
    public static void lateClaimDenialHasNoPaperOrMachineSideEffectsThenRetry(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5, 3, 5));
        var p = prepare(h, pos);
        var dose = effect("speed", 253);
        var host = attach(h, Items.CHEST, cut(Items.CRAFTING_TABLE, "block_ui"), dose, cut(Items.SAND, "block_gravity:sand"));
        var keep = host.copy();
        var denial = new LateDenial(p, pos);
        NeoForge.EVENT_BUS.register(denial);
        try {
            h.assertTrue(place(p, host, top(pos)) == InteractionResult.FAIL && denial.seen == 1 && !denial.premature,
                    "Installation or refund ran before the last claim handler");
        } finally {
            NeoForge.EVENT_BUS.unregister(denial);
        }
        h.assertTrue(level.isEmptyBlock(pos) && ItemStack.matches(keep, p.getMainHandItem())
                && p.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get()) == 0
                && level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1)).isEmpty()
                && getGraftMask(level, pos) == 0 && getMask(level, pos) == 0
                && BlockUiGraftManager.getServerGraft(level, pos) == null, "A canceled click leaked state");
        h.assertTrue(place(p, p.getMainHandItem(), top(pos)).consumesAction() && level.getBlockState(pos).is(Blocks.CHEST)
                && BlockUiGraftManager.getServerGraft(level, pos) != null && keys(h, pos).size() == 1
                && p.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get()) == 1,
                "Retry did not commit the two valid attachments and refund only gravity");
        BlockUiGraftManager.clearGraft(level, pos);
        clearBlockMask(level, pos);
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_commit_place")
    public static void chestReturnsRejectedGravityAndKeepsItsEffect(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5, 3, 5));
        var p = prepare(h, pos);
        var gravity = cut(Items.SAND, "block_gravity:sand");
        var dose = effect("slowness", 372);
        var host = attach(h, Items.CHEST, gravity, dose);
        h.assertTrue(place(p, host, top(pos)).consumesAction() && host.isEmpty()
                && level.getBlockState(pos).is(Blocks.CHEST) && level.getBlockEntity(pos) != null
                && !hasGraftFlag(level, pos, GRAFT_GRAVITY) && hasGraftFlag(level, pos, GRAFT_ABILITY),
                "Container accepted gravity or lost the supported attachment");
        var inv = p.getInventory();
        h.assertTrue(inv.countItem(gravity.getItem()) == 1 && inv.items.stream().anyMatch(s -> ItemStack.matches(s, gravity))
                && level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1)).isEmpty(),
                "The rejected gravity paper must be returned exactly once with its original payload");
        var returned = inv.removeItemNoUpdate(inv.findSlotMatchingItem(gravity));
        var next = pos.east();
        level.setBlockAndUpdate(next.below(), Blocks.STONE.defaultBlockState());
        h.assertTrue(place(p, attach(h, Items.OAK_PLANKS, returned), top(next)).consumesAction()
                && hasGraftFlag(level, next, GRAFT_GRAVITY), "Refunded paper no longer works");
        recover(h, pos, p, dose);
        clearBlockMask(level, next);
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_commit_place")
    public static void doubleSlabMergesTwoIndependentEffects(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5, 3, 5));
        var p = prepare(h, pos);
        var first = effect("speed", 212);
        var second = effect("poison", 357);
        h.assertTrue(place(p, attach(h, Items.OAK_SLAB, first), top(pos)).consumesAction()
                && level.getBlockState(pos).getValue(SlabBlock.TYPE) == SlabType.BOTTOM, "Lower slab did not place");
        var original = keys(h, pos);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        h.assertTrue(original.size() == 1 && place(p, attach(h, Items.OAK_SLAB, second), hit).consumesAction()
                && level.getBlockState(pos).getValue(SlabBlock.TYPE) == SlabType.DOUBLE
                && p.getInventory().isEmpty() && keys(h, pos).containsAll(original), "Merging slabs erased the lower slab");
        recover(h, pos, p, first, second);
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_commit_place")
    public static void wallTorchUsesActualVariantWithSeveredLightAndAddedEffect(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5, 3, 5));
        var p = prepare(h, pos);
        level.removeBlock(pos.below(), false);
        level.setBlockAndUpdate(pos.north(), Blocks.STONE.defaultBlockState());
        var dose = effect("speed", 315);
        var torch = new ItemStack(Items.TORCH);
        var light = ItemMechanicInspector.severItemTrait(torch, OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "block_light:14");
        h.assertTrue(!light.isEmpty() && ConceptItemGrafting.graftTraitOntoItem(torch, dose), "Cannot prepare the torch");
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0, -.5), Direction.SOUTH, pos.north(), false);
        h.assertTrue(place(p, torch, hit).consumesAction() && torch.isEmpty()
                && level.getBlockState(pos).is(Blocks.WALL_TORCH) && hasFlag(level, pos, BLOCK_LIGHT)
                && !hasFlag(level, pos.north(), BLOCK_LIGHT), "The wall variant lost the severed-light bit");
        recover(h, pos, p, dose);
        clearBlockMask(level, pos);
        h.succeed();
    }
}

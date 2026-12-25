package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Check actual player loot, including items of the same kind spawned by another source during removal. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeHarvestLootGameTest {
    private static final int LIGHT = 10; // crying obsidian

    private record Site(GameTestHelper h, ServerLevel level, BlockPos pos, ServerPlayer actor) {
        List<ItemEntity> drops() {
            return level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1), e -> !e.isRemoved());
        }

        List<ItemStack> mine() {
            h.assertTrue(actor.gameMode.destroyBlock(pos) && level.isEmptyBlock(pos), "Survival removal failed");
            h.assertTrue(!hasFlag(level, pos, BLOCK_COLLISION) && !hasGraftFlag(level, pos, GRAFT_LIGHT),
                    "Removed carrier left stale rules at " + pos);
            var entities = drops();
            var loot = entities.stream().map(e -> ItemStack.of(e.getItem().save(new CompoundTag()))).toList();
            entities.forEach(ItemEntity::discard);
            return loot;
        }

        void assertRules(BlockPos at, boolean modified) {
            assertRules(at,modified,modified);
        }

        void assertRules(BlockPos at, boolean modified, boolean missingCollision) {
            var state = level.getBlockState(at);
            h.assertTrue(!state.isAir() && hasFlag(level, at, BLOCK_COLLISION) == missingCollision
                            && state.getCollisionShape(level, at).isEmpty() == missingCollision
                            && hasGraftFlag(level, at, GRAFT_LIGHT) == modified
                            && getGraftedLightByPackedPos(level, at.asLong()) == (modified ? LIGHT : 0),
                    "Unexpected collision or light on " + state + " at " + at + ", expected modified=" + modified);
        }

        void putBack(ItemStack stack, int offset, boolean modified) {
            putBack(stack, offset, modified, modified);
        }

        void putBack(ItemStack stack, int offset, boolean modified, boolean missingCollision) {
            var at = pos.offset(offset, 0, 0);
            level.setBlockAndUpdate(at.below(), Blocks.STONE.defaultBlockState());
            level.removeBlock(at, false);
            var item = stack.getItem();
            actor.setItemInHand(MAIN_HAND, stack);
            h.assertTrue(ConceptItemGrafting.getGraftedBlockLightLevel(actor) == (modified ? LIGHT : 0),
                    "Handheld light changed on returned item " + stack);
            var hit = new BlockHitResult(Vec3.atBottomCenterOf(at), Direction.UP, at.below(), false);
            MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(actor, MAIN_HAND, at.below(), hit));
            h.assertTrue(stack.useOn(new UseOnContext(actor, MAIN_HAND, hit)).consumesAction()
                            && stack.isEmpty() && level.getBlockState(at).getBlock().asItem() == item,
                    "Could not re-place harvested " + item);
            assertRules(at, modified, missingCollision);
            clearBlockMask(level, at);
            level.removeBlock(at, false);
            level.removeBlock(at.below(), false);
        }
    }

    private static Site prepare(GameTestHelper h, BlockState host) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5, 4, 5));
        var donor = pos.west(3);
        var actor = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "HarvestLootQA"));
        actor.setGameMode(GameType.SURVIVAL);
        actor.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + 2.5, 0, 0);
        level.setBlockAndUpdate(pos, host);
        var site = new Site(h, level, pos, actor);
        site.assertRules(pos, false);
        h.assertTrue(severBlockTrait(level, pos, BLOCK_COLLISION, "collision", actor), "Could not take collision");
        actor.getInventory().clearContent();
        level.setBlockAndUpdate(donor, Blocks.CRYING_OBSIDIAN.defaultBlockState());
        h.assertTrue(severBlockTrait(level, donor, BLOCK_LIGHT, "light", actor), "Could not cut original light");
        var paper = actor.getInventory().removeItemNoUpdate(0);
        clearBlockMask(level, donor);
        level.removeBlock(donor, false);
        actor.setItemInHand(MAIN_HAND, paper);
        actor.setShiftKeyDown(true);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        h.assertTrue(paper.getItem().useOn(new UseOnContext(actor, MAIN_HAND, hit)).consumesAction()
                        && paper.isEmpty(), "Light installation failed");
        actor.setShiftKeyDown(false);
        actor.setItemInHand(MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        site.assertRules(pos, true);
        h.assertTrue(site.drops().isEmpty(), "Unexpected drop before break");
        return site;
    }

    @GameTest(template="arena", batch="harvest_loot", timeoutTicks=80)
    public static void doubleSlabProducesOneModifiedCarrierAndOnePlainSlab(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var site = prepare(h, Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE));
            var loot = site.mine();
            h.assertTrue(loot.size() == 2 && loot.stream().allMatch(st -> st.is(Items.OAK_SLAB) && st.getCount() == 1)
                            && loot.stream().filter(ConceptItemGrafting::hasAnyGraft).count() == 1,
                    "Double slab must split one carrier from one plain item, got " + loot);
            var lit = loot.stream().filter(ConceptItemGrafting::hasAnyGraft).findFirst().orElseThrow();
            var plain = loot.stream().filter(st -> !ConceptItemGrafting.hasAnyGraft(st)).findFirst().orElseThrow();
            site.putBack(lit, -1, true);
            site.putBack(plain, 1, false);
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="harvest_loot", timeoutTicks=80)
    public static void changedLootCarriesLightButNotTheOriginalCollisionCut(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var site = prepare(h, Blocks.STONE.defaultBlockState());
            var loot = site.mine();
            h.assertTrue(loot.size()==1 && loot.get(0).is(Items.COBBLESTONE) && loot.get(0).getCount()==1
                    && ConceptItemGrafting.hasAnyGraft(loot.get(0)),"Expected one lit cobblestone " + loot);
            var sheet = ConceptItemGrafting.ungraftAt(loot.get(0).copy(),0,"cobblestone");
            h.assertTrue(sheet.hasTag() && sheet.getTag().getInt(JsonTraitPaperItem.TAG_TRAIT_BIT)
                            == ISeveredCapability.TRAIT_BLOCK_LIGHT && sheet.getTag().getInt(JsonTraitPaperItem.TAG_BLOCK_LIGHT) == LIGHT,
                    "Changed loot lost the original brightness " + sheet);
            site.putBack(loot.get(0),-1,true,false);
            var unrelated = new ItemEntity(site.level, site.pos.getX() + .5, site.pos.getY() + .5, site.pos.getZ() + .5,
                    new ItemStack(Items.STONE));
            h.assertTrue(site.level.addFreshEntity(unrelated) && site.drops().size() == 1
                            && ItemStack.matches(unrelated.getItem(), new ItemStack(Items.STONE)),
                    "Same-tick unrelated stone inherited the removed carrier's rules");
            var untouched = unrelated.getItem().copy();
            unrelated.discard();
            site.putBack(untouched, 1, false);
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="harvest_loot", timeoutTicks=80)
    public static void identicalBarrelInsideBarrelNeverReceivesHostRules(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var site = prepare(h, Blocks.BARREL.defaultBlockState());
            var nested = new ItemStack(Items.BARREL).setHoverName(Component.literal("Inventory barrel"));
            ((Container)site.level.getBlockEntity(site.pos)).setItem(0, nested.copy());
            var loot = site.mine();
            h.assertTrue(loot.size() == 2 && loot.stream().allMatch(st -> st.is(Items.BARREL) && st.getCount() == 1)
                            && loot.stream().anyMatch(st -> ItemStack.matches(nested, st)),
                    "A barrel popped from the inventory became the carrier " + loot);
            site.putBack(loot.stream().filter(st -> !st.hasCustomHoverName()).findFirst().orElseThrow(), -1, true);
            site.putBack(loot.stream().filter(ItemStack::hasCustomHoverName).findFirst().orElseThrow(), 1, false);
            h.succeed();
        });
    }

    public static final class Veto {
        private final Site site;
        private int calls;
        Veto(Site site) { this.site = site; }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void cancel(BlockEvent.BreakEvent event) {
            if (event.getPlayer() == site.actor && site.pos.equals(event.getPos())) {
                calls++;
                event.setCanceled(true);
            }
        }
    }

    @GameTest(template="arena", batch="harvest_loot", timeoutTicks=80)
    public static void lateCancellationLeavesBothPhysicsAndSeveredRulesOnHost(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var site = prepare(h, Blocks.OAK_PLANKS.defaultBlockState());
            var veto = new Veto(site);
            MinecraftForge.EVENT_BUS.register(veto);
            try {
                h.assertTrue(!site.actor.gameMode.destroyBlock(site.pos) && veto.calls == 1 && site.drops().isEmpty()
                                && site.level.getBlockState(site.pos).is(Blocks.OAK_PLANKS),
                        "Canceled harvest removed the block or emitted an early drop");
            } finally {
                MinecraftForge.EVENT_BUS.unregister(veto);
            }
            site.assertRules(site.pos, true);
            var loot = site.mine();
            h.assertTrue(loot.size() == 1 && loot.get(0).is(Items.OAK_PLANKS) && loot.get(0).getCount() == 1,
                    "Second break after veto must produce one carrier " + loot);
            site.putBack(loot.get(0), 1, true);
            h.succeed();
        });
    }
}

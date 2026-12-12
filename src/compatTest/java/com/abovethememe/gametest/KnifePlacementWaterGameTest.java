package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Air-use only. No supplied hit position, block click, or synthetic placement event. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifePlacementWaterGameTest {
    private static final String EGGS = "alexsmobs:triops_eggs";

    private static void aim(Site s, BlockPos surface) {
        var player = s.miner();
        var from = player.getEyePosition();
        var delta = Vec3.atBottomCenterOf(surface).add(0,-.15,0).subtract(from);
        player.setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));
        player.setXRot((float)Math.toDegrees(Math.atan2(-delta.y,delta.horizontalDistance())));
        var hit = s.level().clip(new ClipContext(from,from.add(player.getLookAngle().scale(4.5)),
                ClipContext.Block.OUTLINE,ClipContext.Fluid.SOURCE_ONLY,player));
        s.h().assertTrue(hit.getType()==HitResult.Type.BLOCK && hit.getBlockPos().equals(surface.below()),
                "Player did not face the test water source " + hit.getBlockPos());
    }

    private static InteractionResult use(Site s, ItemStack stack) {
        var player = s.miner();
        player.setItemInHand(MAIN_HAND,stack);
        return player.gameMode.useItem(player,s.level(),stack,MAIN_HAND);
    }

    public static final class DenyInput {
        private final Site site;
        private int seen;

        DenyInput(Site site) { this.site = site; }

        @SubscribeEvent(priority=EventPriority.HIGHEST)
        public void deny(PlayerInteractEvent.RightClickItem event) {
            if (event.getEntity()!=site.miner() || event.getHand()!=MAIN_HAND) return;
            ++seen;
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    private static void noPlacement(Site s, ItemStack held, ItemStack before, Block block, String phase) {
        var pos = s.target();
        s.h().assertTrue(s.level().isEmptyBlock(pos) && s.level().getFluidState(pos.below()).isSource()
                        && !s.level().getBlockTicks().hasScheduledTick(pos,block)
                        && s.miner().getMainHandItem()==held && ItemStack.matches(held,before),
                phase + " changed water, scheduled a hatch or consumed the hand " + held.getTag()
                        + " at " + s.level().getBlockState(pos));
    }

    private static void canceled(Site s, ItemStack host, Block block) {
        var keep = host.copy();
        var input = new DenyInput(s);
        MinecraftForge.EVENT_BUS.register(input);
        try {
            s.h().assertTrue(use(s,host)==InteractionResult.FAIL && input.seen==1,"Skipped Forge air-use denial");
            noPlacement(s,host,keep,block,"Denied input");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(input);
        }
        var late = new KnifePlacementCommitGameTest.LateDenial(s.miner(),s.target());
        MinecraftForge.EVENT_BUS.register(late);
        try {
            use(s,host);
            s.h().assertTrue(late.seen==1 && !late.premature,
                    "Expected one real Forge placement before late denial, got " + late.seen);
            noPlacement(s,host,keep,block,"Canceled water placement");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(late);
        }
    }

    private static int hatch(Site s) {
        var pos = s.target();
        var level = s.level();
        // Run the placed block's original scheduled callback immediately after proving
        // the tick was queued. No test-side mobs are created.
        level.getBlockState(pos).tick(level,pos,level.getRandom());
        var triops = level.getEntitiesOfClass(Entity.class,new AABB(pos).inflate(1.5),
                e -> "alexsmobs:triops".equals(String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(e.getType()))));
        try {
            s.h().assertTrue(level.isEmptyBlock(pos) && triops.size()>=2 && triops.size()<=3,
                    "Borrowed eggs did not hatch through their own callback count=" + triops.size());
            return triops.size();
        } finally {
            triops.forEach(Entity::discard);
        }
    }

    private static void compare(GameTestHelper h, String id) {
        arena(h,s -> {
            var item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id));
            if (!(item instanceof BlockItem source)) throw new AssertionError("Missing water item " + id);
            var block = source.getBlock();
            var level = s.level();
            var target = s.target();
            var control = target.west(2);
            boolean eggs = EGGS.equals(id);
            // Separate water surfaces prevent the control's scheduled hatch from
            // satisfying the assertion for the grafted book.
            for (var at : new BlockPos[]{target,control})
                level.setBlockAndUpdate(at.below(),Blocks.WATER.defaultBlockState());
            try {
                aim(s,control);
                var original = new ItemStack(item);
                var nativeAction = use(s,original);
                var expected = level.getBlockState(control);
                h.assertTrue(nativeAction.consumesAction() && expected.is(block) && original.isEmpty()
                                && level.getFluidState(control.below()).isSource()
                                && level.getBlockTicks().hasScheduledTick(control,block)==eggs,
                        "Bad water-use control " + id + " result=" + nativeAction + " state=" + expected);

                aim(s,target);
                var donor = new ItemStack(item);
                var paper = s.cut(donor,"placement:"+id);
                var disabled = ItemStack.of(donor.serializeNBT());
                var unchanged = disabled.copy();
                use(s,disabled);
                noPlacement(s,disabled,unchanged,block,"Severed source");

                var maker = s.owner();
                var book = new ItemStack(Items.BOOK);
                book.getOrCreateTag().putInt("water_marker",73);
                maker.getInventory().setItem(11,book);
                maker.inventoryMenu.setCarried(paper);
                maker.inventoryMenu.clicked(11,1,ClickType.PICKUP,maker);
                var host = ItemStack.of(maker.getInventory().removeItemNoUpdate(11).serializeNBT());
                h.assertTrue(paper.isEmpty() && maker.inventoryMenu.getCarried().isEmpty()
                                && ConceptItemGrafting.hasAnyGraft(host),"Book rejected water power " + id);
                canceled(s,host,block);
                var action = use(s,host);
                h.assertTrue(action.consumesAction() && expected.equals(level.getBlockState(target))
                                && expected.equals(level.getBlockState(control))
                                && level.getFluidState(target.below()).isSource()
                                && level.getBlockTicks().hasScheduledTick(target,block)==eggs,
                        "Water placement lost its native block or scheduled behavior " + id + " " + action
                                + " " + level.getBlockState(target));
                h.assertTrue(s.miner().getMainHandItem()==host && host.is(Items.BOOK) && host.getCount()==1
                                && host.getOrCreateTag().getInt("water_marker")==73 && !ConceptItemGrafting.hasAnyGraft(host)
                                && ItemMechanicInspector.severItemTrait(host,KIND_ITEM_SPECIAL,0,"ungraft:0").isEmpty(),
                        "Host lost or power duplicated after real placement");
                int hatched = eggs ? hatch(s) : 0;
                level.removeBlock(target,false);
                use(s,host);
                h.assertTrue(level.isEmptyBlock(target) && level.getFluidState(target.below()).isSource()
                                && ItemStack.matches(disabled,unchanged),"Replayed water placement or changed the original");
                AboveTheMemeMod.LOGGER.info("PLACEMENT_WATER_PASS id={} source=disabled air=1 cancel=retry book=1 replay=0 hatch={}",
                        id,hatched);
            } finally {
                for (var at : new BlockPos[]{target,control}) {
                    level.removeBlock(at,false);
                    level.setBlockAndUpdate(at.below(),Blocks.AIR.defaultBlockState());
                }
            }
        });
    }

    @GameTest(template="arena",batch="knife_placement_water",timeoutTicks=140)
    public static void lilyPadUsesThePlayersWaterRayAndRetriesAfterLateDenial(GameTestHelper h) {
        compare(h,"minecraft:lily_pad");
    }

    @GameTest(template="arena",batch="knife_placement_water",timeoutTicks=140)
    public static void alexsMobsTriopsEggsKeepOriginalWaterUseAndHatching(GameTestHelper h) {
        if (!ModList.get().isLoaded("alexsmobs")) {
            AboveTheMemeMod.LOGGER.info("PACK_SKIP scenario=placement:{} missing=alexsmobs",EGGS);
            h.succeed();
            return;
        }
        compare(h,EGGS);
    }
}

package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_LIGHT;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.clearBlockMask;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.hasFlag;
import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifePlacementVariantsGameTest {
    private static final String TORCH = "placement:minecraft:torch";
    private static final String SNOW = "placement:minecraft:powder_snow_bucket";

    // Use the inventory action that consumes the real sheet, then load the host from its save.
    private static ItemStack graft(Site s, ItemStack host, ItemStack paper) {
        var maker = s.owner();
        maker.getInventory().setItem(11,host);
        maker.inventoryMenu.setCarried(paper);
        maker.inventoryMenu.clicked(11,1,ClickType.PICKUP,maker);
        var saved = maker.getInventory().removeItemNoUpdate(11);
        s.h().assertTrue(paper.isEmpty() && maker.inventoryMenu.getCarried().isEmpty()
                        && ConceptItemGrafting.hasAnyGraft(saved),"Inventory rejected the placement");
        return ItemStack.of(saved.serializeNBT());
    }

    private record Use(Site site, InteractionHand hand, BlockHitResult hit) {
        InteractionResult click(boolean direct) {
            var p = site.miner();
            var held = p.getItemInHand(hand);
            return direct ? held.useOn(new UseOnContext(p,hand,hit))
                    : p.gameMode.useItemOn(p,site.level(),held,hand,hit);
        }

        int buckets() {
            var dropped = site.level().getEntitiesOfClass(ItemEntity.class,new AABB(site.target()).inflate(3),
                    entity -> !entity.isRemoved() && entity.getItem().is(Items.BUCKET));
            site.h().assertTrue(dropped.isEmpty(),"Unexpected bucket on the ground");
            return site.miner().getInventory().countItem(Items.BUCKET);
        }

        void exercise(ItemStack paper, boolean direct) {
            var s = site;
            var h = s.h();
            var player = s.miner();
            var otherHand = hand==MAIN_HAND ? OFF_HAND : MAIN_HAND;
            var idle = graft(s,new ItemStack(Items.STICK),s.cut(new ItemStack(Items.STONE),"placement:minecraft:stone"));
            var untouched = idle.copy();
            var book = new ItemStack(Items.BOOK);
            book.getOrCreateTag().putInt("variant_marker",73);
            var host = graft(s,book,paper);
            var before = host.copy();
            player.setItemInHand(otherHand,idle);
            player.setItemInHand(hand,host);
            var denial = new KnifePlacementCommitGameTest.LateDenial(player,s.target());
            MinecraftForge.EVENT_BUS.register(denial);
            try {
                click(direct);
                h.assertTrue(denial.seen==1 && !denial.premature && s.level().isEmptyBlock(s.target())
                                && !hasFlag(s.level(),s.target(),BLOCK_LIGHT) && buckets()==0
                                && player.getItemInHand(hand)==host && ItemStack.matches(host,before)
                                && player.getItemInHand(otherHand)==idle && ItemStack.matches(idle,untouched),
                        "Canceled placement lost a hand, leaked a bucket or changed the target " + hand);
            } finally {
                MinecraftForge.EVENT_BUS.unregister(denial);
            }
            var result = click(direct);
            h.assertTrue(result.consumesAction() && player.getItemInHand(hand)==host
                            && host.is(Items.BOOK) && host.getCount()==1 && host.getOrCreateTag().getInt("variant_marker")==73
                            && player.getItemInHand(otherHand)==idle && ItemStack.matches(idle,untouched)
                            && !ConceptItemGrafting.hasAnyGraft(host)
                            && ItemMechanicInspector.severItemTrait(host,KIND_ITEM_SPECIAL,0,"ungraft:0").isEmpty(),
                    "Retry spent or replaced the wrong item " + hand + " " + result + " " + host.getTag());
        }

        void noReplay(int expectedBuckets) {
            var s = site;
            clearBlockMask(s.level(),s.target());
            s.level().removeBlock(s.target(),false);
            click(false);
            click(true);
            s.h().assertTrue(s.level().isEmptyBlock(s.target()) && buckets()==expectedBuckets
                            && s.miner().getInventory().countItem(Items.BOOK)==1
                            && s.miner().getInventory().countItem(Items.STICK)==1,
                    "Spent placement replayed, duplicated a remainder or consumed a host");
        }
    }

    private static Use setup(Site s, InteractionHand hand, boolean wall) {
        var face = wall ? Direction.NORTH : Direction.UP;
        var support = s.target().relative(face.getOpposite());
        s.level().setBlockAndUpdate(support,Blocks.STONE.defaultBlockState());
        var point = Vec3.atCenterOf(support).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5));
        return new Use(s,hand,new BlockHitResult(point,face,support,false));
    }

    private static void cleanup(Use use) {
        var s = use.site;
        clearBlockMask(s.level(),s.target());
        s.level().removeBlock(s.target(),false);
        s.level().removeBlock(use.hit.getBlockPos(),false);
    }

    // Query the actual light engine. The immutable torch block state still declares level 14
    // when a position-specific severance suppresses its emission.
    private static int emission(Site s) {
        var engine = s.level().getLightEngine().getLayerListener(LightLayer.BLOCK);
        try {
            var get = BlockLightEngine.class.getDeclaredMethod("getEmission",long.class,BlockState.class);
            get.setAccessible(true);
            return (int)get.invoke(engine,s.target().asLong(),s.level().getBlockState(s.target()));
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Cannot read real torch emission",error);
        }
    }

    private static void torch(GameTestHelper h, boolean wall, boolean dark) {
        arena(h,s -> {
            var use = setup(s,wall ? OFF_HAND : MAIN_HAND,wall);
            try {
                s.miner().setItemInHand(use.hand,new ItemStack(Items.TORCH));
                var nativeResult = use.click(false);
                var expected = s.level().getBlockState(s.target());
                h.assertTrue(nativeResult.consumesAction() && expected.is(wall ? Blocks.WALL_TORCH : Blocks.TORCH)
                                && (!wall || expected.getValue(BlockStateProperties.HORIZONTAL_FACING)==Direction.NORTH)
                                && emission(s)==14,"Bad native torch control " + expected);
                s.level().removeBlock(s.target(),false);
                var donor = new ItemStack(Items.TORCH);
                if (dark) {
                    var light = s.cut(donor,"block_light:14");
                    h.assertTrue(light.getOrCreateTag().getInt(JsonTraitPaperItem.TAG_BLOCK_LIGHT)==14,
                            "Did not recover the original light");
                }
                var paper = s.cut(donor,TORCH);
                if (dark) {
                    s.learn(paper);
                    ConceptKnifeDispatcher.severBorrowedTrait(s.level(),s.owner(),s.miner(),"skill:"+TORCH);
                    paper = s.recovered();
                }
                use.exercise(paper,wall);
                var actual = emission(s);
                h.assertTrue(expected.equals(s.level().getBlockState(s.target()))
                                && hasFlag(s.level(),s.target(),BLOCK_LIGHT)==dark
                                && !hasFlag(s.level(),use.hit.getBlockPos(),BLOCK_LIGHT) && actual==(dark ? 0 : 14),
                        "Torch changed variant or misplaced the light loss " + expected + " actual="
                                + s.level().getBlockState(s.target()) + " emission=" + actual);
                use.noReplay(0);
                AboveTheMemeMod.LOGGER.info("PLACEMENT_TORCH_PASS wall={} light={} hand={} cancel=retry",wall,actual,use.hand);
            } finally {
                cleanup(use);
            }
        });
    }

    @GameTest(template="arena",batch="knife_placement_variants",timeoutTicks=140)
    public static void borrowedFloorTorchEmitsFourteenAfterRetry(GameTestHelper h) {
        torch(h,false,false);
    }

    @GameTest(template="arena",batch="knife_placement_variants",timeoutTicks=140)
    public static void borrowedOffhandTorchChoosesLitWallVariant(GameTestHelper h) {
        torch(h,true,false);
    }

    @GameTest(template="arena",batch="knife_placement_variants",timeoutTicks=140)
    public static void severedLightStaysOffAfterPlayerReturnAndOffhandWallPlacement(GameTestHelper h) {
        torch(h,true,true);
    }

    private static void snow(GameTestHelper h, InteractionHand hand) {
        arena(h,s -> {
            var use = setup(s,hand,false);
            try {
                var player = s.miner();
                player.setItemInHand(hand,new ItemStack(Items.POWDER_SNOW_BUCKET));
                h.assertTrue(use.click(false).consumesAction() && player.getItemInHand(hand).is(Items.BUCKET)
                                && use.buckets()==1 && s.level().getBlockState(s.target()).is(Blocks.POWDER_SNOW),
                        "Real powder snow did not return exactly one bucket");
                s.level().removeBlock(s.target(),false);
                var donor = new ItemStack(Items.POWDER_SNOW_BUCKET);
                var paper = s.cut(donor,SNOW);
                player.setItemInHand(hand,donor);
                use.click(false);
                h.assertTrue(s.level().isEmptyBlock(s.target()) && use.buckets()==0
                                && player.getItemInHand(hand)==donor && donor.is(Items.POWDER_SNOW_BUCKET),
                        "Disabled bucket still placed or created an empty bucket");
                use.exercise(paper,hand==OFF_HAND);
                h.assertTrue(s.level().getBlockState(s.target()).is(Blocks.POWDER_SNOW) && use.buckets()==1
                                && player.getInventory().countItem(Items.POWDER_SNOW_BUCKET)==0,
                        "Expected one original powder snow block and one empty bucket, got " + use.buckets());
                use.noReplay(1);
                AboveTheMemeMod.LOGGER.info("PLACEMENT_SNOW_PASS hand={} canceled=0 success=1 replay=0 other=untouched",hand);
            } finally {
                cleanup(use);
            }
        });
    }

    @GameTest(template="arena",batch="knife_placement_variants",timeoutTicks=140)
    public static void mainHandBookKeepsItsSlotAndReceivesOneEmptyBucketOnlyOnSuccess(GameTestHelper h) {
        snow(h,MAIN_HAND);
    }

    @GameTest(template="arena",batch="knife_placement_variants",timeoutTicks=140)
    public static void offHandBookReturnsOneBucketWithoutReplacingEitherHand(GameTestHelper h) {
        snow(h,OFF_HAND);
    }
}

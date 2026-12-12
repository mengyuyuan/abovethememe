package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.function.Consumer;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_RECOVER_ABILITY;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.collectBlockEntries;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.severBlockTrait;
import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Compare a real survival placement to the transferred action at the very same position. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifePlacementPacksGameTest {
    private static final String CHEST = "ironchest:iron_chest";
    private static final String FURNACE = "ironfurnaces:iron_furnace";
    private static final String CABINET = "farmersdelight:oak_cabinet";
    private static final String ONION = "farmersdelight:onion";
    private static final String LETTUCE = "kaleidoscope_cookery:lettuce_seed";

    private static void setup(GameTestHelper h, String id, Consumer<Site> scenario) {
        var mod = ResourceLocation.tryParse(id).getNamespace();
        if (!ModList.get().isLoaded(mod)) {
            AboveTheMemeMod.LOGGER.info("PACK_SKIP scenario=placement:{} missing={}",id,mod);
            h.succeed();
            return;
        }
        arena(h,s -> {
            s.miner().setYRot(90);
            s.level().setBlockAndUpdate(s.target().below(),Blocks.STONE.defaultBlockState());
            try {
                scenario.accept(s);
            } finally {
                s.miner().setShiftKeyDown(false);
                clear(s);
                s.level().removeBlock(s.target().below(),false);
            }
        });
    }

    private static void clear(Site s) {
        if (s.level().getBlockEntity(s.target()) instanceof Container slots) slots.clearContent();
        s.level().removeBlock(s.target(),false);
    }

    private static ItemStack fresh(String id) {
        var item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id));
        if (!(item instanceof BlockItem)) throw new AssertionError("Missing modded BlockItem " + id);
        return new ItemStack(item);
    }

    private static ItemStack saved(ItemStack stack) {
        return ItemStack.of(stack.serializeNBT());
    }

    private static InteractionResult click(Site s, ItemStack stack, boolean direct) {
        var player = s.miner();
        player.setItemInHand(MAIN_HAND,stack);
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(s.target()),Direction.UP,s.target().below(),false);
        return direct ? stack.useOn(new UseOnContext(player,MAIN_HAND,hit))
                : player.gameMode.useItemOn(player,s.level(),stack,MAIN_HAND,hit);
    }

    private record Placed(BlockState state, Class<?> entityType, int slots) {}

    private static Placed placed(Site s) {
        var entity = s.level().getBlockEntity(s.target());
        return new Placed(s.level().getBlockState(s.target()),entity==null ? null : entity.getClass(),
                entity instanceof Container container ? container.getContainerSize() : 0);
    }

    private static Placed control(Site s, String id, boolean direct) {
        var original = fresh(id);
        var block = ((BlockItem)original.getItem()).getBlock();
        var result = click(s,original,direct);
        var nativePlacement = placed(s);
        s.h().assertTrue(result.consumesAction() && original.isEmpty() && nativePlacement.state.is(block),
                "Native control failed for " + id + " " + result + " " + nativePlacement);
        clear(s);
        return nativePlacement;
    }

    private static ItemStack cut(Site s, ItemStack donor, String id) {
        var key = "placement:" + id;
        var rows = ItemMechanicInspector.collectItemEntries(donor).stream()
                .filter(e -> key.equals(e.keyId()) && !e.severed()).toList();
        s.h().assertTrue(rows.size()==1 && rows.get(0).kind()==KIND_ITEM_SPECIAL,
                "Expected one selectable placement row " + key + " got " + rows);
        var paper = s.cut(donor,key);
        s.h().assertTrue(key.equals(paper.getOrCreateTag().getString(JsonTraitPaperItem.TAG_KEY_ID)),
                "Wrong placement paper " + paper.getTag());
        // Both the packet entry point and a direct mod call must respect the cut, even after saving.
        var disabled = saved(donor);
        for (boolean direct : new boolean[]{false,true}) {
            click(s,disabled,direct);
            s.h().assertTrue(disabled.getCount()==1 && disabled.is(donor.getItem())
                            && s.level().isEmptyBlock(s.target())
                            && ItemMechanicInspector.severItemTrait(disabled,KIND_ITEM_SPECIAL,0,key).isEmpty(),
                    "Severed donor spent, placed or duplicated " + id + " direct=" + direct);
        }
        if (ONION.equals(id)) {
            var player = s.miner();
            player.getFoodData().setFoodLevel(5);
            var start = player.gameMode.useItem(player,s.level(),disabled,MAIN_HAND);
            int ticks = player.getUseItemRemainingTicks();
            s.h().assertTrue(start.consumesAction() && player.isUsingItem() && ticks>1 && ticks<=100,
                    "Removing planting also disabled eating an onion");
            for (int i=0;i<ticks;++i) {
                ++player.tickCount;
                player.doTick();
            }
            s.h().assertTrue(!player.isUsingItem() && player.getMainHandItem().isEmpty()
                            && player.getFoodData().getFoodLevel()>5,"No nutrition from the severed onion");
        }
        return paper;
    }

    private static ItemStack attach(Site s, Item item, ItemStack paper) {
        var carrier = new ItemStack(item);
        carrier.getOrCreateTag().putInt("pack_marker",42);
        s.h().assertTrue(ConceptItemGrafting.graftTraitOntoItem(carrier,paper),
                "Cannot attach placement to " + item + " from " + paper.getTag());
        paper.shrink(1);
        return saved(carrier);
    }

    private static void retryable(Site s, ItemStack host, ItemStack expected, String phase) {
        s.h().assertTrue(ItemStack.matches(s.miner().getMainHandItem(),expected) && ItemStack.matches(host,expected)
                        && ConceptItemGrafting.hasAnyGraft(host),
                "Failed placement consumed or changed " + phase + " " + host.getTag());
    }

    private static void transfer(Site s, String id, Item carrier, boolean direct, boolean crop) {
        var h = s.h();
        var level = s.level();
        var soil = s.target().below();
        if (crop) {
            var seed = fresh(id);
            click(s,seed,direct);
            h.assertTrue(!seed.isEmpty() && level.isEmptyBlock(s.target()),"Native seed planted on stone");
            level.setBlockAndUpdate(soil,Blocks.FARMLAND.defaultBlockState());
        }
        var expected = control(s,id,direct);
        if (CHEST.equals(id)) h.assertTrue(expected.slots==54,"Expected a double-size iron chest");
        if (FURNACE.equals(id)) h.assertTrue(expected.slots>=3,"Missing original furnace inventory");
        if (CABINET.equals(id)) h.assertTrue(expected.slots>0
                        && expected.state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                        && expected.state.getValue(BlockStateProperties.HORIZONTAL_FACING)==Direction.EAST,
                "Expected a working east-facing cabinet, got " + expected);
        var paper = cut(s,fresh(id),id);
        var host = attach(s,carrier,paper);
        var keep = host.copy();
        if (crop) {
            level.setBlockAndUpdate(soil,Blocks.STONE.defaultBlockState());
            click(s,host,direct);
            h.assertTrue(level.isEmptyBlock(s.target()),"Borrowed planting ignored invalid soil " + id);
            level.setBlockAndUpdate(soil,Blocks.FARMLAND.defaultBlockState());
        } else {
            level.setBlockAndUpdate(s.target(),Blocks.BEDROCK.defaultBlockState());
            click(s,host,direct);
            h.assertTrue(level.getBlockState(s.target()).is(Blocks.BEDROCK),"Occupied target replaced by " + id);
            clear(s);
        }
        retryable(s,host,keep,id);
        if (CHEST.equals(id)) {
            var denial = new KnifePlacementCommitGameTest.LateDenial(s.miner(),s.target());
            MinecraftForge.EVENT_BUS.register(denial);
            try {
                click(s,host,direct);
                h.assertTrue(denial.seen==1 && !denial.premature && level.isEmptyBlock(s.target())
                                && level.getBlockEntity(s.target())==null,
                        "Did not roll back a real canceled placement, events=" + denial.seen);
            } finally {
                MinecraftForge.EVENT_BUS.unregister(denial);
            }
            retryable(s,host,keep,"late Forge cancellation");
        }
        var back = saved(ConceptItemGrafting.ungraftAt(host,0,"PlaceQA"));
        h.assertTrue(back.getItem() instanceof JsonTraitPaperItem && back.getCount()==1
                        && ("placement:"+id).equals(back.getOrCreateTag().getString(JsonTraitPaperItem.TAG_KEY_ID))
                        && ConceptItemGrafting.ungraftAt(host,0,"PlaceQA").isEmpty(),
                "Could not recover exactly one unused placement " + id);
        host = attach(s,carrier,back);
        var result = click(s,host,direct);
        h.assertTrue(result.consumesAction() && expected.equals(placed(s)),
                "Borrowed " + id + " differs from native " + expected + " got " + result + " " + placed(s));
        h.assertTrue(host.is(carrier) && host.getCount()==1 && s.miner().getMainHandItem()==host
                        && host.getOrCreateTag().getInt("pack_marker")==42,
                "Placement consumed or replaced host " + id);
        clear(s);
        var spent = saved(host);
        h.assertTrue(ConceptItemGrafting.ungraftAt(saved(spent),0,"PlaceQA").isEmpty(),
                "Placement could be recovered immediately after use " + id);
        click(s,spent,direct);
        h.assertTrue(level.isEmptyBlock(s.target()) && !ConceptItemGrafting.hasAnyGraft(spent)
                        && ConceptItemGrafting.ungraftAt(spent,0,"PlaceQA").isEmpty()
                        && s.miner().getInventory().countItem(carrier)==1,
                "Placement replayed or remained recoverable " + id + " " + spent.getTag());
        AboveTheMemeMod.LOGGER.info("PACK_PLACEMENT_PASS id={} direct={} host={} state={} slots={} retry=true spent=true",
                id,direct,carrier,expected.state,expected.slots);
    }

    @GameTest(template="arena",batch="knife_placement_packs",timeoutTicks=140)
    public static void ironChestRetainsFiftyFourSlotsAfterForgeDeniesTheFirstPlacement(GameTestHelper h) {
        setup(h,CHEST,s -> transfer(s,CHEST,Items.BOOK,false,false));
    }

    @GameTest(template="arena",batch="knife_placement_packs",timeoutTicks=140)
    public static void ironFurnaceUsesItsRealBlockEntityWhenAStickIsUsedDirectly(GameTestHelper h) {
        setup(h,FURNACE,s -> transfer(s,FURNACE,Items.STICK,true,false));
    }

    @GameTest(template="arena",batch="knife_placement_packs",timeoutTicks=140)
    public static void borrowedFarmersCabinetFacesThePlayerAndKeepsNativeStorage(GameTestHelper h) {
        setup(h,CABINET,s -> transfer(s,CABINET,Items.STICK,false,false));
    }

    @GameTest(template="arena",batch="knife_placement_packs",timeoutTicks=140)
    public static void farmersOnionRetainsNutritionButOnlyTheBookCanPlantIt(GameTestHelper h) {
        setup(h,ONION,s -> transfer(s,ONION,Items.BOOK,false,true));
    }

    @GameTest(template="arena",batch="knife_placement_packs",timeoutTicks=140)
    public static void kaleidoscopeLettuceStillNeedsFarmlandOnAStick(GameTestHelper h) {
        setup(h,LETTUCE,s -> transfer(s,LETTUCE,Items.STICK,true,true));
    }

    private static List<String> recoverable(Site s) {
        return collectBlockEntries(s.level(),s.floor()).stream()
                .filter(e -> e.traitBit()==BLOCK_RECOVER_ABILITY && e.keyId().startsWith("block_ability:"))
                .map(e -> e.keyId()).toList();
    }

    @GameTest(template="arena",batch="knife_placement_packs",timeoutTicks=140)
    public static void sneakUseOnStoneConsumesOneIronFurnaceFromTheFloor(GameTestHelper h) {
        setup(h,FURNACE,s -> {
            var expected = control(s,FURNACE,false);
            s.paste(cut(s,fresh(FURNACE),FURNACE));
            var pending = recoverable(s);
            h.assertTrue(pending.size()==1,"Expected a single placement on the floor " + pending);
            var stick = new ItemStack(Items.STICK);
            s.tick();
            click(s,stick,false);
            h.assertTrue(s.level().isEmptyBlock(s.target()) && pending.equals(recoverable(s)),
                    "Plain click spent the platform ability");
            s.miner().setShiftKeyDown(true);
            h.assertTrue(click(s,stick,false).consumesAction() && expected.equals(placed(s)),
                    "Platform placed the wrong machine " + placed(s));
            clear(s);
            s.tick();
            click(s,stick,false);
            h.assertTrue(s.level().isEmptyBlock(s.target()) && stick.getCount()==1 && stick.is(Items.STICK)
                            && s.miner().getMainHandItem()==stick && recoverable(s).isEmpty()
                            && !severBlockTrait(s.level(),s.floor(),BLOCK_RECOVER_ABILITY,pending.get(0),s.owner())
                            && s.owner().getInventory().isEmpty(),
                    "Platform duplicated a spent placement or consumed the activator");
            AboveTheMemeMod.LOGGER.info("PACK_PLACEMENT_FLOOR_PASS id={} sneak=1 plain=0 stale=off",FURNACE);
        });
    }

    @GameTest(template="arena",batch="knife_placement_packs",timeoutTicks=140)
    public static void placeARealCarrierFirstThenBorrowItsFurnaceOnce(GameTestHelper h) {
        setup(h,FURNACE,s -> {
            var expected = control(s,FURNACE,false);
            var stone = attach(s,Items.COBBLESTONE,cut(s,fresh(FURNACE),FURNACE));
            var level = s.level();
            var player = s.owner();
            level.removeBlock(s.floor(),false);
            level.setBlockAndUpdate(s.floor().below(),Blocks.STONE.defaultBlockState());
            var hit = new BlockHitResult(Vec3.atBottomCenterOf(s.floor()),Direction.UP,s.floor().below(),false);
            player.setItemInHand(MAIN_HAND,stone);
            player.setShiftKeyDown(true);
            try {
                h.assertTrue(player.gameMode.useItemOn(player,level,stone,MAIN_HAND,hit).consumesAction()
                                && stone.isEmpty() && level.getBlockState(s.floor()).is(Blocks.COBBLESTONE)
                                && recoverable(s).size()==1 && player.getInventory().isEmpty(),
                        "Sneaking should install the carrier and its one placement, without a second paper");
                s.tick();
                var book = new ItemStack(Items.BOOK);
                s.miner().setShiftKeyDown(true);
                h.assertTrue(click(s,book,false).consumesAction() && expected.equals(placed(s))
                                && recoverable(s).isEmpty() && book.getCount()==1,
                        "Placed carrier failed to lend its stored furnace exactly once");
                clear(s);
                click(s,book,false);
                h.assertTrue(level.isEmptyBlock(s.target()) && level.getBlockState(s.floor()).is(Blocks.COBBLESTONE),
                        "Used carrier could place a second furnace");
                AboveTheMemeMod.LOGGER.info("PACK_PLACEMENT_CHAIN_PASS carrier=cobblestone installed=1 floor=furnace repeat=0");
            } finally {
                player.setShiftKeyDown(false);
                level.removeBlock(s.floor().below(),false);
            }
        });
    }

    @GameTest(template="arena",batch="knife_placement_packs",timeoutTicks=140)
    public static void populatedIronChestItemCannotBeCutAndStillPlacesItsContents(GameTestHelper h) {
        setup(h,CHEST,s -> {
            var original = fresh(CHEST);
            h.assertTrue(click(s,original,false).consumesAction(),"No real iron chest");
            var source = fresh(CHEST);
            var entity = s.level().getBlockEntity(s.target());
            var slots = (Container)entity;
            var diamond = new ItemStack(Items.DIAMOND,3);
            diamond.getOrCreateTag().putString("batch","packed");
            slots.setItem(slots.getContainerSize()-1,diamond.copy());
            entity.saveToItem(source);
            clear(s);
            source = saved(source);
            var before = source.serializeNBT().copy();
            h.assertTrue(BlockItem.getBlockEntityData(source)!=null,"Did not pack a chest");
            ItemMechanicInspector.collectItemEntries(source);
            for (int i=0;i<2;++i) {
                var paper = ItemMechanicInspector.severItemTrait(source,KIND_ITEM_SPECIAL,0,"placement:"+CHEST);
                h.assertTrue(paper.isEmpty() && before.equals(source.serializeNBT()),
                        "Packed chest was copied or modified by a refused cut");
            }
            h.assertTrue(click(s,source,false).consumesAction() && source.isEmpty(),"Refused chest cannot place");
            var restored = (Container)s.level().getBlockEntity(s.target());
            h.assertTrue(restored.getContainerSize()==54 && ItemStack.matches(restored.getItem(53),diamond)
                            && restored.countItem(Items.DIAMOND)==3 && s.miner().getInventory().isEmpty(),
                    "Failed cut changed or copied the last slot");
            AboveTheMemeMod.LOGGER.info("PACK_PLACEMENT_OCCUPIED_PASS id={} slot=53 diamonds=3 cut=blocked",CHEST);
        });
    }
}

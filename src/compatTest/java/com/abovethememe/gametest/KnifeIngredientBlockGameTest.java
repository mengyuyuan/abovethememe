package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockHarvest;
import com.abovethememe.core.conceptknife.BlockSliceProcessor;
import com.abovethememe.core.conceptknife.BlockMechanicManager.BlockSeverSavedData;
import com.abovethememe.core.conceptknife.BlockSkillGrafts;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.entity.slice.SlicedBlockEntity;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_MATERIAL;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.clearBlockMask;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.collectBlockEntries;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.severBlockTrait;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;
import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Only player placements and actual survival loot cross the item/block boundary.
 * The 2x2 inventory recipe and its result slot check each recovered material. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeIngredientBlockGameTest {
    private static final String KEY = "ingredient:minecraft:oak_log";

    private static void setup(GameTestHelper h, Consumer<Site> scenario) {
        arena(h,s -> {
            s.level().setBlockAndUpdate(s.target().below(),Blocks.STONE.defaultBlockState());
            try {
                scenario.accept(s);
            } finally {
                clearBlockMask(s.level(),s.target());
                s.level().removeBlock(s.target(),false);
                s.level().removeBlock(s.target().below(),false);
            }
        });
    }

    private static ItemStack saved(ItemStack stack) {
        return ItemStack.of(stack.serializeNBT());
    }

    private static ItemStack paper(Site s) {
        var oak = new ItemStack(Items.OAK_LOG);
        oak.getOrCreateTag().putString("batch","oregon");
        return s.cut(oak,KEY);
    }

    private static void verifyPaper(Site s, ItemStack sheet) {
        var tag = sheet.getOrCreateTag();
        s.h().assertTrue(sheet.getItem() instanceof JsonTraitPaperItem && sheet.getCount()==1
                        && KEY.equals(tag.getString(JsonTraitPaperItem.TAG_KEY_ID))
                        && "minecraft:oak_log".equals(tag.getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID))
                        && "oregon".equals(tag.getCompound(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT).getString("batch")),
                "Drop lost the original material identity or NBT " + tag);
    }

    private static ItemStack attach(Site s, Item carrier, ItemStack sheet) {
        verifyPaper(s,sheet);
        return install(s,carrier,sheet);
    }

    private static ItemStack install(Site s, Item carrier, ItemStack sheet) {
        var owner = s.owner();
        var menu = owner.inventoryMenu;
        owner.getInventory().setItem(11,new ItemStack(carrier));
        menu.setCarried(sheet);
        menu.clicked(11,1,ClickType.PICKUP,owner);
        var host = saved(owner.getInventory().removeItemNoUpdate(11));
        s.h().assertTrue(host.is(carrier) && sheet.isEmpty() && menu.getCarried().isEmpty()
                        && ConceptItemGrafting.hasAnyGraft(host),"Cannot attach to " + carrier);
        return host;
    }

    private static BlockHitResult top(BlockPos pos) {
        return new BlockHitResult(Vec3.atBottomCenterOf(pos.above()),Direction.UP,pos,false);
    }

    private static void place(Site s, ItemStack stack) {
        var player = s.miner();
        var item = stack.getItem();
        player.setItemInHand(MAIN_HAND,stack);
        var result = player.gameMode.useItemOn(player,s.level(),stack,MAIN_HAND,top(s.target().below()));
        s.h().assertTrue(result.consumesAction() && stack.isEmpty() && s.level().getBlockState(s.target()).getBlock().asItem()==item
                        && player.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get())==0,
                "Placement failed or immediately refunded the material " + item);
    }

    private static List<ItemStack> mine(Site s, boolean silk) {
        var miner = s.miner();
        var tool = new ItemStack(Items.DIAMOND_PICKAXE);
        if (silk) tool.enchant(Enchantments.SILK_TOUCH,1);
        miner.setItemInHand(MAIN_HAND,tool);
        var bounds = new AABB(s.target()).inflate(1);
        s.h().assertTrue(s.level().getEntitiesOfClass(ItemEntity.class,bounds,e -> !e.isRemoved()).isEmpty(),
                "Paper or loot appeared before the break");
        s.h().assertTrue(miner.gameMode.destroyBlock(s.target()) && s.level().isEmptyBlock(s.target()),
                "Survival break failed");
        var drops = s.level().getEntitiesOfClass(ItemEntity.class,bounds,e -> !e.isRemoved());
        var result = drops.stream().map(e -> saved(e.getItem())).toList();
        drops.forEach(ItemEntity::discard);
        s.h().assertTrue(miner.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get())==0
                        && s.owner().getInventory().isEmpty() && result.stream().allMatch(stack -> stack.getCount()==1),
                "Unexpected extra material or paper " + result);
        return result;
    }

    private static ItemStack cycle(Site s, ItemStack stack, boolean silk) {
        var item = stack.getItem();
        place(s,stack);
        var loot = mine(s,silk);
        s.h().assertTrue(loot.size()==1 && loot.get(0).is(item),
                "Expected the original carrier only " + item + " got " + loot);
        return loot.get(0);
    }

    private static void craft(Site s, ItemStack ingredient, boolean allowed) {
        var actor = s.miner();
        var menu = actor.inventoryMenu;
        var keep = ingredient.copy();
        var oak = Ingredient.of(Items.OAK_LOG);
        s.h().assertTrue(oak.test(ingredient)==allowed,
                "Unexpected material identity " + ingredient + " " + ingredient.getTag());
        menu.setCarried(ingredient);
        menu.clicked(1,0,ClickType.PICKUP,actor);
        s.h().assertTrue(menu.getCarried().isEmpty() && ItemStack.matches(keep,menu.getSlot(1).getItem()),
                "Could not insert recovered carrier");
        menu.clicked(0,0,ClickType.PICKUP,actor);
        if (allowed) {
            s.h().assertTrue(ItemStack.matches(menu.getCarried(),new ItemStack(Items.OAK_PLANKS,4))
                            && !menu.getSlot(1).hasItem() && !menu.getSlot(0).hasItem(),
                    "Material did not yield exactly four planks " + menu.getCarried());
        } else {
            s.h().assertTrue(menu.getCarried().isEmpty() && !menu.getSlot(0).hasItem()
                            && ItemStack.matches(keep,menu.getSlot(1).getItem()),
                    "Severed or unrelated loot activated the vanilla recipe");
            menu.clicked(1,0,ClickType.PICKUP,actor);
        }
        menu.setCarried(ItemStack.EMPTY);
    }

    /** Round-trip the real saved payload but replace only this arena's position. */
    private static void reload(Site s, int cuts, int papers) {
        var data = BlockSeverSavedData.get(s.level());
        long pos = s.target().asLong();
        var list = data.save(new CompoundTag()).getList("grafts",Tag.TAG_COMPOUND);
        for (int i=0;i<list.size();++i) {
            var row = list.getCompound(i);
            if (row.getLong("p")!=pos) continue;
            try {
                var bytes = new ByteArrayOutputStream();
                NbtIo.writeCompressed(row.getCompound("abilities"),bytes);
                var payload = NbtIo.readCompressed(new ByteArrayInputStream(bytes.toByteArray()));
                s.h().assertTrue(payload.getInt("materialCuts")==cuts
                                && payload.getList("papers",Tag.TAG_COMPOUND).size()==papers,
                        "Incorrect recorded material quantities " + payload);
                var field = BlockSeverSavedData.class.getDeclaredField("abilities");
                field.setAccessible(true);
                var load = BlockSkillGrafts.class.getDeclaredMethod("load",long.class,CompoundTag.class);
                load.setAccessible(true);
                s.h().assertTrue(Boolean.TRUE.equals(load.invoke(field.get(data),pos,payload)),
                        "Could not restore saved material " + payload);
                return;
            } catch (ReflectiveOperationException | IOException error) {
                throw new AssertionError("Cannot read the block's own saved data",error);
            }
        }
        throw new AssertionError("Material state missing from save at " + s.target());
    }

    @GameTest(template="arena",batch="knife_ingredient_block",timeoutTicks=140)
    public static void mergedSlabsRememberOneOrTwoSeveredUnitsAcrossBinarySave(GameTestHelper h) {
        setup(h,s -> {
            var slab = Ingredient.of(Items.OAK_SLAB);
            var p = s.miner();
            for (int mask : new int[]{1,2,3}) {
                int cuts = Integer.bitCount(mask);
                var bottom = new ItemStack(Items.OAK_SLAB);
                var top = new ItemStack(Items.OAK_SLAB);
                if ((mask&1)!=0) s.cut(bottom,"ingredient:minecraft:oak_slab");
                if ((mask&2)!=0) s.cut(top,"ingredient:minecraft:oak_slab");
                place(s,bottom);
                h.assertTrue(s.level().getBlockState(s.target()).getValue(SlabBlock.TYPE)==SlabType.BOTTOM,
                        "No lower slab to merge");
                var hit = new BlockHitResult(Vec3.atCenterOf(s.target()),Direction.UP,s.target(),false);
                p.setItemInHand(MAIN_HAND,top);
                h.assertTrue(p.gameMode.useItemOn(p,s.level(),top,MAIN_HAND,hit).consumesAction()
                                && top.isEmpty() && s.level().getBlockState(s.target()).getValue(SlabBlock.TYPE)==SlabType.DOUBLE,
                        "Upper slab did not merge with the lower slab");
                reload(s,cuts,0);
                var drops = mine(s,false);
                h.assertTrue(drops.size()==2 && drops.stream().allMatch(stack -> stack.is(Items.OAK_SLAB))
                                && drops.stream().filter(slab::test).count()==2-cuts,
                        "Merged slab lost the material count mask=" + mask + " loot=" + drops);
                for (var stack : drops) if (!slab.test(stack))
                    h.assertTrue(ItemMechanicInspector.severItemTrait(stack,KIND_ITEM_SPECIAL,0,
                            "ingredient:minecraft:oak_slab").isEmpty(),"A returned slab gave a second paper");
            }
            AboveTheMemeMod.LOGGER.info("INGREDIENT_BLOCK_SLAB_PASS cuts=lower+upper+both valid=1+1+0 nbt=gzip");
        });
    }

    private static ItemStack cutInWorld(Site s, String id) {
        String key = "ingredient:"+id;
        var rows = collectBlockEntries(s.level(),s.target()).stream()
                .filter(e -> !e.severed() && e.traitBit()==BLOCK_MATERIAL && key.equals(e.keyId())).toList();
        s.h().assertTrue(rows.size()==1,"Expected one world material entry " + key);
        var before = s.level().getBlockState(s.target());
        s.h().assertTrue(severBlockTrait(s.level(),s.target(),BLOCK_MATERIAL,key,s.owner())
                        && !severBlockTrait(s.level(),s.target(),BLOCK_MATERIAL,key,s.owner())
                        && s.level().getBlockState(s.target()).equals(before),
                "World cut removed the block or failed to transfer exactly once " + key);
        var sheet = s.recovered();
        var tag = sheet.getOrCreateTag();
        s.h().assertTrue(key.equals(tag.getString(JsonTraitPaperItem.TAG_KEY_ID))
                        && id.equals(tag.getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID)),
                "Wrong source on the world material " + tag);
        reload(s,1,0);
        s.h().assertTrue(collectBlockEntries(s.level(),s.target()).stream()
                        .noneMatch(e -> key.equals(e.keyId()) && !e.severed())
                        && !severBlockTrait(s.level(),s.target(),BLOCK_MATERIAL,key,s.owner()),
                "Reload re-enabled a cut world material");
        return sheet;
    }

    @GameTest(template="arena",batch="knife_ingredient_block",timeoutTicks=140)
    public static void materialCutDirectlyFromAPlacedLogMakesStoneCraftPlanks(GameTestHelper h) {
        setup(h,s -> {
            place(s,new ItemStack(Items.OAK_LOG));
            var sheet = cutInWorld(s,"minecraft:oak_log");
            var loot = mine(s,false);
            h.assertTrue(loot.size()==1 && loot.get(0).is(Items.OAK_LOG)
                            && ItemMechanicInspector.severItemTrait(loot.get(0),KIND_ITEM_SPECIAL,0,KEY).isEmpty(),
                    "A placed log yielded an extra ingredient or lost its native drop");
            craft(s,loot.get(0),false);
            craft(s,install(s,Items.STONE,sheet),true);
            AboveTheMemeMod.LOGGER.info("INGREDIENT_WORLD_CUT_PASS source=oak_log stale=off harvest=disabled stone=4");
        });
    }

    @GameTest(template="arena",batch="knife_ingredient_block",timeoutTicks=140)
    public static void aPlacedUpperSlabCannotReturnItsMaterialTwice(GameTestHelper h) {
        setup(h,s -> {
            var p = s.miner();
            var ceiling = s.target().above();
            s.level().setBlockAndUpdate(ceiling,Blocks.STONE.defaultBlockState());
            try {
                var slab = new ItemStack(Items.OAK_SLAB);
                var face = new BlockHitResult(Vec3.atBottomCenterOf(ceiling),Direction.DOWN,ceiling,false);
                p.setItemInHand(MAIN_HAND,slab);
                h.assertTrue(p.gameMode.useItemOn(p,s.level(),slab,MAIN_HAND,face).consumesAction()
                                && slab.isEmpty() && s.level().getBlockState(s.target()).getValue(SlabBlock.TYPE)==SlabType.TOP,
                        "Failed to place an actual top slab");
                var sheet = cutInWorld(s,"minecraft:oak_slab");
                var loot = mine(s,false);
                h.assertTrue(loot.size()==1 && loot.get(0).is(Items.OAK_SLAB)
                                && !Ingredient.of(Items.OAK_SLAB).test(loot.get(0))
                                && ItemMechanicInspector.severItemTrait(loot.get(0),KIND_ITEM_SPECIAL,0,
                                        "ingredient:minecraft:oak_slab").isEmpty(),
                        "Top slab regained a spent ingredient after harvest");
                var host = install(s,Items.DIAMOND,sheet);
                h.assertTrue(Ingredient.of(Items.OAK_SLAB).test(host),"Top slab paper was unusable");
                AboveTheMemeMod.LOGGER.info("INGREDIENT_WORLD_TOP_PASS orientation=top harvest=disabled duplicate=0 alias=1");
            } finally {
                s.level().removeBlock(ceiling,false);
            }
        });
    }

    @GameTest(template="arena",batch="knife_ingredient_block",timeoutTicks=140)
    public static void severedLogShattersIntoOneUnusableItemFromTheUpperHalfOnly(GameTestHelper h) {
        setup(h,s -> {
            var level = s.level();
            var pos = s.target();
            var player = s.miner();
            place(s,new ItemStack(Items.OAK_LOG));
            var sheet = cutInWorld(s,"minecraft:oak_log");
            h.assertTrue(BlockHarvest.run(player,pos,() -> BlockHarvest.remove(player,pos,
                            () -> BlockSliceProcessor.sliceSingleBlock(level,pos,new Vec3(0,1,0),false)))
                            && level.isEmptyBlock(pos),"Survival slice failed");
            var area = new AABB(pos).inflate(2);
            var halves = level.getEntitiesOfClass(SlicedBlockEntity.class,area,e -> !e.isRemoved());
            h.assertTrue(halves.size()==2 && halves.stream().allMatch(e -> e.getBlockState().is(Blocks.OAK_LOG)),
                    "Expected two actual sliced log entities");
            var upper = halves.stream().filter(e -> e.getHalfSign()>0).findFirst().orElseThrow();
            var lower = halves.stream().filter(e -> e.getHalfSign()<0).findFirst().orElseThrow();
            try {
                // Drop the support one block. Let both real entity timers run through
                // hover, falling and shattering, then exercise a repeated interaction.
                level.setBlockAndUpdate(pos.below(2),Blocks.STONE.defaultBlockState());
                level.removeBlock(pos.below(),false);
                for (int tick=0;tick<12;++tick) {
                    if (!lower.isRemoved()) lower.tick();
                    if (!upper.isRemoved()) upper.tick();
                }
                h.assertTrue(lower.isRemoved() && !upper.isRemoved()
                                && level.getEntitiesOfClass(ItemEntity.class,area,e -> !e.isRemoved()).isEmpty(),
                        "The lower half or harvest frame produced unexpected loot");
                for (int tick=12;tick<30 && !upper.isRemoved();++tick) upper.tick();
                h.assertTrue(upper.isRemoved() && upper.getY()<pos.getY()-.25,"Upper half did not fall and shatter");
                player.setShiftKeyDown(true);
                upper.interact(player,MAIN_HAND);
                lower.interact(player,MAIN_HAND);
                var drops = level.getEntitiesOfClass(ItemEntity.class,area,e -> !e.isRemoved());
                h.assertTrue(drops.size()==1 && drops.get(0).getItem().is(Items.OAK_LOG)
                                && drops.get(0).getItem().getCount()==1 && sheet.getCount()==1,
                        "Repeated shatter produced more than one log or another paper " + drops);
                var log = saved(drops.get(0).getItem());
                drops.get(0).discard();
                h.assertTrue(ItemMechanicInspector.severItemTrait(log,KIND_ITEM_SPECIAL,0,KEY).isEmpty(),
                        "Upper half restored a cut material");
                craft(s,log,false);
                AboveTheMemeMod.LOGGER.info("INGREDIENT_SLICE_PASS halves=2 lower=0 upper=1 replay=0 craft=blocked");
            } finally {
                player.setShiftKeyDown(false);
                halves.forEach(SlicedBlockEntity::discard);
                level.removeBlock(pos.below(2),false);
            }
        });
    }

    @GameTest(template="arena",batch="knife_ingredient_block",timeoutTicks=140)
    public static void cuttingPlacementAfterMaterialCannotRestoreOakByBorrowingThePlacement(GameTestHelper h) {
        setup(h,s -> {
            var donor = new ItemStack(Items.OAK_LOG);
            var material = s.cut(donor,KEY);
            var placement = s.cut(donor,"placement:minecraft:oak_log");
            var book = install(s,Items.BOOK,placement);
            var actor = s.miner();
            actor.setItemInHand(MAIN_HAND,book);
            h.assertTrue(actor.gameMode.useItemOn(actor,s.level(),book,MAIN_HAND,top(s.target().below())).consumesAction()
                            && s.level().getBlockState(s.target()).is(Blocks.OAK_LOG)
                            && actor.getMainHandItem()==book && !ConceptItemGrafting.hasAnyGraft(book),
                    "Could not spend the placement independently of the material");
            reload(s,1,0);
            var loot = mine(s,false);
            h.assertTrue(loot.size()==1 && loot.get(0).is(Items.OAK_LOG)
                            && ItemMechanicInspector.severItemTrait(loot.get(0),KIND_ITEM_SPECIAL,0,KEY).isEmpty()
                            && !Ingredient.of(Items.OAK_LOG).test(donor),
                    "Borrowed placement restored or duplicated the source material");
            craft(s,loot.get(0),false);
            craft(s,install(s,Items.DIAMOND,material),true);
            AboveTheMemeMod.LOGGER.info("INGREDIENT_PLACEMENT_PASS material=first book=spent harvest=disabled diamond=4");
        });
    }

    @GameTest(template="arena",batch="knife_ingredient_block",timeoutTicks=140)
    public static void removedOakMaterialStaysOffAfterPlacingAndMiningTwice(GameTestHelper h) {
        setup(h,s -> {
            var original = new ItemStack(Items.OAK_LOG);
            var sheet = s.cut(original,KEY);
            var recovered = cycle(s,cycle(s,saved(original),false),false);
            craft(s,recovered,false);
            h.assertTrue(sheet.getCount()==1,"Lost the original ingredient paper");
            // Same position, same block, no loan. A stale mask cannot disable the next log.
            craft(s,cycle(s,new ItemStack(Items.OAK_LOG),false),true);
            AboveTheMemeMod.LOGGER.info("INGREDIENT_BLOCK_CUT_PASS source=oak_log cycles=2 disabled=1 nextLog=4");
        });
    }

    @GameTest(template="arena",batch="knife_ingredient_block",timeoutTicks=140)
    public static void cobblestoneCarriesOakThroughTwoSurvivalHarvests(GameTestHelper h) {
        setup(h,s -> {
            var host = attach(s,Items.COBBLESTONE,paper(s));
            var recovered = cycle(s,cycle(s,host,false),false);
            h.assertTrue(ConceptItemGrafting.getGraftedTraitsTag(recovered).size()==1,
                    "Repeated harvest lost or duplicated the material on cobblestone");
            craft(s,recovered,true);
            craft(s,cycle(s,new ItemStack(Items.COBBLESTONE),false),false);
            AboveTheMemeMod.LOGGER.info("INGREDIENT_BLOCK_LOOT_PASS host=cobblestone cycles=2 planks=4 next=plain");
        });
    }

    @GameTest(template="arena",batch="knife_ingredient_block",timeoutTicks=140)
    public static void changedLootKeepsTheGraftThroughPlacementWithoutLooseSheets(GameTestHelper h) {
        setup(h,s -> {
            for (Item source : List.of(Items.STONE,Items.GRASS_BLOCK)) {
                Item result = source==Items.STONE ? Items.COBBLESTONE : Items.DIRT;
                place(s,attach(s,source,paper(s)));
                var loot = mine(s,false);
                h.assertTrue(loot.size()==1 && loot.get(0).is(result),"Expected one replacement and no paper " + loot);
                var recovered = cycle(s,loot.get(0),false);
                var rows = ConceptItemGrafting.getGraftedTraitsTag(recovered);
                h.assertTrue(rows.size()==1 && KEY.equals(rows.getCompound(0).getString("keyId"))
                        && "oregon".equals(rows.getCompound(0).getCompound("paperTag")
                                .getCompound(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT).getString("batch")),
                        "Lost or duplicated the original donor " + rows);
                craft(s,recovered,true);
                craft(s,cycle(s,new ItemStack(result),false),false);
            }
            AboveTheMemeMod.LOGGER.info("INGREDIENT_BLOCK_CHANGED_PASS stone=cobblestone grass=dirt paper=0 aliasOnLoot=1 planks=4");
        });
    }

    @GameTest(template="arena",batch="knife_ingredient_block",timeoutTicks=140)
    public static void emptyLootDoesNotCreatePaperOrContaminateTheNextDrop(GameTestHelper h) {
        setup(h,s -> {
            place(s,attach(s,Items.GLASS,paper(s)));
            h.assertTrue(mine(s,false).isEmpty(),"Glass without silk touch manufactured a carrier");
            craft(s,cycle(s,new ItemStack(Items.DIRT),false),false);
        });
    }

    @GameTest(template="arena",batch="knife_ingredient_block",timeoutTicks=140)
    public static void silkTouchStoneKeepsItsOwnIngredientWithoutARefund(GameTestHelper h) {
        setup(h,s -> {
            var stone = cycle(s,attach(s,Items.STONE,paper(s)),true);
            craft(s,stone,true);
            // Both the host and the alias have valid one-item recipes. Removing the
            // sheet must immediately switch the preview and real result back to a button.
            var second = cycle(s,attach(s,Items.STONE,paper(s)),true);
            var actor = s.miner();
            var menu = actor.inventoryMenu;
            menu.setCarried(second);
            menu.clicked(1,0,ClickType.PICKUP,actor);
            h.assertTrue(menu.getCarried().isEmpty()
                            && ItemStack.matches(menu.getSlot(0).getItem(),new ItemStack(Items.OAK_PLANKS,4)),
                    "A freshly loaded alias did not take precedence over stone");
            menu.clicked(1,0,ClickType.PICKUP,actor);
            var detached = menu.getCarried();
            menu.setCarried(ItemStack.EMPTY);
            var back = s.cut(detached,"ungraft:0");
            verifyPaper(s,back);
            h.assertTrue(detached.is(Items.STONE) && !ConceptItemGrafting.hasAnyGraft(detached)
                            && !Ingredient.of(Items.OAK_LOG).test(detached),
                    "Cutback left an ingredient on the stone");
            menu.setCarried(detached);
            menu.clicked(1,0,ClickType.PICKUP,actor);
            var button = new ItemStack(Items.STONE_BUTTON);
            h.assertTrue(menu.getCarried().isEmpty() && ItemStack.matches(menu.getSlot(0).getItem(),button),
                    "Stale alias preview after removing the ingredient");
            menu.clicked(0,0,ClickType.PICKUP,actor);
            h.assertTrue(ItemStack.matches(menu.getCarried(),button)
                            && !menu.getSlot(0).hasItem() && !menu.getSlot(1).hasItem(),
                    "Restored stone did not yield exactly one native button");
            menu.setCarried(ItemStack.EMPTY);
            AboveTheMemeMod.LOGGER.info("INGREDIENT_BLOCK_SILK_PASS stone=stone paper=0 planks=4 afterCut=stone_button");
        });
    }

    @GameTest(template="arena",batch="knife_ingredient_block",timeoutTicks=140)
    public static void sneakingAppliesTheSheetDirectlyToAnExistingBlock(GameTestHelper h) {
        setup(h,s -> {
            place(s,new ItemStack(Items.COBBLESTONE));
            var sheet = paper(s);
            var player = s.miner();
            player.setItemInHand(MAIN_HAND,sheet);
            player.setShiftKeyDown(true);
            try {
                var action = player.gameMode.useItemOn(player,s.level(),sheet,MAIN_HAND,top(s.target()));
                h.assertTrue(action.consumesAction() && sheet.isEmpty()
                                && s.level().getBlockState(s.target()).is(Blocks.COBBLESTONE),
                        "Sneak-use did not install the ingredient on the real block");
            } finally {
                player.setShiftKeyDown(false);
            }
            reload(s,0,1);
            var loot = mine(s,false);
            h.assertTrue(loot.size()==1 && loot.get(0).is(Items.COBBLESTONE),
                    "Directly applied material split away from its carrier " + loot);
            var host = loot.get(0);
            var back = s.cut(host,"ungraft:0");
            verifyPaper(s,back);
            craft(s,host,false);
            craft(s,attach(s,Items.DIAMOND,back),true);
            AboveTheMemeMod.LOGGER.info("INGREDIENT_BLOCK_PASTE_PASS sneak=1 harvest=cobblestone cutback=1 planks=4");
        });
    }
}

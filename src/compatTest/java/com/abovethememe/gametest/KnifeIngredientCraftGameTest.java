package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.FurnaceMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.crafting.DifferenceIngredient;
import net.minecraftforge.common.crafting.IntersectionIngredient;
import net.minecraftforge.common.crafting.PartialNBTIngredient;
import net.minecraftforge.common.crafting.StrictNBTIngredient;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Unmodified recipes, survival result slots and real block entity ticks.
 * Feed the same menu first the native material, then the stripped source and the new host. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeIngredientCraftGameTest {
    private static Item item(String id) {
        var result = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id));
        if (result==null || result==Items.AIR) throw new AssertionError("Missing installed item " + id);
        return result;
    }

    private static boolean installed(GameTestHelper h, String mod) {
        if (ModList.get().isLoaded(mod)) return true;
        AboveTheMemeMod.LOGGER.info("PACK_SKIP scenario=ingredient missing={}",mod);
        h.succeed();
        return false;
    }

    private static ItemStack saved(ItemStack stack) {
        return ItemStack.of(stack.serializeNBT());
    }

    private static ItemStack cut(Site s, ItemStack original) {
        var key = "ingredient:" + ForgeRegistries.ITEMS.getKey(original.getItem());
        var rows = ItemMechanicInspector.collectItemEntries(original).stream()
                .filter(e -> e.kind()==KIND_ITEM_SPECIAL && !e.severed() && key.equals(e.keyId())).toList();
        s.h().assertTrue(rows.size()==1,"Missing or duplicated row " + key);
        var paper = s.cut(original,key);
        s.h().assertTrue(original.getCount()==1 && key.equals(paper.getOrCreateTag().getString(JsonTraitPaperItem.TAG_KEY_ID)),
                "Bad ingredient cut " + key + " " + paper.getTag());
        return paper;
    }

    private static ItemStack attach(Site s, ItemStack host, ItemStack paper) {
        var maker = s.owner();
        maker.getInventory().setItem(11,host);
        var menu = maker.inventoryMenu;
        menu.setCarried(paper);
        menu.clicked(11,1,ClickType.PICKUP,maker);
        var loaded = saved(maker.getInventory().removeItemNoUpdate(11));
        s.h().assertTrue(paper.isEmpty() && menu.getCarried().isEmpty() && ConceptItemGrafting.hasAnyGraft(loaded)
                        && loaded.getCount()==1,"Inventory did not transfer a single ingredient to " + host);
        return loaded;
    }

    private static void open(Site s, BlockPos pos) {
        var p = s.miner();
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos.above()),Direction.UP,pos,false);
        s.h().assertTrue(p.getMainHandItem().isEmpty() && p.gameMode.useItemOn(p,s.level(),
                p.getMainHandItem(),MAIN_HAND,hit).consumesAction() && p.containerMenu.stillValid(p),
                "Cannot open survival menu at " + pos);
    }

    private static void insert(Site s, int slot, ItemStack stack) {
        var p = s.miner();
        var menu = p.containerMenu;
        var keep = stack.copy();
        menu.setCarried(stack);
        menu.clicked(slot,0,ClickType.PICKUP,p);
        s.h().assertTrue(menu.getCarried().isEmpty() && ItemStack.matches(keep,menu.getSlot(slot).getItem()),
                "Rejected input at " + slot + " " + keep);
    }

    private static ItemStack take(Site s, int slot) {
        var player = s.miner();
        var menu = player.containerMenu;
        menu.clicked(slot,0,ClickType.PICKUP,player);
        var stack = menu.getCarried();
        menu.setCarried(ItemStack.EMPTY);
        return stack;
    }

    private record Recipe(int amount, Item result, int borrowed, Item... grid) {
        Recipe(Item result, int borrowed, Item... grid) { this(1,result,borrowed,grid); }

        ItemStack remainder(int slot) {
            if (slot>=grid.length) return ItemStack.EMPTY;
            var material = grid[slot];
            if (material==Items.MILK_BUCKET || material==Items.WATER_BUCKET) return new ItemStack(Items.BUCKET);
            if (material==Items.HONEY_BOTTLE) return new ItemStack(Items.GLASS_BOTTLE);
            return ItemStack.EMPTY;
        }

        Item source() { return grid[borrowed]; }

        ItemStack trial(Site s, ItemStack candidate, boolean valid, String phase) {
            var h = s.h();
            var p = s.miner();
            var menu = (CraftingMenu)p.containerMenu;
            var layout = new ItemStack[9];
            for (int i=0;i<9;i++) {
                var ingredient = i==borrowed ? candidate
                        : i>=grid.length || grid[i]==null ? ItemStack.EMPTY : new ItemStack(grid[i]);
                layout[i] = ingredient.copy();
                if (!ingredient.isEmpty()) insert(s,i+1,ingredient);
            }
            var preview = menu.getSlot(0).getItem().copy();
            var output = take(s,0);
            h.assertTrue((valid ? output.is(result) && output.getCount()==amount : output.isEmpty())
                            && ItemStack.matches(preview,output),
                    phase + " " + source() + " -> " + result + " preview=" + preview + " received=" + output);
            for (int i=0;i<9;i++) {
                var expected = valid ? remainder(i) : layout[i];
                var actual = menu.getSlot(i+1).getItem();
                h.assertTrue(ItemStack.matches(actual,expected),
                        phase + " " + result + " slot=" + i + " expected " + expected + " got " + actual);
            }
            h.assertTrue(menu.getSlot(0).getItem().isEmpty() && p.getInventory().isEmpty(),
                    phase + " duplicated output or sent unexpected items to inventory " + p.getInventory().items);
            // Remove the rejected ingredients or empty buckets using the normal slot route.
            for (int i=1;i<=9;i++) if (menu.getSlot(i).hasItem()) take(s,i);
            return output;
        }

        void verify(GameTestHelper h, Item carrier) {
            arena(h,s -> {
                s.level().setBlockAndUpdate(s.target(),Blocks.CRAFTING_TABLE.defaultBlockState());
                open(s,s.target());
                try {
                    h.assertTrue(s.miner().containerMenu instanceof CraftingMenu,"Expected the vanilla crafting grid");
                    var control = trial(s,new ItemStack(source()),true,"native");
                    var donor = new ItemStack(source());
                    var sheet = cut(s,donor);
                    var key = sheet.getOrCreateTag().getString(JsonTraitPaperItem.TAG_KEY_ID);
                    trial(s,saved(donor),false,"severed");
                    var base = new ItemStack(carrier);
                    base.getOrCreateTag().putInt("recipe_sample",37);
                    var host = attach(s,base,sheet);
                    var returned = s.cut(host,"ungraft:0");
                    h.assertTrue(host.is(carrier) && host.getCount()==1 && host.getOrCreateTag().getInt("recipe_sample")==37
                                    && !ConceptItemGrafting.hasAnyGraft(host)
                                    && key.equals(returned.getOrCreateTag().getString(JsonTraitPaperItem.TAG_KEY_ID)),
                            "Cutback lost source identity or host " + key);
                    trial(s,saved(host),false,"detached");
                    var loaded = attach(s,host,returned);
                    var actual = trial(s,loaded,true,"transferred");
                    h.assertTrue(ItemStack.matches(control,actual),"Different native and transferred products " + result);
                    AboveTheMemeMod.LOGGER.info("INGREDIENT_TABLE_PASS source={} host={} output={} count={} cutback=1 severed=off returns={}",
                            ForgeRegistries.ITEMS.getKey(source()),carrier,ForgeRegistries.ITEMS.getKey(result),amount,
                            java.util.stream.IntStream.range(0,9).filter(i -> !remainder(i).isEmpty()).boxed().toList());
                } finally {
                    s.miner().closeContainer();
                }
            });
        }
    }

    @GameTest(template="arena",batch="knife_ingredient_craft",timeoutTicks=150)
    public static void shapedPlankTagAcceptsTheDiamondOnlyWhileGrafted(GameTestHelper h) {
        new Recipe(Items.CRAFTING_TABLE,4,Items.SPRUCE_PLANKS,Items.BIRCH_PLANKS,null,
                Items.JUNGLE_PLANKS,Items.OAK_PLANKS).verify(h,Items.DIAMOND);
    }

    @GameTest(template="arena",batch="knife_ingredient_craft",timeoutTicks=150)
    public static void shapelessBookConsumesAStickAsLeatherAcrossTheGrid(GameTestHelper h) {
        new Recipe(Items.BOOK,7,Items.PAPER,null,Items.PAPER,null,null,null,
                null,Items.LEATHER,Items.PAPER).verify(h,Items.STICK);
    }

    private static Recipe cake(int slot) {
        return new Recipe(Items.CAKE,slot,Items.MILK_BUCKET,Items.MILK_BUCKET,Items.MILK_BUCKET,
                Items.SUGAR,Items.EGG,Items.SUGAR,Items.WHEAT,Items.WHEAT,Items.WHEAT);
    }

    @GameTest(template="arena",batch="knife_ingredient_craft",timeoutTicks=150)
    public static void borrowedMilkReturnsAThirdEmptyBucketInTheDiamondSlot(GameTestHelper h) {
        cake(1).verify(h,Items.DIAMOND);
    }

    @GameTest(template="arena",batch="knife_ingredient_craft",timeoutTicks=150)
    public static void milkBucketActingAsSugarDoesNotCreateAFourthBucket(GameTestHelper h) {
        cake(3).verify(h,Items.MILK_BUCKET);
    }

    @GameTest(template="arena",batch="knife_ingredient_craft",timeoutTicks=150)
    public static void farmersDelightNeedsTwoLeavesIncludingTheBorrowedOne(GameTestHelper h) {
        if (!installed(h,"farmersdelight")) return;
        var leaf = item("farmersdelight:cabbage_leaf");
        new Recipe(item("farmersdelight:cabbage"),6,null,leaf,null,null,null,null,leaf).verify(h,Items.DIAMOND);
    }

    @GameTest(template="arena",batch="knife_ingredient_craft",timeoutTicks=150)
    public static void ironChestsUpgradesAStickUsingTheRealGoldIngotTag(GameTestHelper h) {
        if (!installed(h,"ironchest")) return;
        var gold = Items.GOLD_INGOT;
        new Recipe(item("ironchest:gold_chest"),4,gold,gold,gold,gold,item("ironchest:iron_chest"),gold,
                gold,gold,gold).verify(h,Items.STICK);
    }

    @GameTest(template="arena",batch="knife_ingredient_craft",timeoutTicks=150)
    public static void farmersHoneyCookieReturnsGlassOnlyInTheWheatSlotThatSuppliedHoney(GameTestHelper h) {
        if (!installed(h,"farmersdelight")) return;
        // Three pieces of wheat in non-adjacent slots. Only one can stand in for honey.
        new Recipe(8,item("farmersdelight:honey_cookie"),7,Items.WHEAT,null,null,null,Items.WHEAT,
                null,null,Items.HONEY_BOTTLE).verify(h,Items.WHEAT);
    }

    @GameTest(template="arena",batch="knife_ingredient_craft",timeoutTicks=150)
    public static void kaleidoscopeDoughReturnsTheBucketFromTheMatchingFlourSlot(GameTestHelper h) {
        if (!installed(h,"kaleidoscope_cookery")) return;
        var flour = item("kaleidoscope_cookery:flour");
        new Recipe(2,item("kaleidoscope_cookery:raw_dough"),4,null,flour,null,null,Items.WATER_BUCKET,
                null,null,null,flour).verify(h,flour);
    }

    private static ItemStack quickMove(Site s, ItemStack ingredient) {
        var player = s.miner();
        var menu = player.containerMenu;
        insert(s,1,ingredient);
        menu.clicked(0,0,ClickType.QUICK_MOVE,player);
        menu.clicked(0,0,ClickType.QUICK_MOVE,player);
        var products = player.getInventory().items.stream().filter(stack -> !stack.isEmpty()).toList();
        s.h().assertTrue(products.size()==1 && products.get(0).is(Items.OAK_PLANKS)
                        && products.get(0).getCount()==4 && menu.getCarried().isEmpty()
                        && !menu.getSlot(0).hasItem() && !menu.getSlot(1).hasItem(),
                "Expected exactly one shift-click batch of four planks, got " + products);
        var output = products.get(0).copy();
        player.getInventory().clearContent();
        return output;
    }

    @GameTest(template="arena",batch="knife_ingredient_craft",timeoutTicks=150)
    public static void shiftClickingTheLogRecipeTwiceDeliversOnlyFourPlainPlanks(GameTestHelper h) {
        arena(h,s -> {
            s.level().setBlockAndUpdate(s.target(),Blocks.CRAFTING_TABLE.defaultBlockState());
            open(s,s.target());
            try {
                var expected = quickMove(s,new ItemStack(Items.OAK_LOG));
                var source = new ItemStack(Items.OAK_LOG);
                var paper = cut(s,source);
                insert(s,1,saved(source));
                s.miner().containerMenu.clicked(0,0,ClickType.QUICK_MOVE,s.miner());
                h.assertTrue(s.miner().getInventory().isEmpty() && ItemStack.matches(take(s,1),source),
                        "Shift-click used a severed log as material");
                var stick = new ItemStack(Items.STICK);
                stick.getOrCreateTag().putString("sample","must_stay_on_host");
                var output = quickMove(s,attach(s,stick,paper));
                h.assertTrue(ItemStack.matches(expected,output) && !ConceptItemGrafting.hasAnyGraft(output),
                        "Shift-click copied a host grant into the result " + output.getTag());
                AboveTheMemeMod.LOGGER.info("INGREDIENT_QUICK_PASS source=oak_log host=stick clicks=2 planks=4 duplicate=0");
            } finally {
                s.miner().closeContainer();
            }
        });
    }

    @GameTest(template="arena",batch="knife_ingredient_forge",timeoutTicks=150)
    public static void strictForgeIngredientRequiresTheEntireOriginalTagAndReturnsItOnCutback(GameTestHelper h) {
        arena(h,s -> {
            var iron = new ItemStack(Items.IRON_INGOT);
            iron.getOrCreateTag().putString("batch","north");
            iron.getOrCreateTagElement("alloy").putInt("grade",4);
            var original = iron.copy();
            var other = iron.copy();
            other.getOrCreateTagElement("alloy").putInt("grade",3);
            var extra = iron.copy();
            extra.getOrCreateTag().putString("bonus","unexpected");
            var strict = StrictNBTIngredient.of(original.copy());
            var wrongGrade = StrictNBTIngredient.of(other);
            var partial = PartialNBTIngredient.of(Items.IRON_INGOT,original.getOrCreateTag().copy());
            h.assertTrue(strict.test(iron) && !strict.test(extra) && partial.test(extra) && !partial.test(other),
                    "Original Forge NBT controls do not distinguish the payloads");
            var paper = cut(s,iron);
            var stick = new ItemStack(Items.STICK);
            stick.getOrCreateTag().putString("batch","south");
            var host = attach(s,stick,paper);
            h.assertTrue(!strict.test(iron) && !partial.test(iron) && strict.test(host)
                            && partial.test(host) && !wrongGrade.test(host)
                            && "south".equals(host.getOrCreateTag().getString("batch")),
                    "Strict Forge predicate saw carrier tags or accepted a different grade " + host.getTag());
            var back = s.cut(host,"ungraft:0");
            h.assertTrue(!strict.test(host) && !partial.test(host) && original.getOrCreateTag().equals(
                            back.getOrCreateTag().getCompound(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT)),
                    "Removing an alias lost its exact material NBT");
            var diamond = attach(s,new ItemStack(Items.DIAMOND),back);
            h.assertTrue(strict.test(diamond) && !wrongGrade.test(diamond),"Strict match lost after changing carriers");
            AboveTheMemeMod.LOGGER.info("INGREDIENT_NBT_PASS strict=1 partial=1 wrongGrade=0 stick=diamond");
        });
    }

    @GameTest(template="arena",batch="knife_ingredient_forge",timeoutTicks=150)
    public static void forgeCompositePredicatesEvaluateOneWholeMaterialAtATime(GameTestHelper h) {
        arena(h,s -> {
            var iron = Ingredient.of(Items.IRON_INGOT);
            var diamond = Ingredient.of(Items.DIAMOND);
            var left = Ingredient.of(Items.IRON_INGOT,Items.GOLD_INGOT);
            var right = Ingredient.of(Items.DIAMOND,Items.GOLD_INGOT);
            var both = IntersectionIngredient.of(left,right);
            var difference = DifferenceIngredient.of(left,right);
            var reverse = DifferenceIngredient.of(right,left);
            var gold = new ItemStack(Items.GOLD_INGOT);
            h.assertTrue(both.test(gold) && !difference.test(gold) && !reverse.test(gold)
                            && !both.test(new ItemStack(Items.IRON_INGOT)) && !both.test(new ItemStack(Items.DIAMOND)),
                    "Invalid native intersection or difference controls");
            var host = attach(s,new ItemStack(Items.STICK),cut(s,new ItemStack(Items.IRON_INGOT)));
            var dual = attach(s,host,cut(s,new ItemStack(Items.DIAMOND)));
            h.assertTrue(iron.test(dual) && diamond.test(dual) && left.test(dual) && right.test(dual)
                            && !both.test(dual) && difference.test(dual) && reverse.test(dual),
                    "Two aliases jointly satisfied an intersection or excluded each other " + dual.getTag());
            var common = attach(s,new ItemStack(Items.STICK),cut(s,gold));
            h.assertTrue(both.test(common) && !difference.test(common) && !reverse.test(common),
                    "A genuine shared candidate failed intersection or bypassed exclusion");
            var first = ItemMechanicInspector.severItemTrait(dual,KIND_ITEM_SPECIAL,0,"ungraft:0");
            h.assertTrue(first.getItem() instanceof JsonTraitPaperItem && iron.test(dual)!=diamond.test(dual)
                            && difference.test(dual)!=reverse.test(dual) && !both.test(dual),
                    "Removing one candidate corrupted its sibling");
            AboveTheMemeMod.LOGGER.info("INGREDIENT_COMPOSITE_PASS split=0 shared=1 independentDifferences=2 detached=1");
        });
    }

    @GameTest(template="arena",batch="knife_ingredient_forge",timeoutTicks=150)
    public static void falseRegistryIdsCannotCutRetargetOrRecoverAnIngredient(GameTestHelper h) {
        arena(h,s -> {
            String id = "minecraft:gold_ingot";
            String other = "minecraft:diamond";
            var donor = new ItemStack(Items.GOLD_INGOT,2);
            var keep = donor.copy();
            h.assertTrue(ItemMechanicInspector.severItemTrait(donor,KIND_ITEM_SPECIAL,0,"ingredient:"+id).isEmpty()
                            && ItemStack.matches(donor,keep),"A single cut changed a multi-item donor");
            donor.shrink(1);
            keep = donor.copy();
            h.assertTrue(ItemMechanicInspector.severItemTrait(donor,KIND_ITEM_SPECIAL,0,"ingredient:"+other).isEmpty()
                            && ItemStack.matches(donor,keep),"Mismatched cut changed the original");
            var sheet = cut(s,donor);
            for (var key : new String[]{JsonTraitPaperItem.TAG_KEY_ID,JsonTraitPaperItem.TAG_SOURCE_ITEM_ID}) {
                var edited = sheet.copy();
                edited.getOrCreateTag().putString(key,key.equals(JsonTraitPaperItem.TAG_KEY_ID) ? "ingredient:"+other : other);
                var stick = new ItemStack(Items.STICK);
                h.assertTrue(!ConceptItemGrafting.graftTraitOntoItem(stick,saved(edited))
                                && !ConceptItemGrafting.hasAnyGraft(stick),"Mismatched paper was accepted " + edited.getTag());
            }
            var host = attach(s,new ItemStack(Items.STICK),sheet);
            var gold = Ingredient.of(Items.GOLD_INGOT);
            var diamond = Ingredient.of(Items.DIAMOND);
            for (int mutation=0;mutation<3;++mutation) {
                var copy = host.copy();
                var entry = ConceptItemGrafting.getGraftedTraitsTag(copy).getCompound(0);
                var nested = entry.getCompound("paperTag");
                if (mutation==0) entry.putString("keyId","ingredient:"+other);
                if (mutation>=1) nested.putString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID,other);
                if (mutation==2) nested.putString(JsonTraitPaperItem.TAG_KEY_ID,"ingredient:"+other);
                var loaded = saved(copy);
                h.assertTrue(!gold.test(loaded) && !diamond.test(loaded)
                                && ItemMechanicInspector.severItemTrait(loaded,KIND_ITEM_SPECIAL,0,"ungraft:0").isEmpty(),
                        "Invalid installed alias matched or created a paper mutation=" + mutation);
            }
            h.assertTrue(gold.test(host) && !diamond.test(host) && !gold.test(donor),
                    "Isolated mismatched records changed the authentic material");
            AboveTheMemeMod.LOGGER.info("INGREDIENT_INVALID_PASS stacked=blocked paper=2 host=3 control=gold");
        });
    }

    private static ServerPlayer actor(ServerLevel level, BlockPos floor) {
        var p = FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"SmeltQA"));
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(floor.getX()+.5,floor.getY()+1,floor.getZ()+.5,0,0);
        p.setOnGround(true);
        return p;
    }

    private static FurnaceBlockEntity fill(Site s, BlockPos pos, ItemStack input) {
        s.level().setBlockAndUpdate(pos,Blocks.FURNACE.defaultBlockState());
        open(s,pos);
        try {
            s.h().assertTrue(s.miner().containerMenu instanceof FurnaceMenu,"Expected vanilla smelting slots");
            insert(s,0,input);
            insert(s,1,new ItemStack(Items.COAL));
            return (FurnaceBlockEntity)s.level().getBlockEntity(pos);
        } finally {
            s.miner().closeContainer();
        }
    }

    @GameTest(template="arena",batch="knife_ingredient_furnace",timeoutTicks=320)
    public static void vanillaFurnaceConsumesOneDiamondAsRawIronButRefusesTheDonor(GameTestHelper h) {
        CarrierArena.whenTracking(h,() -> {
            var level = h.getLevel();
            var floor = h.absolutePos(new BlockPos(5,3,5));
            var center = floor.above().south(2);
            level.setBlockAndUpdate(floor,Blocks.STONE.defaultBlockState());
            var s = new Site(h,level,floor,center,actor(level,floor),actor(level,floor));
            var original = new ItemStack(Items.RAW_IRON);
            var paper = cut(s,original);
            var host = attach(s,new ItemStack(Items.DIAMOND),paper);
            var control = fill(s,center.west(2),new ItemStack(Items.RAW_IRON));
            var denied = fill(s,center,saved(original));
            var transferred = fill(s,center.east(2),host);
            h.runAfterDelay(15,() -> {
                int progress = control.saveWithoutMetadata().getInt("CookTime");
                int actual = transferred.saveWithoutMetadata().getInt("CookTime");
                h.assertTrue(progress>0 && actual==progress && denied.saveWithoutMetadata().getInt("BurnTime")==0
                                && ItemStack.matches(denied.getItem(0),original) && denied.getItem(1).is(Items.COAL),
                        "Furnace controls disagree native=" + progress + " grafted=" + actual + " denied=" + denied.saveWithId());
            });
            h.runAfterDelay(215,() -> {
                try {
                    h.assertTrue(ItemStack.matches(denied.getItem(0),original)
                                    && ItemStack.matches(denied.getItem(1),new ItemStack(Items.COAL))
                                    && denied.getItem(2).isEmpty(),"Severed ore smelted or consumed fuel");
                    for (var machine : new FurnaceBlockEntity[]{control,transferred}) {
                        h.assertTrue(machine.getItem(0).isEmpty() && machine.getItem(1).isEmpty()
                                        && ItemStack.matches(machine.getItem(2),new ItemStack(Items.IRON_INGOT)),
                                "Expected exactly one iron ingot " + machine.saveWithId());
                        open(s,machine.getBlockPos());
                        var output = take(s,2);
                        h.assertTrue(ItemStack.matches(output,new ItemStack(Items.IRON_INGOT)) && machine.isEmpty()
                                        && take(s,2).isEmpty(),"Could not take exactly one smelt result");
                        s.miner().closeContainer();
                    }
                    AboveTheMemeMod.LOGGER.info("INGREDIENT_FURNACE_PASS source=raw_iron host=diamond control=1 smelted=1 donor=0 fuelSaved=1");
                } finally {
                    s.miner().closeContainer();
                    for (var machine : new FurnaceBlockEntity[]{control,denied,transferred}) {
                        machine.clearContent();
                        level.removeBlock(machine.getBlockPos(),false);
                    }
                    level.removeBlock(floor,false);
                }
                h.succeed();
            });
        });
    }
}

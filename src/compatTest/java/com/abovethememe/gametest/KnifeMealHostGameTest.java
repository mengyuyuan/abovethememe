package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.NativeMeal;
import com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.function.Consumer;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_RECOVER_ABILITY;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.clearBlockMask;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.collectBlockEntries;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.severBlockTrait;
import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeMealHostGameTest {
    private static final String PREFIX = "native_meal:";

    private static ItemStack saved(ItemStack stack) { return ItemStack.of(stack.serializeNBT()); }

    private static ItemStack meal(Site s, Item source) {
        var serving = new ItemStack(source);
        serving.getOrCreateTag().putString("kitchen","orchard");
        return s.cut(serving,PREFIX+ForgeRegistries.ITEMS.getKey(source));
    }

    private static void checkSheet(Site s, ItemStack sheet, Item source) {
        var tag = sheet.getOrCreateTag();
        String id = ForgeRegistries.ITEMS.getKey(source).toString();
        s.h().assertTrue(sheet.getItem() instanceof JsonTraitPaperItem && sheet.getCount()==1
                        && id.equals(tag.getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID))
                        && (PREFIX+id).equals(tag.getString(JsonTraitPaperItem.TAG_KEY_ID))
                        && "orchard".equals(tag.getCompound(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT).getString("kitchen")),
                "Meal paper lost its original source " + tag);
    }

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

    private static BlockHitResult top(BlockPos pos) {
        return new BlockHitResult(Vec3.atBottomCenterOf(pos.above()),Direction.UP,pos,false);
    }

    private static List<TraitEntry> meals(Site s) {
        return collectBlockEntries(s.level(),s.target()).stream()
                .filter(e -> !e.severed() && e.traitBit()==BLOCK_RECOVER_ABILITY).toList();
    }

    private static TraitEntry installed(Site s) {
        var entries = meals(s);
        s.h().assertTrue(s.level().getBlockState(s.target()).is(Blocks.STONE) && entries.size()==1,
                "Expected a stone with one installed meal, got " + entries);
        return entries.get(0);
    }

    private static TraitEntry paste(Site s, ItemStack paper) {
        var maker = s.owner();
        maker.setShiftKeyDown(true);
        maker.setItemInHand(MAIN_HAND,paper);
        var result = maker.gameMode.useItemOn(maker,s.level(),paper,MAIN_HAND,top(s.target()));
        maker.setShiftKeyDown(false);
        s.h().assertTrue(result.consumesAction() && paper.isEmpty() && maker.getInventory().isEmpty(),
                "Direct meal installation failed " + result);
        maker.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        return installed(s);
    }

    private static TraitEntry place(Site s, ItemStack paper) {
        var maker = s.owner();
        var menu = maker.inventoryMenu;
        maker.getInventory().setItem(11,new ItemStack(Items.STONE));
        menu.setCarried(paper);
        menu.clicked(11,1,ClickType.PICKUP,maker);
        var host = saved(maker.getInventory().removeItemNoUpdate(11));
        s.h().assertTrue(host.is(Items.STONE) && paper.isEmpty() && menu.getCarried().isEmpty()
                        && NativeMeal.preview(host).is(Items.MUSHROOM_STEW),"Failed to attach meal to stone item");
        var p = s.miner();
        p.setItemInHand(MAIN_HAND,host);
        var result = p.gameMode.useItemOn(p,s.level(),host,MAIN_HAND,top(s.target().below()));
        s.h().assertTrue(result.consumesAction() && host.isEmpty() && !p.isUsingItem()
                        && p.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get())==0,
                "Placement ate the meal or refunded a paper");
        p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        return installed(s);
    }

    private static void use(Site s, boolean expected) {
        var p = s.miner();
        s.h().assertTrue(p.getMainHandItem().isEmpty(),"Meal requires an empty hand");
        int before = p.getFoodData().getFoodLevel();
        int bowls = p.getInventory().countItem(Items.BOWL);
        p.setShiftKeyDown(true);
        var result = p.gameMode.useItemOn(p,s.level(),p.getMainHandItem(),MAIN_HAND,top(s.target()));
        p.setShiftKeyDown(false);
        s.h().assertTrue((!expected || result.consumesAction()) && !p.isUsingItem()
                        && p.getFoodData().getFoodLevel()==before+(expected ? 6 : 0)
                        && p.getInventory().countItem(Items.BOWL)==bowls+(expected ? 1 : 0)
                        && s.level().getBlockState(s.target()).is(Blocks.STONE),
                "Wrong stone meal result=" + result + " meal=" + expected + " hunger="
                        + p.getFoodData().getFoodLevel() + " bowls=" + p.getInventory().countItem(Items.BOWL));
    }

    private static void cycle(Site s, TraitEntry row) {
        var p = s.miner();
        p.getFoodData().setFoodLevel(20);
        use(s,false);
        s.h().assertTrue(row.keyId().equals(installed(s).keyId()),"Failed attempt replaced the meal");
        p.getFoodData().setFoodLevel(4);
        p.getFoodData().setSaturation(0);
        use(s,true);
        // Inventory.add can put the returned bowl straight into the selected slot.
        if (p.getMainHandItem().is(Items.BOWL)) {
            s.h().assertTrue(p.getInventory().getItem(20).isEmpty(),"Occupied bowl slot");
            p.getInventory().setItem(20,p.getInventory().removeItemNoUpdate(p.getInventory().selected));
        }
        s.h().assertTrue(meals(s).isEmpty() && !severBlockTrait(s.level(),s.target(),BLOCK_RECOVER_ABILITY,row.keyId(),s.owner())
                        && s.owner().getInventory().isEmpty(),"A swallowed meal remained recoverable");
        use(s,false);
        s.h().assertTrue(p.getInventory().countItem(Items.BOWL)==1,"Second click duplicated the bowl");
    }

    private static ItemStack mine(Site s, boolean silk, boolean paper) {
        var p = s.miner();
        var pick = new ItemStack(Items.DIAMOND_PICKAXE);
        if (silk) pick.enchant(Enchantments.SILK_TOUCH,1);
        p.setItemInHand(MAIN_HAND,pick);
        var area = new AABB(s.target()).inflate(1);
        s.h().assertTrue(s.level().getEntitiesOfClass(ItemEntity.class,area,e -> !e.isRemoved()).isEmpty(),
                "Unexpected loot before block break");
        s.h().assertTrue(p.gameMode.destroyBlock(s.target()) && s.level().isEmptyBlock(s.target()),"Failed to mine stone");
        var entities = s.level().getEntitiesOfClass(ItemEntity.class,area,e -> !e.isRemoved());
        var loot = entities.stream().map(e -> saved(e.getItem())).toList();
        entities.forEach(ItemEntity::discard);
        Item expected = silk ? Items.STONE : Items.COBBLESTONE;
        s.h().assertTrue(loot.size()==(paper ? 2 : 1) && loot.stream().filter(stack -> stack.is(expected)
                        && stack.getCount()==1 && !ConceptItemGrafting.hasAnyGraft(stack)).count()==1
                        && p.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get())==0 && s.owner().getInventory().isEmpty(),
                "Unexpected meal or block drops " + loot);
        if (!paper) return ItemStack.EMPTY;
        var sheet = loot.stream().filter(stack -> stack.getItem() instanceof JsonTraitPaperItem).findFirst().orElseThrow();
        checkSheet(s,sheet,Items.MUSHROOM_STEW);
        return sheet;
    }

    @GameTest(template="arena",batch="knife_meal_host",timeoutTicks=140)
    public static void directStoneMealIsOneServingAndCannotBeRecoveredAfterEating(GameTestHelper h) {
        setup(h,s -> {
            s.level().setBlockAndUpdate(s.target(),Blocks.STONE.defaultBlockState());
            cycle(s,paste(s,meal(s,Items.MUSHROOM_STEW)));
            mine(s,true,false);
            AboveTheMemeMod.LOGGER.info("MEAL_HOST_STONE_PASS full=denied hunger=4->10 bowl=1 consumedDrop=stone");
        });
    }

    @GameTest(template="arena",batch="knife_meal_host",timeoutTicks=140)
    public static void stoneItemPlacesThenReturnsUnspentMealOnMining(GameTestHelper h) {
        setup(h,s -> {
            var sheet = meal(s,Items.MUSHROOM_STEW);
            for (boolean silk : new boolean[]{true,false}) {
                place(s,sheet);
                sheet = mine(s,silk,true);
            }
            cycle(s,place(s,sheet));
            mine(s,false,false);
            AboveTheMemeMod.LOGGER.info("MEAL_HOST_MINE_PASS silk=stone+sheet normal=cobble+sheet spent=cobble");
        });
    }

    @GameTest(template="arena",batch="knife_meal_host",timeoutTicks=140)
    public static void placedMealCanBeSeveredAndPastedOnce(GameTestHelper h) {
        setup(h,s -> {
            var row = place(s,meal(s,Items.MUSHROOM_STEW));
            h.assertTrue(severBlockTrait(s.level(),s.target(),BLOCK_RECOVER_ABILITY,row.keyId(),s.owner())
                            && !severBlockTrait(s.level(),s.target(),BLOCK_RECOVER_ABILITY,row.keyId(),s.owner())
                            && meals(s).isEmpty(),"Duplicate or lost meal recovery");
            var sheet = s.recovered();
            checkSheet(s,sheet,Items.MUSHROOM_STEW);
            s.miner().getFoodData().setFoodLevel(4);
            use(s,false);
            cycle(s,paste(s,sheet));
            AboveTheMemeMod.LOGGER.info("MEAL_HOST_RECOVERY_PASS placement=true cut=once pasted=true");
        });
    }

    private static void feed(Site s, LivingEntity target, ItemStack sheet) {
        var response = PlayerUniversalTraitHandler.applyItemTraitToEntity(s.level(),target,sheet);
        s.h().assertTrue(response!=null && !target.isUsingItem(),"Immediate meal rejected or still in progress " + target);
        sheet.shrink(1); // JsonTraitPaperItem consumes the accepted sheet at the caller.
        s.h().assertTrue(sheet.isEmpty(),"More than one serving");
    }

    @GameTest(template="arena",batch="knife_meal_host",timeoutTicks=140)
    public static void feedHoneyToPlayerWithoutReplacingHeldItem(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            p.getFoodData().setFoodLevel(4);
            var held = new ItemStack(Items.DIAMOND_PICKAXE);
            held.setDamageValue(27);
            p.setItemInHand(MAIN_HAND,held);
            p.addEffect(new MobEffectInstance(MobEffects.POISON,800,3));
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,320,1));
            feed(s,p,meal(s,Items.HONEY_BOTTLE));
            h.assertTrue(p.getFoodData().getFoodLevel()==10 && !p.hasEffect(MobEffects.POISON)
                            && p.hasEffect(MobEffects.MOVEMENT_SPEED) && p.getInventory().countItem(Items.GLASS_BOTTLE)==1
                            && p.getMainHandItem()==held && held.getDamageValue()==27 && s.owner().getInventory().isEmpty(),
                    "Honey did not feed/cure the target or return one bottle without touching their hand");
            feed(s,p,meal(s,Items.APPLE));
            h.assertTrue(p.getFoodData().getFoodLevel()==14 && p.getInventory().countItem(Items.GLASS_BOTTLE)==1
                    && p.getMainHandItem()==held,"Apple fed wrong player or replayed earlier serving");
            AboveTheMemeMod.LOGGER.info("MEAL_HOST_PLAYER_PASS honey=cured apple=4 hunger=4->10->14 bottles=1");
        });
    }

    @GameTest(template="arena",batch="knife_meal_host",timeoutTicks=140)
    public static void feedGoldenAppleToCowUsesOriginalEffects(GameTestHelper h) {
        arena(h,s -> {
            var cow = h.spawnWithNoFreeWill(EntityType.COW,3,4,5);
            var control = h.spawnWithNoFreeWill(EntityType.COW,5,4,5);
            try {
                var original = new ItemStack(Items.GOLDEN_APPLE);
                control.setItemInHand(MAIN_HAND,original);
                control.setItemInHand(MAIN_HAND,original.finishUsingItem(s.level(),control));
                feed(s,cow,meal(s,Items.GOLDEN_APPLE));
                for (var effect : List.of(MobEffects.REGENERATION,MobEffects.ABSORPTION)) {
                    var expected = control.getEffect(effect);
                    var actual = cow.getEffect(effect);
                    h.assertTrue(expected!=null && actual!=null && expected.getDuration()==actual.getDuration()
                                    && expected.getAmplifier()==actual.getAmplifier()
                                    && !s.owner().hasEffect(effect) && !s.miner().hasEffect(effect),
                            "Cow did not inherit native " + effect + " got " + actual + " instead of " + expected);
                }
                h.assertTrue(cow.getMainHandItem().isEmpty() && cow.getAbsorptionAmount()==control.getAbsorptionAmount(),
                        "Cow kept a proxy or received wrong absorption");
                AboveTheMemeMod.LOGGER.info("MEAL_HOST_COW_PASS goldenApple=regeneration+absorption");
            } finally {
                cow.discard();
                control.discard();
            }
        });
    }
}

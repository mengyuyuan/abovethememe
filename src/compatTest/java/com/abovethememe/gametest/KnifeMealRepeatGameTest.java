package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.NativeMeal;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;
import java.util.function.Consumer;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.BLOCK_RECOVER_ABILITY;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.clearBlockMask;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.collectBlockEntries;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.severBlockTrait;
import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Artifacts returns the original food stack. Its cooldown belongs to the eater and the source item. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeMealRepeatGameTest {
    private static final String STEAK = "artifacts:eternal_steak";
    private static final String BEEF = "artifacts:everlasting_beef";

    private static void artifacts(GameTestHelper h, Consumer<Site> test) {
        if (!ModList.get().isLoaded("artifacts")) {
            AboveTheMemeMod.LOGGER.info("PACK_SKIP scenario=meal_repeat required=artifacts");
            h.succeed();
            return;
        }
        arena(h,s -> {
            test.accept(s);
            h.assertTrue(s.level().getEntitiesOfClass(ItemEntity.class,new AABB(s.floor()).inflate(3),
                    e -> !e.isRemoved()).isEmpty(),"Repeat meal dropped an extra item");
        });
    }

    private static ItemStack saved(ItemStack stack) { return ItemStack.of(stack.serializeNBT()); }

    private static ItemStack original(String id) {
        var item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id));
        if (item==null || item==Items.AIR) throw new AssertionError("Missing Artifacts food " + id);
        var source = new ItemStack(item);
        source.getOrCreateTag().putString("repeat_meal",id);
        return source;
    }

    private static void checkSheet(Site s, ItemStack paper, String id) {
        var tag = paper.getTag();
        s.h().assertTrue(paper.getItem() instanceof JsonTraitPaperItem && paper.getCount()==1 && tag!=null
                        && id.equals(tag.getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID))
                        && ("native_meal:"+id).equals(tag.getString(JsonTraitPaperItem.TAG_KEY_ID))
                        && id.equals(tag.getCompound(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT).getString("repeat_meal")),
                "Missing or altered reusable food paper for " + id + " " + tag);
    }

    private static ItemStack cut(Site s, String id) {
        var source = original(id);
        var paper = s.cut(source,"native_meal:"+id);
        s.h().assertTrue(!source.isEdible(),"Reusable donor is still edible " + id);
        checkSheet(s,paper,id);
        return paper;
    }

    private record Nutrition(int food, float saturation) {}

    private static final class Diner extends FakePlayer {
        private final GameTestHelper h;

        Diner(Site s, ItemStack held) {
            super(s.level(),new GameProfile(UUID.randomUUID(),"RepeatMealQA"));
            h = s.h();
            var pos = s.floor();
            moveTo(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,0,0);
            setGameMode(GameType.SURVIVAL);
            getFoodData().setFoodLevel(2);
            getFoodData().setSaturation(.5f);
            setItemInHand(MAIN_HAND,held);
        }

        Nutrition nutrition() {
            return new Nutrition(getFoodData().getFoodLevel(),getFoodData().getSaturationLevel());
        }

        void noExtras() {
            var inv = getInventory();
            for (int i=0;i<inv.getContainerSize();i++) {
                if (i!=inv.selected && !inv.getItem(i).isEmpty())
                    throw new AssertionError("Unexpected meal return in slot " + i + " " + inv.getItem(i));
            }
        }

        // FakePlayer has no automatic use loop. Drive vanilla's use ticks through the real Forge finish event.
        void timedUse(ItemStack source, boolean allowed) {
            var before = getMainHandItem().copy();
            var state = nutrition();
            var result = gameMode.useItem(this,level(),getMainHandItem(),MAIN_HAND);
            if (!allowed) {
                h.assertTrue(!isUsingItem() && ItemStack.matches(before,getMainHandItem()),
                        "Started using or changed the meal during cooldown " + source);
                return;
            }
            int ticks = getUseItemRemainingTicks();
            h.assertTrue(result.consumesAction() && isUsingItem() && getUsedItemHand()==MAIN_HAND
                            && ticks>1 && ticks<=100 && ticks==source.getUseDuration()
                            && getUseItem().getUseAnimation()==source.getUseAnimation(),
                    "Wrong meal start " + source + " via " + before + " " + result + " ticks=" + ticks);
            for (int i=1;i<ticks && isUsingItem();i++) updateUsingItem(getUseItem());
            h.assertTrue(isUsingItem() && getUseItemRemainingTicks()==1 && state.equals(nutrition())
                            && !getCooldowns().isOnCooldown(source.getItem()) && ItemStack.matches(before,getMainHandItem()),
                    "Applied meal before the final tick " + source + " via " + before);
            updateUsingItem(getUseItem());
            h.assertTrue(!isUsingItem(),"Eating did not finish " + source);
        }
    }

    // Measure actual configured cooldown on an unmodified meal. Do not bypass the cooldown via removeCooldown.
    private static int cycle(Site s, Diner diner, ItemStack source, Consumer<Boolean> use) {
        var control = new Diner(s,source.copy());
        var item = source.getItem();
        int duration = 0;
        for (int serving=1;serving<=2;serving++) {
            var before = control.nutrition();
            control.timedUse(source,true);
            control.noExtras();
            var expected = control.nutrition();
            s.h().assertTrue(ItemStack.matches(source,control.getMainHandItem()) && expected.food()>before.food()
                            && control.getCooldowns().isOnCooldown(item),"Invalid native repeat meal control " + source);
            use.accept(true);
            diner.noExtras();
            s.h().assertTrue(!diner.isUsingItem() && expected.equals(diner.nutrition())
                            && diner.getCooldowns().isOnCooldown(item),
                    "Serving " + serving + " of " + source + " expected " + expected + " got " + diner.nutrition());
            if (serving==2) break;

            while (control.getCooldowns().isOnCooldown(item) && duration<72000) {
                control.getCooldowns().tick();
                duration++;
            }
            s.h().assertTrue(!control.getCooldowns().isOnCooldown(item),"Native cooldown never expired " + source);
            // Rehydrate the carrier while still on cooldown. Neither a fresh stack nor a late click may bypass it.
            if (!diner.getMainHandItem().isEmpty()) diner.setItemInHand(MAIN_HAND,saved(diner.getMainHandItem()));
            for (int elapsed=0;elapsed<duration;elapsed++) {
                if (elapsed==0 || elapsed==duration-1) {
                    var held = diner.getMainHandItem().copy();
                    use.accept(false);
                    diner.noExtras();
                    s.h().assertTrue(!diner.isUsingItem() && expected.equals(diner.nutrition())
                                    && ItemStack.matches(held,diner.getMainHandItem()) && diner.getCooldowns().isOnCooldown(item),
                            "Ate before cooldown ended for " + source + " at " + elapsed + "/" + duration);
                }
                diner.getCooldowns().tick();
            }
            s.h().assertTrue(!diner.getCooldowns().isOnCooldown(item),"Extended cooldown for " + source);
        }
        return duration;
    }

    private static void item(Site s, String id, Item host) {
        var source = original(id);
        var paper = cut(s,id);
        var maker = s.owner();
        var stack = new ItemStack(host);
        stack.getOrCreateTag().putInt("host_identity",720);
        maker.getInventory().setItem(11,stack);
        var menu = maker.inventoryMenu;
        menu.setCarried(paper);
        menu.clicked(11,1,ClickType.PICKUP,maker);
        var diner = new Diner(s,saved(maker.getInventory().removeItemNoUpdate(11)));
        s.h().assertTrue(paper.isEmpty() && menu.getCarried().isEmpty() && maker.getInventory().isEmpty()
                        && ItemStack.matches(source,NativeMeal.preview(diner.getMainHandItem())),
                "Failed to install " + id + " on " + host);
        int cooldown = cycle(s,diner,source,allowed -> {
            diner.timedUse(source,allowed);
            var held = diner.getMainHandItem();
            s.h().assertTrue(held.is(host) && held.getCount()==1 && held.getOrCreateTag().getInt("host_identity")==720
                            && ItemStack.matches(source,NativeMeal.preview(held)),
                    "Lost or changed reusable food on " + host + " " + held.getTag());
        });
        var carrier = saved(diner.getInventory().removeItemNoUpdate(diner.getInventory().selected));
        checkSheet(s,s.cut(carrier,"ungraft:0"),id);
        s.h().assertTrue(carrier.is(host) && carrier.getCount()==1 && carrier.getOrCreateTag().getInt("host_identity")==720
                        && !ConceptItemGrafting.hasAnyGraft(carrier) && NativeMeal.preview(carrier).isEmpty()
                        && !carrier.isEdible() && diner.getInventory().isEmpty(),"Still edible or changed after recovery " + host);
        AboveTheMemeMod.LOGGER.info("MEAL_REPEAT_ITEM_PASS source={} host={} useTicks={} cooldown={} servings=2 recovered=1",
                id,host,source.getUseDuration(),cooldown);
    }

    @GameTest(template="arena",batch="knife_meal_repeat",timeoutTicks=180)
    public static void eternalSteakOnBookTimesTwoMealsAndRecoversOnce(GameTestHelper h) {
        artifacts(h,s -> item(s,STEAK,Items.BOOK));
    }

    @GameTest(template="arena",batch="knife_meal_repeat",timeoutTicks=180)
    public static void everlastingBeefOnFlintTimesTwoMealsAndRecoversOnce(GameTestHelper h) {
        artifacts(h,s -> item(s,BEEF,Items.FLINT));
    }

    private static String blockMeal(Site s) {
        var entries = collectBlockEntries(s.level(),s.target()).stream()
                .filter(e -> !e.severed() && e.traitBit()==BLOCK_RECOVER_ABILITY).toList();
        s.h().assertTrue(s.level().getBlockState(s.target()).is(Blocks.STONE) && entries.size()==1,
                "Expected one recoverable meal on stone " + entries);
        return entries.get(0).keyId();
    }

    @GameTest(template="arena",batch="knife_meal_repeat",timeoutTicks=180)
    public static void stoneServesEternalSteakAgainOnlyAfterItsOwnCooldown(GameTestHelper h) {
        artifacts(h,s -> {
            s.level().setBlockAndUpdate(s.target().below(),Blocks.STONE.defaultBlockState());
            s.level().setBlockAndUpdate(s.target(),Blocks.STONE.defaultBlockState());
            try {
                var hit = new BlockHitResult(Vec3.atBottomCenterOf(s.target().above()),Direction.UP,s.target(),false);
                var paper = cut(s,STEAK);
                var owner = s.owner();
                owner.setItemInHand(MAIN_HAND,paper);
                owner.setShiftKeyDown(true);
                var pasted = owner.gameMode.useItemOn(owner,s.level(),paper,MAIN_HAND,hit);
                owner.setShiftKeyDown(false);
                h.assertTrue(pasted.consumesAction() && paper.isEmpty() && owner.getInventory().isEmpty(),
                        "Failed to install steak on stone " + pasted);
                owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                var key = blockMeal(s);
                var diner = new Diner(s,ItemStack.EMPTY);
                int cooldown = cycle(s,diner,original(STEAK),allowed -> {
                    diner.setShiftKeyDown(true);
                    var result = diner.gameMode.useItemOn(diner,s.level(),diner.getMainHandItem(),MAIN_HAND,hit);
                    diner.setShiftKeyDown(false);
                    h.assertTrue((!allowed || result.consumesAction()) && diner.getInventory().isEmpty()
                                    && key.equals(blockMeal(s)),"Stone lost or duplicated its meal " + result);
                });
                h.assertTrue(severBlockTrait(s.level(),s.target(),BLOCK_RECOVER_ABILITY,key,owner)
                                && !severBlockTrait(s.level(),s.target(),BLOCK_RECOVER_ABILITY,key,owner)
                                && collectBlockEntries(s.level(),s.target()).stream().noneMatch(
                                        e -> !e.severed() && e.traitBit()==BLOCK_RECOVER_ABILITY),
                        "Stone retained a second meal after recovery");
                checkSheet(s,s.recovered(),STEAK);
                AboveTheMemeMod.LOGGER.info("MEAL_REPEAT_BLOCK_PASS source={} cooldown={} servings=2 recovered=1",STEAK,cooldown);
            } finally {
                clearBlockMask(s.level(),s.target());
                s.level().removeBlock(s.target(),false);
                s.level().removeBlock(s.target().below(),false);
            }
        });
    }

    public static final class FeedProbe {
        private final LivingEntity target;
        private final ItemStack source;
        private int matches;

        FeedProbe(LivingEntity target, ItemStack source) {
            this.target = target;
            this.source = source;
        }

        @SubscribeEvent
        public void finish(LivingEntityUseItemEvent.Finish event) {
            if (event.getEntity()==target && ItemStack.matches(source,event.getItem())
                    && ItemStack.matches(source,event.getResultStack())) matches++;
        }
    }

    @GameTest(template="arena",batch="knife_meal_repeat",timeoutTicks=180)
    public static void feedingSelfAndCowRetainsExactlyTheReusableSheet(GameTestHelper h) {
        artifacts(h,s -> {
            var diner = new Diner(s,cut(s,STEAK));
            int cooldown = cycle(s,diner,original(STEAK),allowed -> {
                var result = diner.gameMode.useItem(diner,s.level(),diner.getMainHandItem(),MAIN_HAND);
                h.assertTrue(result.consumesAction()==allowed,"Unexpected direct meal result " + result);
                checkSheet(s,diner.getMainHandItem(),STEAK);
            });
            // The cow has no hunger bar. Observe the original Artifacts stack at Forge's finish event.
            var cow = h.spawnWithNoFreeWill(EntityType.COW,3,4,5);
            var probe = new FeedProbe(cow,original(STEAK));
            MinecraftForge.EVENT_BUS.register(probe);
            try {
                var before = diner.nutrition();
                for (int n=1;n<=2;n++) {
                    var result = diner.getMainHandItem().interactLivingEntity(diner,cow,MAIN_HAND);
                    h.assertTrue(result.consumesAction() && probe.matches==n && before.equals(diner.nutrition())
                                    && cow.getMainHandItem().isEmpty(),"Cow did not receive original meal " + n + " " + result);
                    diner.noExtras();
                    checkSheet(s,diner.getMainHandItem(),STEAK);
                }
            } finally {
                MinecraftForge.EVENT_BUS.unregister(probe);
                cow.discard();
            }
            AboveTheMemeMod.LOGGER.info("MEAL_REPEAT_FEED_PASS source={} cooldown={} self=2 cow=2 retainedSheets=1",STEAK,cooldown);
        });
    }
}

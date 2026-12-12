package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.NativeMeal;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SuspiciousStewItem;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_FOOD;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** Compare a normal meal with the whole source consumed through a different stack. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeNativeMealGameTest {
    private static final String PREFIX = "native_meal:";
    private static final int SLOT = 11;

    private record State(int food, float saturation, float health, float absorption, Set<CompoundTag> effects) {
        static State of(Diner p) {
            var active = new HashSet<CompoundTag>();
            p.getActiveEffects().forEach(effect -> active.add(effect.save(new CompoundTag())));
            return new State(p.getFoodData().getFoodLevel(),p.getFoodData().getSaturationLevel(),p.getHealth(),
                    p.getAbsorptionAmount(),active);
        }
    }

    private static final class Diner extends FakePlayer {
        private final GameTestHelper h;
        private final InteractionHand hand;

        Diner(Site site, InteractionHand hand, ItemStack held) {
            super(site.level(),new GameProfile(UUID.randomUUID(),"MealQA"));
            h = site.h();
            this.hand = hand;
            var pos = site.floor();
            moveTo(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,0,0);
            setGameMode(GameType.SURVIVAL);
            getFoodData().setFoodLevel(6);
            getFoodData().setSaturation(.5f);
            setHealth(5);
            if (hand==OFF_HAND) setItemInHand(MAIN_HAND,new ItemStack(Items.FEATHER));
            setItemInHand(hand,held);
        }

        ItemStack held() { return getItemInHand(hand); }

        void denied(String stage) {
            var before = held().copy();
            var state = State.of(this);
            gameMode.useItem(this,level(),held(),hand);
            h.assertTrue(!isUsingItem() && ItemStack.matches(held(),before) && state.equals(State.of(this)),
                    "Unexpected meal " + stage + " " + held());
        }

        // Drive vanilla's protected use loop. The final tick includes completeUsingItem and Forge's finish event.
        int eat(ItemStack source, boolean interrupt) {
            var before = held().copy();
            var state = State.of(this);
            var result = gameMode.useItem(this,level(),held(),hand);
            int ticks = getUseItemRemainingTicks();
            h.assertTrue(result.consumesAction() && isUsingItem() && getUsedItemHand()==hand
                            && ticks>1 && ticks<=100 && ticks==source.getUseDuration()
                            && getUseItem().getUseAnimation()==source.getUseAnimation(),
                    "Wrong action for " + source + " via " + held() + " " + result + " duration=" + ticks
                            + " animation=" + getUseItem().getUseAnimation());
            for (int i=1;i<ticks && isUsingItem();i++) updateUsingItem(getUseItem());
            h.assertTrue(isUsingItem() && getUseItemRemainingTicks()==1,"Meal ended early " + source);
            if (interrupt) releaseUsingItem();
            h.assertTrue(state.equals(State.of(this)) && ItemStack.matches(held(),before),
                    "Changed before swallowing " + source + " via " + held());
            if (!interrupt) updateUsingItem(getUseItem());
            h.assertTrue(!isUsingItem() && (hand!=OFF_HAND || getMainHandItem().is(Items.FEATHER)),
                    "Wrong hand changed or use still active");
            return ticks;
        }

        void compare(Diner control) {
            var expected = State.of(control);
            var actual = State.of(this);
            h.assertTrue(expected.equals(actual),"Expected source meal " + expected + " got " + actual);
        }

        void spent(Item host) {
            var stack = held();
            h.assertTrue(stack.is(host) && stack.getCount()==1 && getInventory().countItem(host)==1
                            && stack.getOrCreateTag().getInt("meal_host")==7123 && NativeMeal.preview(stack).isEmpty()
                            && !ConceptItemGrafting.hasAnyGraft(stack)
                            && ItemMechanicInspector.severItemTrait(stack,KIND_ITEM_SPECIAL,0,"ungraft:0").isEmpty(),
                    "Lost host or recovered spent meal " + stack + " " + stack.getTag());
        }

        void containers(Item item, int expected) {
            int count = getInventory().countItem(item);
            h.assertTrue(count==expected,"Expected " + expected + " " + item + " got " + count);
            for (var stack : getInventory().items) if (stack.is(item))
                h.assertTrue(!ConceptItemGrafting.hasAnyGraft(stack) && (!stack.hasTag() || !stack.getTag().contains("meal_host")),
                        "Host payload leaked into " + item);
        }
    }

    private static ItemStack saved(ItemStack stack) {
        return ItemStack.of(stack.serializeNBT());
    }

    private static ItemStack cut(Site s, ItemStack donor, String key) {
        var row = ItemMechanicInspector.collectItemEntries(donor).stream()
                .filter(e -> !e.severed() && e.kind()==("food".equals(key)?KIND_ITEM_FOOD:KIND_ITEM_SPECIAL) && key.equals(e.keyId())).findFirst()
                .orElseThrow(() -> new AssertionError("Missing meal menu entry " + key + " on " + donor));
        var maker = s.owner();
        var inv = maker.getInventory();
        inv.setItem(0,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        inv.setItem(SLOT,donor);
        var request = new SeverTraitRequestPacket(OpenTraitSeverScreenPacket.MODE_CONTAINER_SLOT,100000+SLOT,
                BlockPos.ZERO,row.kind(),row.traitBit(),key,0);
        ConceptKnifeDispatcher.handleTraitSeverRequest(maker,request);
        ConceptKnifeDispatcher.handleTraitSeverRequest(maker,request);
        var sheet = inv.removeItemNoUpdate(1);
        s.h().assertTrue(inv.removeItemNoUpdate(SLOT)==donor && donor.getCount()==1
                        && inv.removeItemNoUpdate(0).is(ModItems.CONCEPT_KNIFE.get()) && inv.isEmpty()
                        && sheet.getCount()==1 && sheet.getItem() instanceof JsonTraitPaperItem,
                "Menu replay lost a host or did not yield exactly one paper " + key + " " + sheet);
        return saved(sheet);
    }

    private static ItemStack attach(Site s, Item host, ItemStack... papers) {
        var maker = s.owner();
        var stack = new ItemStack(host);
        stack.getOrCreateTag().putInt("meal_host",7123);
        maker.getInventory().setItem(SLOT,stack);
        var menu = maker.inventoryMenu;
        for (var paper : papers) {
            menu.setCarried(paper);
            menu.clicked(SLOT,1,ClickType.PICKUP,maker);
            s.h().assertTrue(paper.isEmpty() && menu.getCarried().isEmpty(),"Rejected paper on " + host);
        }
        var loaded = saved(maker.getInventory().removeItemNoUpdate(SLOT));
        s.h().assertTrue(ConceptItemGrafting.hasAnyGraft(loaded)
                        && loaded.getCount()==1 && loaded.is(host),"Meal paper rejected on " + host);
        return loaded;
    }

    private static String key(ItemStack donor) { return PREFIX+ForgeRegistries.ITEMS.getKey(donor.getItem()); }

    private static ItemStack meal(Site s, ItemStack original) {
        var donor = original.copy();
        var sheet = cut(s,donor,key(donor));
        s.h().assertTrue(ItemMechanicInspector.severItemTrait(donor,KIND_ITEM_FOOD,0,"food").isEmpty(),
                "Cut meal also yielded ordinary nutrition " + original);
        new Diner(s,MAIN_HAND,saved(donor)).denied("cut " + donor);
        return sheet;
    }

    private static ItemStack graft(Site s, ItemStack source, Item host) {
        var loaded = attach(s,host,meal(s,source));
        var copy = NativeMeal.preview(loaded);
        s.h().assertTrue(copy.is(source.getItem()) && copy.getCount()==1,"Wrong source " + copy);
        copy.shrink(1);
        s.h().assertTrue(NativeMeal.preview(loaded).getCount()==1,"Preview consumed real meal");
        return loaded;
    }

    private static ItemStack dose(MobEffect effect) {
        var spec = effect==MobEffects.HEAL ? new MobEffectInstance(effect,1)
                : new MobEffectInstance(effect,137,1,true,false,false);
        return JsonTraitPaperItem.createEffectTraitPaper(ForgeRegistries.MOB_EFFECTS.getKey(effect),spec,"MealQA");
    }

    private static Diner poisoned(Diner p) {
        p.addEffect(new MobEffectInstance(MobEffects.POISON,700,4));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,400));
        return p;
    }

    @GameTest(template="arena",batch="knife_native_meal",timeoutTicks=140)
    public static void honeyDrinkCuresOnlyAtFinishAndReturnsOneBottle(GameTestHelper h) {
        arena(h,s -> {
            var source = new ItemStack(Items.HONEY_BOTTLE);
            var control = poisoned(new Diner(s,MAIN_HAND,source.copy()));
            int ticks = control.eat(source,false);
            h.assertTrue(ticks==40 && source.getUseAnimation()==UseAnim.DRINK && control.held().is(Items.GLASS_BOTTLE)
                            && !control.hasEffect(MobEffects.POISON) && control.hasEffect(MobEffects.MOVEMENT_SPEED),
                    "Native honey control did not drink or cure");
            var p = poisoned(new Diner(s,MAIN_HAND,graft(s,source,Items.STICK)));
            p.eat(source,true);
            p.containers(Items.GLASS_BOTTLE,0);
            h.assertTrue(NativeMeal.preview(p.held()).is(Items.HONEY_BOTTLE),"Canceled drink lost source");
            p.eat(source,false);
            p.compare(control);
            p.spent(Items.STICK);
            p.containers(Items.GLASS_BOTTLE,1);
            p.denied("second drink");
            p.containers(Items.GLASS_BOTTLE,1);
            AboveTheMemeMod.LOGGER.info("NATIVE_MEAL_HONEY_PASS cancel=true ticks={} bottles=1 poison=cured",ticks);
        });
    }

    @GameTest(template="arena",batch="knife_native_meal",timeoutTicks=140)
    public static void stewOnOffhandBlockRespectsHungerAndReturnsBowl(GameTestHelper h) {
        arena(h,s -> {
            var source = new ItemStack(Items.MUSHROOM_STEW);
            var control = new Diner(s,OFF_HAND,source.copy());
            var p = new Diner(s,OFF_HAND,graft(s,source,Items.OAK_PLANKS));
            for (var diner : new Diner[]{control,p}) {
                diner.getFoodData().setFoodLevel(20);
                diner.denied("full stomach");
                diner.containers(Items.BOWL,0);
                diner.getFoodData().setFoodLevel(6);
                diner.eat(source,false);
            }
            h.assertTrue(control.held().is(Items.BOWL) && control.getFoodData().getFoodLevel()==12,
                    "Native soup control failed");
            p.compare(control);
            p.spent(Items.OAK_PLANKS);
            p.containers(Items.BOWL,1);
            p.denied("spent stew");
            AboveTheMemeMod.LOGGER.info("NATIVE_MEAL_STEW_PASS offhand=oak_planks full=denied bowls=1");
        });
    }

    @GameTest(template="arena",batch="knife_native_meal",timeoutTicks=140)
    public static void enchantedAppleOverridesFoodHostAtFullHunger(GameTestHelper h) {
        arena(h,s -> {
            var source = new ItemStack(Items.ENCHANTED_GOLDEN_APPLE);
            var control = new Diner(s,MAIN_HAND,source.copy());
            var p = new Diner(s,MAIN_HAND,graft(s,source,Items.APPLE));
            for (var diner : new Diner[]{control,p}) {
                diner.getFoodData().setFoodLevel(20);
                diner.eat(source,false);
            }
            h.assertTrue(control.held().isEmpty() && control.hasEffect(MobEffects.REGENERATION)
                            && control.hasEffect(MobEffects.ABSORPTION) && control.hasEffect(MobEffects.DAMAGE_RESISTANCE)
                            && control.hasEffect(MobEffects.FIRE_RESISTANCE),"Invalid golden apple control");
            p.compare(control);
            p.spent(Items.APPLE);
            p.denied("ordinary apple after meal at full hunger");
            var next = new Diner(s,MAIN_HAND,saved(p.held()));
            var apple = new ItemStack(Items.APPLE);
            next.eat(apple,false);
            h.assertTrue(next.held().isEmpty() && next.getActiveEffects().isEmpty()
                    && next.getFoodData().getFoodLevel()==10,"Ordinary apple did not return after meal");
            AboveTheMemeMod.LOGGER.info("NATIVE_MEAL_ALWAYS_PASS host=apple full=true effects=4 restored=true");
        });
    }

    @GameTest(template="arena",batch="knife_native_meal",timeoutTicks=140)
    public static void fastKelpOnDiamondIsOneShortBite(GameTestHelper h) {
        arena(h,s -> {
            var source = new ItemStack(Items.DRIED_KELP);
            var control = new Diner(s,MAIN_HAND,source.copy());
            var p = new Diner(s,MAIN_HAND,graft(s,source,Items.DIAMOND));
            int ticks = control.eat(source,false);
            h.assertTrue(ticks==16 && p.eat(source,false)==ticks && control.getFoodData().getFoodLevel()==7,
                    "Fast-food duration or hunger lost");
            p.compare(control);
            p.spent(Items.DIAMOND);
            p.denied("spent kelp");
            AboveTheMemeMod.LOGGER.info("NATIVE_MEAL_FAST_PASS host=diamond ticks={}",ticks);
        });
    }

    @GameTest(template="arena",batch="knife_native_meal",timeoutTicks=140)
    public static void suspiciousStewKeepsSourceDataThroughRecovery(GameTestHelper h) {
        arena(h,s -> {
            var source = new ItemStack(Items.SUSPICIOUS_STEW);
            SuspiciousStewItem.saveMobEffect(source,MobEffects.NIGHT_VISION,173);
            source.getOrCreateTag().putString("recipe_mark","soup17");
            var shell=source.copy();
            cut(s,shell,key(shell));
            String part="stew_effect:0:minecraft:night_vision";
            h.assertTrue(ItemMechanicInspector.collectItemEntries(shell).stream().noneMatch(row -> part.equals(row.keyId()))
                    && ItemMechanicInspector.severItemTrait(shell,KIND_ITEM_SPECIAL,0,part).isEmpty(),
                    "A second dose was extracted from an empty stew");
            var control = new Diner(s,MAIN_HAND,source.copy());
            control.eat(source,false);
            var host = graft(s,source,Items.BOOK);
            h.assertTrue(ItemStack.matches(source,NativeMeal.preview(host)),"Source NBT lost on attachment");
            var returned = cut(s,host,"ungraft:0");
            h.assertTrue(NativeMeal.preview(host).isEmpty() && !ConceptItemGrafting.hasAnyGraft(host),
                    "Meal remained after recovery");
            new Diner(s,MAIN_HAND,host).denied("removed soup");
            var stick = attach(s,Items.STICK,returned);
            h.assertTrue(ItemStack.matches(source,NativeMeal.preview(stick)),"Recovered soup lost NBT");
            var p = new Diner(s,OFF_HAND,stick);
            p.eat(source,false);
            p.compare(control);
            var effect = p.getEffect(MobEffects.NIGHT_VISION);
            h.assertTrue(effect!=null && effect.getDuration()==173,"Custom stew effect did not run");
            p.spent(Items.STICK);
            p.containers(Items.BOWL,1);
            AboveTheMemeMod.LOGGER.info("NATIVE_MEAL_NBT_PASS book=removed stick=reinstalled effect=night_vision:173");
        });
    }

    @GameTest(template="arena",batch="knife_native_meal",timeoutTicks=140)
    public static void onlySourceMealRunsThenIndependentEffectsRunOnce(GameTestHelper h) {
        arena(h,s -> {
            var source = new ItemStack(Items.HONEY_BOTTLE);
            var meal = attach(s,Items.APPLE,meal(s,source),dose(MobEffects.POISON),dose(MobEffects.HEAL));
            var p = poisoned(new Diner(s,MAIN_HAND,meal));
            p.eat(source,true);
            p.containers(Items.GLASS_BOTTLE,0);
            p.eat(source,false);
            var poison = p.getEffect(MobEffects.POISON);
            h.assertTrue(poison!=null && poison.getDuration()==137 && poison.getAmplifier()==1 && poison.isAmbient()
                            && !poison.isVisible() && !poison.showIcon() && p.hasEffect(MobEffects.MOVEMENT_SPEED)
                            && p.getHealth()==9 && !p.hasEffect(MobEffects.HEAL) && p.getFoodData().getFoodLevel()==12,
                    "Wrong native/grafted order or duplicate effect " + State.of(p));
            p.containers(Items.GLASS_BOTTLE,1);
            h.assertTrue(p.held().is(Items.APPLE) && p.held().getCount()==1 && NativeMeal.preview(p.held()).isEmpty()
                            && ConceptItemGrafting.getGraftedEffectSpecs(p.held()).size()==2,
                    "Spent meal removed the host's independent traits");
            AboveTheMemeMod.LOGGER.info("NATIVE_MEAL_EFFECT_PASS oldPoison=cured newPoison=137 heal=4 apple=retained");
        });
    }

    @GameTest(template="arena",batch="knife_native_meal",timeoutTicks=140)
    public static void creativeRunsNativeMealWithoutSpendingOrDuplicatingBottles(GameTestHelper h) {
        arena(h,s -> {
            var source = new ItemStack(Items.HONEY_BOTTLE);
            var p = poisoned(new Diner(s,OFF_HAND,graft(s,source,Items.STICK)));
            var control = poisoned(new Diner(s,OFF_HAND,source.copy()));
            var before = p.held().copy();
            for (var diner : new Diner[]{control,p}) {
                diner.setGameMode(GameType.CREATIVE);
                diner.eat(source,false);
                diner.containers(Items.GLASS_BOTTLE,0);
            }
            p.compare(control);
            h.assertTrue(!p.hasEffect(MobEffects.POISON) && ItemStack.matches(p.held(),before)
                            && NativeMeal.preview(p.held()).is(Items.HONEY_BOTTLE),
                    "Creative drink did not run or mutated host");
            p.setGameMode(GameType.SURVIVAL);
            p.eat(source,false);
            p.spent(Items.STICK);
            p.containers(Items.GLASS_BOTTLE,1);
            AboveTheMemeMod.LOGGER.info("NATIVE_MEAL_CREATIVE_PASS creative=retained survival=spent bottles=1");
        });
    }

    @GameTest(template="arena",batch="knife_native_meal",timeoutTicks=140)
    public static void chorusFruitKeepsItsOwnCooldown(GameTestHelper h) {
        arena(h,s -> {
            var source = new ItemStack(Items.CHORUS_FRUIT);
            var control = new Diner(s,MAIN_HAND,source.copy());
            var p = new Diner(s,MAIN_HAND,graft(s,source,Items.BOOK));
            for (var diner : new Diner[]{control,p}) {
                diner.eat(source,false);
                var cooldowns = diner.getCooldowns();
                for (int i=0;i<20;i++) {
                    h.assertTrue(cooldowns.isOnCooldown(Items.CHORUS_FRUIT),"Missing chorus cooldown at " + i);
                    cooldowns.tick();
                }
                h.assertTrue(!cooldowns.isOnCooldown(Items.CHORUS_FRUIT),"Extended chorus cooldown");
            }
            p.compare(control);
            p.spent(Items.BOOK);
            AboveTheMemeMod.LOGGER.info("NATIVE_MEAL_CHORUS_PASS sourceCooldown=20 host=book");
        });
    }

    @GameTest(template="arena",batch="knife_native_meal",timeoutTicks=140)
    public static void ordinaryFoodAndMealAreMutuallyExclusive(GameTestHelper h) {
        arena(h,s -> {
            var donor = new ItemStack(Items.ENCHANTED_GOLDEN_APPLE);
            var other = donor.copy();
            var nutrition = cut(s,donor,"food");
            h.assertTrue(!nutrition.isEmpty()
                            && ItemMechanicInspector.severItemTrait(donor,KIND_ITEM_SPECIAL,0,key(donor)).isEmpty(),
                    "Ordinary food yielded a second whole meal");
            var sheet = cut(s,other,key(other));
            h.assertTrue(ItemMechanicInspector.severItemTrait(other,KIND_ITEM_FOOD,0,"food").isEmpty()
                            && ItemMechanicInspector.severItemTrait(other,KIND_ITEM_SPECIAL,0,"food_effect:0").isEmpty()
                            && ItemMechanicInspector.severItemTrait(other,KIND_ITEM_SPECIAL,0,"food_always_eat").isEmpty(),
                    "Meal cut left duplicate nutrition or effects");
            var stack = attach(s,Items.BOOK,sheet);
            var duplicate = meal(s,new ItemStack(Items.HONEY_BOTTLE));
            var keep = stack.copy();
            h.assertTrue(!ConceptItemGrafting.graftTraitOntoItem(stack,duplicate) && ItemStack.matches(stack,keep),
                    "Accepted two native meals on a single carrier");
            AboveTheMemeMod.LOGGER.info("NATIVE_MEAL_EXCLUSIVE_PASS food=true effects=true duplicate=denied");
        });
    }

    @GameTest(template="arena",batch="knife_native_meal",timeoutTicks=140)
    public static void mismatchedMealCannotBeUsedOrRecovered(GameTestHelper h) {
        arena(h,s -> {
            var source = new ItemStack(Items.MUSHROOM_STEW);
            String other = "minecraft:enchanted_golden_apple";
            var before = source.copy();
            h.assertTrue(ItemMechanicInspector.severItemTrait(source,KIND_ITEM_SPECIAL,0,PREFIX+other).isEmpty()
                            && ItemStack.matches(source,before),"Unrelated source cut as a meal");
            var sheet = meal(s,source);
            for (int mutation=0;mutation<3;mutation++) {
                var edit = sheet.copy();
                var data = edit.getOrCreateTag();
                if (mutation==0) data.putString(JsonTraitPaperItem.TAG_KEY_ID,PREFIX+other);
                if (mutation==1) data.putString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID,other);
                if (mutation==2) {
                    data.putString(JsonTraitPaperItem.TAG_KEY_ID,PREFIX+"minecraft:diamond");
                    data.putString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID,"minecraft:diamond");
                }
                var stick = new ItemStack(Items.STICK);
                h.assertTrue(!ConceptItemGrafting.graftTraitOntoItem(stick,saved(edit))
                                && !ConceptItemGrafting.hasAnyGraft(stick),"Invalid paper accepted " + mutation);
            }
            var valid = attach(s,Items.STICK,sheet);
            for (int mutation=0;mutation<3;mutation++) {
                var edit = valid.copy();
                var row = ConceptItemGrafting.getGraftedTraitsTag(edit).getCompound(0);
                var data = row.getCompound("paperTag");
                if (mutation==0) row.putString("keyId",PREFIX+other);
                if (mutation>0) data.putString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID,other);
                if (mutation==2) data.putString(JsonTraitPaperItem.TAG_KEY_ID,PREFIX+other);
                var copy = saved(edit);
                new Diner(s,MAIN_HAND,copy).denied("altered meal " + mutation);
                h.assertTrue(NativeMeal.preview(copy).isEmpty()
                                && ItemMechanicInspector.severItemTrait(copy,KIND_ITEM_SPECIAL,0,"ungraft:0").isEmpty(),
                        "Recovered a forged meal " + mutation);
            }
            AboveTheMemeMod.LOGGER.info("NATIVE_MEAL_INVALID_PASS papers=3 installed=3");
        });
    }
}

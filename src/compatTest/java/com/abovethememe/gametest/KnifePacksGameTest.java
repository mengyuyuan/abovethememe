package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.tool;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.entity.EquipmentSlot.CHEST;

/** Optional local packs. A skipped scenario never emits its success marker. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifePacksGameTest {
    private static final String FARM = "farmersdelight";
    private static final String COOK = "kaleidoscope_cookery";
    private static final String ICARUS = "locusazzurro_icaruswings";
    private static final String WAND = "constructionwand";
    private static final String FEATHER = ICARUS + ":feather_wings";
    private static final String GOLD = ICARUS + ":golden_feather_wings";
    private static final String STONE = WAND + ":stone_wand";

    private static void play(GameTestHelper h, String scenario, Consumer<Site> action, String... mods) {
        for (var mod : mods) {
            if (!ModList.get().isLoaded(mod)) {
                AboveTheMemeMod.LOGGER.info("PACK_SKIP scenario={} missing={}",scenario,mod);
                h.succeed();
                return;
            }
        }
        arena(h,action);
    }

    private static void step(ServerPlayer p) {
        ++p.tickCount;
        p.doTick();
    }

    private static ItemStack attach(Site s, ItemStack host, ItemStack... papers) {
        var maker = s.owner();
        maker.getInventory().setItem(11,host);
        for (var paper : papers) {
            maker.inventoryMenu.setCarried(paper);
            maker.inventoryMenu.clicked(11,1,ClickType.PICKUP,maker);
            s.h().assertTrue(maker.inventoryMenu.getCarried().isEmpty() && paper.isEmpty(),
                    "Could not attach one paper to " + host);
        }
        var result = maker.getInventory().removeItemNoUpdate(11);
        s.h().assertTrue(result.getCount()==1 && result.is(host.getItem()),"Replaced target " + host);
        return ItemStack.of(result.save(new CompoundTag()));
    }

    private static ItemStack meal(String id) {
        var item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id));
        if (item==null || item==Items.AIR) throw new AssertionError("Missing original meal " + id);
        return new ItemStack(item);
    }

    private static MobEffectInstance recipe(Site s, ItemStack meal, String id) {
        var food = meal.getFoodProperties(s.miner());
        s.h().assertTrue(food!=null && food.getEffects().size()==1 && food.getEffects().get(0).getSecond()==1f,
                "Unexpected meal properties for " + meal);
        var dose = food.getEffects().get(0).getFirst();
        s.h().assertTrue(id.equals(String.valueOf(ForgeRegistries.MOB_EFFECTS.getKey(dose.getEffect()))),
                "Expected " + id + " got " + dose);
        return dose;
    }

    private record Nutrition(int hunger, float saturation) {}

    private static Nutrition eat(Site s, ItemStack meal, boolean bowl, MobEffectInstance... expected) {
        var h = s.h();
        var p = s.miner();
        p.removeAllEffects();
        p.getInventory().clearContent();
        p.getFoodData().setFoodLevel(3);
        p.getFoodData().setSaturation(0);
        var item = meal.getItem();
        p.setItemInHand(MAIN_HAND,meal);
        var result = p.gameMode.useItem(p,s.level(),meal,MAIN_HAND);
        int duration = p.getUseItemRemainingTicks();
        h.assertTrue(result.consumesAction() && p.isUsingItem() && duration>1 && duration<=100,
                "Did not start eating " + item + " result=" + result);
        for (int i=1; i<duration; ++i) step(p);
        h.assertTrue(p.getUseItemRemainingTicks()==1 && p.getFoodData().getFoodLevel()==3
                && p.getActiveEffects().isEmpty(),"Early delivery from " + item + " " + p.getActiveEffects());
        step(p);
        h.assertTrue(!p.isUsingItem() && p.getInventory().countItem(item)==0
                        && p.getInventory().countItem(Items.BOWL)==(bowl ? 1 : 0)
                        && !ConceptItemGrafting.hasAnyGraft(p.getMainHandItem()),
                "Incorrect food or bowl count after eating " + item + " inventory=" + p.getInventory().items);
        h.assertTrue(p.getActiveEffects().size()==expected.length,
                "After eating " + item + " expected " + List.of(expected) + " got " + p.getActiveEffects());
        for (var dose : expected) {
            var actual = p.getEffect(dose.getEffect());
            h.assertTrue(actual!=null && actual.getDuration()==dose.getDuration()
                    && actual.getAmplifier()==dose.getAmplifier(),"Expected " + dose + " got " + actual + " on " + item);
        }
        h.assertTrue(p.getFoodData().getFoodLevel()>3 && s.owner().getActiveEffects().isEmpty(),
                "Lost nutrition or gave a dose to the maker");
        return new Nutrition(p.getFoodData().getFoodLevel(),p.getFoodData().getSaturationLevel());
    }

    private static void course(Site s, String id, String effect) {
        var original = meal(id);
        var dose = recipe(s,original,effect);
        var ref = eat(s,meal(id),true,dose);
        var poison = PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION),Potions.STRONG_POISON);
        var slow = PotionUtils.setPotion(new ItemStack(Items.LINGERING_POTION),Potions.SLOWNESS);
        var a = PotionUtils.getMobEffects(poison).get(0);
        var b = PotionUtils.getMobEffects(slow).get(0);
        var combined = attach(s,meal(id),s.cut(poison,"potion:0:minecraft:poison"),
                s.cut(slow,"potion:0:minecraft:slowness"));
        s.h().assertTrue(PotionUtils.getMobEffects(poison).isEmpty() && PotionUtils.getMobEffects(slow).isEmpty(),
                "Source potions retained their doses");
        s.h().assertTrue(ref.equals(eat(s,combined,true,dose,a,b)),"Added doses changed nutrition " + id);
        var paper = s.cut(original,"food_effect:0");
        s.h().assertTrue(ref.equals(eat(s,original,true)),"Cutting the effect also cut nutrition " + id);
        var apple = attach(s,new ItemStack(Items.APPLE),paper);
        s.h().assertTrue(eat(s,apple,false,dose).hunger()==7,"Original meal replaced apple nutrition");
        AboveTheMemeMod.LOGGER.info("PACK_MEAL_PASS id={} effect={} ticks={} hunger={} poison={} slow={} cut=off apple=on bowl=1",
                id,effect,dose.getDuration(),ref.hunger(),a.getDuration(),b.getDuration());
    }

    @GameTest(template="arena",batch="knife_packs_meals",timeoutTicks=150)
    public static void farmersChickenSoupTransfersComfortAndStillReturnsItsBowl(GameTestHelper h) {
        play(h,"chicken_soup",s -> course(s,FARM+":chicken_soup",FARM+":comfort"),FARM);
    }

    @GameTest(template="arena",batch="knife_packs_meals",timeoutTicks=150)
    public static void farmersPastaTransfersNourishmentAndAcceptsTwoDebuffs(GameTestHelper h) {
        play(h,"pasta",s -> course(s,FARM+":pasta_with_meatballs",FARM+":nourishment"),FARM);
    }

    @GameTest(template="arena",batch="knife_packs_meals",timeoutTicks=150)
    public static void kaleidoscopeNoodlesTransferVitalityAndAcceptTwoDebuffs(GameTestHelper h) {
        play(h,"noodles",s -> course(s,COOK+":beef_noodle",COOK+":vitality"),COOK);
    }

    @GameTest(template="arena",batch="knife_packs_meals",timeoutTicks=150)
    public static void kaleidoscopeMeatballSoupTransfersWarmthAndKeepsItsBowl(GameTestHelper h) {
        play(h,"meatball_soup",s -> course(s,COOK+":beef_meatball_soup",COOK+":warmth"),COOK);
    }

    @GameTest(template="arena",batch="knife_packs_meals",timeoutTicks=150)
    public static void modMealsCanSwapTheirOriginalPostMealEffects(GameTestHelper h) {
        play(h,"meal_swap",s -> {
            var farmers = meal(FARM+":chicken_soup");
            var kaleido = meal(COOK+":beef_noodle");
            var comfort = recipe(s,farmers,FARM+":comfort");
            var vitality = recipe(s,kaleido,COOK+":vitality");
            var f = s.cut(farmers,"food_effect:0");
            var k = s.cut(kaleido,"food_effect:0");
            eat(s,attach(s,farmers,k),true,vitality);
            eat(s,attach(s,kaleido,f),true,comfort);
            AboveTheMemeMod.LOGGER.info("PACK_MEAL_SWAP_PASS chicken_soup=vitality beef_noodle=comfort original=off bowls=2");
        },FARM,COOK);
    }

    private static Site dimension(Site s, ResourceKey<Level> key) {
        if (s.level().dimension()==key) return s;
        var level = s.level().getServer().getLevel(key);
        s.h().assertTrue(level!=null,"Missing test dimension " + key.location());
        var pilot = FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"WingPilot"));
        var author = FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"WingAuthor"));
        pilot.setGameMode(GameType.SURVIVAL);
        author.setGameMode(GameType.SURVIVAL);
        return new Site(s.h(),level,s.floor(),s.target(),author,pilot);
    }

    private static void air(Site s) {
        var p = s.miner();
        p.clearFire();
        p.moveTo(.5,s.level().dimension()==Level.OVERWORLD ? 48 : 190,.5,0,0);
        p.setDeltaMovement(0,-.2,0);
        p.setOnGround(false);
    }

    private static void glide(Site s, int ticks) {
        var p = s.miner();
        s.h().assertTrue(!p.isFallFlying() && p.tryToStartFallFlying() && !p.getAbilities().flying,
                "Could not launch real survival glide in " + s.level().dimension().location());
        for (int i=1; i<=ticks; ++i) {
            step(p);
            s.h().assertTrue(p.isFallFlying() && p.getFallFlyingTicks()==i,
                    "Lost Icarus flight at tick " + i + " in " + s.level().dimension().location());
        }
    }

    private static void stopped(Site s) {
        var p = s.miner();
        step(p);
        s.h().assertTrue(!p.isFallFlying() && !p.tryToStartFallFlying(),"Extracted wings still work");
    }

    private static void flight(Site s, String id, int cost, boolean fire) {
        var p = s.miner();
        var donor = tool(id,3);
        p.setItemSlot(CHEST,donor);
        air(s);
        glide(s,20);
        s.h().assertTrue(donor.getDamageValue()==3+cost && p.isOnFire()==fire,
                "Unexpected original " + id + " wear=" + donor.getDamageValue() + " burning=" + p.isOnFire());
        var paper = s.cut(donor);
        stopped(s);
        s.learn(paper);
        air(s);
        glide(s,20);
        s.h().assertTrue(p.isOnFire()==fire && p.getItemBySlot(CHEST)==donor && donor.getDamageValue()==3+cost
                && ItemMechanicInspector.isSpecialSevered(donor),"Source or fire differs after learning " + id);
        var recovered = s.unlearn(id);
        s.wear(recovered,id,3,3+2*cost);
        stopped(s);
        p.setItemSlot(CHEST,ItemStack.EMPTY);
        var book = attach(s,new ItemStack(Items.BOOK),recovered);
        p.setItemInHand(MAIN_HAND,book);
        air(s);
        glide(s,20);
        s.h().assertTrue(p.isOnFire()==fire && p.getMainHandItem()==book && p.getItemBySlot(CHEST).isEmpty(),
                "Grafted flight changed equipment or fire " + id);
        var back = ConceptItemGrafting.ungraftAt(book,0,"WingPilot");
        s.wear(back,id,3,3+3*cost);
        stopped(s);
        AboveTheMemeMod.LOGGER.info("PACK_ICARUS_PASS wing={} dimension={} cost={} fire={} native=self=book cut=off",
                id,s.level().dimension().location(),cost,fire);
    }

    @GameTest(template="arena",batch="knife_packs_wings",timeoutTicks=150)
    public static void featherWingsCostOneInLowOverworld(GameTestHelper h) {
        play(h,"feather_low",s -> flight(s,FEATHER,1,false),ICARUS);
    }

    @GameTest(template="arena",batch="knife_packs_wings",timeoutTicks=150)
    public static void ordinaryFeathersBurnTheirPilotAndCostFiveInTheNether(GameTestHelper h) {
        play(h,"feather_nether",s -> flight(dimension(s,Level.NETHER),FEATHER,5,true),ICARUS);
    }

    @GameTest(template="arena",batch="knife_packs_wings",timeoutTicks=150)
    public static void goldenFeathersKeepTheNetherSurchargeButDoNotIgnite(GameTestHelper h) {
        play(h,"gold_nether",s -> flight(dimension(s,Level.NETHER),GOLD,5,false),ICARUS);
    }

    @GameTest(template="arena",batch="knife_packs_wings",timeoutTicks=150)
    public static void featherWingsKeepTheirEndRestrictionAfterTransfer(GameTestHelper h) {
        play(h,"feather_end",arena -> {
            var s = dimension(arena,Level.END);
            var p = s.miner();
            air(s);
            var donor = tool(FEATHER,4);
            p.setItemSlot(CHEST,new ItemStack(Items.ELYTRA));
            glide(s,1);
            p.setItemSlot(CHEST,donor);
            stopped(s);
            var paper = s.cut(donor);
            p.setItemSlot(CHEST,ItemStack.EMPTY);
            s.learn(paper);
            h.assertTrue(!p.tryToStartFallFlying(),"Learned feather wings bypassed End rule");
            var book = attach(s,new ItemStack(Items.BOOK),s.unlearn(FEATHER));
            p.setItemInHand(MAIN_HAND,book);
            h.assertTrue(!p.tryToStartFallFlying(),"Book bypassed End rule");
            s.wear(ConceptItemGrafting.ungraftAt(book,0,"WingPilot"),FEATHER,4,4);
            AboveTheMemeMod.LOGGER.info("PACK_ICARUS_END_PASS vanilla=true native=self=book=false wear=0");
        },ICARUS);
    }

    @GameTest(template="arena",batch="knife_packs_wings",timeoutTicks=150)
    public static void paperWingsBreakOnTheirFinalPointAndLeaveTheItemIntact(GameTestHelper h) {
        play(h,"paper_wings",s -> {
            var p = s.miner();
            var donor = tool(ICARUS+":paper_wings",9);
            h.assertTrue(donor.getMaxDamage()==10,"Unexpected paper durability");
            p.setItemSlot(CHEST,donor.copy());
            air(s);
            glide(s,20);
            h.assertTrue(p.getItemBySlot(CHEST).isEmpty(),"Physical paper wings survived final wear");
            stopped(s);
            p.setItemSlot(CHEST,donor);
            var stick = attach(s,new ItemStack(Items.STICK),s.cut(donor));
            h.assertTrue(!p.tryToStartFallFlying(),"Severed paper wings still worked");
            p.setItemInHand(MAIN_HAND,stick);
            air(s);
            glide(s,20);
            stopped(s);
            h.assertTrue(p.getMainHandItem()==stick && stick.getCount()==1 && !ConceptItemGrafting.hasAnyGraft(stick)
                            && ConceptItemGrafting.ungraftAt(stick,0,"WingPilot").isEmpty(),
                    "Broken wings consumed the host or could be recovered");
            AboveTheMemeMod.LOGGER.info("PACK_ICARUS_BREAK_PASS remaining=1 native=broken stick=intact recoverable=0");
        },ICARUS);
    }

    private static void build(Site s, boolean active, String where) {
        var p = s.miner();
        var level = s.level();
        var at = s.target();
        for (int i=-1; i<=1; ++i) {
            level.setBlockAndUpdate(at.east(i),Blocks.STONE.defaultBlockState());
            level.removeBlock(at.east(i).above(),false);
        }
        int inventory = p.getInventory().countItem(Items.STONE);
        var hit = new BlockHitResult(Vec3.atCenterOf(at).relative(Direction.UP,.5),Direction.UP,at,false);
        p.setShiftKeyDown(true);
        try {
            var action = p.gameMode.useItemOn(p,level,p.getMainHandItem(),MAIN_HAND,hit);
            int spent = inventory-p.getInventory().countItem(Items.STONE);
            s.h().assertTrue(action.consumesAction()==active && spent==(active ? 3 : 0),
                    where + " action=" + action + " spent=" + spent + " held=" + p.getMainHandItem());
            for (int i=-1; i<=1; ++i) {
                var placed = level.getBlockState(at.east(i).above());
                s.h().assertTrue(active ? placed.is(Blocks.STONE) : placed.isAir(),
                        where + " wrong block at offset " + i + " " + placed);
            }
        } finally {
            p.setShiftKeyDown(false);
            for (int i=-1; i<=1; ++i) {
                level.removeBlock(at.east(i).above(),false);
                level.removeBlock(at.east(i),false);
            }
        }
    }

    @GameTest(template="arena",batch="knife_packs_wand",timeoutTicks=150)
    public static void stoneWandBuildsChargesAndStopsWhenRemoved(GameTestHelper h) {
        play(h,"constructionwand",s -> {
            var p = s.miner();
            var wand = tool(STONE,1);
            p.getInventory().setItem(12,new ItemStack(Items.STONE,18));
            p.setItemInHand(MAIN_HAND,wand);
            build(s,true,"real wand");
            h.assertTrue(wand.getDamageValue()==4,"Original cost differed " + wand.getTag());
            var sheet = s.cut(wand);
            build(s,false,"severed wand");
            s.learn(sheet);
            var held = new ItemStack(Items.STICK);
            p.setItemInHand(MAIN_HAND,held);
            build(s,true,"learned wand");
            var recovered = s.unlearn(STONE);
            s.wear(recovered,STONE,1,7);
            build(s,false,"unlearned wand");
            s.paste(recovered);
            s.stand(s.floor());
            build(s,true,"platform wand");
            s.stand(s.floor().west(2));
            build(s,false,"away from platform");
            s.wear(s.take(STONE),STONE,1,10);
            h.assertTrue(p.getMainHandItem()==held && !held.hasTag() && wand.getDamageValue()==4
                    && p.getInventory().countItem(Items.STONE)==9,"Wand changed the host or free block count");
            AboveTheMemeMod.LOGGER.info("PACK_WAND_PASS rows=3 blocks=9 native=1->4 self=4->7 floor=7->10 cut=off");
        },WAND);
    }

    private static final String ART = "artifacts";
    private static final String GAUNTLET = ART+":fire_gauntlet";
    private static final String HEART = ART+":crystal_heart";
    private static final String GOGGLES = ART+":night_vision_goggles";

    private static void wear(Site s, String slot, ItemStack actual) {
        try {
            String api = "top.theillusivec4.curios.api.";
            var inventory = (LazyOptional<?>)Class.forName(api+"CuriosApi")
                    .getMethod("getCuriosInventory",LivingEntity.class).invoke(null,s.miner());
            Class.forName(api+"type.capability.ICuriosItemHandler")
                    .getMethod("setEquippedCurio",String.class,int.class,ItemStack.class)
                    .invoke(inventory.resolve().orElseThrow(),slot,0,actual);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Unable to equip actual " + actual,error);
        }
        s.tick();
    }

    @GameTest(template="arena",batch="knife_packs_artifacts",timeoutTicks=150)
    public static void crystalHeartKeepsItsActualHealthBonusOnPlayerItemAndFloor(GameTestHelper h) {
        play(h,"crystal_heart",s -> {
            var p = s.miner();
            float base = p.getMaxHealth();
            var donor = tool(HEART,0);
            wear(s,"belt",donor);
            float raised = p.getMaxHealth();
            h.assertTrue(raised>base,"Original Crystal Heart did not raise max health");
            var sheet = s.cut(donor);
            s.tick();
            h.assertTrue(p.getMaxHealth()==base,"Severed heart in belt retained health");
            s.learn(sheet);
            h.assertTrue(p.getMaxHealth()==raised,"Learned heart changed original health amount");
            var book = attach(s,new ItemStack(Items.BOOK),s.unlearn(HEART));
            s.tick();
            h.assertTrue(p.getMaxHealth()==base,"Player kept the extracted health");
            p.setItemInHand(MAIN_HAND,book);
            s.tick();
            h.assertTrue(p.getMaxHealth()==raised,"Health missing from handheld book");
            var recovered = ConceptItemGrafting.ungraftAt(book,0,"HeartQA");
            s.paste(recovered);
            s.stand(s.floor());
            h.assertTrue(p.getMaxHealth()==raised,"Heart not active on platform");
            s.stand(s.floor().west(2));
            h.assertTrue(p.getMaxHealth()==base,"Heart still active off platform");
            s.wear(s.take(HEART),HEART,0,0);
            AboveTheMemeMod.LOGGER.info("PACK_ART_HEART_PASS base={} raised={} belt=self=book=floor cut=off",base,raised);
        },ART);
    }

    private static int strike(Site s, LivingEntity target) {
        var p = s.miner();
        target.setHealth(target.getMaxHealth());
        target.invulnerableTime = 0;
        target.clearFire();
        s.h().assertTrue(target.hurt(p.damageSources().playerAttack(p),1),"Control melee hit failed");
        return Math.max(0,target.getRemainingFireTicks());
    }

    @GameTest(template="arena",batch="knife_packs_artifacts",timeoutTicks=150)
    public static void fireGauntletKeepsArchitecturyMeleeEventAcrossTransfers(GameTestHelper h) {
        play(h,"fire_gauntlet",s -> {
            var p = s.miner();
            var target = EntityType.COW.create(s.level());
            target.moveTo(p.getX()+1,p.getY(),p.getZ());
            h.assertTrue(s.level().addFreshEntity(target),"Could not create gauntlet target");
            try {
                var donor = tool(GAUNTLET,0);
                wear(s,"hands",donor);
                int original = strike(s,target);
                h.assertTrue(original>0,"Physical gauntlet did not ignite the target");
                var sheet = s.cut(donor);
                s.tick();
                h.assertTrue(strike(s,target)==0,"Original kept the melee event after cutting");
                var apple = attach(s,new ItemStack(Items.APPLE),sheet);
                p.setItemInHand(MAIN_HAND,apple);
                s.tick();
                h.assertTrue(strike(s,target)==original,"Handheld apple changed the fire event");
                var back = ConceptItemGrafting.ungraftAt(apple,0,"GauntletQA");
                s.learn(back);
                h.assertTrue(strike(s,target)==original,"Learning changed the fire event");
                s.wear(s.unlearn(GAUNTLET),GAUNTLET,0,0);
                s.tick();
                h.assertTrue(strike(s,target)==0,"Fire event survived removal");
                AboveTheMemeMod.LOGGER.info("PACK_ART_FIRE_PASS ticks={} hands=apple=self cut=off",original);
            } finally {
                target.discard();
            }
        },ART);
    }

    private static MobEffectInstance night(Site s) {
        s.miner().removeEffect(MobEffects.NIGHT_VISION);
        s.tick();
        return s.miner().getEffect(MobEffects.NIGHT_VISION);
    }

    @GameTest(template="arena",batch="knife_packs_artifacts",timeoutTicks=150)
    public static void gogglesKeepNightVisionAndItsOwnActivationFlag(GameTestHelper h) {
        play(h,"goggles",s -> {
            var p = s.miner();
            var goggles = tool(GOGGLES,0);
            wear(s,"head",goggles);
            var original = night(s);
            h.assertTrue(original!=null,"Original goggles gave no night vision");
            var sheet = s.cut(goggles);
            h.assertTrue(night(s)==null,"Severed goggles kept refreshing night vision");
            s.paste(sheet);
            s.stand(s.floor());
            h.assertTrue(original.equals(night(s)),"Platform goggles changed night vision");
            s.stand(s.floor().west(2));
            h.assertTrue(night(s)==null,"Goggles still active after leaving");
            var stick = attach(s,new ItemStack(Items.STICK),s.take(GOGGLES));
            p.setItemInHand(MAIN_HAND,stick);
            h.assertTrue(original.equals(night(s)),"Held goggles did not refresh original effect");
            s.wear(ConceptItemGrafting.ungraftAt(stick,0,"GogglesQA"),GOGGLES,0,0);
            h.assertTrue(night(s)==null,"Extracted goggles still refreshed");
            var disabled = tool(GOGGLES,0);
            disabled.getOrCreateTag().putBoolean("isActivated",false);
            wear(s,"head",disabled);
            var nativeOff = night(s);
            s.learn(s.cut(disabled));
            h.assertTrue(java.util.Objects.equals(nativeOff,night(s)),"Disabled goggles changed after transfer");
            var state = s.wear(s.unlearn(GOGGLES),GOGGLES,0,0);
            h.assertTrue(state.contains("isActivated") && !state.getBoolean("isActivated"),"Lost goggles toggle");
            night(s);
            AboveTheMemeMod.LOGGER.info("PACK_ART_NIGHT_PASS ticks={} head=floor=stick toggle=preserved cut=off",
                    original.getDuration());
        },ART);
    }
}

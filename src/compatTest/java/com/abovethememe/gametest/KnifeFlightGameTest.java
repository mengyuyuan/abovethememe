package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.tool;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.entity.EquipmentSlot.CHEST;

/** Compare the unmodified donor with a genuinely severed and reinstalled power.
 * Exercise the vanilla player start, airborne update, game event and wear paths. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeFlightGameTest {
    private static final String WINGS = "minecraft:elytra";
    private static final String HAWK = "alexsmobs:tarantula_hawk_elytra";
    private static final String IGNITIUM = "cataclysm:ignitium_elytra_chestplate";
    private static final String SPORE = "spore:r_elytron";
    private static final String EXO = "spore:inf_up_chest";
    private static final String INFINITY = "avaritia:infinity_elytra";

    public static final class GlideSignals implements AutoCloseable {
        private final LivingEntity actor;
        final List<Integer> ticks = new ArrayList<>();

        GlideSignals(LivingEntity actor) {
            this.actor = actor;
            MinecraftForge.EVENT_BUS.register(this);
        }

        @SubscribeEvent(priority=EventPriority.LOWEST)
        public void hearGlide(VanillaGameEvent event) {
            if (event.getCause()==actor && event.getVanillaEvent()==GameEvent.ELYTRA_GLIDE)
                ticks.add(actor.getFallFlyingTicks()+1);
        }

        @Override public void close() { MinecraftForge.EVENT_BUS.unregister(this); }
    }

    private static void step(ServerPlayer actor) {
        // FakePlayer.tick is a no-op. doTick is the actual Player.tick path used by
        // ServerGamePacketListenerImpl. A non-registered player needs its age advanced.
        ++actor.tickCount;
        actor.doTick();
    }

    private static void air(Site s) {
        var p = s.miner();
        p.moveTo(s.floor().getX()+.5,s.floor().getY()+24,s.floor().getZ()+.5,0,0);
        p.setDeltaMovement(0,-.2,0);
        p.setOnGround(false);
    }

    private static void land(Site s, BlockPos floor) {
        var p = s.miner();
        p.moveTo(floor.getX()+.5,floor.getY()+1,floor.getZ()+.5,0,0);
        // Give the floor a real downward collision. A zero vector makes Entity.move
        // clear the grounded flag even when the player's feet touch a solid block.
        p.setDeltaMovement(0,-.08,0);
        p.setOnGround(true);
        step(p);
        s.h().assertTrue(p.onGround(),"Did not collide with landing block at " + floor + " pos=" + p.position());
        s.h().assertTrue(!p.isFallFlying() && p.getFallFlyingTicks()==0 && !p.tryToStartFallFlying(),
                "Grounded player can still fly");
    }

    private static void launch(Site s) {
        var p = s.miner();
        s.h().assertTrue(!p.isFallFlying() && p.tryToStartFallFlying() && p.isFallFlying()
                && !p.tryToStartFallFlying() && !p.getAbilities().flying && !p.getAbilities().mayfly,
                "Expected a single survival glide, equipment=" + p.getItemBySlot(CHEST));
    }

    private static List<Integer> glide(Site s, int ticks) {
        var p = s.miner();
        int first = p.getFallFlyingTicks();
        try (var events = new GlideSignals(p)) {
            for (int i=1; i<=ticks; ++i) {
                step(p);
                s.h().assertTrue(p.isFallFlying() && p.getFallFlyingTicks()==first+i,
                        "Lost glide or ran twice at step " + (first+i) + " got " + p.getFallFlyingTicks());
            }
            return events.ticks;
        }
    }

    private static void stopped(Site s, String reason) {
        var p = s.miner();
        step(p);
        s.h().assertTrue(!p.isFallFlying() && !p.tryToStartFallFlying(),reason);
    }

    private static ItemStack graft(Site s, ItemStack item, ItemStack sheet) {
        s.h().assertTrue(ConceptItemGrafting.graftTraitOntoItem(item,sheet),"Cannot put flight on " + item);
        sheet.shrink(1);
        return ItemStack.of(item.save(new CompoundTag()));
    }

    private static ItemStack peel(Site s, ItemStack host) {
        var sheet = ConceptItemGrafting.ungraftAt(host,0,"GlideQA");
        s.h().assertTrue(sheet.getCount()==1 && sheet.getItem() instanceof JsonTraitPaperItem
                && ConceptItemGrafting.ungraftAt(host,0,"GlideQA").isEmpty(),"Lost or duplicated wings on " + host);
        return ItemStack.of(sheet.save(new CompoundTag()));
    }

    @GameTest(template="arena",batch="knife_flight",timeoutTicks=120)
    public static void severedElytraMovesToPlayerAndKeepsItsExactCadence(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            var donor = tool(WINGS,3);
            p.setItemSlot(CHEST,donor);
            air(s);
            launch(s);
            var nativeEvents = glide(s,20);
            h.assertTrue(nativeEvents.equals(List.of(10,20)) && donor.getDamageValue()==4,
                    "Bad native glide control " + nativeEvents + " " + donor.getTag());
            var sheet = s.cut(donor);
            stopped(s,"Wearing the severed donor still supports glide");
            s.learn(sheet);
            p.addEffect(new MobEffectInstance(MobEffects.LEVITATION,30));
            h.assertTrue(!p.tryToStartFallFlying(),"Borrowed wings ignored levitation");
            p.removeEffect(MobEffects.LEVITATION);
            air(s);
            launch(s);
            h.assertTrue(glide(s,20).equals(nativeEvents),"First borrowed cycle differs from the original");
            h.assertTrue(glide(s,20).equals(List.of(30,40)),"Bad second cycle");
            h.assertTrue(p.getItemBySlot(CHEST)==donor && donor.getDamageValue()==4
                    && ItemMechanicInspector.isSpecialSevered(donor),"Real donor was replaced or charged");
            s.wear(s.unlearn(WINGS),WINGS,3,6);
            stopped(s,"Lost power still supported a second launch");
            AboveTheMemeMod.LOGGER.info("FLIGHT_LEARN_PASS native={} donor=3->4 learned=4->6 levitation=off cut=off",nativeEvents);
        });
    }

    @GameTest(template="arena",batch="knife_flight",timeoutTicks=120)
    public static void foodHandAndBootsKeepWearWithoutReplacingArmor(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            var armor = new ItemStack(Items.IRON_CHESTPLATE);
            armor.setDamageValue(43);
            p.setItemSlot(CHEST,armor);
            var apple = graft(s,new ItemStack(Items.APPLE),s.cut(tool(WINGS,12)));
            p.getInventory().setItem(13,apple);
            air(s);
            h.assertTrue(!p.tryToStartFallFlying(),"Inactive inventory stack could fly");
            p.setItemInHand(MAIN_HAND,p.getInventory().removeItemNoUpdate(13));
            launch(s);
            h.assertTrue(glide(s,20).equals(List.of(10,20)) && p.getMainHandItem()==apple && apple.isEdible(),
                    "Apple was replaced or lost its native food");
            p.getInventory().setItem(13,p.getInventory().removeItemNoUpdate(p.getInventory().selected));
            stopped(s,"Wings remained after returning the apple to the bag");
            var sheet = peel(s,p.getInventory().removeItemNoUpdate(13));
            s.wear(sheet,WINGS,12,13);
            var boots = graft(s,new ItemStack(Items.IRON_BOOTS),sheet);
            p.setItemSlot(EquipmentSlot.FEET,boots);
            launch(s);
            h.assertTrue(glide(s,20).equals(List.of(10,20)) && p.getItemBySlot(EquipmentSlot.FEET)==boots
                    && p.getItemBySlot(CHEST)==armor && armor.getDamageValue()==43 && boots.getDamageValue()==0,
                    "Wearing borrowed wings modified real armor");
            s.wear(peel(s,boots),WINGS,12,14);
            stopped(s,"Removed armor power still flies");
            AboveTheMemeMod.LOGGER.info("FLIGHT_GEAR_PASS apple=12->13 boots=13->14 chest=43 inactiveSlot=off");
        });
    }

    private static void startBite(Site s) {
        var p = s.miner();
        var result = p.gameMode.useItem(p,s.level(),p.getMainHandItem(),MAIN_HAND);
        s.h().assertTrue(result.consumesAction() && p.isUsingItem() && p.getUseItemRemainingTicks()==32,
                "Apple did not start a normal bite, result=" + result + " remaining=" + p.getUseItemRemainingTicks());
    }

    private static boolean noDoses(ServerPlayer p) {
        return !p.hasEffect(MobEffects.POISON) && !p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN);
    }

    @GameTest(template="arena",batch="knife_flight",timeoutTicks=120)
    public static void oneFlyingAppleOnlyDeliversPoisonAndSlownessWhenSwallowed(GameTestHelper h) {
        arena(h,s -> {
            var maker = s.owner();
            var p = s.miner();
            var poison = PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION),Potions.STRONG_POISON);
            var slow = PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION),Potions.SLOWNESS);
            var doses = List.of(PotionUtils.getMobEffects(poison).get(0),PotionUtils.getMobEffects(slow).get(0));
            maker.getInventory().setItem(11,new ItemStack(Items.APPLE,2));
            var sheets = List.of(s.cut(tool(WINGS,22)),s.cut(poison,"potion:0:minecraft:poison"),
                    s.cut(slow,"potion:0:minecraft:slowness"));
            for (int i=0; i<sheets.size(); i++) {
                maker.inventoryMenu.setCarried(sheets.get(i));
                // The first right-click splits one apple into hotbar slot zero.
                maker.inventoryMenu.clicked(i==0 ? 11 : 36,1,ClickType.PICKUP,maker);
                h.assertTrue(maker.inventoryMenu.getCarried().isEmpty() && sheets.get(i).isEmpty(),
                        "Failed to attach paper " + i + " to a single apple");
            }
            var plain = maker.getInventory().removeItemNoUpdate(11);
            var apple = ItemStack.of(maker.getInventory().removeItemNoUpdate(0).save(new CompoundTag()));
            h.assertTrue(ItemStack.matches(plain,new ItemStack(Items.APPLE)) && apple.is(Items.APPLE)
                    && apple.getCount()==1 && ConceptItemGrafting.getGraftedTraitsTag(apple).size()==3,
                    "The three grafts were not confined to one apple");

            p.getFoodData().setFoodLevel(4);
            p.setItemInHand(MAIN_HAND,plain);
            air(s);
            h.assertTrue(!p.tryToStartFallFlying(),"The other apple grew wings");
            land(s,s.floor());
            startBite(s);
            for (int i=0; i<32; ++i) step(p);
            h.assertTrue(noDoses(p) && p.getMainHandItem().isEmpty() && p.getFoodData().getFoodLevel()==8,
                    "Plain sibling apple was affected");

            p.setItemInHand(MAIN_HAND,apple);
            air(s);
            launch(s);
            h.assertTrue(glide(s,20).equals(List.of(10,20)) && noDoses(p),"Flying gave the pilot a dose");
            startBite(s);
            h.assertTrue(glide(s,31).equals(List.of(30,40,50)) && p.getUseItemRemainingTicks()==1
                    && p.getMainHandItem()==apple && p.getFoodData().getFoodLevel()==8 && noDoses(p),
                    "Chewing interrupted flight or applied a dose before swallowing");
            stopped(s,"Eating the last flying apple left a permanent ability");
            h.assertTrue(!p.onGround() && p.getMainHandItem().isEmpty() && !p.isUsingItem()
                    && p.getFoodData().getFoodLevel()==12 && noDoses(maker),"Last bite affected wrong player or nutrition");
            for (var expected : doses) {
                var actual = p.getEffect(expected.getEffect());
                h.assertTrue(actual!=null && actual.getDuration()==expected.getDuration()
                                && actual.getAmplifier()==expected.getAmplifier(),
                        "Swallowed dose expected " + expected + " got " + actual);
            }
            AboveTheMemeMod.LOGGER.info("FLIGHT_FOOD_PASS plain=clean glide=51 poison={} slow={} eaten=flight_off",
                    doses.get(0).getDuration(),doses.get(1).getDuration());
        });
    }

    @GameTest(template="arena",batch="knife_flight",timeoutTicks=120)
    public static void launchPlatformHasOneShortWindowAndNoPermanentWing(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            s.paste(s.cut(tool(WINGS,15)));
            land(s,s.floor());
            air(s);
            for (int i=0; i<11; i++) step(p);
            h.assertTrue(!p.tryToStartFallFlying(),"Launch still allowed after eleven airborne ticks");
            land(s,s.floor());
            air(s);
            for (int i=0; i<10; i++) step(p);
            launch(s);
            h.assertTrue(glide(s,40).equals(List.of(10,20,30,40)),"Active flight expired with launch window");
            land(s,s.floor().west(2));
            air(s);
            h.assertTrue(!p.tryToStartFallFlying(),"Landing elsewhere retained a platform loan");
            land(s,s.floor());
            air(s);
            launch(s);
            glide(s,3);
            s.wear(s.take(WINGS),WINGS,15,17);
            stopped(s,"Cutting the platform did not revoke the loan");
            AboveTheMemeMod.LOGGER.info("FLIGHT_PAD_PASS tick10=on tick11=off airborne=40 landing=off wear=15->17 cut=off");
        });
    }

    @GameTest(template="arena",batch="knife_flight",timeoutTicks=120)
    public static void replacingThePadInFlightNeverRebindsToANewPaper(GameTestHelper h) {
        arena(h,s -> {
            s.paste(s.cut(tool(WINGS,25)));
            land(s,s.floor());
            air(s);
            launch(s);
            glide(s,18);
            s.wear(s.take(WINGS),WINGS,25,25);
            s.paste(s.cut(tool(WINGS,25)));
            stopped(s,"Replaced paper silently inherited a former user's flight");
            s.wear(s.take(WINGS),WINGS,25,25);
            AboveTheMemeMod.LOGGER.info("FLIGHT_REPLACE_PASS sameSource=true sameNBT=true charges=0 stopped=true");
        });
    }

    @GameTest(template="arena",batch="knife_flight",timeoutTicks=120)
    public static void nativeGraftedLearnedAndPlatformWingsPayOnlyOnce(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            s.paste(s.cut(tool(WINGS,40)));
            s.learn(s.cut(tool(WINGS,30)));
            var hand = graft(s,new ItemStack(Items.STICK),s.cut(tool(WINGS,20)));
            p.setItemInHand(MAIN_HAND,hand);
            var original = tool(WINGS,10);
            p.setItemSlot(CHEST,original);
            for (int i=0; i<4; ++i) {
                land(s,s.floor());
                air(s);
                launch(s);
                h.assertTrue(glide(s,20).equals(List.of(10,20)),"Extra or absent event for source " + i);
                if (i==0) {
                    h.assertTrue(original.getDamageValue()==11,"Real wings did not win priority");
                    p.setItemSlot(CHEST,ItemStack.EMPTY);
                }
                if (i==1) s.wear(peel(s,hand),WINGS,20,21);
                if (i==2) s.wear(s.unlearn(WINGS),WINGS,30,31);
                if (i==3) s.wear(s.take(WINGS),WINGS,40,41);
            }
            stopped(s,"An exhausted set of loans still supports glide");
            AboveTheMemeMod.LOGGER.info("FLIGHT_PRIORITY_PASS real=11 hand=21 self=31 pad=41 events=8");
        });
    }

    @GameTest(template="arena",batch="knife_flight",timeoutTicks=120)
    public static void leavingABoatLendsOnlyItsActualPaperUntilExtraction(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            var boat = EntityType.BOAT.create(s.level());
            boat.moveTo(s.floor().getX()+.5,s.floor().getY()+1,s.floor().getZ()+.5);
            h.assertTrue(s.level().addFreshEntity(boat),"Missing carrier boat");
            try {
                var owner = s.owner();
                var paper = s.cut(tool(WINGS,32));
                owner.setShiftKeyDown(true);
                owner.setItemInHand(MAIN_HAND,paper);
                var install = new PlayerInteractEvent.EntityInteract(owner,MAIN_HAND,boat);
                MinecraftForge.EVENT_BUS.post(install);
                h.assertTrue(install.isCanceled() && paper.isEmpty(),"Boat rejected wings");
                owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                air(s);
                s.tick();
                h.assertTrue(!p.tryToStartFallFlying(),"Boat provided wings without a passenger");
                h.assertTrue(p.startRiding(boat,true),"Cannot board carrier boat");
                s.tick();
                p.stopRiding();
                air(s);
                launch(s);
                h.assertTrue(glide(s,20).equals(List.of(10,20)),"Vehicle did not preserve the original callback");
                owner.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(owner,MAIN_HAND,boat));
                s.wear(owner.getInventory().removeItemNoUpdate(1),WINGS,32,33);
                stopped(s,"Passenger still flies after vehicle power was removed");
                MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(owner,MAIN_HAND,boat));
                h.assertTrue(owner.getInventory().getItem(1).isEmpty(),"Recovered the same flight twice");
                AboveTheMemeMod.LOGGER.info("FLIGHT_BOAT_PASS passenger=offboard events=10/20 wear=32->33 cut=off");
            } finally {
                p.stopRiding();
                s.owner().stopRiding();
                boat.discard();
            }
        });
    }

    private static void compareMod(Site s, String id, boolean spends, boolean glides, boolean food) {
        var p = s.miner();
        var control = tool(id,0);
        p.setItemSlot(CHEST,control);
        air(s);
        launch(s);
        p.getFoodData().setExhaustion(0);
        var events = glide(s,20);
        float exhaustion = p.getFoodData().getExhaustionLevel();
        int wear = control.getDamageValue();
        s.h().assertTrue(events.equals(glides ? List.of(10,20) : List.of()) && wear==(spends ? 1 : 0)
                        && (!food || Math.abs(exhaustion-.1f)<.001f),
                "Native control was unexpected " + id + " events=" + events + " exhaustion=" + exhaustion + " wear=" + wear);
        var sheet = s.cut(control);
        stopped(s,"Donor still flies after severing " + id);
        p.setItemSlot(CHEST,ItemStack.EMPTY);
        var host = graft(s,new ItemStack(Items.BOOK),sheet);
        p.setItemInHand(MAIN_HAND,host);
        air(s);
        launch(s);
        p.getFoodData().setExhaustion(0);
        var borrowed = glide(s,20);
        float paid = p.getFoodData().getExhaustionLevel();
        s.h().assertTrue(events.equals(borrowed) && Math.abs(exhaustion-paid)<.001f
                        && p.getMainHandItem()==host && p.getItemBySlot(CHEST).isEmpty(),
                "Borrowed flight differs from " + id + " events=" + borrowed + " exhaustion=" + paid);
        s.wear(peel(s,host),id,0,2*wear);
        stopped(s,"Ghost flight after removal " + id);
        AboveTheMemeMod.LOGGER.info("FLIGHT_MOD_PASS source={} events={} wearDelta={} exhaustion={}",id,events,wear,paid);
    }

    @GameTest(template="arena",batch="knife_flight_mod",timeoutTicks=120)
    public static void tarantulaHawkSpendsDurabilityWithoutVanillaVibrations(GameTestHelper h) {
        arena(h,s -> compareMod(s,HAWK,true,false,false));
    }

    @GameTest(template="arena",batch="knife_flight_mod",timeoutTicks=120)
    public static void ignitiumMakesVibrationsWithoutVanillaWear(GameTestHelper h) {
        arena(h,s -> compareMod(s,IGNITIUM,false,true,false));
    }

    @GameTest(template="arena",batch="knife_flight_mod",timeoutTicks=120)
    public static void infectedElytronChargesFoodExhaustionAndWear(GameTestHelper h) {
        arena(h,s -> compareMod(s,SPORE,true,true,true));
    }

    @GameTest(template="arena",batch="knife_flight_mod",timeoutTicks=120)
    public static void upgradedExoskeletonKeepsFlightAlongsideArmorTick(GameTestHelper h) {
        arena(h,s -> compareMod(s,EXO,true,true,true));
    }

    @GameTest(template="arena",batch="knife_flight_mod",timeoutTicks=120)
    public static void wingSpecificDurabilityThresholdsSurviveLearningAndPeeling(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            for (var id : List.of(WINGS,SPORE)) {
                int limit = id.equals(SPORE) ? 10 : 1;
                int damage = tool(id,0).getMaxDamage()-limit;
                var inactive = tool(id,damage);
                p.setItemSlot(CHEST,inactive);
                air(s);
                h.assertTrue(!p.tryToStartFallFlying(),"Original did not enforce threshold " + id);
                var sheet = s.cut(inactive);
                p.setItemSlot(CHEST,new ItemStack(Items.LEATHER_CHESTPLATE));
                s.learn(sheet);
                h.assertTrue(!p.tryToStartFallFlying(),"Learning refreshed broken " + id);
                var returned = s.unlearn(id);
                s.wear(returned,id,damage,damage);
                var host = graft(s,new ItemStack(Items.STICK),returned);
                p.setItemInHand(MAIN_HAND,host);
                h.assertTrue(!p.tryToStartFallFlying(),"Grafting refreshed broken " + id);
                s.wear(peel(s,host),id,damage,damage);
                p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                s.learn(s.cut(tool(id,damage-1)));
                launch(s);
                glide(s,20);
                stopped(s,"Stale flight after reaching threshold on " + id);
                s.wear(s.unlearn(id),id,damage-1,damage);
            }
            AboveTheMemeMod.LOGGER.info("FLIGHT_LIMITS_PASS vanilla=2->1 spore=11->10 end=inactive refresh=none");
        });
    }

    private static Cow cow(Site s, double distance) {
        var p = s.miner();
        var cow = EntityType.COW.create(s.level());
        if (cow == null) throw new AssertionError("Missing test cow");
        cow.setNoAi(true);
        cow.setNoGravity(true);
        cow.moveTo(p.getX()+distance,p.getY(),p.getZ(),0,0);
        s.h().assertTrue(s.level().addFreshEntity(cow),"Could not add cow");
        return cow;
    }

    private static void impact(Site s) {
        var p = s.miner();
        var near = cow(s,1.5);
        var far = cow(s,5);
        try {
            float oldHealth = near.getHealth();
            float otherHealth = far.getHealth();
            launch(s);
            p.fallDistance = 18;
            step(p);
            s.h().assertTrue(p.isFallFlying() && p.fallDistance < 1
                            && (near.getHealth()<oldHealth || !near.isAlive()) && near.getDeltaMovement().x > 0
                            && far.getHealth()==otherHealth && far.getDeltaMovement().lengthSqr()==0,
                    "Infinity flight range or reset lost, fall=" + p.fallDistance + " near=" + near.getHealth()
                            + " velocity=" + near.getDeltaMovement() + " far=" + far.getHealth());
        } finally {
            near.discard();
            far.discard();
        }
    }

    @GameTest(template="arena",batch="knife_flight_mod",timeoutTicks=120)
    public static void infinityCallbackStillPushesNearbyTargetsOnlyAndResetsFallDistance(GameTestHelper h) {
        arena(h,s -> {
            var p=s.miner();
            var wings=tool(INFINITY,0);
            p.setItemSlot(CHEST,wings);
            air(s);
            impact(s);
            var sheet = s.cut(wings);
            stopped(s,"Infinity donor still flies");
            p.setItemSlot(CHEST,ItemStack.EMPTY);
            s.learn(sheet);
            air(s);
            impact(s);
            s.wear(s.unlearn(INFINITY),INFINITY,0,0);
            stopped(s,"Infinity effect survived extraction");
            AboveTheMemeMod.LOGGER.info("FLIGHT_INFINITY_PASS native=match near=push far=off fall=reset cut=off");
        });
    }

    @GameTest(template="arena",batch="knife_flight",timeoutTicks=120)
    public static void learnedMobStartsWhenFallingAndLosesGlideOnExtraction(GameTestHelper h) {
        arena(h,s -> {
            air(s);
            var animal = cow(s,1);
            try {
                animal.setNoAi(false);
                animal.setNoGravity(false);
                animal.setOnGround(false);
                var sheet = s.cut(tool(WINGS,41));
                h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(s.level(),animal,sheet)!=null,
                        "Could not transfer wings to animal");
                sheet.shrink(1);
                animal.setDeltaMovement(0,.2,0);
                animal.tick();
                h.assertTrue(!animal.isFallFlying(),"Animal opened the wings while ascending");
                animal.setDeltaMovement(0,-.4,0);
                try (var signals = new GlideSignals(animal)) {
                    for (int i=0; i<20; ++i) {
                        ++animal.tickCount;
                        animal.tick();
                        h.assertTrue(animal.isFallFlying() && animal.getFallFlyingTicks()==i+1,
                                "Falling creature lost the glide on step " + (i+1));
                    }
                    h.assertTrue(signals.ticks.equals(List.of(10,20)),"Mob did not emit original glide signals " + signals.ticks);
                }
                ConceptKnifeDispatcher.severBorrowedTrait(s.level(),s.owner(),animal,"skill:item_power:"+WINGS);
                s.wear(s.recovered(),WINGS,41,42);
                ++animal.tickCount;
                animal.tick();
                h.assertTrue(!animal.isFallFlying() && animal.getItemBySlot(CHEST).isEmpty(),
                        "Extracted cow still had a wing or phantom equipment");
                AboveTheMemeMod.LOGGER.info("FLIGHT_MOB_PASS ascending=closed falling=glide events=10/20 wear=41->42 removed=off");
            } finally {
                animal.discard();
            }
        });
    }
}

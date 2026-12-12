package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.tool;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** Use the real Curios inventory as control. No Curios compile dependency or replacement test items. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeCurioGameTest {
    private static final String CLAW = "cataclysm:chitin_claw";
    private static final String FEET = "cataclysm:sturdy_boots";
    private static final String BELT = "cataclysm:belt_of_beginner";
    private static final String SKULL = "cataclysm:unbreakable_skull";
    private static final String GRIPS = "cataclysm:blazing_grips";
    private static final String SHOVEL = "avaritia:crystal_shovel";
    private static final String WINGS = "avaritia:infinity_elytra";

    private static final String API = "top.theillusivec4.curios.api.";
    private static final String INVENTORY = "type.capability.ICuriosItemHandler";
    private static Object call(String api, Object target, String method, Class<?>[] types, Object... args) {
        try {
            return Class.forName(API+api).getMethod(method,types).invoke(target,args);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Curios API failed at " + api + "." + method,error);
        }
    }

    private static Optional<?> availableInventory(LivingEntity actor) {
        var cap = (LazyOptional<?>)call("CuriosApi",null,"getCuriosInventory",new Class<?>[]{LivingEntity.class},actor);
        return cap.resolve();
    }

    private static Object inventory(LivingEntity actor) {
        return availableInventory(actor).orElseThrow(() -> new AssertionError("No Curios capability on " + actor));
    }

    private static IItemHandlerModifiable slots(LivingEntity actor, String id) {
        var handler = (Optional<?>)call(INVENTORY,inventory(actor),"getStacksHandler",new Class<?>[]{String.class},id);
        return (IItemHandlerModifiable)call("type.inventory.ICurioStacksHandler",
                handler.orElseThrow(() -> new AssertionError("Missing actual slot " + id)),"getStacks",new Class<?>[0]);
    }

    private static void equip(Site s, String slot, ItemStack stack) {
        var handler = slots(s.miner(),slot);
        s.h().assertTrue(handler.getSlots()>0 && (stack.isEmpty() || handler.isItemValid(0,stack)),
                "Bad native Curios control " + stack + " in " + slot + " size=" + handler.getSlots());
        handler.setStackInSlot(0,stack);
        s.tick();
        s.h().assertTrue(ItemStack.matches(handler.getStackInSlot(0),stack),"Curios discarded " + stack);
    }

    /** Check both query forms used by Cataclysm, independently of the physical stack handler. */
    private static void query(GameTestHelper h, LivingEntity actor, String id, boolean present, String where) {
        var item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id));
        if (!present && !(actor instanceof ServerPlayer) && availableInventory(actor).isEmpty()) return;
        var inv = inventory(actor);
        var first = (Optional<?>)call(INVENTORY,inv,"findFirstCurio",new Class<?>[]{Item.class},item);
        Predicate<ItemStack> predicate = candidate -> candidate.is(item);
        var all = (List<?>)call(INVENTORY,inv,"findCurios",new Class<?>[]{Predicate.class},predicate);
        h.assertTrue(first.isPresent()==present && all.size()==(present ? 1 : 0),
                where + " " + id + " first=" + first + " all=" + all.size());
        if (present) {
            var result = (ItemStack)call("SlotResult",first.get(),"stack",new Class<?>[0]);
            h.assertTrue(result.is(item) && !ItemMechanicInspector.isSpecialSevered(result),
                    where + " query yielded invalid or severed " + result);
        }
    }

    private static ItemStack graft(Site s, ItemStack host, ItemStack sheet) {
        s.h().assertTrue(ConceptItemGrafting.graftTraitOntoItem(host,sheet),"Cannot graft to " + host);
        sheet.shrink(1);
        return ItemStack.of(host.save(new CompoundTag()));
    }

    private static ItemStack recover(Site s, ItemStack host, String id) {
        var result = ConceptItemGrafting.ungraftAt(host,0,"CurioQA");
        s.h().assertTrue(result.getCount()==1 && result.getItem() instanceof JsonTraitPaperItem
                && ConceptItemGrafting.ungraftAt(host,0,"CurioQA").isEmpty(),"Lost or duplicated " + id);
        s.wear(result,id,0,0);
        return ItemStack.of(result.save(new CompoundTag()));
    }

    private record Reach(double block, double entity) {
        static Reach of(LivingEntity wearer) {
            return new Reach(wearer.getAttributeValue(ForgeMod.BLOCK_REACH.get()),
                    wearer.getAttributeValue(ForgeMod.ENTITY_REACH.get()));
        }

        void verify(Site s, boolean active, String where) {
            var now = of(s.miner());
            var expected = active ? new Reach(block+1,entity+.25) : this;
            s.h().assertTrue(now.equals(expected),where + " expected " + expected + " got " + now);
            query(s.h(),s.miner(),CLAW,active,where);
        }
    }

    @GameTest(template="arena",batch="knife_curio",timeoutTicks=120)
    public static void clawMovesFromActualHandsSlotToAppleArmorAndAnotherCurio(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            var base = Reach.of(p);
            var donor = tool(CLAW,0);
            equip(s,"hands",donor);
            base.verify(s,true,"native claw");
            var paper = s.cut(donor);
            s.tick();
            base.verify(s,false,"cut in place");
            h.assertTrue(ItemMechanicInspector.isSpecialSevered(slots(p,"hands").getStackInSlot(0)),
                    "Removed the donor instead of disabling its power");
            var apple = graft(s,new ItemStack(Items.APPLE),paper);
            p.getInventory().setItem(13,apple);
            s.tick();
            base.verify(s,false,"bag");
            p.setItemInHand(OFF_HAND,p.getInventory().removeItemNoUpdate(13));
            s.tick();
            base.verify(s,true,"offhand");
            var hat = graft(s,new ItemStack(Items.CHAINMAIL_HELMET),recover(s,apple,CLAW));
            s.tick();
            base.verify(s,false,"offhand removed");
            p.setItemSlot(EquipmentSlot.HEAD,hat);
            s.tick();
            base.verify(s,true,"hat");
            var gloves = graft(s,tool("cataclysm:sticky_gloves",0),recover(s,hat,CLAW));
            equip(s,"hands",ItemStack.EMPTY);
            base.verify(s,false,"hat removed");
            equip(s,"hands",gloves);
            base.verify(s,true,"another Curios item");
            h.assertTrue(slots(p,"hands").getStackInSlot(0)==gloves && p.getOffhandItem()==apple
                    && p.getItemBySlot(EquipmentSlot.HEAD)==hat,"Physical equipment was replaced");
            recover(s,gloves,CLAW);
            s.tick();
            base.verify(s,false,"another Curios item extracted");
            AboveTheMemeMod.LOGGER.info("CURIO_CLAW_PASS native=hands cut=off apple=offhand hat=head gloves=hands reach=1/.25");
        });
    }

    @GameTest(template="arena",batch="knife_curio",timeoutTicks=120)
    public static void physicalLearnedHeldAndFloorClawsHaveOneEffectiveSource(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            var base = Reach.of(p);
            s.paste(s.cut(tool(CLAW,0)));
            s.learn(s.cut(tool(CLAW,0)));
            var stick = graft(s,new ItemStack(Items.STICK),s.cut(tool(CLAW,0)));
            p.setItemInHand(MAIN_HAND,stick);
            s.tick();
            base.verify(s,true,"three loans");
            var original = tool(CLAW,0);
            equip(s,"hands",original);
            for (int i=0; i<4; ++i) {
                s.tick();
                base.verify(s,true,"real plus three loans " + i);
            }
            recover(s,stick,CLAW);
            s.wear(s.unlearn(CLAW),CLAW,0,0);
            s.wear(s.take(CLAW),CLAW,0,0);
            s.tick();
            base.verify(s,true,"only actual claw remains");
            h.assertTrue(slots(p,"hands").getStackInSlot(0)==original,"Removed real item with virtual source");
            equip(s,"hands",ItemStack.EMPTY);
            base.verify(s,false,"all removed");
            AboveTheMemeMod.LOGGER.info("CURIO_PRIORITY_PASS original=1 threeLoans=1 ticks=stable final=0");
        });
    }

    private static void footing(Site s, double base, boolean active, String where) {
        var p = s.miner();
        var step = p.getAttributeValue(ForgeMod.STEP_HEIGHT_ADDITION.get());
        boolean snow = PowderSnowBlock.canEntityWalkOnPowderSnow(p);
        s.h().assertTrue(step==base+(active ? .5 : 0) && snow==active,
                where + " added step=" + (step-base) + " snow=" + snow);
        query(s.h(),p,FEET,active,where);
    }

    @GameTest(template="arena",batch="knife_curio",timeoutTicks=120)
    public static void bootsGrantStepHeightAndPowderSnowWalkingOnlyOnSupportOrBoat(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            var base = p.getAttributeValue(ForgeMod.STEP_HEIGHT_ADDITION.get());
            var donor = tool(FEET,0);
            equip(s,"feet",donor);
            footing(s,base,true,"native feet");
            var sheet = s.cut(donor);
            s.tick();
            footing(s,base,false,"severed feet");
            equip(s,"feet",ItemStack.EMPTY);
            s.paste(sheet);
            s.stand(s.floor());
            footing(s,base,true,"support block");
            s.stand(s.floor().west(2));
            footing(s,base,false,"walked away");
            s.stand(s.floor());
            footing(s,base,true,"back on support");
            var recovered = s.take(FEET);
            s.tick();
            footing(s,base,false,"cut under player");
            var boat = EntityType.BOAT.create(s.level());
            boat.moveTo(p.getX(),p.getY(),p.getZ());
            h.assertTrue(s.level().addFreshEntity(boat),"No boat for Curios test");
            var owner = s.owner();
            try {
                owner.setShiftKeyDown(true);
                owner.setItemInHand(MAIN_HAND,recovered);
                var install = new PlayerInteractEvent.EntityInteract(owner,MAIN_HAND,boat);
                MinecraftForge.EVENT_BUS.post(install);
                h.assertTrue(install.isCanceled() && recovered.isEmpty(),"Boat rejected boots");
                s.tick();
                footing(s,base,false,"nearby boat");
                h.assertTrue(p.startRiding(boat,true),"Cannot board boat");
                s.tick();
                footing(s,base,true,"boat passenger");
                p.stopRiding();
                s.stand(s.floor().west(2));
                footing(s,base,false,"after dismount");
                h.assertTrue(p.startRiding(boat,true),"Cannot reboard boat");
                s.tick();
                footing(s,base,true,"aboard again");
                owner.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(owner,MAIN_HAND,boat));
                s.wear(owner.getInventory().removeItemNoUpdate(1),FEET,0,0);
                s.tick();
                footing(s,base,false,"cut from boat");
                AboveTheMemeMod.LOGGER.info("CURIO_BOOTS_PASS step=.5 powderSnow=true platform=on/off boat=on/off cut=off");
            } finally {
                p.stopRiding();
                owner.stopRiding();
                boat.discard();
            }
        });
    }

    private record Defense(double armor, double toughness) {
        static Defense of(LivingEntity owner) {
            return new Defense(owner.getAttributeValue(Attributes.ARMOR),
                    owner.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
        }

        void verify(GameTestHelper h, LivingEntity owner, boolean active, String where) {
            var expected = active ? new Defense(armor+1,toughness+1) : this;
            var now = of(owner);
            h.assertTrue(now.equals(expected),where + " expected " + expected + " got " + now);
            query(h,owner,SKULL,active,where);
        }
    }

    private static void stun(Site s, boolean equipped, String where) {
        var p = s.miner();
        var source = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(SKULL));
        var stun = ForgeRegistries.MOB_EFFECTS.getValue(ResourceLocation.tryParse("cataclysm:stun"));
        var cooldown = p.getCooldowns();
        s.h().assertTrue(stun!=null && !p.hasEffect(stun) && !cooldown.isOnCooldown(source),
                "Bad initial stun state " + where);
        p.addEffect(new MobEffectInstance(stun,30));
        s.h().assertTrue(p.hasEffect(stun)!=equipped && cooldown.isOnCooldown(source)==equipped,
                "Stun and cooldown did not follow the skull at " + where);
        if (equipped) {
            p.addEffect(new MobEffectInstance(stun,30));
            s.h().assertTrue(p.hasEffect(stun),"Second stun should bypass an active cooldown at " + where);
            for (int i=0; i<899; ++i) cooldown.tick();
            s.h().assertTrue(cooldown.isOnCooldown(source),"Cooldown shorter than 900 ticks");
            cooldown.tick();
            s.h().assertTrue(!cooldown.isOnCooldown(source),"Cooldown longer than 900 ticks");
        }
        p.removeEffect(stun);
    }

    @GameTest(template="arena",batch="knife_curio",timeoutTicks=120)
    public static void skullPreservesTheOriginalStunVetoCooldownAndArmor(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            equip(s,"waist",tool(BELT,0));
            var base = Defense.of(p);
            var donor = tool(SKULL,0);
            equip(s,"talisman",donor);
            base.verify(h,p,true,"actual skull");
            stun(s,true,"native");
            var sheet = s.cut(donor);
            s.tick();
            base.verify(h,p,false,"severed skull");
            stun(s,false,"severed");
            equip(s,"talisman",ItemStack.EMPTY);
            equip(s,"waist",ItemStack.EMPTY);
            s.learn(sheet);
            base.verify(h,p,true,"learned skull without belt");
            stun(s,true,"learned");
            s.wear(s.unlearn(SKULL),SKULL,0,0);
            s.tick();
            base.verify(h,p,false,"removed from player");
            stun(s,false,"removed");
            AboveTheMemeMod.LOGGER.info("CURIO_STUN_PASS native=match armor=1 toughness=1 cooldown=900 second=stunned cut=off");
        });
    }

    @GameTest(template="arena",batch="knife_curio",timeoutTicks=120)
    public static void beltCreatesRealSlotsAndReturnsTheirContentsExactlyOnce(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            int initial = slots(p,"talisman").getSlots();
            var belt = tool(BELT,0);
            equip(s,"waist",belt);
            h.assertTrue(slots(p,"talisman").getSlots()==initial+2,"Native belt gave wrong slot count");
            var sheet = s.cut(belt);
            s.tick();
            h.assertTrue(slots(p,"talisman").getSlots()==initial,"Cut belt still expands slot count");
            equip(s,"waist",ItemStack.EMPTY);
            var host = graft(s,new ItemStack(Items.BOOK),sheet);
            p.setItemInHand(MAIN_HAND,host);
            for (int i=0; i<4; ++i) {
                s.tick();
                h.assertTrue(slots(p,"talisman").getSlots()==initial+2,"Borrowed belt slots missing or accumulated");
            }
            var base = Defense.of(p);
            var skull = tool(SKULL,0);
            skull.getOrCreateTag().putString("origin","extra-slot");
            slots(p,"talisman").setStackInSlot(initial+1,skull.copy());
            s.tick();
            base.verify(h,p,true,"real skull in borrowed slot");
            recover(s,host,BELT);
            // Curios queues invalid stacks for delivery at the beginning of the next inventory tick.
            for (int i=0; i<4; ++i) s.tick();
            h.assertTrue(slots(p,"talisman").getSlots()==initial && p.getInventory().countItem(skull.getItem())==1
                    && p.getInventory().items.stream().anyMatch(stack -> ItemStack.matches(stack,skull)),
                    "Lost or duplicated extra-slot item after shrinking " + p.getInventory().items);
            base.verify(h,p,false,"returned skull must be inactive");
            AboveTheMemeMod.LOGGER.info("CURIO_BELT_PASS extra=2 stable=true withdrawn=2 contents=returned_once armor=reset");
        });
    }

    private static Cow cow(Site s) {
        var cow = EntityType.COW.create(s.level());
        cow.setNoAi(true);
        cow.setNoGravity(true);
        cow.moveTo(s.miner().getX()+1.5,s.miner().getY(),s.miner().getZ());
        s.h().assertTrue(s.level().addFreshEntity(cow),"Could not create Curios test animal");
        return cow;
    }

    @GameTest(template="arena",batch="knife_curio",timeoutTicks=120)
    public static void cowWithoutNativeSlotsCanWearAndReturnSkullPower(GameTestHelper h) {
        arena(h,s -> {
            var cow = cow(s);
            try {
                var base = Defense.of(cow);
                boolean initial = availableInventory(cow).isPresent();
                var sheet = s.cut(tool(SKULL,0));
                h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(s.level(),cow,sheet)!=null,
                        "Cow rejected skull paper");
                sheet.shrink(1);
                for (int i=0; i<4; ++i) {
                    ++cow.tickCount;
                    cow.tick();
                    base.verify(h,cow,true,"cow tick " + i);
                }
                ConceptKnifeDispatcher.severBorrowedTrait(s.level(),s.owner(),cow,"skill:item_power:"+SKULL);
                s.wear(s.recovered(),SKULL,0,0);
                ++cow.tickCount;
                cow.tick();
                base.verify(h,cow,false,"returned cow power");
                h.assertTrue(availableInventory(cow).isPresent()==initial,"Cow retained an artificial slot provider");
                AboveTheMemeMod.LOGGER.info("CURIO_MOB_PASS cow=armor+1/toughness+1 equipment=none recovered=1");
            } finally {
                cow.discard();
            }
        });
    }

    private static ItemStack bonuses(Site s, Cow target, boolean active, String where) {
        var p = s.miner();
        var inv = inventory(p);
        var fortune = (int)call(INVENTORY,inv,"getFortuneLevel",new Class<?>[]{LootContext.class},(Object)null);
        var looting = (int)call(INVENTORY,inv,"getLootingLevel",
                new Class<?>[]{DamageSource.class,LivingEntity.class,int.class},p.damageSources().playerAttack(p),target,0);
        var bySlot = (List<?>)call(INVENTORY,inv,"findCurios",new Class<?>[]{String[].class},(Object)new String[]{"hands"});
        s.h().assertTrue(fortune==(active ? 2 : 0) && looting==(active ? 3 : 0) && bySlot.size()==(active ? 1 : 0),
                where + " fortune=" + fortune + " looting=" + looting + " results=" + bySlot.size());
        if (active) {
            var ctx = call("SlotResult",bySlot.get(0),"slotContext",new Class<?>[0]);
            var index = (int)call("SlotContext",ctx,"index",new Class<?>[0]);
            var found = (Optional<?>)call(INVENTORY,inv,"findCurio",new Class<?>[]{String.class,int.class},"hands",index);
            s.h().assertTrue(found.isPresent(),"Could not resolve " + where + " by its slot and index " + index);
            var stack = (ItemStack)call("SlotResult",found.get(),"stack",new Class<?>[0]);
            s.h().assertTrue(stack==call("SlotResult",bySlot.get(0),"stack",new Class<?>[0])
                    && stack.getEnchantmentLevel(Enchantments.BLOCK_FORTUNE)==2
                    && stack.getEnchantmentLevel(Enchantments.MOB_LOOTING)==3,"Index returned wrong stack in " + where);
            return stack;
        }
        return ItemStack.EMPTY;
    }

    @GameTest(template="arena",batch="knife_curio_mod",timeoutTicks=120)
    public static void curioBonusQueriesUseTheSavedEnchantmentsAndOriginalSlot(GameTestHelper h) {
        arena(h,s -> {
            var claw = tool(CLAW,0);
            claw.enchant(Enchantments.BLOCK_FORTUNE,2);
            claw.enchant(Enchantments.MOB_LOOTING,3);
            var target = cow(s);
            try {
                equip(s,"hands",claw);
                bonuses(s,target,true,"physical claw");
                var sheet = s.cut(claw);
                s.tick();
                bonuses(s,target,false,"disabled claw");
                s.learn(sheet);
                var projected = bonuses(s,target,true,"virtual claw");
                projected.getOrCreateTag().putInt("curio_charges",29);
                s.tick();
                h.assertTrue(slots(s.miner(),"hands").getStackInSlot(0)==claw
                                && !claw.getOrCreateTag().contains("curio_charges"),
                        "Virtual slot mutation changed the physical claw");
                var state = s.wear(s.unlearn(CLAW),CLAW,0,0);
                h.assertTrue(state.getInt("curio_charges")==29,"Query mutation lost when recovering paper");
                s.tick();
                bonuses(s,target,false,"recovered claw");
                AboveTheMemeMod.LOGGER.info("CURIO_BONUS_PASS fortune=2 looting=3 slot=hands index=roundtrip charges=29 cut=off");
            } finally {
                target.discard();
            }
        });
    }

    private static long branding(Site s, Cow target, MobEffect brand) {
        // Use the same real damage path with the same victim RNG sequence each time.
        // Comparing the whole hit pattern catches a doubled 15% roll as well as a missing one.
        var p = s.miner();
        long marks = 0;
        for (int i=0; i<48; ++i) {
            target.removeEffect(brand);
            target.invulnerableTime = 0;
            target.setHealth(target.getMaxHealth());
            target.setDeltaMovement(Vec3.ZERO);
            target.getRandom().setSeed(i*100003L+73);
            s.h().assertTrue(target.hurt(p.damageSources().playerAttack(p),1),"Control hit failed " + i);
            var mark = target.getEffect(brand);
            if (mark==null) continue;
            s.h().assertTrue(mark.getDuration()==60 && mark.getAmplifier()==0,"Wrong brand dose " + mark);
            marks |= 1L << i;
        }
        target.removeEffect(brand);
        return marks;
    }

    @GameTest(template="arena",batch="knife_curio_mod",timeoutTicks=120)
    public static void blazingGripsKeepTheirExactDamageEventRollAndDoNotDoubleProc(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            var target = cow(s);
            try {
                var brand = ForgeRegistries.MOB_EFFECTS.getValue(ResourceLocation.tryParse("cataclysm:blazing_brand"));
                var donor = tool(GRIPS,0);
                equip(s,"hands",donor);
                long nativeHits = branding(s,target,brand);
                h.assertTrue(nativeHits!=0 && Long.bitCount(nativeHits)<48,"Missing native brand control");
                var sheet = s.cut(donor);
                s.tick();
                query(h,p,GRIPS,false,"severed grips");
                h.assertTrue(branding(s,target,brand)==0,"Severed grips still branded targets");
                var book = graft(s,new ItemStack(Items.BOOK),sheet);
                p.setItemInHand(MAIN_HAND,book);
                s.tick();
                query(h,p,GRIPS,true,"book");
                h.assertTrue(branding(s,target,brand)==nativeHits,"Book changed brand rolls");
                s.paste(s.cut(tool(GRIPS,0)));
                s.tick();
                query(h,p,GRIPS,true,"book and floor");
                h.assertTrue(branding(s,target,brand)==nativeHits,"Duplicate source changed brand rolls");
                recover(s,book,GRIPS);
                s.tick();
                h.assertTrue(branding(s,target,brand)==nativeHits,"Floor changed brand rolls");
                s.stand(s.floor().west(2));
                h.assertTrue(branding(s,target,brand)==0,"Residual fire brand away from floor");
                s.wear(s.take(GRIPS),GRIPS,0,0);
                AboveTheMemeMod.LOGGER.info("CURIO_GRIPS_PASS branded={}/48 dose=60 book=floor=native combined=once cut=off",
                        Long.bitCount(nativeHits));
            } finally {
                target.discard();
            }
        });
    }

    private static void shovel(Site s, boolean active, String where) {
        var p = s.miner();
        // The original effect is infinite and the mod doesn't remove it on unequip.
        // Remove the prior dose ourselves and check whether this tick refreshes it.
        p.removeEffect(MobEffects.MOVEMENT_SPEED);
        p.removeEffect(MobEffects.DIG_SPEED);
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,50));
        p.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN,50));
        s.tick();
        for (var effect : List.of(MobEffects.MOVEMENT_SPEED,MobEffects.DIG_SPEED)) {
            var got = p.getEffect(effect);
            s.h().assertTrue(active ? got!=null && got.getDuration()==-1 && got.getAmplifier()==2 : got==null,
                    where + " wrong Curios tick effect " + got);
        }
        s.h().assertTrue(p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)!=active && p.hasEffect(MobEffects.DIG_SLOWDOWN)!=active,
                where + " wrong negative effect cleanup");
        query(s.h(),p,SHOVEL,active,where);
    }

    @GameTest(template="arena",batch="knife_curio_mod",timeoutTicks=120)
    public static void crystalShovelKeepsItsCurioTickDistinctFromTheHotbarBuff(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            var donor = tool(SHOVEL,0);
            equip(s,"back",donor);
            shovel(s,true,"original back");
            var sheet = s.cut(donor);
            shovel(s,false,"disabled back");
            equip(s,"back",ItemStack.EMPTY);
            var carrot = graft(s,new ItemStack(Items.CARROT),sheet);
            p.setItemInHand(MAIN_HAND,carrot);
            shovel(s,true,"held carrot");
            shovel(s,true,"refreshed carrot");
            var learned = recover(s,carrot,SHOVEL);
            shovel(s,false,"extracted carrot");
            s.learn(learned);
            shovel(s,true,"learned");
            var floor = s.unlearn(SHOVEL);
            shovel(s,false,"unlearned");
            s.paste(floor);
            shovel(s,true,"platform");
            s.stand(s.floor().west(2));
            shovel(s,false,"walked away");
            s.wear(s.take(SHOVEL),SHOVEL,0,0);
            AboveTheMemeMod.LOGGER.info("CURIO_SHOVEL_PASS speed=III haste=III infinite=true cleanse=2 hand=self=floor cut=off");
        });
    }

    private static Site secondUser(Site s) {
        return new Site(s.h(),s.level(),s.floor(),s.target(),s.miner(),s.owner());
    }

    private static ItemStack shovelView(Site s, int wear, int charges) {
        var item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(SHOVEL));
        var result = (Optional<?>)call(INVENTORY,inventory(s.miner()),"findFirstCurio",new Class<?>[]{Item.class},item);
        s.h().assertTrue(result.isPresent(),"Missing shovel for " + s.miner().getUUID());
        var stack = (ItemStack)call("SlotResult",result.get(),"stack",new Class<?>[0]);
        s.h().assertTrue(stack.is(item) && stack.isDamageableItem() && stack.getDamageValue()==wear
                        && stack.getOrCreateTag().getInt("curio_charges")==charges,
                "Shovel expected damage=" + wear + " charges=" + charges + " got " + stack.getTag());
        return stack;
    }

    @GameTest(template="arena",batch="knife_curio_mod",timeoutTicks=120)
    public static void twoWearersSharePlatformWearWithoutChangingARealOrReplacementShovel(GameTestHelper h) {
        arena(h,s -> {
            var other = secondUser(s);
            var actual = tool(SHOVEL,7);
            actual.getOrCreateTag().putInt("curio_charges",90);
            equip(other,"back",actual);
            s.paste(s.cut(tool(SHOVEL,13)));
            s.stand(s.floor());
            other.stand(s.floor());
            var first = shovelView(s,13,0);
            first.hurtAndBreak(1,s.miner(),ignored -> h.fail("Fresh platform shovel broke"));
            first.getOrCreateTag().putInt("curio_charges",41);
            s.tick();
            other.tick();
            h.assertTrue(shovelView(other,7,90)==actual,"Borrowed shovel replaced another wearer's real one");
            equip(other,"back",ItemStack.EMPTY);
            var next = shovelView(other,14,41);
            next.hurtAndBreak(1,other.miner(),ignored -> h.fail("Second wear broke the shovel"));
            next.getOrCreateTag().putInt("curio_charges",42);
            other.tick();
            s.tick();
            var old = shovelView(s,15,42);
            var returned = s.take(SHOVEL);
            h.assertTrue(s.wear(returned,SHOVEL,13,15).getInt("curio_charges")==42,
                    "Second wearer's changes lost on recovery");

            // Simulate a delayed event which kept a reference from before the replacement.
            s.paste(s.cut(tool(SHOVEL,19)));
            old.setDamageValue(88);
            old.getOrCreateTag().putInt("curio_charges",99);
            other.tick();
            s.tick();
            h.assertTrue(shovelView(s,19,0)!=old && shovelView(other,19,0)!=next,
                    "Reattached stale view to replacement source");
            var state = s.wear(s.take(SHOVEL),SHOVEL,19,19);
            h.assertTrue(!state.contains("curio_charges") && actual.getDamageValue()==7
                            && actual.getOrCreateTag().getInt("curio_charges")==90
                            && s.wear(returned,SHOVEL,13,15).getInt("curio_charges")==42,
                    "Stale event modified replacement, actual or returned shovel");
            s.tick();
            other.tick();
            query(h,s.miner(),SHOVEL,false,"first player after extraction");
            query(h,other.miner(),SHOVEL,false,"second player after extraction");
            AboveTheMemeMod.LOGGER.info("CURIO_SHARED_PASS wear=13->14->15 charges=41->42 physical=7/90 replacement=19/0");
        });
    }

    @GameTest(template="arena",batch="knife_curio_mod",timeoutTicks=120)
    public static void lastPointOfDurabilityRemovesBothWearersAndCannotBeRecovered(GameTestHelper h) {
        arena(h,s -> {
            var other = secondUser(s);
            int used = tool(SHOVEL,0).getMaxDamage()-1;
            h.assertTrue(used>0,"No durability on crystal shovel");
            s.paste(s.cut(tool(SHOVEL,used)));
            var entry = s.row(SHOVEL);
            s.stand(s.floor());
            other.stand(s.floor());
            shovelView(other,used,0);
            var last = shovelView(s,used,0);
            int[] breaks = {0};
            last.hurtAndBreak(1,s.miner(),ignored -> ++breaks[0]);
            h.assertTrue(breaks[0]==1 && last.isEmpty(),"Original one-point wear did not break the stack");
            s.tick();
            other.tick();
            shovel(s,false,"first wearer after break");
            shovel(other,false,"other wearer after break");
            h.assertTrue(!BlockMechanicManager.severBlockTrait(s.level(),s.floor(),entry.traitBit(),entry.keyId(),s.owner())
                            && s.owner().getInventory().isEmpty(),
                    "Spent platform source was recoverable");
            AboveTheMemeMod.LOGGER.info("CURIO_BREAK_PASS crystalShovel={} wear=last break=1 both=off recoverable=0",used+1);
        });
    }

    public static final class ImpactCounter {
        final Cow target;
        int hits;
        ImpactCounter(Cow target) { this.target = target; }

        @SubscribeEvent
        public void onImpact(LivingAttackEvent event) {
            if (event.getEntity()==target) ++hits;
        }
    }

    private static void flightTick(ServerPlayer p) {
        // FakePlayer.tick is empty. Drive the actual player tick, including Curios and Forge flight.
        ++p.tickCount;
        p.doTick();
    }

    private static void impact(Site s, boolean expected, String where) {
        var animal = cow(s);
        var monitor = new ImpactCounter(animal);
        MinecraftForge.EVENT_BUS.register(monitor);
        try {
            float health = animal.getHealth();
            flightTick(s.miner());
            s.h().assertTrue(s.miner().isFallFlying() && monitor.hits==(expected ? 1 : 0)
                    && (animal.getHealth()<health)==expected,where + " flight attacks=" + monitor.hits
                    + " health=" + animal.getHealth() + " flying=" + s.miner().isFallFlying());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(monitor);
            animal.discard();
        }
    }

    @GameTest(template="arena",batch="knife_curio_mod",timeoutTicks=120)
    public static void infinityFlightUsesExactlyOneAttackWithCuriosAndForgePresent(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            var wings = tool(WINGS,0);
            equip(s,"back",wings);
            p.moveTo(p.getX(),p.getY()+24,p.getZ(),0,0);
            p.setOnGround(false);
            p.setDeltaMovement(0,-.2,0);
            // Without Caelus the actual back slot only adds its callback to an existing glide.
            p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.ELYTRA));
            h.assertTrue(p.tryToStartFallFlying(),"No native glide");
            flightTick(p);
            impact(s,true,"physical back during vanilla glide");
            var sheet = s.cut(wings);
            impact(s,false,"severed back during vanilla glide");
            equip(s,"back",ItemStack.EMPTY);
            p.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);
            flightTick(p);
            h.assertTrue(!p.isFallFlying(),"Control glide did not end");
            s.learn(sheet);
            h.assertTrue(p.tryToStartFallFlying(),"Could not launch learned wings");
            flightTick(p);
            impact(s,true,"learned wings after warm-up");
            impact(s,true,"learned wings subsequent tick");
            s.wear(s.unlearn(WINGS),WINGS,0,0);
            flightTick(p);
            h.assertTrue(!p.isFallFlying() && !p.tryToStartFallFlying(),"Phantom wings after removal");
            AboveTheMemeMod.LOGGER.info("CURIO_INFINITY_PASS back=1 severed=0 learned=1 subsequent=1 withdrawn=off");
        });
    }
}

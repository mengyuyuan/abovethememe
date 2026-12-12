package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_ID;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** Measure original Ice and Fire / Spore callbacks and the resulting effect, charge and wear.
 * No test-only items or direct calls to the mod's proxy implementations. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifePassiveCarrierGameTest {
    private static final String HEART = "iceandfire:hydra_heart";
    private static final String BLINDFOLD = "iceandfire:blindfold";
    private static final String EYE = "iceandfire:cyclops_eye";
    private static final String AXE = "spore:armads";

    private record Dose(int ticks, int amplifier, boolean ambient, boolean visible, boolean icon) {}

    private static Dose dose(GameTestHelper h, LivingEntity who, MobEffect effect, String stage) {
        var value = who.getEffect(effect);
        h.assertTrue(value != null, stage + " did not deliver " + effect.getDescriptionId());
        var result = new Dose(value.getDuration(),value.getAmplifier(),value.isAmbient(),value.isVisible(),value.showIcon());
        // A real status can outlive the carrier. Remove it before probing for a fresh callback.
        who.removeEffect(effect);
        return result;
    }

    private static void move(LivingEntity actor, BlockPos floor) {
        actor.moveTo(floor.getX()+.5,floor.getY()+1,floor.getZ()+.5,0,0);
        actor.setOnGround(true);
    }

    private static ServerPlayer player(GameTestHelper h, BlockPos floor) {
        var actor = FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"PassiveQA"));
        actor.setGameMode(GameType.SURVIVAL);
        actor.getAbilities().instabuild = false;
        actor.getAbilities().mayBuild = true;
        move(actor,floor);
        return actor;
    }

    private static void tick(LivingEntity actor) {
        ++actor.tickCount;
        MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(actor));
    }

    private static void inventory(ServerPlayer actor) {
        ++actor.tickCount;
        actor.getInventory().tick();
    }

    private static ItemStack source(String id) {
        var stack = new ItemStack(ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id)));
        stack.getOrCreateTag().putInt("passive_marker",471);
        return stack;
    }

    private static ItemStack paper(GameTestHelper h, ItemStack stack, String id) {
        String key = "item_power:" + id;
        var row = ItemMechanicInspector.collectItemEntries(stack).stream()
                .filter(e -> !e.severed() && key.equals(e.keyId())).findFirst().orElseThrow();
        var result = ItemMechanicInspector.severItemTrait(stack,row.kind(),row.traitBit(),row.keyId());
        h.assertTrue(ItemMechanicInspector.isSpecialSevered(stack) && result.getItem() instanceof JsonTraitPaperItem
                && id.equals(result.getOrCreateTag().getString(TAG_SOURCE_ITEM_ID))
                && ItemMechanicInspector.severItemTrait(stack,row.kind(),row.traitBit(),key).isEmpty(),
                "Original was not cut exactly once " + id);
        return result;
    }

    private static ItemStack ungraft(GameTestHelper h, ItemStack host) {
        var sheet = ItemMechanicInspector.severItemTrait(host,OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,0,"ungraft:0");
        h.assertTrue(sheet.getItem() instanceof JsonTraitPaperItem && ConceptItemGrafting.getGraftedTraitsTag(host).isEmpty(),
                "Equipped passive was lost or duplicated during removal");
        return sheet;
    }

    private static void learn(GameTestHelper h, LivingEntity actor, ItemStack sheet) {
        h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(h.getLevel(),actor,sheet) != null,
                "Could not learn passive " + sheet.getTag());
        sheet.shrink(1);
    }

    private static ItemStack take(GameTestHelper h, ServerPlayer collector, LivingEntity actor, String id) {
        h.assertTrue(collector.getInventory().isEmpty(),"Receiver not empty");
        for (int i=0; i<2; ++i)
            ConceptKnifeDispatcher.severBorrowedTrait(h.getLevel(),collector,actor,"skill:item_power:" + id);
        var result = collector.getInventory().removeItemNoUpdate(0);
        h.assertTrue(result.getCount()==1 && collector.getInventory().isEmpty()
                && id.equals(result.getOrCreateTag().getString(TAG_SOURCE_ITEM_ID)),"Failed to recover " + id + " once");
        return result;
    }

    private static void install(GameTestHelper h, ServerPlayer actor, BlockPos floor, ItemStack sheet) {
        h.getLevel().setBlockAndUpdate(floor,Blocks.OAK_PLANKS.defaultBlockState());
        actor.setShiftKeyDown(true);
        actor.setItemInHand(MAIN_HAND,sheet);
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(floor.above()),Direction.UP,floor,false);
        h.assertTrue(sheet.getItem().useOn(new UseOnContext(actor,MAIN_HAND,hit)).consumesAction()
                && sheet.isEmpty(),"Passive paper not installed on block");
        actor.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        actor.setShiftKeyDown(false);
    }

    private static ItemStack detach(GameTestHelper h, ServerPlayer actor, BlockPos floor) {
        var level = h.getLevel();
        var row = collectBlockEntries(level,floor).stream()
                .filter(e -> !e.severed() && e.traitBit()==BLOCK_RECOVER_ABILITY).findFirst().orElseThrow();
        h.assertTrue(actor.getInventory().isEmpty() && severBlockTrait(level,floor,row.traitBit(),row.keyId(),actor)
                && !severBlockTrait(level,floor,row.traitBit(),row.keyId(),actor),"Block recovery did not commit exactly once");
        var result = actor.getInventory().removeItemNoUpdate(0);
        h.assertTrue(result.getCount()==1 && actor.getInventory().isEmpty() && result.getItem() instanceof JsonTraitPaperItem,
                "Expected exactly one passive on recovery");
        return ItemStack.of(result.save(new CompoundTag()));
    }

    @GameTest(template="arena",batch="knife_passive_carrier")
    public static void hydraHeartKeepsHotbarAndHealthThresholds(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(5,3,5));
        var control = player(h,pos);
        var user = player(h,pos);
        var original = source(HEART);
        var donor = source(HEART);
        var item = new ItemStack(Items.STICK);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(item,paper(h,donor,HEART)),"Heart refused on stick");
        control.getInventory().setItem(7,original);
        user.getInventory().setItem(7,donor);
        user.setHealth(3);
        inventory(user);
        h.assertTrue(!user.hasEffect(MobEffects.REGENERATION),"Heart's passive survived severing");
        user.getInventory().setItem(7,ItemStack.EMPTY);
        user.getInventory().setItem(11,item);
        inventory(user);
        h.assertTrue(!user.hasEffect(MobEffects.REGENERATION),"Heart triggered outside its native hotbar range");
        user.getInventory().setItem(11,ItemStack.EMPTY);
        user.getInventory().setItem(7,item);
        for (int i=0;i<4;i++) {
            float fraction = (7-2*i)/8f;
            control.setHealth(control.getMaxHealth()*fraction);
            user.setHealth(user.getMaxHealth()*fraction);
            inventory(control);
            inventory(user);
            var expected = dose(h,control,MobEffects.REGENERATION,"native heart");
            var actual = dose(h,user,MobEffects.REGENERATION,"stick heart");
            h.assertTrue(expected.ticks==900 && expected.amplifier==i && expected.equals(actual),
                    "Health scaling or visibility changed " + expected + " / " + actual);
        }
        var recovered = ungraft(h,item);
        inventory(user);
        h.assertTrue(!user.hasEffect(MobEffects.REGENERATION) && user.getInventory().getItem(7)==item,
                "Item still grants regeneration or was replaced");
        learn(h,user,recovered);
        user.setHealth(user.getMaxHealth());
        tick(user);
        h.assertTrue(!user.hasEffect(MobEffects.REGENERATION),"A healthy player received unconditional regeneration");
        user.setHealth(user.getMaxHealth()/8);
        tick(user);
        var learned = dose(h,user,MobEffects.REGENERATION,"learned heart");
        h.assertTrue(learned.ticks==900 && learned.amplifier==3,"Learned heart does not scale");
        var back = take(h,player(h,pos),user,HEART);
        tick(user);
        h.assertTrue(!user.hasEffect(MobEffects.REGENERATION)
                && back.getOrCreateTag().getCompound(TAG_SOURCE_ITEM_NBT).getInt("passive_marker")==471,
                "Recovered heart lost data or continues to heal");
        AboveTheMemeMod.LOGGER.info("PASSIVE_HEART_PASS slot11=off slot7=0/1/2/3 duration=900 learned={} cut=off",learned);
        h.succeed();
    }

    @GameTest(template="arena",batch="knife_passive_carrier")
    public static void blindfoldTransfersFromArmorToBoatPassenger(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(5,3,5));
        var owner = player(h,pos.west());
        var rider = player(h,pos);
        var original = source(BLINDFOLD);
        rider.setItemSlot(EquipmentSlot.HEAD,original);
        inventory(rider);
        var expected = dose(h,rider,MobEffects.BLINDNESS,"blindfold");
        var sheet = paper(h,original,BLINDFOLD);
        inventory(rider);
        h.assertTrue(!rider.hasEffect(MobEffects.BLINDNESS),"Cut blindfold still runs Forge armor tick");
        var cap = new ItemStack(Items.LEATHER_HELMET);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(cap,sheet),"Armor passive rejected");
        rider.setItemSlot(EquipmentSlot.HEAD,cap);
        inventory(rider);
        h.assertTrue(expected.ticks==50 && expected.equals(dose(h,rider,MobEffects.BLINDNESS,"cap"))
                && rider.getItemBySlot(EquipmentSlot.HEAD)==cap,"Wrong armor callback");
        var boat = EntityType.BOAT.create(h.getLevel());
        boat.moveTo(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5);
        h.assertTrue(h.getLevel().addFreshEntity(boat),"Could not add test boat");
        try {
            var transferable = ungraft(h,cap);
            owner.setShiftKeyDown(true);
            owner.setItemInHand(MAIN_HAND,transferable);
            var action = new PlayerInteractEvent.EntityInteract(owner,MAIN_HAND,boat);
            MinecraftForge.EVENT_BUS.post(action);
            h.assertTrue(action.isCanceled() && transferable.isEmpty(),"Boat refused transferred armor tick");
            inventory(rider);
            tick(rider);
            h.assertTrue(!rider.hasEffect(MobEffects.BLINDNESS) && rider.startRiding(boat,true),"Nearby player became blind");
            var sentinel = cap.copy();
            tick(rider);
            h.assertTrue(expected.equals(dose(h,rider,MobEffects.BLINDNESS,"boat")) && rider.getItemBySlot(EquipmentSlot.HEAD)==cap
                    && ItemStack.matches(cap,sentinel),"Boat changed real armor or effect");
            rider.stopRiding();
            tick(rider);
            h.assertTrue(!rider.hasEffect(MobEffects.BLINDNESS),"Former passenger still receives the callback");
            owner.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(owner,MAIN_HAND,boat));
            h.assertTrue(owner.getInventory().getItem(1).getOrCreateTag().getString(TAG_SOURCE_ITEM_ID).equals(BLINDFOLD),
                    "Boat did not return the original armor power");
            h.assertTrue(rider.startRiding(boat,true),"Could not remount");
            tick(rider);
            h.assertTrue(!rider.hasEffect(MobEffects.BLINDNESS),"Empty boat repeated the old callback");
        } finally {
            rider.stopRiding();
            boat.discard();
        }
        AboveTheMemeMod.LOGGER.info("PASSIVE_ARMOR_PASS native={} cap=match mounted=match dismounted=off cut=off",expected);
        h.succeed();
    }

    @GameTest(template="arena",batch="knife_passive_carrier")
    public static void sporeAxeObservesMobLifeAndSixtiethTick(GameTestHelper h) {
        var floor = h.absolutePos(new BlockPos(6,3,5));
        var owner = player(h,floor.west());
        var cow = h.spawnWithNoFreeWill(EntityType.COW,6,4,5);
        var axe = source(AXE);
        cow.setItemInHand(MAIN_HAND,axe);
        cow.setHealth(cow.getMaxHealth()/2);
        cow.tickCount = 60;
        axe.inventoryTick(h.getLevel(),cow,0,true);
        var expected = dose(h,cow,MobEffects.MOVEMENT_SPEED,"native Armads");
        h.assertTrue(expected.ticks==60 && expected.amplifier==0,"Unexpected Armads configuration");
        var sheet = paper(h,axe,AXE);
        axe.inventoryTick(h.getLevel(),cow,0,true);
        h.assertTrue(!cow.hasEffect(MobEffects.MOVEMENT_SPEED),"Axe retained its passive after extraction");
        var actual = new ItemStack(Items.CARROT);
        cow.setItemInHand(MAIN_HAND,actual);
        learn(h,cow,sheet);
        cow.tickCount = 118;
        tick(cow);
        h.assertTrue(!cow.hasEffect(MobEffects.MOVEMENT_SPEED),"Armads triggered on tick 119");
        tick(cow);
        h.assertTrue(expected.equals(dose(h,cow,MobEffects.MOVEMENT_SPEED,"learned Armads"))
                && cow.getMainHandItem()==actual,"Passive replaced the real main hand");
        cow.setHealth(cow.getMaxHealth());
        cow.tickCount = 179;
        tick(cow);
        h.assertTrue(!cow.hasEffect(MobEffects.MOVEMENT_SPEED),"Armads ignored the health threshold");
        cow.setHealth(cow.getMaxHealth()/2);
        var back = take(h,owner,cow,AXE);
        cow.tickCount = 239;
        tick(cow);
        h.assertTrue(!cow.hasEffect(MobEffects.MOVEMENT_SPEED),"Learned Armads remained after recovery");
        try {
            install(h,owner,floor,back);
            move(cow,floor);
            cow.tickCount = 299;
            tick(cow);
            h.assertTrue(expected.equals(dose(h,cow,MobEffects.MOVEMENT_SPEED,"Armads platform"))
                    && cow.getMainHandItem()==actual,"Platform changed native Armads behavior");
            move(cow,floor.east(2));
            cow.tickCount = 359;
            tick(cow);
            h.assertTrue(!cow.hasEffect(MobEffects.MOVEMENT_SPEED),"Mob kept the ground passive after leaving");
            var recovered = detach(h,owner,floor);
            h.assertTrue(AXE.equals(recovered.getOrCreateTag().getString(TAG_SOURCE_ITEM_ID)),"Lost Armads id");
        } finally {
            clearBlockMask(h.getLevel(),floor);
            h.getLevel().removeBlock(floor,false);
            cow.discard();
        }
        AboveTheMemeMod.LOGGER.info("PASSIVE_ARMADS_PASS native={} tick119=off tick120=on healthy=off floor=on departed=off",expected);
        h.succeed();
    }

    private static ItemStack eye(int ticks) {
        var eye = source(EYE);
        eye.setDamageValue(7);
        eye.getOrCreateTag().putInt("HurtingTicks",ticks);
        return eye;
    }

    private static CompoundTag eyeState(GameTestHelper h, ItemStack sheet) {
        var data = sheet.getOrCreateTag().getCompound(TAG_SOURCE_ITEM_NBT);
        h.assertTrue(EYE.equals(sheet.getOrCreateTag().getString(TAG_SOURCE_ITEM_ID))
                && data.getInt("passive_marker")==471 && data.contains("HurtingTicks"),"Eye state missing " + data);
        return data;
    }

    @GameTest(template="arena",batch="knife_passive_carrier",timeoutTicks=90)
    public static void cyclopsEyeReadsOffHandAndSpendsItsOwnDurability(GameTestHelper h) {
        CarrierArena.whenTracking(h,()-> {
            var floor = h.absolutePos(new BlockPos(5,3,5));
            var owner = player(h,floor);
            var enemy = h.spawnWithNoFreeWill(EntityType.HUSK,6,4,5);
            var original = eye(120);
            var control = original.copy();
            owner.setItemInHand(OFF_HAND,control);
            inventory(owner);
            var expected = dose(h,enemy,MobEffects.WEAKNESS,"native eye");
            h.assertTrue(expected.ticks==10 && expected.amplifier==1 && control.getDamageValue()==8
                    && control.getOrCreateTag().getInt("HurtingTicks")==0,"Eye did not consume its 121st tick");
            var host = new ItemStack(Items.IRON_PICKAXE);
            host.setDamageValue(19);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(host,paper(h,original,EYE)),"Pickaxe rejected eye");
            owner.setItemInHand(OFF_HAND,ItemStack.EMPTY);
            owner.getInventory().setItem(13,host);
            inventory(owner);
            h.assertTrue(!enemy.hasEffect(MobEffects.WEAKNESS),"An unheld eye ran its held-only callback");
            owner.getInventory().setItem(13,ItemStack.EMPTY);
            var main = new ItemStack(Items.BOOK);
            owner.setItemInHand(MAIN_HAND,main);
            owner.setItemInHand(OFF_HAND,host);
            inventory(owner);
            h.assertTrue(expected.equals(dose(h,enemy,MobEffects.WEAKNESS,"offhand eye"))
                    && owner.getMainHandItem()==main && owner.getOffhandItem()==host && host.getDamageValue()==19,
                    "Original hand identity was lost or real pickaxe paid the proxy's cost");
            var state = eyeState(h,ungraft(h,host));
            h.assertTrue(state.getInt("Damage")==control.getDamageValue() && state.getInt("HurtingTicks")==0,
                    "Eye wear or running count diverged from native control " + state);
            inventory(owner);
            h.assertTrue(!enemy.hasEffect(MobEffects.WEAKNESS),"Ghost eye after item recovery");
            enemy.discard();
            AboveTheMemeMod.LOGGER.info("PASSIVE_EYE_PASS native={} offhand=match damage={} host=19 count=0",expected,state.getInt("Damage"));
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="knife_passive_carrier",timeoutTicks=90)
    public static void learnedAndBorrowedCopiesDispatchOneEyeTick(GameTestHelper h) {
        CarrierArena.whenTracking(h,()-> {
            var floor = h.absolutePos(new BlockPos(5,3,5));
            var owner = player(h,floor.west());
            var visitor = player(h,floor);
            var enemy = h.spawnWithNoFreeWill(EntityType.HUSK,6,4,5);
            var held = new ItemStack(Items.STICK);
            visitor.setItemInHand(MAIN_HAND,held);
            try {
                install(h,owner,floor,paper(h,eye(20),EYE));
                learn(h,visitor,paper(h,eye(40),EYE));
                tick(visitor);
                var overlap = dose(h,enemy,MobEffects.WEAKNESS,"overlapping eyes");
                var fromVisitor = eyeState(h,take(h,owner,visitor,EYE));
                tick(visitor);
                h.assertTrue(overlap.equals(dose(h,enemy,MobEffects.WEAKNESS,"borrowed eye only")),
                        "Platform stopped when personal copy was removed");
                var fromFloor = eyeState(h,detach(h,owner,floor));
                int personalTicks = fromVisitor.getInt("HurtingTicks")-40;
                int floorTicks = fromFloor.getInt("HurtingTicks")-20;
                h.assertTrue(personalTicks>=0 && personalTicks<=1 && floorTicks>=1 && personalTicks+floorTicks==2
                        && fromVisitor.getInt("Damage")==7 && fromFloor.getInt("Damage")==7,
                        "Two visits charged an incorrect number of callback ticks " + fromVisitor + " / " + fromFloor);
                tick(visitor);
                h.assertTrue(!enemy.hasEffect(MobEffects.WEAKNESS) && visitor.getMainHandItem()==held && !held.hasTag(),
                        "Recovered ground power remained active or mutated the hand");
                AboveTheMemeMod.LOGGER.info("PASSIVE_OVERLAP_PASS learned={} floor={} total=2 removed=off",personalTicks,floorTicks);
            } finally {
                clearBlockMask(h.getLevel(),floor);
                h.getLevel().removeBlock(floor,false);
                enemy.discard();
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="knife_passive_carrier",timeoutTicks=90)
    public static void lastChargeOnPlatformIsPaidByTheSourceOnly(GameTestHelper h) {
        CarrierArena.whenTracking(h,()-> {
            var floor = h.absolutePos(new BlockPos(4,3,4));
            var owner = player(h,floor.west());
            var visitor = player(h,floor);
            var enemy = h.spawnWithNoFreeWill(EntityType.HUSK,6,4,5);
            var donor = eye(120);
            donor.setDamageValue(donor.getMaxDamage()-1);
            var control = donor.copy();
            visitor.setItemInHand(MAIN_HAND,control);
            inventory(visitor);
            var expected = dose(h,enemy,MobEffects.WEAKNESS,"native last eye charge");
            h.assertTrue(control.isEmpty(),"Final native callback did not break the eye");
            var held = new ItemStack(Items.IRON_SHOVEL);
            held.setDamageValue(23);
            var backup = held.copy();
            visitor.setItemInHand(MAIN_HAND,held);
            try {
                install(h,owner,floor,paper(h,donor,EYE));
                var row = collectBlockEntries(h.getLevel(),floor).stream()
                        .filter(e -> e.traitBit()==BLOCK_RECOVER_ABILITY).findFirst().orElseThrow();
                tick(visitor);
                h.assertTrue(expected.equals(dose(h,enemy,MobEffects.WEAKNESS,"last borrowed eye charge")),
                        "Final borrowed callback was skipped");
                tick(visitor);
                h.assertTrue(!enemy.hasEffect(MobEffects.WEAKNESS) && visitor.getMainHandItem()==held && ItemStack.matches(held,backup)
                                && !hasGraftFlag(h.getLevel(),floor,GRAFT_ABILITY)
                                && !severBlockTrait(h.getLevel(),floor,row.traitBit(),row.keyId(),owner)
                                && owner.getInventory().isEmpty(),
                        "Broken source was duplicated, retained or charged to the wrong item");
                AboveTheMemeMod.LOGGER.info("PASSIVE_LAST_PASS charge=1 released=1 stalePaper=0 shovelDamage={}",held.getDamageValue());
            } finally {
                clearBlockMask(h.getLevel(),floor);
                h.getLevel().removeBlock(floor,false);
                enemy.discard();
            }
            h.succeed();
        });
    }
}

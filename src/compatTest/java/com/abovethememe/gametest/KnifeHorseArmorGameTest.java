package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.MountArmor;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeableHorseArmorItem;
import net.minecraft.world.item.HorseArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.SoundType;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_ID;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeHorseArmorGameTest {
    private static final int ARMOR=401;
    private static final int COLOR=0x35c8a1;

    // Invoke the actual protected gallop and drop routines deterministically. Neither
    // the test horses nor their passenger are added to the world's natural spawn cycle.
    private static final class TestHorse extends Horse {
        TestHorse(Site s) {
            super(EntityType.HORSE,s.level());
            moveTo(s.target().getX()+.5,s.target().getY(),s.target().getZ()+.5,0,0);
            setTamed(true);
            setOwnerUUID(s.miner().getUUID());
            setNoAi(true);
            setNoGravity(true);
        }
        void gallop() { super.playGallopSound(SoundType.STONE); }
        ItemStack drop(GameTestHelper h) {
            var loot=new ArrayList<ItemEntity>();
            var previous=captureDrops(loot);
            try { super.dropEquipment(); }
            finally { captureDrops(previous); }
            h.assertTrue(loot.size()==1,"Unexpected horse drops " + loot);
            return loot.get(0).getItem();
        }
    }

    private static String id(Item item) {
        return ForgeRegistries.ITEMS.getKey(item).toString();
    }

    private static ItemStack graft(Site s,ItemStack donor,Item carrier) {
        var host=new ItemStack(carrier);
        var paper=s.cut(donor,MountArmor.KEY+id(donor.getItem()));
        s.h().assertTrue(ConceptItemGrafting.graftTraitOntoItem(host,paper)
                        && MountArmor.effective(host).is(donor.getItem()),"Failed to transfer " + donor);
        return ItemStack.of(host.serializeNBT());
    }

    private static ItemStack recover(Site s,ItemStack host,Item expected) {
        var result=s.cut(host,"ungraft:0");
        s.h().assertTrue(!MountArmor.has(host) && !ConceptItemGrafting.hasAnyGraft(host)
                && id(expected).equals(result.getOrCreateTag().getString(TAG_SOURCE_ITEM_ID)),"Incorrect returned armor " + result);
        return result;
    }

    @GameTest(template="arena",batch="knife_mount",timeoutTicks=140)
    public static void dyedArmorSurvivesFeedingSaveSwapAndDrop(GameTestHelper h) {
        arena(h,s -> {
            var horse=new TestHorse(s);
            var leather=new ItemStack(Items.LEATHER_HORSE_ARMOR);
            var armor=(DyeableHorseArmorItem)leather.getItem();
            armor.setColor(leather,COLOR);
            var apple=graft(s,leather,Items.APPLE);
            h.assertTrue(!horse.isArmor(leather) && !horse.getSlot(ARMOR).set(leather)
                    && horse.isFood(new ItemStack(Items.APPLE)) && !horse.isFood(apple),"Apple or donor has the wrong role");
            var actor=s.miner();
            actor.setItemInHand(MAIN_HAND,apple);
            horse.setHealth(horse.getMaxHealth()-5);
            float before=horse.getHealth();
            h.assertTrue(horse.interact(actor,MAIN_HAND).consumesAction() && actor.getMainHandItem().isEmpty()
                    && horse.getArmor().is(Items.APPLE) && horse.getHealth()==before,"Horse ate the armor or failed to equip");
            var loaded=new TestHorse(s);
            loaded.load(horse.saveWithoutId(new CompoundTag()));
            var slot=loaded.getSlot(ARMOR);
            var physical=slot.get();
            var view=MountArmor.effective(physical);
            h.assertTrue(physical.is(Items.APPLE) && loaded.getArmor()==physical && view.is(armor)
                            && armor.getColor(view)==COLOR && loaded.getArmorValue()==armor.getProtection(),
                    "Horse armor lost after loading " + physical.serializeNBT());
            var replacement=graft(s,new ItemStack(Items.DIAMOND_HORSE_ARMOR),Items.IRON_HORSE_ARMOR);
            h.assertTrue(slot.set(replacement) && loaded.getArmor().is(Items.IRON_HORSE_ARMOR)
                    && loaded.getArmorValue()==((HorseArmorItem)Items.DIAMOND_HORSE_ARMOR).getProtection(),
                    "Native armor took priority over borrowed armor");
            var saved=recover(s,physical,armor);
            h.assertTrue(saved.getOrCreateTag().getCompound(TAG_SOURCE_ITEM_NBT).getCompound("display").getInt("color")==COLOR
                    && horse.isFood(physical),"Dyed armor or normal apple not recovered");
            var dropped=loaded.drop(h);
            h.assertTrue(dropped.is(Items.IRON_HORSE_ARMOR) && dropped.getCount()==1
                    && MountArmor.effective(dropped).is(Items.DIAMOND_HORSE_ARMOR),"Dropped a proxy");
            recover(s,dropped,Items.DIAMOND_HORSE_ARMOR);
            h.assertTrue(MountArmor.effective(dropped).is(Items.IRON_HORSE_ARMOR),"Host's original armor not restored");
            AboveTheMemeMod.LOGGER.info("MOUNT_HORSE_DYE_PASS host=apple color=35c8a1 fed=false saved=true swapped=diamond_on_iron drops=1");
        });
    }

    public static final class Watch {
        private final Horse horse;
        private int adds,removes;
        private boolean visible;
        Watch(Horse horse) { this.horse=horse; }

        @SubscribeEvent
        public void observe(LivingEquipmentChangeEvent event) {
            if (event.getEntity()!=horse || event.getSlot()!=EquipmentSlot.CHEST) return;
            if (event.getTo().is(Items.GOLDEN_HORSE_ARMOR)) {
                adds++;
                visible=horse.getArmor()==event.getTo() && horse.getSlot(ARMOR).get().is(Items.BOOK);
                event.getTo().getOrCreateTag().putInt("horse_event",71);
            }
            if (event.getFrom().is(Items.GOLDEN_HORSE_ARMOR) && event.getTo().isEmpty()) removes++;
        }
    }

    @GameTest(template="arena",batch="knife_mount",timeoutTicks=140)
    public static void equipmentEventsObserveSourceAndPersistChanges(GameTestHelper h) {
        arena(h,s -> {
            var horse=new TestHorse(s);
            var host=graft(s,new ItemStack(Items.GOLDEN_HORSE_ARMOR),Items.BOOK);
            var listener=new Watch(horse);
            MinecraftForge.EVENT_BUS.register(listener);
            try {
                h.assertTrue(horse.getSlot(ARMOR).set(host),"Rejected book");
                horse.tick();
                horse.tick();
                h.assertTrue(horse.getArmor()==host && listener.visible && listener.adds==1
                        && !host.getOrCreateTag().contains("horse_event"),"Wrong equipment event view");
                h.assertTrue(horse.getSlot(ARMOR).set(ItemStack.EMPTY),"Failed to remove book");
                horse.tick();
                h.assertTrue(listener.removes==1 && horse.getArmorValue()==0,"Failed to remove armor");
                var paper=recover(s,host,Items.GOLDEN_HORSE_ARMOR);
                h.assertTrue(paper.getOrCreateTag().getCompound(TAG_SOURCE_ITEM_NBT).getInt("horse_event")==71,"Event change lost");
                AboveTheMemeMod.LOGGER.info("MOUNT_HORSE_EVENT_PASS host=book source=gold equip=1 unequip=1 event_data=71");
            } finally { MinecraftForge.EVENT_BUS.unregister(listener); }
        });
    }

    private record Trace(double armor,double toughness,int regen,double y,double movement,double swim) {}

    private static Trace gallop(Site s,ItemStack stack) {
        var horse=new TestHorse(s);
        var slot=horse.getSlot(ARMOR);
        double baseMove=horse.getAttributeValue(Attributes.MOVEMENT_SPEED);
        double baseSwim=horse.getAttributeValue(ForgeMod.SWIM_SPEED.get());
        s.h().assertTrue(slot.set(stack),"Horse rejected " + stack);
        horse.tick();
        double armor=horse.getAttributeValue(Attributes.ARMOR);
        double toughness=horse.getAttributeValue(Attributes.ARMOR_TOUGHNESS);
        var passenger=EntityType.ARMOR_STAND.create(s.level());
        s.h().assertTrue(passenger!=null && passenger.startRiding(horse,true),"Could not seat rider");
        horse.setHealth(horse.getMaxHealth()-5);
        horse.horizontalCollision=true;
        horse.setDeltaMovement(0,0,0);
        horse.tickCount=20;
        horse.gallop();
        var regeneration=horse.getEffect(MobEffects.REGENERATION);
        var result=new Trace(armor,toughness,regeneration==null ? 0 : regeneration.getDuration(),horse.getDeltaMovement().y,
                horse.getAttributeValue(Attributes.MOVEMENT_SPEED)-baseMove,
                horse.getAttributeValue(ForgeMod.SWIM_SPEED.get())-baseSwim);
        passenger.stopRiding();
        s.h().assertTrue(horse.getArmor()==stack && slot.set(ItemStack.EMPTY),"Horse lost the physical item");
        horse.tick();
        s.h().assertTrue(horse.getArmorValue()==0 && horse.getAttributeValue(Attributes.ARMOR_TOUGHNESS)==0
                        && horse.getAttributeValue(Attributes.MOVEMENT_SPEED)==baseMove
                        && horse.getAttributeValue(ForgeMod.SWIM_SPEED.get())==baseSwim,
                "Attribute residue after removing " + stack);
        return result;
    }

    @GameTest(template="arena",batch="knife_mount",timeoutTicks=140)
    public static void sporeArmorMutationsUseNativeStats(GameTestHelper h) {
        if (!ModList.get().isLoaded("spore")) { h.succeed(); return; }
        arena(h,s -> {
            var item=ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse("spore:living_horse_armor"));
            h.assertTrue(item instanceof HorseArmorItem,"Missing living horse armor");
            // ForgeConfigs influence the base protection. Measure the original before modifying it.
            var baseline=gallop(s,new ItemStack(item));
            for (int mutation=1;mutation<=4;mutation++) {
                var donor=new ItemStack(item);
                var agent=donor.getOrCreateTagElement("agent");
                agent.putInt("mutation",mutation);
                agent.putDouble("mutant_protection",7);
                agent.putDouble("mutant_toughness",2);
                var control=gallop(s,donor.copy());
                var host=graft(s,donor,Items.DIAMOND_CHESTPLATE);
                var result=gallop(s,host);
                h.assertTrue(control.equals(result) && result.armor()!=baseline.armor()
                                && result.toughness()==(mutation==2 ? 3 : 2)
                                && (mutation!=1 || result.movement()<0)
                                && (mutation!=2 || result.movement()>0)
                                && (mutation!=3 || result.swim()==.25),
                        "Mutated armor mismatch " + mutation + " " + control + " vs " + result);
                var paper=recover(s,host,item);
                h.assertTrue(agent.equals(paper.getOrCreateTag().getCompound(TAG_SOURCE_ITEM_NBT).getCompound("agent")),
                        "Mutation lost on removal " + mutation);
                AboveTheMemeMod.LOGGER.info("MOUNT_HORSE_VARIANT_PASS mutation={} host=diamond_chestplate native={} grafted={}",
                        mutation,control,result);
            }
        });
    }

    @GameTest(template="arena",batch="knife_mount",timeoutTicks=140)
    public static void sporeArmorKeepsItsGallopAndDefense(GameTestHelper h) {
        if (!ModList.get().isLoaded("spore")) { h.succeed(); return; }
        arena(h,s -> {
            for (var type : new String[]{"flesh","living","plated"}) {
                String key="spore:"+type+"_horse_armor";
                var item=ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(key));
                h.assertTrue(item instanceof HorseArmorItem,"Missing " + key);
                var control=gallop(s,new ItemStack(item));
                var donor=new ItemStack(item);
                var host=graft(s,donor,Items.STICK);
                for (var slot:EquipmentSlot.values())
                    h.assertTrue(donor.getAttributeModifiers(slot).isEmpty(),"Cut source retained modifiers " + slot);
                var actual=gallop(s,host);
                h.assertTrue(control.equals(actual) && actual.armor()>0
                                && actual.regen()==(type.equals("plated") ? 0 : 200)
                                && actual.y()==(type.equals("flesh") ? 0 : .15),
                        key+" gallop mismatch " + control + " vs " + actual);
                var returned=recover(s,host,item);
                h.assertTrue(returned.getOrCreateTag().getCompound(TAG_SOURCE_ITEM_NBT).contains("agent"),
                        "Native attribute initialization was not persisted");
                AboveTheMemeMod.LOGGER.info("MOUNT_HORSE_SPORE_PASS id={} host=stick native={} grafted={}",key,control,actual);
            }
        });
    }
}

package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ItemCallbacks;
import com.abovethememe.core.conceptknife.WearableRules;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.registry.ModItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.extensions.IForgeItem;
import net.minecraftforge.event.entity.living.EnderManAngerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.tool;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeWearableGameTest {
    private static final String BOOTS = "minecraft:leather_boots";
    private static final String CAP = "minecraft:leather_helmet";
    private static final String GOLD = "minecraft:golden_chestplate";
    private static final String INFINITY = "avaritia:infinity_helmet";

    // Class literals test the descriptors without creating unregistered items.
    private static class Decoy extends Item {
        Decoy() { super(new Properties()); }
        public boolean canWalkOnPowderedSnow(ItemStack stack,Player who) { return true; }
        public boolean makesPiglinsNeutral(ItemStack stack) { return true; }
        public boolean isEnderMask(ItemStack stack,LivingEntity who,EnderMan mob) { return true; }
    }

    private interface SnowDefault extends IForgeItem {
        @Override default boolean canWalkOnPowderedSnow(ItemStack stack,LivingEntity who) { return true; }
    }
    private static class SnowChild extends Decoy implements SnowDefault {}

    @GameTest(template="arena",batch="knife_wearable")
    public static void distinguishRealHooksFromOverloadsAndCurios(GameTestHelper h) {
        h.assertTrue(ItemCallbacks.describeClass(Decoy.class).isEmpty(),"Overload mistaken for wearable rule");
        h.assertTrue("踏行细雪".equals(ItemCallbacks.describeClass(SnowChild.class)),"Inherited Forge default lost");
        h.assertTrue(!ItemCallbacks.snow(tool("cataclysm:sturdy_boots",0).getItem()),"Curios overload misclassified");
        h.assertTrue(!WearableRules.supports(Items.STICK) && !WearableRules.supports(Items.IRON_HELMET),
                "Generic carriers should have no personal rule");
        var helmet = tool(INFINITY,0);
        var text = WearableRules.describe(helmet);
        h.assertTrue(ItemCallbacks.enderMask(helmet.getItem()) && ItemCallbacks.piglins(helmet.getItem())
                && text.contains("防冻") && text.contains("猪灵中立") && text.contains("末影人面具"),
                "Infinity rules missing from inspection " + text);
        AboveTheMemeMod.LOGGER.info("WEARABLE_SIGNATURE_PASS inherited=true decoy=false curios=false infinity=3");
        h.succeed();
    }

    private static ItemStack graft(Site s,Item host,ItemStack sheet) {
        var carrier = new ItemStack(host);
        s.h().assertTrue(ConceptItemGrafting.graftTraitOntoItem(carrier,sheet),"Cannot graft to " + host);
        sheet.shrink(1);
        return ItemStack.of(carrier.save(new CompoundTag()));
    }

    private static ItemStack peel(Site s,ItemStack stack) {
        var sheet = ConceptItemGrafting.ungraftAt(stack,0,"WearableQA");
        s.h().assertTrue(sheet.getItem() instanceof JsonTraitPaperItem && sheet.getCount()==1
                && ConceptItemGrafting.ungraftAt(stack,0,"WearableQA").isEmpty(),"Lost or duplicated rule");
        return ItemStack.of(sheet.save(new CompoundTag()));
    }

    private static void cold(Site s,LivingEntity actor,boolean snow,boolean warm,String phase) {
        boolean walks = PowderSnowBlock.canEntityWalkOnPowderSnow(actor);
        boolean freezes = actor.canFreeze();
        s.h().assertTrue(walks==snow && freezes!=warm,phase+" snow="+walks+" canFreeze="+freezes);
    }

    @GameTest(template="arena",batch="knife_wearable",timeoutTicks=120)
    public static void snowAndWarmthFollowActualSourceAndNeverGloballyStripTags(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            cold(s,p,false,false,"baseline");
            var boots = tool(BOOTS,7);
            p.setItemSlot(EquipmentSlot.FEET,boots);
            cold(s,p,true,true,"physical boots");
            var sheet = s.cut(boots);
            cold(s,p,false,false,"cut while worn");
            h.assertTrue(!boots.canWalkOnPowderedSnow(p) && boots.is(ItemTags.FREEZE_IMMUNE_WEARABLES),
                    "Cut must disable stack rule and preserve tag membership");
            var apple = graft(s,Items.APPLE,sheet);
            p.getInventory().setItem(14,apple);
            s.tick();
            cold(s,p,false,false,"bag");
            p.setItemInHand(OFF_HAND,p.getInventory().removeItemNoUpdate(14));
            cold(s,p,true,true,"apple in offhand");
            h.assertTrue(p.getItemBySlot(EquipmentSlot.FEET)==boots && p.getOffhandItem()==apple,
                    "Borrowed equipment leaked to a physical slot");
            var hat = graft(s,Items.IRON_HELMET,peel(s,apple));
            cold(s,p,false,false,"apple peeled");
            p.setItemSlot(EquipmentSlot.HEAD,hat);
            cold(s,p,true,true,"boots on a helmet");
            s.learn(peel(s,hat));
            cold(s,p,true,true,"learned");
            s.wear(s.unlearn(BOOTS),BOOTS,7,7);
            cold(s,p,false,false,"unlearned");
            var cap = tool(CAP,4);
            p.setItemSlot(EquipmentSlot.HEAD,cap);
            cold(s,p,false,true,"leather cap only");
            s.learn(s.cut(cap));
            cold(s,p,false,true,"tag only learned");
            s.wear(s.unlearn(CAP),CAP,4,4);
            cold(s,p,false,false,"cap removed");
            AboveTheMemeMod.LOGGER.info("WEARABLE_COLD_PASS boots=snow+warmth cap=warmth apple=offhand hat=head body=on/off damage=7");
        });
    }

    @GameTest(template="arena",batch="knife_wearable",timeoutTicks=120)
    public static void piglinNeutralityFollowsSupportVehicleAndMob(GameTestHelper h) {
        arena(h,s -> {
            var player = s.miner();
            var original = tool(GOLD,3);
            player.setItemSlot(EquipmentSlot.CHEST,original);
            h.assertTrue(PiglinAi.isWearingGold(player),"Real gold armor control");
            var paper = s.cut(original);
            h.assertTrue(!PiglinAi.isWearingGold(player) && !original.makesPiglinsNeutral(player),"Cut gold still active");
            s.paste(paper);
            s.stand(s.floor());
            h.assertTrue(PiglinAi.isWearingGold(player) && !PiglinAi.isWearingGold(s.owner()),"Support leaked");
            s.stand(s.floor().west(2));
            h.assertTrue(!PiglinAi.isWearingGold(player),"Left support");
            var recovered = s.take(GOLD);
            var boat = EntityType.BOAT.create(s.level());
            boat.moveTo(player.getX(),player.getY(),player.getZ());
            h.assertTrue(s.level().addFreshEntity(boat),"No vehicle");
            var owner = s.owner();
            try {
                owner.setShiftKeyDown(true);
                owner.setItemInHand(MAIN_HAND,recovered);
                var event = new PlayerInteractEvent.EntityInteract(owner,MAIN_HAND,boat);
                MinecraftForge.EVENT_BUS.post(event);
                h.assertTrue(event.isCanceled() && recovered.isEmpty() && !PiglinAi.isWearingGold(player),"Vehicle graft");
                h.assertTrue(player.startRiding(boat,true) && PiglinAi.isWearingGold(player),"Passenger missing rule");
                player.stopRiding();
                h.assertTrue(!PiglinAi.isWearingGold(player),"Rule persisted after dismount");
                owner.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(owner,MAIN_HAND,boat));
                recovered = owner.getInventory().removeItemNoUpdate(1);
                s.wear(recovered,GOLD,3,3);
            } finally {
                owner.setShiftKeyDown(false);
                owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                player.stopRiding();
                boat.discard();
            }
            var cow = EntityType.COW.create(s.level());
            cow.moveTo(player.getX()+2,player.getY(),player.getZ());
            h.assertTrue(s.level().addFreshEntity(cow),"No mob");
            try {
                h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(s.level(),cow,recovered)!=null,"Mob graft");
                recovered.shrink(1);
                h.assertTrue(PiglinAi.isWearingGold(cow),"Mob loan missing");
                ConceptKnifeDispatcher.severBorrowedTrait(s.level(),owner,cow,"skill:item_power:"+GOLD);
                s.wear(s.recovered(),GOLD,3,3);
                h.assertTrue(!PiglinAi.isWearingGold(cow),"Mob kept rule");
                AboveTheMemeMod.LOGGER.info("WEARABLE_GOLD_PASS gold=disabled support=on/off passenger=on/off cow=on/off damage=3");
            } finally {
                cow.discard();
            }
        });
    }

    public static final class AngerCounter {
        private final Player player;
        int posts;
        AngerCounter(Player player) { this.player = player; }
        @SubscribeEvent public void onLook(EnderManAngerEvent event) {
            if (event.getPlayer()==player) posts++;
        }
    }

    private static boolean masked(Player player,EnderMan mob) {
        return ForgeHooks.shouldSuppressEnderManAnger(mob,player,player.getItemBySlot(EquipmentSlot.HEAD));
    }

    @GameTest(template="arena",batch="knife_wearable",timeoutTicks=120)
    public static void pumpkinAndModMasksFollowForgeBeforePostingAnger(GameTestHelper h) {
        arena(h,s -> {
            var player = s.miner();
            var enderman = EntityType.ENDERMAN.create(s.level());
            var counter = new AngerCounter(player);
            MinecraftForge.EVENT_BUS.register(counter);
            try {
                for (String id : new String[]{"minecraft:carved_pumpkin","witherstormmod:tainted_carved_pumpkin",
                        "legendary_monsters:annihilator_helmet"}) {
                    var original = tool(id,0);
                    player.setItemSlot(EquipmentSlot.HEAD,original);
                    int start = counter.posts;
                    h.assertTrue(masked(player,enderman) && counter.posts==start,"Native mask missing " + id);
                    var sheet = s.cut(original);
                    h.assertTrue(!original.isEnderMask(player,enderman) && !masked(player,enderman)
                            && counter.posts==start+1,"Cut mask still active " + id);
                    var host = graft(s,Items.STICK,sheet);
                    player.setItemInHand(MAIN_HAND,host);
                    h.assertTrue(masked(player,enderman) && counter.posts==start+1,
                            "Borrowed mask did not preserve Forge event order " + id);
                    h.assertTrue(player.getItemBySlot(EquipmentSlot.HEAD)==original && player.getMainHandItem()==host,
                            "Mask replaced actual gear");
                    s.wear(peel(s,host),id,0,0);
                    h.assertTrue(!masked(player,enderman) && counter.posts==start+2,"Anger event not restored " + id);
                }
                AboveTheMemeMod.LOGGER.info("WEARABLE_MASK_PASS vanilla=1 witherstorm=1 legendary=1 angerEvents={}",counter.posts);
            } finally {
                MinecraftForge.EVENT_BUS.unregister(counter);
                enderman.discard();
            }
        });
    }

    @GameTest(template="arena",batch="knife_wearable",timeoutTicks=120)
    public static void icarusArmorUsesMaterialAndPieceConditionsWhenBorrowed(GameTestHelper h) {
        String mod = "locusazzurro_icaruswings";
        if (!ModList.get().isLoaded(mod)) {
            AboveTheMemeMod.LOGGER.info("PACK_SKIP scenario=wearable_icarus missing={}",mod);
            h.succeed();
            return;
        }
        arena(h,s -> {
            var p = s.miner();
            var mob = EntityType.ENDERMAN.create(s.level());
            try {
                var wax = tool(mod+":beeswax_boots",1);
                p.setItemSlot(EquipmentSlot.FEET,wax);
                h.assertTrue(PiglinAi.isWearingGold(p),"Wax armor control");
                var stick = graft(s,Items.STICK,s.cut(wax));
                h.assertTrue(!PiglinAi.isWearingGold(p),"Cut wax still active");
                p.setItemInHand(OFF_HAND,stick);
                h.assertTrue(PiglinAi.isWearingGold(p),"Wax material check was lost");
                // Both pieces implement the same method. Only the helmet permits eye contact.
                for (String piece : new String[]{"synapse_chestplate","synapse_helmet"}) {
                    String id = mod+":"+piece;
                    var source = tool(id,2);
                    boolean expected = source.isEnderMask(p,mob);
                    h.assertTrue(ItemCallbacks.enderMask(source.getItem()) && expected==piece.endsWith("_helmet"),
                            "Unexpected native mask condition " + id);
                    var carrier = graft(s,Items.BOOK,s.cut(source));
                    p.setItemInHand(MAIN_HAND,carrier);
                    h.assertTrue(masked(p,mob)==expected && PiglinAi.isWearingGold(p),"Wrong rule for " + id);
                    s.wear(peel(s,carrier),id,2,2);
                    h.assertTrue(!masked(p,mob),"Recovered mask stayed active " + id);
                }
                s.wear(peel(s,stick),mod+":beeswax_boots",1,1);
                h.assertTrue(!PiglinAi.isWearingGold(p),"Recovered wax stayed active");
                AboveTheMemeMod.LOGGER.info("WEARABLE_ICARUS_PASS beeswax=neutral synapseHelmet=true chestplate=false");
            } finally {
                mob.discard();
            }
        });
    }

    @GameTest(template="arena",batch="knife_wearable",timeoutTicks=120)
    public static void infinityHelmetRetainsTwoForgeHooksAndItsDataPackTag(GameTestHelper h) {
        arena(h,s -> {
            var p = s.miner();
            var mob = EntityType.ENDERMAN.create(s.level());
            try {
                var source = tool(INFINITY,0);
                p.setItemSlot(EquipmentSlot.HEAD,source);
                h.assertTrue(PiglinAi.isWearingGold(p) && masked(p,mob) && !p.canFreeze(),"Infinity control failed");
                var sheet = s.cut(source);
                h.assertTrue(!PiglinAi.isWearingGold(p) && !masked(p,mob) && p.canFreeze(),"Cut infinity helmet leaked");
                var carrier = graft(s,Items.APPLE,sheet);
                p.setItemInHand(OFF_HAND,carrier);
                for (int i=0;i<3;i++) {
                    h.assertTrue(PiglinAi.isWearingGold(p) && masked(p,mob) && !p.canFreeze(),"Incomplete inheritance " + i);
                    h.assertTrue(!PowderSnowBlock.canEntityWalkOnPowderSnow(p),"Freeze immunity granted snow walking");
                }
                s.wear(peel(s,carrier),INFINITY,0,0);
                h.assertTrue(!PiglinAi.isWearingGold(p) && !masked(p,mob) && p.canFreeze(),"Unequipped infinity helmet leaked");
                AboveTheMemeMod.LOGGER.info("WEARABLE_INFINITY_PASS gold=true mask=true freezeImmune=true snow=false cut=off");
            } finally {
                mob.discard();
            }
        });
    }
}

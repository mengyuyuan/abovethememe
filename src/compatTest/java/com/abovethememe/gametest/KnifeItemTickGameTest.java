package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeItemTickGameTest {
    private static ItemStack source(String path) {
        return new ItemStack(ForgeRegistries.ITEMS.getValue(ResourceLocation.tryBuild("iceandfire",path)));
    }

    private static ItemStack cut(GameTestHelper h, ItemStack item) {
        var name = "item_power:" + ForgeRegistries.ITEMS.getKey(item.getItem());
        var entry = ItemMechanicInspector.collectItemEntries(item).stream()
                .filter(e -> e.keyId().equals(name)).findFirst().orElseThrow();
        var sheet = ItemMechanicInspector.severItemTrait(item,entry.kind(),entry.traitBit(),name);
        h.assertTrue(!sheet.isEmpty() && ItemMechanicInspector.isSpecialSevered(item),"Could not cut " + name);
        return sheet;
    }

    private static ServerPlayer actor(GameTestHelper h) {
        var user = FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"TickQA"));
        var at = h.absolutePos(new BlockPos(5,4,5));
        user.setGameMode(GameType.SURVIVAL);
        user.getAbilities().instabuild = false;
        user.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
        user.getInventory().selected = 5;
        return user;
    }

    @GameTest(template="arena",batch="knife_item_ticks")
    public static void blindfoldCannotEquipItselfOrStealOtherRightClickActions(GameTestHelper h) {
        var user = actor(h);
        var stick = new ItemStack(Items.STICK);
        var paper = cut(h,source("blindfold"));
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick,paper),"Failed to graft blindfold");
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        user.setItemInHand(hand,stick);
        var helmet = new ItemStack(Items.GOLDEN_HELMET);
        helmet.setDamageValue(17);
        for (var head : new ItemStack[]{ItemStack.EMPTY,helmet}) {
            user.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,head);
            var click = stick.use(h.getLevel(),user,hand);
            h.assertTrue(!click.getResult().consumesAction() && !user.isUsingItem()
                    && !ConceptItemGrafting.hasGraftedAirUse(stick) && stick.getUseDuration()==0
                    && user.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD)==head
                    && user.getMainHandItem()==stick && helmet.getDamageValue()==17
                    && ConceptItemGrafting.getGraftedTraitsTag(stick).size()==1,
                    "Implicit armor swap replaced a real slot or consumed a passive");
        }
        var spyglass = new ItemStack(Items.SPYGLASS);
        int duration = spyglass.getUseDuration();
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick,cut(h,spyglass)),
                "Could not combine a passive with a use callback");
        var action = stick.use(h.getLevel(),user,hand);
        h.assertTrue(action.getResult().consumesAction() && user.getUseItem()==stick
                && stick.getUseAnimation()==net.minecraft.world.item.UseAnim.SPYGLASS
                && user.getUseItemRemainingTicks()==duration && ConceptItemGrafting.hasActiveProxyUse(stick),
                "Passive hid the active spyglass callback");
        user.releaseUsingItem();
        var apple = new ItemStack(Items.APPLE);
        int bite = apple.getUseDuration();
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(apple,ConceptItemGrafting.ungraftAt(stick,0,"TickQA")),
                "Could not transfer passive to apple");
        user.setItemInHand(hand,apple);
        user.getFoodData().setFoodLevel(8);
        apple.use(h.getLevel(),user,hand);
        h.assertTrue(user.getUseItem()==apple && user.getUseItemRemainingTicks()==bite
                && apple.getUseAnimation()==net.minecraft.world.item.UseAnim.EAT
                && user.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD)==helmet
                && helmet.getDamageValue()==17 && !ConceptItemGrafting.hasActiveProxyUse(apple),
                "Passive intercepted the apple action or changed the real helmet");
        user.releaseUsingItem();
        AboveTheMemeMod.LOGGER.info("ITEM_TICK_USE_PASS swap=off stick=pass spyglass={} apple={} helmet=17",duration,bite);
        h.succeed();
    }

    private static void mobTick(net.minecraft.world.entity.LivingEntity wearer) {
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent(wearer));
    }

    @GameTest(template="arena",batch="knife_item_ticks",timeoutTicks=90)
    public static void mobHoldsProxyInOffhandAndRetainsBothOriginalStacks(GameTestHelper h) {
        CarrierArena.whenTracking(h,() -> {
            var user = h.spawnWithNoFreeWill(EntityType.COW,5,4,5);
            var foe = h.spawnWithNoFreeWill(EntityType.HUSK,6,4,5);
            try {
                var original = source("cyclops_eye");
                original.getOrCreateTag().putInt("HurtingTicks",8);
                var main = new ItemStack(Items.BOOK);
                var off = new ItemStack(Items.STICK);
                h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(off,cut(h,original)),"Could not attach eye");
                user.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,main);
                user.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,off);
                ++user.tickCount;
                mobTick(user);
                off.inventoryTick(h.getLevel(),user,40,false);
                var paper = ConceptItemGrafting.ungraftAt(off,0,"MobQA");
                h.assertTrue(paper.getOrCreateTag().getCompound(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT)
                        .getInt("HurtingTicks")==9 && foe.hasEffect(MobEffects.WEAKNESS)
                        && user.getMainHandItem()==main && user.getOffhandItem()==off,
                        "Did not resolve the mob's offhand exactly once");
                foe.removeEffect(MobEffects.WEAKNESS);
                ++user.tickCount;
                mobTick(user);
                h.assertTrue(!foe.hasEffect(MobEffects.WEAKNESS),"Offhand effect remained after removal");
                AboveTheMemeMod.LOGGER.info("ITEM_TICK_MOB_PASS offhand=1 timer=8->9 removed=off");
            } finally {
                foe.discard();
                user.discard();
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="knife_item_ticks",timeoutTicks=90)
    public static void physicalMobMeleeRunsOnceEvenWithSameLearnedSource(GameTestHelper h) {
        var user = h.spawnWithNoFreeWill(EntityType.ZOMBIE,5,4,5);
        var victim = h.spawnWithNoFreeWill(EntityType.COW,6,4,5);
        try {
            var host = new ItemStack(Items.CARROT);
            var first = source("hippocampus_slapper");
            first.setDamageValue(9);
            var second = source("hippocampus_slapper");
            second.setDamageValue(22);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(host,cut(h,first))
                    && JsonTraitPaperItem.applyPaperPermanentlyToEntity(h.getLevel(),user,cut(h,second))!=null,
                    "Could not grant both physical and learned sources");
            user.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,host);
            try (var events = new KnifeItemCombatCallbackGameTest.Sounds(h.getLevel())) {
                victim.setInvulnerable(true);
                user.doHurtTarget(victim);
                h.assertTrue(events.count==0 && !victim.hasEffect(MobEffects.CONFUSION),"Rejected damage triggered a proc");
                victim.setInvulnerable(false);
                user.doHurtTarget(victim);
                h.assertTrue(events.count==1 && user.getMainHandItem()==host
                        && victim.hasEffect(MobEffects.CONFUSION) && victim.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
                        "Expected a single contact on the real victim. Sound count " + events.count);
                var back = ConceptItemGrafting.ungraftAt(host,0,"MobQA");
                var collector = actor(h);
                com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.severBorrowedTrait(
                        h.getLevel(),collector,user,"skill:item_power:iceandfire:hippocampus_slapper");
                var learned = collector.getInventory().getItem(0);
                h.assertTrue(back.getOrCreateTag().getCompound(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT).getInt("Damage")==10
                        && learned.getOrCreateTag().getCompound(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT).getInt("Damage")==22,
                        "Wear did not stay with the firing source");
                AboveTheMemeMod.LOGGER.info("ITEM_HIT_MOB_PASS held=9->10 learned=22->22 sound=1 rejected=0");
            }
        } finally {
            user.discard();
            victim.discard();
        }
        h.succeed();
    }

    @GameTest(template="arena",batch="knife_item_ticks",timeoutTicks=90)
    public static void wornOutFirstSourceLeavesFollowingPaperOnSeveredHost(GameTestHelper h) {
        CarrierArena.whenTracking(h,() -> {
            var user = actor(h);
            var host = source("hydra_heart");
            var oldHeart = cut(h,host);
            var eye = source("cyclops_eye");
            eye.setDamageValue(eye.getMaxDamage()-1);
            eye.getOrCreateTag().putInt("HurtingTicks",120);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(host,cut(h,eye))
                    && ConceptItemGrafting.graftTraitOntoItem(host,cut(h,source("blindfold"))),"Could not layer passives");
            user.getInventory().setItem(5,host);
            var helmet = new ItemStack(Items.GOLDEN_HELMET);
            user.getInventory().setItem(39,helmet);
            user.setHealth(3);
            var enemy = h.spawnWithNoFreeWill(EntityType.HUSK,6,4,5);
            try {
                user.getInventory().tick();
                h.assertTrue(user.hasEffect(MobEffects.BLINDNESS) && !user.hasEffect(MobEffects.REGENERATION)
                        && enemy.hasEffect(MobEffects.WEAKNESS),"Next graft skipped or donated heart still firing");
                h.assertTrue(user.getMainHandItem()==host && user.getInventory().getItem(39)==helmet
                        && ConceptItemGrafting.getGraftedTraitsTag(host).size()==1,"Broken source replaced real gear");
                var paper = ConceptItemGrafting.ungraftAt(host,0,"TickQA");
                h.assertTrue("iceandfire:blindfold".equals(paper.getOrCreateTag().getString(JsonTraitPaperItem.TAG_SOURCE_ITEM_ID))
                        && ConceptItemGrafting.ungraftAt(host,0,"TickQA").isEmpty(),"Spent eye was recoverable");
                user.removeEffect(MobEffects.BLINDNESS);
                enemy.removeEffect(MobEffects.WEAKNESS);
                h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(host,oldHeart),"Could not return original passive");
                ++user.tickCount;
                user.getInventory().tick();
                h.assertTrue(user.hasEffect(MobEffects.REGENERATION) && !user.hasEffect(MobEffects.BLINDNESS)
                        && !enemy.hasEffect(MobEffects.WEAKNESS),"Returned passive or recovered effects leaked");
                AboveTheMemeMod.LOGGER.info("ITEM_TICK_CHAIN_PASS spent=1 next=blindness original=off returned=regeneration");
            } finally {
                enemy.discard();
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="knife_item_ticks",timeoutTicks=90)
    public static void inventoryAndVanillaEntryPointsShareOneTickAndPersistAfterReload(GameTestHelper h) {
        CarrierArena.whenTracking(h,() -> {
            var user = actor(h);
            var carrier = new ItemStack(Items.DIAMOND);
            var eye = source("cyclops_eye");
            eye.getOrCreateTag().putInt("HurtingTicks",13);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(carrier,cut(h,eye)),"Eye refused");
            user.getInventory().setItem(5,carrier);
            var enemy = h.spawnWithNoFreeWill(EntityType.HUSK,6,4,5);
            try {
                user.getInventory().tick();
                carrier.inventoryTick(h.getLevel(),user,5,true);
                user.getInventory().tick();
                var data = ConceptItemGrafting.getGraftedTraitsTag(carrier).getCompound(0)
                        .getCompound("paperTag").getCompound(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT);
                h.assertTrue(data.getInt("HurtingTicks")==14 && enemy.hasEffect(MobEffects.WEAKNESS),
                        "Expected exactly one increment, got " + data);
                var restored = ItemStack.of(carrier.save(new CompoundTag()));
                user.getInventory().setItem(5,restored);
                ++user.tickCount;
                user.getInventory().tick();
                var back = ConceptItemGrafting.ungraftAt(restored,0,"TickQA");
                h.assertTrue(back.getOrCreateTag().getCompound(JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT)
                        .getInt("HurtingTicks")==15,"Snapshot did not resume the source timer");
                AboveTheMemeMod.LOGGER.info("ITEM_TICK_COUNT_PASS start=13 inventory+vanilla+inventory=14 reload=15");
            } finally {
                enemy.discard();
            }
            h.succeed();
        });
    }
}

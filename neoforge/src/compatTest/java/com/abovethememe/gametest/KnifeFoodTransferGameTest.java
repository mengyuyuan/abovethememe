package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.*;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.abovethememe.port.PotionUtils;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeFoodTransferGameTest {
    private static ServerPlayer actor(GameTestHelper h) {
        var p = FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"FoodTransfer"));
        var pos = h.absolutePos(new BlockPos(4,3,4));
        p.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+1.5,0,0);
        p.getAbilities().mayBuild = true;
        p.getAbilities().instabuild = false;
        p.getFoodData().setFoodLevel(4);
        p.setHealth(8);
        return p;
    }

    private static ItemStack cut(ItemStack source,String key) {
        var row = ItemMechanicInspector.collectItemEntries(source).stream()
                .filter(entry -> entry.keyId().equals(key)).findFirst().orElseThrow();
        return ItemMechanicInspector.severItemTrait(source,OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                row.traitBit(),row.keyId());
    }

    private static ItemStack dose(MobEffect effect, float chance) {
        var paper = JsonTraitPaperItem.createEffectTraitPaper(net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect),0,81,"Transfer");
        StackData.getOrCreateTag(paper).putFloat(FoodEffectTransfer.CHANCE,chance);
        return paper;
    }

    @GameTest(template="arena",batch="knife_food_transfer")
    public static void twoNegativeDosesOnOneAppleOutOfThree(GameTestHelper h) {
        var maker = actor(h);
        var eater = actor(h);
        var apples = new ItemStack(Items.APPLE,3);
        maker.getInventory().setItem(11,apples);
        var poison = PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION), Potions.STRONG_POISON);
        var slow = PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION), Potions.SLOWNESS);
        var first = PotionUtils.getMobEffects(poison).get(0);
        var second = PotionUtils.getMobEffects(slow).get(0);
        var menu = maker.inventoryMenu;
        menu.setCarried(cut(poison,"potion:0:minecraft:poison"));
        menu.clicked(11,1,ClickType.PICKUP,maker);
        var single = maker.getInventory().getItem(0);
        h.assertTrue(menu.getCarried().isEmpty() && single.is(Items.APPLE) && single.getCount()==1
                && apples.getCount()==2 && !ConceptItemGrafting.hasAnyGraft(apples),"Did not isolate exactly one apple");
        menu.setCarried(cut(slow,"potion:0:minecraft:slowness"));
        menu.clicked(36,1,ClickType.PICKUP,maker);
        h.assertTrue(menu.getCarried().isEmpty() && ConceptItemGrafting.getGraftedTraitsTag(single).size()==2,
                "Second negative status did not attach to the same apple");
        maker.getInventory().removeItemNoUpdate(0);
        eater.setItemInHand(InteractionHand.MAIN_HAND,StackData.load(StackData.save(single, new CompoundTag())));
        var held = eater.getMainHandItem();
        held.use(h.getLevel(),eater,InteractionHand.MAIN_HAND);
        eater.releaseUsingItem();
        h.assertTrue(!eater.hasEffect(MobEffects.POISON) && !eater.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)
                && held.getCount()==1,"Interrupted bite consumed food or a status");
        var result = held.finishUsingItem(h.getLevel(),eater);
        var a = eater.getEffect(MobEffects.POISON);
        var b = eater.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        h.assertTrue(result.isEmpty() && eater.getFoodData().getFoodLevel()==8 && a!=null && b!=null
                && a.getDuration()==first.getDuration() && a.getAmplifier()==first.getAmplifier()
                && b.getDuration()==second.getDuration() && b.getAmplifier()==second.getAmplifier()
                && !maker.hasEffect(MobEffects.POISON) && !maker.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
                "Doses escaped to the maker or lost their native timing");
        AboveTheMemeMod.LOGGER.info("FOOD_DOUBLE_PASS poison={} slow={} plain={}",a.getDuration(),b.getDuration(),apples.getCount());
        h.succeed();
    }

    @GameTest(template="arena",batch="knife_food_transfer")
    public static void realPotionToFoodAndBack(GameTestHelper h) {
        var eater = actor(h);
        var source = PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION),Potions.STRONG_POISON);
        PotionUtils.setCustomEffects(source,List.of(new MobEffectInstance(MobEffects.WEAKNESS,241)));
        var before = PotionUtils.getMobEffects(source).get(0);
        var paper = cut(source,"potion:0:minecraft:poison");
        var left = PotionUtils.getMobEffects(source);
        h.assertTrue(left.size()==1 && left.get(0).getEffect()==MobEffects.WEAKNESS,"Uncut custom effect duplicated or removed");
        var apple = new ItemStack(Items.APPLE);
        eater.getInventory().setItem(11,apple);
        eater.inventoryMenu.setCarried(paper);
        eater.inventoryMenu.clicked(11,1,ClickType.PICKUP,eater);
        h.assertTrue(eater.inventoryMenu.getCarried().isEmpty() && ConceptItemGrafting.hasAnyGraft(apple),
                "Actual potion paper not accepted by apple");
        var back = cut(apple,"ungraft:0");
        h.assertTrue(!ConceptItemGrafting.hasAnyGraft(apple) && !back.isEmpty(),"Could not recover dose");
        var pie = new ItemStack(Items.PUMPKIN_PIE);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(pie,back),"Could not move original dose to pie");
        var saved = StackData.load(StackData.save(pie, new CompoundTag()));
        var result = saved.finishUsingItem(h.getLevel(),eater);
        var poison = eater.getEffect(MobEffects.POISON);
        h.assertTrue(result.isEmpty() && poison!=null && poison.getDuration()==before.getDuration()
                && poison.getAmplifier()==before.getAmplifier() && !eater.hasEffect(MobEffects.WEAKNESS)
                && eater.getFoodData().getFoodLevel()==12,"Original potion dose or native nutrition changed");
        AboveTheMemeMod.LOGGER.info("FOOD_TRANSFER splash -> apple -> pie ticks={} amp={} uncut=1",poison.getDuration(),poison.getAmplifier());
        h.succeed();
    }

    @GameTest(template="arena",batch="knife_food_transfer")
    public static void nativeMealCombinesNutritionAndDoseWithoutDuplicatingBowl(GameTestHelper h) {
        var eater = actor(h);
        var soup = new ItemStack(Items.MUSHROOM_STEW);
        var nativeEffects = new ListTag();
        var skipped = Port.saveEffect(new MobEffectInstance(MobEffects.WITHER,100), new CompoundTag());
        skipped.putFloat("prob",0f);
        nativeEffects.add(skipped);
        nativeEffects.add(Port.saveEffect(new MobEffectInstance(MobEffects.HEAL,1), new CompoundTag()));
        var nutrition = JsonTraitPaperItem.createItemFoodPaper(8,.4f,nativeEffects,"QA");
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(soup,nutrition)
                && ConceptItemGrafting.graftTraitOntoItem(soup,dose(MobEffects.POISON.value(),1f))
                && ConceptItemGrafting.graftTraitOntoItem(soup,dose(MobEffects.WEAKNESS.value(),0f)),"Meal refused");
        ItemStack bowl = soup.finishUsingItem(h.getLevel(),eater);
        h.assertTrue(bowl.is(Items.BOWL) && bowl.getCount()==1 && soup.isEmpty() && eater.getHealth()==12
                && !eater.hasEffect(MobEffects.WITHER) && !eater.hasEffect(MobEffects.WEAKNESS)
                && eater.hasEffect(MobEffects.POISON) && eater.getFoodData().getFoodLevel()==12
                && !ConceptItemGrafting.hasAnyGraft(bowl),"Layered meal lost its bowl, probability or dose");
        h.succeed();
    }

    @GameTest(template="arena",batch="knife_food_transfer")
    public static void chanceSurvivesRoundTripAndOnlySuccessfulBitesDeliverDoses(GameTestHelper h) {
        var p = actor(h);
        var level = h.getLevel();
        var food = new ItemStack(Items.ROTTEN_FLESH);
        float nativeChance = food.getFoodProperties(p).effects().get(0).probability();
        var hunger = cut(food,"food_effect:0");
        var stack = new ItemStack(Items.BREAD);
        h.assertTrue(nativeChance > 0 && nativeChance < 1 && FoodEffectTransfer.chance(StackData.getTag(hunger))==nativeChance
                && ConceptItemGrafting.graftTraitOntoItem(stack,hunger),"Source effect lost native chance");
        var back = cut(stack,"ungraft:0");
        h.assertTrue(FoodEffectTransfer.chance(StackData.getTag(back))==nativeChance
                && FoodEffectTransfer.chance(BlockSkillGrafts.sanitize(StackData.getTag(back)))==nativeChance,"Chance lost when removed");
        var pos = h.absolutePos(new BlockPos(4,3,4));
        level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        var ingredients = new ListTag();
        var skipped = Port.saveEffect(new MobEffectInstance(MobEffects.WITHER,100), new CompoundTag());
        skipped.putFloat("prob",0f);
        ingredients.add(skipped);
        var paper = JsonTraitPaperItem.createItemFoodPaper(2,.3f,ingredients,"QA");
        StackData.getOrCreateTag(paper).putInt("edibleBitesLeft",2);
        p.setItemInHand(InteractionHand.MAIN_HAND,paper);
        p.setShiftKeyDown(true);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        h.assertTrue(paper.useOn(new UseOnContext(p,InteractionHand.MAIN_HAND,hit)).consumesAction(),"Stone not edible");
        p.setShiftKeyDown(false);
        for (var effect : List.of(dose(MobEffects.POISON.value(),1f),dose(MobEffects.HEAL.value(),1f),dose(MobEffects.WEAKNESS.value(),0f))) {
            h.assertTrue(BlockSkillGrafts.install(level,p,pos,effect,true).consumesAction(),"Could not attach to stone");
        }
        for (int i=0;i<2;i++) {
            p.removeEffect(MobEffects.POISON);
            h.assertTrue(BlockMechanicManager.consumeGraftedEdibleBite(level,p,pos) && p.hasEffect(MobEffects.POISON)
                    && !p.hasEffect(MobEffects.WITHER) && !p.hasEffect(MobEffects.WEAKNESS)
                    && p.getHealth()==12+4*i,"A serving applied effects at the wrong chance or more than once");
        }
        h.assertTrue(level.getBlockState(pos).isAir() && !BlockMechanicManager.consumeGraftedEdibleBite(level,p,pos),
                "A third serving was possible");
        h.succeed();
    }
}

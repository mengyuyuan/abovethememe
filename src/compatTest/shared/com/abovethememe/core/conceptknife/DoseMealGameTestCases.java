package com.abovethememe.core.conceptknife;

import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.finish;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.item.JsonTraitPaperItem.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Ordinary potion paper, including grafts installed before recipient selection existed. */
final class DoseMealGameTestCases {
    private final GameTestHelper h;
    private final ServerPlayer owner,feeder;

    DoseMealGameTestCases(GameTestHelper h) {
        this.h=h;
        var pos=h.absolutePos(new BlockPos(4,4,2));
        owner=player(h,pos);
        feeder=MealDamageGameTestCases.diner(h,pos.east(3));
    }

    private static boolean exact(MobEffectInstance dose) {
        return dose!=null && dose.getDuration()==137 && dose.getAmplifier()==1 && dose.isAmbient()
                && !dose.isVisible() && !dose.showIcon();
    }

    private void ordinary(ItemStack paper,float chance) {
        var tag=ConceptRules.data(paper);
        h.assertTrue(paper.getItem() instanceof JsonTraitPaperItem && paper.getCount()==1 && tag!=null
                && KIND_EFFECT.equals(tag.getString(TAG_PAPER_KIND)) && !ConceptRules.special(paper)
                && tag.getString(TAG_EFFECT_ID).equals("minecraft:poison") && exact(CarrierEffects.read(tag,""))
                && tag.contains(FoodEffectTransfer.CHANCE) && FoodEffectTransfer.chance(tag)==chance,
                "Expected one ordinary Poison II x137 paper with chance "+chance+", got "+tag);
    }

    private ItemStack cut(float chance) {
        var bottle=DoseMealGameTest.potion();
        var row=ItemMechanicInspector.collectItemEntries(bottle).stream()
                .filter(e->e.keyId().equals("potion:0:minecraft:poison")).findFirst().orElseThrow();
        var paper=ItemMechanicInspector.severItemTrait(owner,bottle,row.kind(),row.traitBit(),row.keyId());
        h.assertTrue(!paper.isEmpty()
                && ItemMechanicInspector.severItemTrait(owner,bottle,row.kind(),row.traitBit(),row.keyId()).isEmpty()
                && ItemMechanicInspector.collectItemEntries(reload(bottle)).stream()
                        .anyMatch(e->e.keyId().equals("potion:0:minecraft:wither")),
                "Stale cut removed another ingredient or duplicated poison");
        ConceptRules.write(paper).putFloat(FoodEffectTransfer.CHANCE,chance);
        ordinary(paper,chance);
        return paper;
    }

    private void redirect(ItemStack item,int recipient) {
        var host=held(owner,item);
        String prefix=DirectionRules.EDIT+"recipient:0:direct/dose/";
        var rows=ConceptRules.entries(host).stream().filter(e->!e.severed() && e.keyId().startsWith(prefix)).toList();
        h.assertTrue(rows.size()==1,"Expected one ordinary dose editor for "+item);
        String edit=rows.get(0).keyId()+"/"+recipient;
        h.assertTrue(ActionRoutes.configure(host,edit) && !ActionRoutes.configure(host,edit),
                "Could not select recipient or accepted stale request "+edit);
    }

    private void redirected(ItemStack host) {
        String prefix=DirectionRules.EDIT+"recipient:2:direct/host/use_status/";
        h.assertTrue(ConceptItemGrafting.getGraftedEffectSpecs(host).isEmpty()
                && ConceptRules.entries(held(owner,host)).stream()
                .filter(e->!e.severed() && e.keyId().startsWith(prefix)).count()==1,
                "Missing or duplicate feeder route on "+host);
    }

    private int refundSlot() {
        int slot=-1;
        for (int i=0;i<36;i++) {
            var stack=feeder.getInventory().getItem(i);
            if (!(stack.getItem() instanceof JsonTraitPaperItem)) continue;
            h.assertTrue(slot<0 && stack.getCount()==1,"Duplicated dose refund");
            slot=i;
        }
        return slot;
    }

    private ItemStack apple(ItemStack paper) {
        var apple=new ItemStack(Items.APPLE);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(apple,paper)
                && ConceptItemGrafting.getGraftedEffectSpecs(apple).size()==1,"Legacy effect installation failed");
        paper.shrink(1);
        apple=reload(apple);
        redirect(apple,2);
        apple=reload(apple);
        redirected(apple);
        feeder.getFoodData().setFoodLevel(8);
        feeder.setItemInHand(MAIN_HAND,apple);
        apple.use(h.getLevel(),feeder,MAIN_HAND);
        h.assertTrue(feeder.getUseItem()==apple,"Apple use did not start");
        feeder.stopUsingItem();
        h.assertTrue(apple.getCount()==1 && refundSlot()<0 && !feeder.hasEffect(MobEffects.POISON),
                "Interrupted apple consumed, refunded or applied poison");
        redirected(apple);

        finish(feeder,apple);
        h.assertTrue(apple.isEmpty() && feeder.getFoodData().getFoodLevel()==12
                && !feeder.hasEffect(MobEffects.POISON) && !owner.hasEffect(MobEffects.POISON),
                "Self-eating should restore hunger without a feeder");
        int slot=refundSlot();
        h.assertTrue(slot>=0,"Missing ordinary dose refund");
        var back=reload(feeder.getInventory().removeItemNoUpdate(slot));
        ordinary(back,1f);
        return back;
    }

    void transfer(boolean viaApple) {
        var paper=cut(viaApple ? 1f : 0f);
        if (viaApple) paper=apple(paper);
        redirect(paper,2);
        paper=reload(paper);
        var wheat=new ItemStack(Items.WHEAT);
        h.assertTrue(ConceptRules.apply(held(owner,wheat),paper) && paper.isEmpty(),
                "Could not attach redirected dose to wheat");
        wheat=reload(wheat);
        redirected(wheat);
        feeder.setItemInHand(MAIN_HAND,wheat);
        var cow=h.spawnWithNoFreeWill(EntityType.COW,7,4,4);
        try {
            cow.setAge(100);
            cow.interact(feeder,MAIN_HAND);
            h.assertTrue(wheat.getCount()==1 && !cow.isInLove() && refundSlot()<0 && !cow.hasEffect(MobEffects.POISON)
                    && !feeder.hasEffect(MobEffects.POISON),"Rejected feed consumed or applied dose");
            redirected(wheat);
            cow.setAge(0);
            h.assertTrue(cow.interact(feeder,MAIN_HAND).consumesAction() && wheat.isEmpty() && cow.isInLove(),
                    "Normal wheat feeding failed");
            var dose=feeder.getEffect(MobEffects.POISON);
            h.assertTrue((viaApple ? exact(dose) : dose==null) && !cow.hasEffect(MobEffects.POISON)
                    && !owner.hasEffect(MobEffects.POISON) && refundSlot()<0,
                    "Wrong feeding recipient, probability, flags or refund, feeder got "+dose);
        } finally {
            cow.discard();
        }
        System.out.println(viaApple
                ? "DOSE_MEAL_POISON cut=1 cancel=0 apple=8/12 refund=1 feeder=137x2 cow=0 donor=0"
                : "DOSE_MEAL_ZERO cut=1 chance=0 wheat=1 feeder=0 cow=0 donor=0");
        h.succeed();
    }

    private ItemStack areaApple(float mealChance,float doseChance,boolean reroute) {
        var site=owner.blockPosition().below();
        var level=h.getLevel();
        level.setBlockAndUpdate(site,Blocks.BEACON.defaultBlockState());
        var rules=new BatchRules();
        var radius=rules.cut(ConceptRules.block(owner,site),"range/beacon/10");
        level.removeBlock(site,false);
        var apple=new ItemStack(Items.APPLE);
        var host=held(owner,apple);
        var chance=rules.cut(held(owner,cut(mealChance)),"chance/source/"+mealChance);
        h.assertTrue(!radius.isEmpty() && !chance.isEmpty() && ConceptRules.apply(host,radius)
                && ConceptRules.apply(host,chance),"Missing area or meal roll");
        var poison=cut(doseChance);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(apple,poison),"Cannot attach poison");
        poison.shrink(1);
        if (reroute) {
            redirect(apple,RecipientRoutes.SELF);
            var prefix=DirectionRules.EDIT+"recipient:1:direct/host/use_status/";
            var row=ConceptRules.entries(host).stream().filter(e->e.keyId().startsWith(prefix)).findFirst().orElseThrow();
            h.assertTrue(ActionRoutes.configure(host,row.keyId()+"/0"),"Could not restore original eater");
        }
        // One legacy dose and one switched dose must participate in the same draw.
        var regen=JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.tryParse("minecraft:regeneration"),0,173,"QA");
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(apple,regen),"Cannot attach legacy regeneration");
        regen.shrink(1);
        return reload(apple);
    }

    void batch() {
        var cows=new ArrayList<LivingEntity>();
        try {
            for (double distance:new double[]{2,10,10.01}) {
                var cow=h.spawnWithNoFreeWill(EntityType.COW,7,4,4);
                cow.moveTo(feeder.getX(),feeder.getY(),feeder.getZ()+distance,0,0);
                cows.add(cow);
            }
            for (int pass=0;pass<4;pass++) {
                var apple=areaApple(pass==2 ? 0f : 1f,pass==3 ? 0f : 1f,pass!=0);
                var plan=BatchPlan.Meal.capture(apple);
                h.assertTrue(plan!=null && plan.radius()==10 && !plan.roll().isEmpty(),"Batch setup lost");
                finish(feeder,apple);
                h.assertTrue(apple.isEmpty() && refundSlot()<0,"Failed meal draw incorrectly refunded the paper");
                for (var e:List.of(feeder,cows.get(0),cows.get(1),cows.get(2))) {
                    boolean inRange=e!=cows.get(2);
                    var poison=e.getEffect(MobEffects.POISON);
                    h.assertTrue((inRange && pass<2 ? exact(poison) : poison==null)
                            && e.hasEffect(MobEffects.REGENERATION)==(inRange && pass!=2),
                            "Meal wave mismatch pass="+pass+" target="+e);
                    e.removeEffect(MobEffects.POISON);
                    e.removeEffect(MobEffects.REGENERATION);
                }
            }
        } finally {
            cows.forEach(LivingEntity::discard);
        }
        System.out.println("DOSE_MEAL_BATCH plain=3 restored=3 radius=10 outside=0 meal0=0 dose0=0 legacy=3 refunds=0");
        h.succeed();
    }

    void cake() {
        var level=h.getLevel();
        var pos=owner.blockPosition().east(2).south();
        level.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
        var paper=cut(1f);
        redirect(paper,1);
        var cake=new ItemStack(Items.CAKE);
        h.assertTrue(ConceptRules.apply(held(owner,cake),paper) && paper.isEmpty(),"Could not attach dose to cake");
        owner.setItemInHand(MAIN_HAND,cake);
        var floor=new BlockHitResult(Vec3.atBottomCenterOf(pos),Direction.UP,pos.below(),false);
        h.assertTrue(cake.useOn(new UseOnContext(owner,MAIN_HAND,floor)).consumesAction()
                && cake.isEmpty() && level.getBlockState(pos).is(Blocks.CAKE),"Cake was not placed");
        owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        var block=ConceptRules.block(owner,pos);
        var rows=ConceptRules.entries(block);
        h.assertTrue(rows.stream().anyMatch(e->e.keyId().startsWith(
                DirectionRules.EDIT+"recipient:1:direct/host/use_status/")),"Placement lost eater role");
        UseGrants.step(feeder,pos,MiningGrants.read(block));
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        feeder.getFoodData().setFoodLevel(20);
        feeder.gameMode.useItemOn(feeder,level,ItemStack.EMPTY,MAIN_HAND,hit);
        h.assertTrue(!feeder.hasEffect(MobEffects.POISON) && level.getBlockState(pos).getValue(CakeBlock.BITES)==0,
                "Stepping or a full stomach triggered an edible block");
        feeder.getFoodData().setFoodLevel(8);
        feeder.gameMode.useItemOn(feeder,level,ItemStack.EMPTY,MAIN_HAND,hit);
        h.assertTrue(exact(feeder.getEffect(MobEffects.POISON)) && !owner.hasEffect(MobEffects.POISON)
                && level.getBlockState(pos).getValue(CakeBlock.BITES)==1 && feeder.getFoodData().getFoodLevel()==10,
                "Cake did not serve its eater");
        feeder.removeEffect(MobEffects.POISON);
        var edge=rows.stream().filter(e->e.keyId().startsWith(
                DirectionRules.EDIT+"blockedge:0:direct/host/use_status/")).findFirst().orElseThrow();
        h.assertTrue(ActionRoutes.configure(block,edge.keyId()+"/1"),"Could not change cake to step trigger");
        feeder.gameMode.useItemOn(feeder,level,ItemStack.EMPTY,MAIN_HAND,hit);
        h.assertTrue(!feeder.hasEffect(MobEffects.POISON) && level.getBlockState(pos).getValue(CakeBlock.BITES)==2,
                "Explicit step route also fired on bite");
        UseGrants.step(feeder,pos,MiningGrants.read(block));
        h.assertTrue(exact(feeder.getEffect(MobEffects.POISON)) && refundSlot()<0,"Step failed or duplicated paper");
        // A paper placed directly on the cake keeps its bite trigger when only its recipient changes.
        feeder.removeEffect(MobEffects.POISON);
        var old=cut(1f);
        h.assertTrue(BlockSkillGrafts.install(level,owner,pos,old,true,Direction.UP).consumesAction()
                && old.isEmpty(),"Could not attach an ordinary paper to the placed cake");
        for (int i=0;i<2;i++) {
            int from=i==0 ? RecipientRoutes.ORIGINAL : RecipientRoutes.OTHER;
            int to=i==0 ? RecipientRoutes.OTHER : RecipientRoutes.SELF;
            String prefix=DirectionRules.EDIT+"recipient:"+from+":direct/dose/";
            var key=ConceptRules.entries(block).stream().map(e->e.keyId()).filter(k->k.startsWith(prefix))
                    .findFirst().orElseThrow();
            h.assertTrue(ActionRoutes.configure(block,key+"/"+to) && BlockSkillGrafts.foodEffects(level,pos).size()==1,
                    "Recipient edit removed the existing bite trigger");
            feeder.gameMode.useItemOn(feeder,level,ItemStack.EMPTY,MAIN_HAND,hit);
            var effect=feeder.getEffect(MobEffects.POISON);
            h.assertTrue((i==0 ? effect==null : exact(effect)) && level.getBlockState(pos).getValue(CakeBlock.BITES)==3+i,
                    "Unexpected recipient of cake bite "+i);
        }
        System.out.println("DOSE_MEAL_CAKE placed=1 full=0 defaultStep=0 bite=137x2 explicitBite=0 step=137x2 legacyOther=0 legacySelf=137x2");
        h.succeed();
    }
}

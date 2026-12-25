package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.BatchPlan.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class BatchRulesGameTest {
    private static ItemStack take(GameTestHelper h,Focus f,String prefix) {
        var rows=ConceptRules.entries(f);
        var row=rows.stream().filter(r->r.keyId().startsWith("batch:"+prefix)).findFirst().orElseThrow();
        var group=ConceptDirectory.Group.valueOf(prefix.split("/")[0].toUpperCase(java.util.Locale.ROOT));
        h.assertTrue(new ConceptDirectory(rows).includes(row,group),"Wrong directory "+row);
        var layer=new BatchRules();
        String key=row.keyId().substring(6);
        var paper=layer.cut(f,key);
        h.assertTrue(!paper.isEmpty() && layer.cut(f,key).isEmpty(),"Missing or repeated "+key);
        return paper;
    }

    private static void put(GameTestHelper h,Focus f,ItemStack paper) {
        String key=ConceptRules.key(paper);
        h.assertTrue(ConceptRules.apply(f,paper) && paper.isEmpty(),"Cannot install "+key);
    }

    private static ItemStack effect(GameTestHelper h) {
        var meat=new ItemStack(Items.CHICKEN);
        var paper=ItemMechanicInspector.severItemTrait(meat,KIND_ITEM_SPECIAL,0,"food_effect:0");
        h.assertTrue(!paper.isEmpty() && FoodEffectTransfer.chance(ConceptRules.data(paper))==.3f,"Raw chicken chance");
        return paper;
    }

    @GameTest(template="arena",batch="batch_rules",timeoutTicks=90)
    public static void threeOrOneAfterTransferAndReload(GameTestHelper h) {
        ready(h,()->{
            var level=h.getLevel();
            var pos=h.absolutePos(new BlockPos(5,4,3));
            var p=player(h,pos);
            var bow=new ItemStack(Items.CROSSBOW);
            var enchant=JsonTraitPaperItem.createItemEnchantPaper("minecraft:multishot",1,"QA");
            h.assertTrue(ItemEnchantments.apply(bow,ConceptRules.data(enchant)),"Cannot enchant crossbow");
            var count=take(h,held(p,bow),"count/volley");
            h.assertTrue(ItemEnchantments.rows(bow).isEmpty(),"Multishot left behind");
            var old=effect(h);
            var chance=take(h,held(p,old),"chance/source");
            h.assertTrue(FoodEffectTransfer.chance(ConceptRules.data(old))==1f,"Chance duplicated");
            edit(h,held(p,chance),1);
            var hen=EntityType.CHICKEN.create(level);
            hen.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
            hen.setNoAi(true);
            hen.setNoGravity(true);
            put(h,ConceptRules.entity(p,hen),count);
            put(h,ConceptRules.entity(p,hen),chance);
            for (double sample:new double[]{.249,.25}) {
                hen.eggTime=2;
                var roll=hen.getPersistentData().getCompound(ROLL);
                h.assertTrue(!roll.hasUUID("batch") && chance(roll)==.25f,"Stale batch");
                int[] draws={0};
                start(roll,()->{draws[0]++;return sample;});
                var id=roll.getUUID("batch");
                hen.aiStep();
                var moved=take(h,ConceptRules.entity(p,hen),"chance/take");
                put(h,ConceptRules.entity(p,hen),moved);
                var loaded=EntityType.CHICKEN.create(level);
                loaded.load(hen.saveWithoutId(new CompoundTag()));
                var saved=loaded.getPersistentData().getCompound(ROLL);
                start(saved,()->{draws[0]++;return 1-sample;});
                h.assertTrue(id.equals(saved.getUUID("batch")) && draws[0]==1 && loaded.eggTime==1,"Redrew pending batch");
                loaded.aiStep();
                var drops=level.getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(2),ActionRouteGameTest::laidEgg);
                int n=sample<.25 ? 3 : 1;
                h.assertTrue(drops.size()==1 && drops.get(0).getItem().getCount()==n && loaded.eggTime>=6000
                        && !saved.hasUUID("batch"),"Expected one drop of "+n+" got "+drops);
                drops.get(0).discard();
                hen=loaded;
                System.out.println("BATCH_EGG sample="+sample+" eggs="+n+" draws=1 drops=1 recut+reload="+id);
            }
            var alternate=net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .getOptional(net.minecraft.resources.ResourceLocation.tryParse("iceandfire:rotten_egg")).orElse(Items.TURTLE_EGG);
            var product=new ItemStack(alternate);
            var substituted=new ItemEntity(level,pos.getX(),pos.getY(),pos.getZ(),product.copy());
            var next=hen.getPersistentData().getCompound(ROLL);
            start(next,()->0);
            BatchPlan.laid(hen,substituted);
            h.assertTrue(ItemStack.matches(product.copyWithCount(3),substituted.getItem()) && !next.hasUUID("batch"),
                    "Modded output lost its identity or the batch was left pending");
            put(h,held(p,bow),take(h,ConceptRules.entity(p,hen),"count/take"));
            put(h,held(p,old),take(h,ConceptRules.entity(p,hen),"chance/take"));
            h.assertTrue(ItemEnchantments.rows(bow).size()==1 && FoodEffectTransfer.chance(ConceptRules.data(old))==.25f,
                    "Cannot restore configured chance or multishot");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="batch_rules",timeoutTicks=90)
    public static void oneWaveOrOneDrawPerTarget(GameTestHelper h) {
        ready(h,()->{
            var level=h.getLevel();
            var pos=h.absolutePos(new BlockPos(5,4,3)).above(30);
            var p=player(h,pos);
            var site=pos.below();
            level.setBlock(site,Blocks.BEACON.defaultBlockState(),3);
            var beacon=ConceptRules.block(p,site);
            var area=take(h,beacon,"range/beacon");
            h.assertTrue(beaconRadius(level,site,10)==0,"Beacon radius still present");
            var apple=new ItemStack(Items.APPLE);
            var host=held(p,apple);
            put(h,host,area);
            var old=effect(h);
            var dice=take(h,held(p,old),"chance/source");
            put(h,host,dice);
            edit(h,host,1);
            var cows=new ArrayList<LivingEntity>();
            for (double distance:new double[]{2,10,10.01}) {
                var cow=EntityType.COW.create(level);
                cow.moveTo(p.getX(),p.getY(),p.getZ()+distance,0,0);
                cow.setNoAi(true);
                cow.setNoGravity(true);
                h.assertTrue(level.addFreshEntity(cow),"Missing target");
                cows.add(cow);
            }
            var targets=new ArrayList<LivingEntity>();
            int[] draws={0};
            Meal.capture(apple).distribute(p,()->{draws[0]++;return 0;},targets::add);
            h.assertTrue(draws[0]==1 && targets.equals(List.of(p,cows.get(0),cows.get(1))),"Wave or boundary "+targets);
            edit(h,host,9);
            targets.clear();
            draws[0]=0;
            Meal.capture(apple).distribute(p,()->++draws[0]==2?.75:0,targets::add);
            h.assertTrue(draws[0]==3 && targets.equals(List.of(p,cows.get(1))),"Per-target "+targets);
            var key=ConceptRules.entries(host).stream().filter(r->r.keyId().startsWith(BatchRules.EDIT)).findFirst().orElseThrow().keyId();
            h.assertTrue(!ConceptRules.cut(host,new SeverTraitRequestPacket(host.mode(),0,host.pos(),KIND_RULE,0,key+"/15",0)),
                    "Invalid mode accepted");
            edit(h,host,4);
            var detached=take(h,host,"range/take");
            put(h,beacon,detached);
            h.assertTrue(beaconRadius(level,site,10)==10,"Beacon did not recover");
            put(h,host,take(h,beacon,"range/beacon"));
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(apple,old),"Cannot attach Hunger");
            p.getFoodData().setFoodLevel(8);
            p.setItemInHand(MAIN_HAND,apple);
            apple.use(level,p,MAIN_HAND);
            var result=apple.finishUsingItem(level,p);
            p.stopUsingItem();
            h.assertTrue(result.isEmpty() && p.hasEffect(MobEffects.HUNGER) && cows.get(0).hasEffect(MobEffects.HUNGER)
                    && cows.get(1).hasEffect(MobEffects.HUNGER) && !cows.get(2).hasEffect(MobEffects.HUNGER),"Actual bite or effect radius");
            cows.forEach(LivingEntity::discard);
            level.removeBlock(site,false);
            System.out.println("BATCH_MEAL draws=1/3 targets=3/2 Hunger eater+2+10 outside10.01=false beacon=10/0/10");
            h.succeed();
        });
    }
}

package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.entity.slice.SlicedBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.SpectralArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ConditionGameTest {
    private static ItemStack take(GameTestHelper h,Focus focus,String part) {
        RuleLayer layer=focus.block() ? new MiningException() : new ArrowRules();
        var rows=ConceptRules.entries(focus);
        var row=rows.stream().filter(r->!r.severed() && r.keyId().startsWith(layer.prefix()+part+"/"))
                .findFirst().orElseThrow(()->new IllegalStateException("Missing "+part+" on "+focus.stack()));
        var directory=new ConceptDirectory(rows);
        if (focus.block()) h.assertTrue(directory.includes(row,ConceptDirectory.Group.EXCEPTION),"Missing category 34");
        if (part.equals("check")) h.assertTrue(directory.includes(row,ConceptDirectory.Group.CONDITION),"Missing category 27");
        String key=row.keyId().substring(layer.prefix().length());
        var paper=layer.cut(focus,key);
        h.assertTrue(!paper.isEmpty() && layer.cut(focus,key).isEmpty(),"Repeated cut "+part);
        return paper;
    }

    private static void shots(GameTestHelper h,LivingEntity owner,int count,boolean spectral) {
        var list=h.getLevel().getEntitiesOfClass(AbstractArrow.class,owner.getBoundingBox().inflate(4),
                shot->shot.isAlive() && shot.getOwner()==owner);
        h.assertTrue(list.size()==count,"Unexpected shots "+list+" expected "+count+" from "+owner.getType());
        for (var arrow:list) {
            if (owner instanceof ServerPlayer player && BuiltInRegistries.ITEM.getKey(player.getMainHandItem().getItem()).getNamespace().equals("iceandfire")) {
                boolean nativeArrow=BuiltInRegistries.ENTITY_TYPE.getKey(arrow.getType()).getNamespace().equals("iceandfire");
                h.assertTrue(nativeArrow!=ArrowRules.generateOnly(player.getMainHandItem()),"Lost selected arrow family "+arrow.getType());
            }
            h.assertTrue((arrow instanceof SpectralArrow)==spectral,"Wrong projectile "+arrow.getType());
            if (owner instanceof ServerPlayer p && ArrowRules.free(p.getMainHandItem()))
                h.assertTrue(arrow.pickup!=AbstractArrow.Pickup.ALLOWED,"Free shot can duplicate ammunition");
            arrow.discard();
        }
    }

    private static void fire(GameTestHelper h,ServerPlayer p,int hold,int count,boolean spectral) {
        var bow=p.getMainHandItem();
        int wear=bow.getDamageValue();
        bow.use(h.getLevel(),p,MAIN_HAND);
        h.assertTrue(p.isUsingItem(),"Could not draw "+ConceptRules.data(bow));
        bow.releaseUsing(h.getLevel(),p,bow.getUseDuration(p)-hold);
        p.stopUsingItem();
        shots(h,p,count,spectral);
        h.assertTrue(bow.getDamageValue()==wear+count,"Unrelated wear changed");
    }

    @GameTest(template="arena",batch="conditions",timeoutTicks=90)
    public static void startCheckDoesNotSupplyOrPay(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(4,4,3)));
            var bow=new ItemStack(Items.BOW);
            p.setItemInHand(MAIN_HAND,bow);
            var f=held(p,bow);
            bow.use(h.getLevel(),p,MAIN_HAND);
            h.assertTrue(!p.isUsingItem(),"Unmodified survival bow accepted no arrows");
            var check=take(h,f,"check");
            h.assertTrue(ConceptRules.entries(f).stream().anyMatch(r->r.title().contains("缺少弹体")),"Missing source not explained");
            fire(h,p,20,0,false);
            var ammo=new ItemStack(Items.SPECTRAL_ARROW,4);
            p.setItemInHand(OFF_HAND,ammo);
            fire(h,p,1,0,false);
            h.assertTrue(ammo.getCount()==4,"Early release charged");
            fire(h,p,20,1,true);
            h.assertTrue(ammo.getCount()==3,"Check also removed cost");
            var spend=take(h,f,"cost");
            fire(h,p,20,1,true);
            h.assertTrue(ammo.getCount()==3,"Cost not removed");
            var supply=take(h,f,"quiver");
            fire(h,p,20,0,false);
            attach(h,f,supply);
            attach(h,f,spend);
            attach(h,f,check);
            fire(h,p,20,1,true);
            h.assertTrue(ammo.getCount()==2 && bow.getDamageValue()==3 && ArrowRules.needsCheck(bow),"Restore lost original cost");
            p.setItemInHand(OFF_HAND,ItemStack.EMPTY);
            bow.use(h.getLevel(),p,MAIN_HAND);
            h.assertTrue(!p.isUsingItem(),"Restore lost original check");
            System.out.println("CONDITION_BOW_OK empty=drawOnly spectral=4>4>3>3>3>2 wear=3 restored");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="conditions",timeoutTicks=90)
    public static void skeletonAndBowExchangeSources(GameTestHelper h) {
        ready(h,()->{
            var at=h.absolutePos(new BlockPos(4,4,3));
            var p=player(h,at);
            var cow=witness(h,at);
            var skeleton=h.spawn(EntityType.SKELETON,h.relativePos(at.east(3)));
            skeleton.setNoAi(true);
            skeleton.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.BOW));
            var mob=ConceptRules.entity(p,skeleton);
            var bow=new ItemStack(Items.BOW);
            p.setItemInHand(MAIN_HAND,bow);
            var f=held(p,bow);
            var create=take(h,mob,"create");
            skeleton.performRangedAttack(cow,1);
            shots(h,skeleton,0,false);
            var check=take(h,f,"check");
            var quiver=take(h,f,"quiver");
            attach(h,f,create);
            fire(h,p,20,0,false);
            var ammo=new ItemStack(Items.SPECTRAL_ARROW,2);
            p.setItemInHand(OFF_HAND,ammo);
            fire(h,p,20,1,false);
            h.assertTrue(ammo.getCount()==1,"Generating bypassed real cost");
            var cost=take(h,f,"cost");
            p.setItemInHand(OFF_HAND,ItemStack.EMPTY);
            fire(h,p,20,1,false);

            attach(h,mob,quiver);
            attach(h,mob,cost);
            attach(h,mob,check);
            skeleton.setItemSlot(EquipmentSlot.OFFHAND,ammo);
            skeleton.performRangedAttack(cow,1);
            shots(h,skeleton,1,true);
            h.assertTrue(ammo.isEmpty(),"Skeleton did not pay");
            skeleton.performRangedAttack(cow,1);
            shots(h,skeleton,0,false);
            for (String part:new String[]{"check","quiver","cost"}) attach(h,f,take(h,mob,part));
            attach(h,mob,take(h,f,"create"));
            skeleton.performRangedAttack(cow,1);
            shots(h,skeleton,1,false);
            h.assertTrue(bow.getDamageValue()==2 && !ArrowRules.free(bow),"Restore lost source or wear");
            System.out.println("CONDITION_TRADE_OK generated=paid+free skeleton=stopped>spectral>empty>normal wear=2");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="conditions",timeoutTicks=100)
    public static void dragonBowRetainsItsRegisteredArrow(GameTestHelper h) {
        var item=BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse("iceandfire:dragonbone_bow"));
        if (item.isEmpty()) {
            System.out.println("CONDITION_DRAGON_UNAVAILABLE");
            h.succeed();
            return;
        }
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(4,4,3)));
            var bow=new ItemStack(item.orElseThrow());
            var ammo=new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse("iceandfire:dragonbone_arrow")).orElseThrow(),4);
            var f=held(p,bow);
            p.setItemInHand(MAIN_HAND,bow);
            p.setItemInHand(OFF_HAND,ammo);
            fire(h,p,20,1,false);
            h.assertTrue(ammo.getCount()==3,"Native mod control failed");
            var cost=take(h,f,"cost");
            fire(h,p,20,1,false);
            h.assertTrue(ammo.getCount()==3,"Mod still charged");
            var nativeSource=take(h,f,"quiver");
            fire(h,p,20,0,false);
            var skeleton=h.spawn(EntityType.SKELETON,new BlockPos(6,4,4));
            skeleton.setNoAi(true);
            var mob=ConceptRules.entity(p,skeleton);
            attach(h,f,take(h,mob,"create"));
            var check=take(h,f,"check");
            p.setItemInHand(OFF_HAND,ItemStack.EMPTY);
            fire(h,p,20,1,false);
            p.setItemInHand(OFF_HAND,ammo);
            attach(h,f,cost);
            fire(h,p,20,1,false);
            h.assertTrue(ammo.getCount()==2,"Generated shot did not charge correctly");
            attach(h,mob,take(h,f,"create"));
            attach(h,f,nativeSource);
            attach(h,f,check);
            fire(h,p,20,1,false);
            h.assertTrue(ammo.getCount()==1 && bow.getDamageValue()==5,"Native source not restored");
            System.out.println("CONDITION_DRAGON_OK "+item.orElseThrow().getClass().getName()+" native>free>missing>generated>paid>native arrows=4>3>3>3>3>2>1 wear=5");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="conditions",timeoutTicks=90)
    public static void wholeBowKeepsItsMissingCheck(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(4,4,3)));
            var bow=new ItemStack(Items.BOW);
            var check=take(h,held(p,bow),"check");
            var whole=ItemMechanicInspector.severItemTrait(p,bow,KIND_ITEM_SPECIAL,0,"item_power:minecraft:bow");
            h.assertTrue(!whole.isEmpty(),"Whole bow cut rejected");
            h.assertTrue(ConceptRules.entries(held(p,bow)).stream().noneMatch(r->r.keyId().startsWith("arrow_rule:")),
                    "Original still has detachable parts");
            var stick=new ItemStack(Items.STICK);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick,whole),"Whole bow could not attach");
            var carrier=held(p,stick);
            h.assertTrue(ConceptRules.entries(carrier).stream().noneMatch(r->r.keyId().startsWith("arrow_rule:check/")),
                    "Grafting regenerated missing condition");
            attach(h,carrier,check);
            var debit=take(h,carrier,"cost");
            var returned=ConceptItemGrafting.ungraftAt(stick,0,"木棍");
            h.assertTrue(!returned.isEmpty(),"Did not recover bow power");
            var sheet=held(p,returned);
            attach(h,sheet,debit);
            h.assertTrue(ConceptRules.entries(sheet).stream().filter(r->!r.severed() && r.keyId().startsWith("arrow_rule:")).count()==3,
                    "Restored counts changed");
            System.out.println("CONDITION_WHOLE_OK bow>paper>stick>paper check and cost restored once");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="conditions",timeoutTicks=90)
    public static void oneMiningExceptionLeavesHardnessAndOtherPositionsAlone(GameTestHelper h) {
        ready(h,()->{
            var level=h.getLevel();
            var a=h.absolutePos(new BlockPos(4,4,4));
            var b=a.east();
            var c=a.west();
            var p=player(h,a.north(2));
            p.setItemInHand(MAIN_HAND,new ItemStack(Items.DIAMOND_PICKAXE));
            var bedrock=Blocks.BEDROCK.defaultBlockState();
            var stone=Blocks.STONE.defaultBlockState();
            level.setBlockAndUpdate(a,bedrock);
            level.setBlockAndUpdate(b,bedrock);
            level.setBlockAndUpdate(c,stone);
            var first=ConceptRules.block(p,a);
            var wall=ConceptRules.block(p,c);
            float originalStone=stone.getDestroyProgress(p,level,c);
            h.assertTrue(bedrock.getDestroyProgress(p,level,a)==0 && originalStone>0,"Bad control");
            var exception=take(h,first,"take");
            float work=bedrock.getDestroyProgress(p,level,a);
            h.assertTrue(work>0 && work<1 && bedrock.getDestroyProgress(p,level,b)==0
                    && bedrock.getDestroySpeed(level,a)==-1 && !hasFlag(level,a,BLOCK_HARDNESS)
                    && !hasFlag(level,a,BLOCK_BLAST),"Leaked to hardness, blast or adjacent bedrock");
            attach(h,wall,exception);
            h.assertTrue(stone.getDestroyProgress(p,level,c)==0 && stone.getDestroySpeed(level,c)==stone.getBlock().defaultDestroyTime(),
                    "Exception replaced stone hardness");
            attach(h,first,take(h,wall,"take"));
            h.assertTrue(bedrock.getDestroyProgress(p,level,a)==0 && stone.getDestroyProgress(p,level,c)==originalStone,
                    "Could not restore both hosts");
            take(h,first,"take");
            level.setBlockAndUpdate(a,stone);
            h.assertTrue(!hasGraftFlag(level,a,GRAFT_MINING_EXCEPTION) && stone.getDestroyProgress(p,level,a)==originalStone,
                    "New block inherited old exemption");
            h.assertTrue(severBlockTrait(level,b,BLOCK_HARDNESS,"hardness",p)
                    && bedrock.getDestroySpeed(level,b)==.2f && bedrock.getDestroyProgress(p,level,b)>work,
                    "Legacy hardness cut stopped working");
            level.setBlockAndUpdate(a,bedrock);
            h.assertTrue(BlockSliceProcessor.sliceSingleBlock(level,a,new Vec3(1,1,0).normalize(),true)
                    && level.getBlockState(a).isAir() && level.getEntitiesOfClass(SlicedBlockEntity.class,new AABB(a).inflate(1)).size()==2,
                    "Legacy slice lost a half");
            System.out.println("MINING_EXCEPTION_OK one="+work+" neighbor=0 raw=-1 stone=blocked>restored legacy=0.2 halves=2");
            h.succeed();
        });
    }
}

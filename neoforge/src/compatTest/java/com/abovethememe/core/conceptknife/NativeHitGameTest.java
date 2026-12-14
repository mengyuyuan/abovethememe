package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static net.minecraft.world.InteractionHand.*;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class NativeHitGameTest {
    private static final String SWORD="iceandfire:dragonbone_sword_fire";
    private static final ToolRatings LAYER=new ToolRatings();

    private static ItemStack sword() {
        var s=new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse(SWORD)).orElseThrow());
        s.setDamageValue(7);
        return s;
    }
    private static ItemStack take(GameTestHelper h,Focus f,String path) {
        var rows=ConceptRules.entries(f);
        var row=rows.stream().filter(r->!r.severed() && r.keyId().startsWith(ToolRatings.PREFIX+path+"/"))
                .findFirst().orElseThrow(()->new AssertionError("No "+path+" in "+rows.stream().map(r->r.keyId()).toList()));
        var key=row.keyId().substring(ToolRatings.PREFIX.length());
        var paper=LAYER.cut(f,key);
        h.assertTrue(!paper.isEmpty() && LAYER.cut(f,key).isEmpty(),"Missing or duplicate "+path);
        return paper;
    }
    private static ItemStack remove(GameTestHelper h,Focus f) { return take(h,f,"take/on_hit"); }
    private static void give(GameTestHelper h,Focus f,ItemStack paper) {
        h.assertTrue(ConceptRules.apply(f,paper) && paper.isEmpty(),"Cannot apply "+ConceptRules.key(paper));
    }
    private static Cow cow(LivingEntity user) {
        var victim=EntityType.COW.create(user.level());
        victim.moveTo(user.getX(),user.getY(),user.getZ()+1,0,0);
        return victim;
    }
    private static int strike(GameTestHelper h,LivingEntity user,boolean fire,String stage) {
        var target=cow(user);
        if (user instanceof ServerPlayer player) player.attack(target);
        else target.hurt(user.damageSources().mobAttack(user),2);
        h.assertTrue(target.getHealth()<target.getMaxHealth() && target.isOnFire()==fire,
                stage+" health="+target.getHealth()+" fire="+target.getRemainingFireTicks());
        return target.getRemainingFireTicks();
    }

    @GameTest(template="arena",batch="native_hit",timeoutTicks=140)
    public static void modHitSurvivesRoundtripAndDebitsExactlyOnce(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var original=sword();
            h.assertTrue(!NativeHit.supports(Items.IRON_SWORD) && !NativeHit.supports(Items.STICK),"Inherited wear advertised");
            p.setItemInHand(MAIN_HAND,original);
            int ticks=strike(h,p,true,"uncut");
            int cost=original.getDamageValue()-7;
            h.assertTrue(cost>0,"Original hit did not spend wear");
            var stick=new ItemStack(Items.STICK);
            give(h,held(p,stick),take(h,held(p,original),"on_hit/item"));
            strike(h,p,false,"severed");
            h.assertTrue(original.getDamageValue()==7+cost,"Severed callback still charged");
            var saved=com.abovethememe.port.StackData.load(com.abovethememe.port.StackData.serializeNBT(stick));
            p.setItemInHand(MAIN_HAND,saved);
            h.assertTrue(strike(h,p,true,"stick")==ticks && p.getMainHandItem()==saved && !ToolWork.installed(saved),
                    "Wrong fire duration, hand or tool branch");
            var back=remove(h,held(p,saved));
            strike(h,p,false,"recut");
            give(h,held(p,original),back);
            h.assertTrue(!ToolRatings.altered(original) && original.getDamageValue()==7+2*cost && MiningGrants.on(saved)==null,
                    "Spent wear not returned exactly once, got "+original.getDamageValue());
            p.setItemInHand(MAIN_HAND,original);
            strike(h,p,true,"restored");
            h.assertTrue(original.getDamageValue()==7+3*cost,"Incorrect final wear");
            System.out.println("HIT_ROUNDTRIP "+SWORD+" fire_ticks="+ticks+" base_hit=kept stick=saved wear="+original.getDamageValue());
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="native_hit",timeoutTicks=140)
    public static void sameModHitTravelsThroughBodiesFloorAndFood(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            var mob=EntityType.ZOMBIE.create(h.getLevel());
            mob.moveTo(p.getX(),p.getY(),p.getZ()+3,0,0);
            var src=held(p,sword());
            var friend=ConceptRules.entity(p,q);
            var carrier=ConceptRules.entity(p,mob);
            give(h,friend,take(h,src,"on_hit/item"));
            p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            strike(h,p,false,"other player");
            strike(h,q,true,"friend");
            var unrelated=cow(q);
            unrelated.hurt(q.damageSources().magic(),1);
            h.assertTrue(!unrelated.isOnFire(),"Magic treated as melee");
            give(h,carrier,remove(h,friend));
            strike(h,q,false,"friend detached");
            strike(h,mob,true,"mob");
            var floor=ConceptRules.block(p,pos.below());
            h.getLevel().setBlockAndUpdate(pos.below(),Blocks.BRICKS.defaultBlockState());
            give(h,floor,remove(h,carrier));
            strike(h,mob,false,"mob detached");
            strike(h,p,true,"floor");
            strike(h,q,false,"off floor");
            var paper=remove(h,floor);
            var apples=new ItemStack(Items.APPLE,5);
            var slot=new net.minecraft.world.inventory.Slot(p.getInventory(),8,0,0);
            slot.set(apples);
            h.assertTrue(ConceptRules.attach(paper,slot,net.minecraft.world.inventory.ClickAction.SECONDARY,p)
                    && paper.isEmpty() && apples.getCount()==4 && MiningGrants.on(apples)==null,"Apple split failed");
            var apple=p.getInventory().items.stream().filter(s->s.is(Items.APPLE) && NativeHit.present(MiningGrants.on(s)))
                    .findFirst().orElseThrow();
            p.getInventory().removeItemNoUpdate(p.getInventory().items.indexOf(apple));
            strike(h,p,false,"floor detached");
            p.getFoodData().setFoodLevel(7);
            p.setItemInHand(MAIN_HAND,apple);
            apple.use(h.getLevel(),p,MAIN_HAND);
            p.stopUsingItem();
            h.assertTrue(!p.isOnFire() && apple.getCount()==1,"Interrupted meal fired");
            finish(p,apple);
            h.assertTrue(p.isOnFire() && apple.isEmpty(),"Finished meal fire="+p.getRemainingFireTicks()+" count="+apple.getCount());
            System.out.println("HIT_HOSTS empty_hand=friend mob=attacker floor=local split=1 cancel=off eater=burning");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="native_hit",timeoutTicks=140)
    public static void wholeItemPowerKeepsMissingHitAndAcceptsRestoration(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var source=sword();
            var row=ItemMechanicInspector.collectItemEntries(source).stream()
                    .filter(r->r.keyId().equals("item_power:"+SWORD)).findFirst().orElseThrow();
            var whole=ItemMechanicInspector.severItemTrait(p,source,row.kind(),row.traitBit(),row.keyId());
            h.assertTrue(!whole.isEmpty(),"Whole item power unavailable");
            var hit=take(h,held(p,whole),"on_hit/paper");
            var flint=new ItemStack(Items.FLINT);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(flint,whole),"Whole graft failed");
            p.setItemInHand(MAIN_HAND,flint);
            strike(h,p,false,"whole missing");
            give(h,ConceptRules.self(p),hit);
            strike(h,p,true,"separate copy");
            give(h,held(p,flint),remove(h,ConceptRules.self(p)));
            h.assertTrue(MiningGrants.on(flint)==null,"Restoration attached separately");
            strike(h,p,true,"whole restored");
            var recut=take(h,held(p,flint),"on_hit/graft");
            strike(h,p,false,"whole recut");
            var wheat=new ItemStack(Items.WHEAT);
            give(h,held(p,wheat),recut);
            var grants=MiningGrants.on(wheat);
            var moved=ToolRatings.preview(grants.getCompound(grants.getAllKeys().iterator().next()));
            h.assertTrue(moved.getDamageValue()==9,"Wrong wear after detached and embedded hits "+moved.getDamageValue());
            p.setItemInHand(MAIN_HAND,wheat);
            var fed=cow(p);
            h.assertTrue(fed.interact(p,MAIN_HAND).consumesAction() && wheat.isEmpty() && fed.isOnFire()
                    && !p.isOnFire(),"Feed missed animal or hit feeder");
            System.out.println("HIT_WHOLE paper=off self=on restored=embedded recut=off feed=cow wear=9");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="native_hit",timeoutTicks=140)
    public static void chargeDoesNotResetWhenPassingTheEffect(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            var s=sword();
            var src=held(p,s);
            p.getCooldowns().addCooldown(s.getItem(),60);
            var friend=ConceptRules.entity(p,q);
            give(h,friend,take(h,src,"on_hit/item"));
            q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            strike(h,q,false,"cooldown transfer");
            p.getCooldowns().removeCooldown(s.getItem());
            give(h,src,remove(h,friend));
            h.assertTrue(ItemPowerActivation.cooldownTicks(p,s.getItem())==60 && s.getDamageValue()==7,"Cooldown lost on return");
            p.getCooldowns().removeCooldown(s.getItem());
            s.setDamageValue(s.getMaxDamage()-1);
            give(h,friend,take(h,src,"on_hit/item"));
            strike(h,q,true,"last use");
            strike(h,q,false,"spent");
            h.assertTrue(MiningGrants.read(friend)==null,"Spent ability still present");
            System.out.println("HIT_CHARGE cooldown=60 last_use=once residue=none");
            h.succeed();
        });
    }
}

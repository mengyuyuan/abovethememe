package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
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
public final class HitPartsGameTest {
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
    private static void check(GameTestHelper h,Cow v,boolean fire,boolean push,String stage) {
        var motion=v.getDeltaMovement();
        h.assertTrue((fire ? v.getRemainingFireTicks()==100 : !v.isOnFire()) &&
                Math.abs(motion.z-(push ? 1 : 0))<.001 && Math.abs(motion.x)<.001,
                stage+" fire="+v.getRemainingFireTicks()+" movement="+motion);
    }
    private static void original(GameTestHelper h,ServerPlayer p,ItemStack s,boolean fire,boolean push) {
        p.setItemInHand(MAIN_HAND,s);
        var target=cow(p);
        s.hurtEnemy(target,p);
        check(h,target,fire,push,"original");
    }
    private static void borrowed(GameTestHelper h,ServerPlayer p,boolean fire,boolean push) {
        var target=cow(p);
        MiningGrants.hit(p,target);
        check(h,target,fire,push,"borrowed");
    }

    @GameTest(template="arena",batch="hit_parts",timeoutTicks=120)
    public static void flameAndForceChangeHandsIndependently(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            var s=sword();
            ConceptRules.write(s).putString("mode","parts_first");
            p.setItemInHand(MAIN_HAND,s);
            var first=cow(p);
            p.attack(first);
            h.assertTrue(first.isOnFire(),"Native attack failed");
            var source=held(p,s);
            var stick=new ItemStack(Items.STICK);
            give(h,held(p,stick),take(h,source,"hit_fire/item"));
            original(h,p,s,false,true);
            give(h,ConceptRules.entity(p,q),take(h,source,"hit_push/item"));
            original(h,p,s,false,false);
            p.setItemInHand(MAIN_HAND,stick);
            borrowed(h,p,true,false);
            var second=cow(p);
            p.attack(second);
            h.assertTrue(second.getRemainingFireTicks()==100,"Stick attack failed");
            q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            var east=cow(q);
            east.moveTo(q.getX()+1,q.getY(),q.getZ(),0,0);
            MiningGrants.hit(q,east);
            h.assertTrue(!east.isOnFire() && Math.abs(east.getDeltaMovement().x-1)<.001
                    && Math.abs(east.getDeltaMovement().z)<.001,"Stale angle "+east.getDeltaMovement());
            System.out.println("HIT_SPLIT actual_attack=learned original=push_then_none stick=fire100 friend=east1");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="hit_parts",timeoutTicks=120)
    public static void remainingHitReturnsWithItsHoles(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            var s=sword();
            original(h,p,s,true,true);
            var source=held(p,s);
            var fire=take(h,source,"hit_fire/item");
            var friend=ConceptRules.entity(p,q);
            give(h,friend,take(h,source,"on_hit/item"));
            original(h,p,s,false,false);
            q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            borrowed(h,q,false,true);
            give(h,source,remove(h,friend));
            original(h,p,s,false,true);
            give(h,source,fire);
            h.assertTrue(!ToolRatings.altered(s) && MiningGrants.on(s)==null,"Child pasted instead of restored");
            original(h,p,s,true,true);
            System.out.println("HIT_HOLES child_first=fire parent=push returned=push restored=both");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="hit_parts",timeoutTicks=120)
    public static void cutFromHitPaperAndFromTheFloor(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var s=sword();
            original(h,p,s,true,true);
            var parent=take(h,held(p,s),"on_hit/item");
            var fire=take(h,held(p,parent),"hit_fire/hit/paper");
            h.getLevel().setBlockAndUpdate(pos.below(),Blocks.BRICKS.defaultBlockState());
            var floor=ConceptRules.block(p,pos.below());
            give(h,floor,parent);
            p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            borrowed(h,p,false,true);
            var push=take(h,floor,"hit_push/hit/on_hit");
            borrowed(h,p,false,false);
            give(h,floor,fire);
            borrowed(h,p,true,false);
            var apple=new ItemStack(Items.APPLE);
            give(h,held(p,apple),take(h,floor,"hit_fire/hit/on_hit"));
            give(h,floor,push);
            borrowed(h,p,false,true);
            finish(p,apple);
            h.assertTrue(apple.isEmpty() && p.getRemainingFireTicks()==100,"Meal failed "+p.getRemainingFireTicks());
            System.out.println("HIT_RECUT paper=fire floor=push_then_none_then_fire_then_push apple=fire100");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="hit_parts",timeoutTicks=120)
    public static void hitScopeAndSampleSurviveIsolation(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var s=sword();
            ConceptRules.write(s).putString("mode","scope_isolated");
            var part=ToolRatings.Part.IGNITE;
            h.assertTrue(HitEffects.observed(h.getLevel(),s,part)==null,"Wrong variant");
            original(h,p,s,true,true);
            var saved=new CompoundTag();
            ObservedItemUse.get(h.getLevel()).hits.save(saved);
            var again=new CompoundTag();
            ObservedItemUse.load(saved).hits.save(again);
            h.assertTrue(!saved.isEmpty() && saved.equals(again),"Hit sample lost");
            take(h,held(p,s),"hit_fire/item");
            var primary=cow(p);
            var other=cow(p);
            try {
                HitEffects.call(s,p,primary,true,()->{
                    ToolWorkHooks.ignite(primary,5);
                    ToolWorkHooks.ignite(other,3);
                    throw new IllegalStateException("test");
                });
            } catch (IllegalStateException expected) {
                h.assertTrue("test".equals(expected.getMessage()),"Unexpected exception");
            }
            h.assertTrue(!primary.isOnFire() && other.getRemainingFireTicks()==60,"Wrong victim");
            ToolWorkHooks.ignite(primary,2);
            h.assertTrue(primary.getRemainingFireTicks()==40,"Leaked suppression");
            System.out.println("HIT_SCOPE variant=isolated reload=ok neighbor=60 outside=40");
            h.succeed();
        });
    }

    private static ItemStack sample(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse("iceandfire:"+id)).orElseThrow());
    }
    private static ItemStack status(GameTestHelper h,Focus focus,String slot) {
        var rows=ConceptRules.entries(focus);
        var row=rows.stream().filter(r->!r.severed() && r.keyId().startsWith(ToolRatings.PREFIX+"hit_status/")
                && r.keyId().endsWith("/"+slot)).findFirst()
                .orElseThrow(()->new AssertionError("Missing "+slot+" in "+rows.stream().map(r->r.keyId()).toList()));
        String key=row.keyId().substring(ToolRatings.PREFIX.length());
        var display=HitStatuses.localTitle(row.keyId(),row.title());
        h.assertTrue(!display.contains(" · [") && row.sourceItem().startsWith("iceandfire:"),"Registry token "+display);
        var paper=LAYER.cut(focus,key);
        h.assertTrue(!paper.getHoverName().getString().contains(" · ["),"Raw paper label "+paper.getHoverName());
        h.assertTrue(!paper.isEmpty() && LAYER.cut(focus,key).isEmpty(),"Duplicate "+slot);
        return paper;
    }
    private static void paddleHit(GameTestHelper h,LivingEntity user,boolean slow,boolean nausea,String stage) {
        var target=cow(user);
        if (user instanceof ServerPlayer p) p.attack(target);
        else target.hurt(user.damageSources().mobAttack(user),2);
        var s=target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        var n=target.getEffect(MobEffects.CONFUSION);
        h.assertTrue(target.getHealth()<target.getMaxHealth() &&
                (slow ? s!=null && s.getDuration()==100 && s.getAmplifier()==2 : s==null) &&
                (nausea ? n!=null && n.getDuration()==100 && n.getAmplifier()==2 : n==null),
                stage+" health="+target.getHealth()+" slow="+s+" nausea="+n);
    }

    @GameTest(template="arena",batch="hit_status",timeoutTicks=140)
    public static void oneStatusThroughFiveCarriers(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            var mob=EntityType.ZOMBIE.create(h.getLevel());
            mob.moveTo(p.getX(),p.getY(),p.getZ()+3,0,0);
            var original=sample("hippocampus_slapper");
            p.setItemInHand(MAIN_HAND,original);
            paddleHit(h,p,true,true,"native");
            var src=held(p,original);
            var ticket=status(h,src,"target/minecraft:nausea");
            String key=ConceptRules.key(ticket);
            paddleHit(h,p,true,false,"remaining");
            var friend=ConceptRules.entity(p,q);
            var animal=ConceptRules.entity(p,mob);
            give(h,friend,ticket);
            q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            paddleHit(h,q,false,true,"friend");
            give(h,animal,take(h,friend,"take/hit_status"));
            paddleHit(h,q,false,false,"friend detached");
            paddleHit(h,mob,false,true,"mob");
            var stick=new ItemStack(Items.STICK);
            give(h,held(p,stick),take(h,animal,"take/hit_status"));
            paddleHit(h,mob,false,false,"mob detached");
            stick=com.abovethememe.port.StackData.load(com.abovethememe.port.StackData.serializeNBT(stick));
            p.setItemInHand(MAIN_HAND,stick);
            paddleHit(h,p,false,true,"stick restored");
            var floor=ConceptRules.block(p,pos.below());
            h.getLevel().setBlockAndUpdate(pos.below(),Blocks.BRICKS.defaultBlockState());
            give(h,floor,take(h,held(p,stick),"take/hit_status"));
            h.assertTrue(MiningGrants.on(stick)==null,"Stick kept copy");
            p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            paddleHit(h,p,false,true,"floor");
            paddleHit(h,q,false,false,"other floor");
            var apple=new ItemStack(Items.APPLE);
            var moved=take(h,floor,"take/hit_status");
            h.assertTrue(key.equals(ConceptRules.key(moved)),"Ticket changed between hosts");
            give(h,held(p,apple),moved);
            paddleHit(h,p,false,false,"floor detached");
            var food=held(p,apple);
            var restored=take(h,food,"take/hit_status");
            h.assertTrue(key.equals(ConceptRules.key(restored)) && MiningGrants.on(apple)==null,"Apple kept copy");
            give(h,src,restored);
            p.setItemInHand(MAIN_HAND,original);
            paddleHit(h,p,true,true,"returned after five hosts");
            h.assertTrue(!ToolRatings.altered(original) && MiningGrants.on(original)==null,"Missing original");
            give(h,food,status(h,src,"target/minecraft:nausea"));
            finish(p,apple);
            var n=p.getEffect(MobEffects.CONFUSION);
            h.assertTrue(apple.isEmpty() && n!=null && n.getDuration()==100 && n.getAmplifier()==2 &&
                    !p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),"Meal delivered wrong status "+n);
            System.out.println("STATUS_FIVE native=slow+nausea kept=slow nauseaIII=100 friend>zombie>saved_stick>floor>apple>original restored=both recut=meal old_hosts=off");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="hit_status",timeoutTicks=140)
    public static void mealRolesReachTheAnimalAndLeaveItsFeederAlone(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var original=sample("hippocampus_slapper");
            p.setItemInHand(MAIN_HAND,original);
            paddleHit(h,p,true,true,"learn feed");
            var wheat=new ItemStack(Items.WHEAT);
            give(h,held(p,wheat),status(h,held(p,original),"target/minecraft:slowness"));
            p.setItemInHand(MAIN_HAND,wheat);
            var animal=cow(p);
            h.assertTrue(animal.interact(p,MAIN_HAND).consumesAction() && wheat.isEmpty(),"Feed failed");
            var received=animal.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            h.assertTrue(received!=null && received.getDuration()==100 && received.getAmplifier()==2 &&
                    !animal.hasEffect(MobEffects.CONFUSION) && !p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
                    "Wrong feed recipient or extra effect "+received);
            p.setItemInHand(MAIN_HAND,original);
            paddleHit(h,p,false,true,"feeding consumed slowness");
            System.out.println("STATUS_FEED wheat=cow slowIII=100 feeder=clear original=nausea");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="hit_status",timeoutTicks=140)
    public static void sameKindHolesReturnOneByOne(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var original=sample("hippocampus_slapper");
            p.setItemInHand(MAIN_HAND,original);
            paddleHit(h,p,true,true,"native");
            var src=held(p,original);
            var nausea=status(h,src,"target/minecraft:nausea");
            var whole=take(h,src,"on_hit/item");
            var slow=status(h,held(p,whole),"target/minecraft:slowness");
            var self=ConceptRules.self(p);
            give(h,self,whole);
            p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            paddleHit(h,p,false,false,"both severed");
            give(h,self,nausea);
            paddleHit(h,p,false,true,"only nausea");
            var again=status(h,self,"target/minecraft:nausea");
            give(h,src,remove(h,self));
            p.setItemInHand(MAIN_HAND,original);
            paddleHit(h,p,false,false,"holes lost");
            give(h,src,slow);
            paddleHit(h,p,true,false,"only slow");
            give(h,src,again);
            paddleHit(h,p,true,true,"both restored");
            h.assertTrue(!ToolRatings.altered(original) && MiningGrants.on(original)==null,"Dangling status marker");
            System.out.println("STATUS_HOLES native>paper>body>original none>nausea>none>slow>both grants=none");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="hit_status",timeoutTicks=140)
    public static void sameEffectOnTwoParticipantsAndRejectedAttempt(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var item=sample("hippocampus_slapper");
            ConceptRules.write(item).putString("mode","status_roles");
            p.setItemInHand(MAIN_HAND,item);
            var target=cow(p);
            var neighbor=cow(p);
            target.addEffect(new MobEffectInstance(MobEffects.REGENERATION,500,3));
            HitEffects.call(item,p,target,true,()->{
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,80),p);
                p.forceAddEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,173,2,true,false,true),p);
                neighbor.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,60));
                target.addEffect(new MobEffectInstance(MobEffects.REGENERATION,20,1));
                return true;
            });
            var slots=HitEffects.statuses(h.getLevel(),item);
            h.assertTrue(slots.equals(java.util.Set.of("target/minecraft:speed","user/minecraft:speed")),
                    "Wrong participants "+slots);
            var saved=new CompoundTag();
            ObservedItemUse.get(h.getLevel()).hits.save(saved);
            var again=new CompoundTag();
            ObservedItemUse.load(saved).hits.save(again);
            h.assertTrue(saved.equals(again),"Status sample lost");
            p.removeEffect(MobEffects.MOVEMENT_SPEED);
            var paper=status(h,held(p,item),"user/minecraft:speed");
            var fresh=cow(p);
            HitEffects.call(item,p,fresh,true,()->{
                p.forceAddEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,173),p);
                fresh.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,80),p);
                return true;
            });
            h.assertTrue(!p.hasEffect(MobEffects.MOVEMENT_SPEED) && fresh.hasEffect(MobEffects.MOVEMENT_SPEED),
                    "Suppressed wrong role");
            var q=player(h,p.blockPosition().east(2));
            give(h,ConceptRules.entity(p,q),paper);
            q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            var victim=cow(q);
            q.attack(victim);
            var applied=q.getEffect(MobEffects.MOVEMENT_SPEED);
            h.assertTrue(applied!=null && applied.getDuration()==173 && applied.getAmplifier()==2 &&
                    applied.isAmbient() && !applied.isVisible() && applied.showIcon() &&
                    !victim.hasEffect(MobEffects.MOVEMENT_SPEED),"Flags or recipient lost "+applied);
            System.out.println("STATUS_ROLE target=80 user=173 flags=kept rejected=ignored neighbor=ignored reload=ok");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="hit_status",timeoutTicks=140)
    public static void frostStatusRetainsItsRegistryIdentity(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var item=sample("dragonbone_sword_ice");
            p.setItemInHand(MAIN_HAND,item);
            var first=cow(p);
            item.hurtEnemy(first,p);
            var id=ResourceLocation.tryParse("iceandfire:frozen");
            var frozen=BuiltInRegistries.MOB_EFFECT.get(id);
            String slot=frozen!=null ? "target/iceandfire:frozen" : "target/minecraft:mining_fatigue";
            var paper=status(h,held(p,item),slot);
            var second=cow(p);
            item.hurtEnemy(second,p);
            var stick=new ItemStack(Items.STICK);
            give(h,held(p,stick),paper);
            p.setItemInHand(MAIN_HAND,stick);
            var third=cow(p);
            MiningGrants.hit(p,third);
            var effect=frozen!=null ? com.abovethememe.port.Port.effect(frozen) : MobEffects.DIG_SLOWDOWN;
            var before=first.getEffect(effect);
            var after=third.getEffect(effect);
            h.assertTrue(before!=null && after!=null && before.getDuration()==after.getDuration() &&
                    before.getAmplifier()==after.getAmplifier() && !second.hasEffect(effect) &&
                    second.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && !third.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
                    "Wrong frost channel "+slot+" before="+before+" after="+after);
            System.out.println("STATUS_FROST "+slot+" duration="+after.getDuration()+" kept_slow=true");
            h.succeed();
        });
    }
}

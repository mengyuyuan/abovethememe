package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import com.abovethememe.core.resonance.ActionMedia;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.CloudImpactGameTest.poison;
import static com.abovethememe.core.conceptknife.CloudImpactGameTest.slow;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Throw real lingering potions at the ground. Add the cow only after the bottle breaks. */
final class CloudImpactGameTestCases {
    private static final String POISON="target/minecraft:poison@shot/use/minecraft:potion";
    private static final String SLOW="target/minecraft:slowness@shot/use/minecraft:potion";
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer actor,other;

    CloudImpactGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(4,4,4));
        actor=player(h,pos);
        other=player(h,pos.south(3));
        for (var p:java.util.List.of(actor,other)) {
            var tile=p.blockPosition().below();
            level.setBlockAndUpdate(tile,Blocks.BRICKS.defaultBlockState());
        }
    }

    private ThrownPotion toss(ServerPlayer owner,ItemStack bottle) {
        owner.setItemInHand(MAIN_HAND,bottle);
        owner.setXRot(90);
        bottle.use(level,owner,MAIN_HAND);
        var shots=level.getEntitiesOfClass(ThrownPotion.class,owner.getBoundingBox().inflate(2),
                shot->!shot.isRemoved() && shot.getOwner()==owner);
        h.assertTrue(shots.size()==1 && shots.get(0).getItem().is(Items.LINGERING_POTION),
                "Missing real lingering bottle "+shots);
        h.assertTrue(bottle.isEmpty()!=owner.getAbilities().instabuild,"Bottle consumption changed");
        return shots.get(0);
    }

    private AreaEffectCloud land(ThrownPotion shot) {
        var owner=shot.getOwner();
        for (int i=0;i<10 && !shot.isRemoved();i++) level.tickNonPassenger(shot);
        var clouds=level.getEntitiesOfClass(AreaEffectCloud.class,shot.getBoundingBox().inflate(3),
                cloud->!cloud.isRemoved() && cloud.getOwner()==owner);
        h.assertTrue(shot.isRemoved() && clouds.size()==1 && !VanillaAndForgeCloud.isReplay(clouds.get(0)),
                "Bottle did not produce its own cloud "+clouds);
        return clouds.get(0);
    }

    private Cow cow(double x,double y,double z) {
        var v=EntityType.COW.create(level);
        v.moveTo(x,y,z,0,0);
        h.assertTrue(level.addFreshEntity(v),"Missing cow");
        return v;
    }

    private int pulse(AreaEffectCloud cloud,boolean poison,boolean slow) {
        var v=cow(cloud.getX(),cloud.getY(),cloud.getZ());
        try {
            for (int i=0;i<9;i++) level.tickNonPassenger(cloud);
            h.assertTrue(!v.hasEffect(MobEffects.POISON) && !v.hasEffect(MobEffects.MOVEMENT_SLOWDOWN),
                    "Cloud skipped its wait time");
            for (int i=0;i<6;i++) level.tickNonPassenger(cloud);
            var dose=v.getEffect(MobEffects.POISON);
            var chill=v.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            h.assertTrue(!cloud.isRemoved() && (poison ? dose!=null && dose.getAmplifier()==0 : dose==null)
                    && (slow ? chill!=null && chill.getAmplifier()==0 : chill==null),
                    "Expected poison="+poison+" slow="+slow+" got "+dose+" / "+chill);
            return dose==null ? 0 : dose.getDuration();
        } finally {
            v.discard();
            cloud.discard();
        }
    }

    private String slot(ItemStack stack,String prefix) {
        var all=HitEffects.slots(level,stack,Part.SHOT_STATUS);
        var match=all.stream().filter(key->key.equals(prefix) || key.startsWith(prefix+"#")).toList();
        h.assertTrue(match.size()==1,"Missing "+prefix+" in "+all);
        return match.get(0);
    }

    private ItemStack cut(ItemStack bottle) {
        return take(h,held(actor,bottle),"shot_status/item",slot(bottle,POISON));
    }

    void transfer() {
        int ticks=pulse(land(toss(actor,poison())),true,false);
        // The demonstrated bottle has already been consumed in survival.
        var bottle=poison();
        var paper=cut(bottle);
        actor.setGameMode(GameType.CREATIVE);
        pulse(land(toss(actor,bottle)),false,false);
        var stick=new ItemStack(Items.STICK);
        give(h,held(actor,stick),reload(paper));
        stick=reload(stick);
        other.setItemInHand(MAIN_HAND,stick);
        other.setYRot(-90);
        other.setYHeadRot(-90);
        var v=cow(other.getX()+3,other.getEyeY()-.8,other.getZ());
        try {
            h.assertTrue(ConceptKnifeDispatcher.findAimedLiving(level,other,32)==v,"Missing stick target");
            stick.use(level,other,MAIN_HAND);
            var dose=v.getEffect(MobEffects.POISON);
            h.assertTrue(dose!=null && dose.getAmplifier()==0 && dose.getDuration()==ticks && !other.hasEffect(MobEffects.POISON),
                    "Wrong graft dose "+dose+" expected "+ticks);
            h.assertTrue(level.getEntitiesOfClass(ThrownPotion.class,other.getBoundingBox().inflate(5)).isEmpty()
                    && level.getEntitiesOfClass(AreaEffectCloud.class,other.getBoundingBox().inflate(5)).isEmpty(),
                    "Status also replayed the bottle or cloud");
        } finally { v.discard(); }
        give(h,held(actor,bottle),take(h,held(actor,stick),"take/shot_status",""));
        h.assertTrue(!ToolRatings.altered(bottle) && MiningGrants.on(stick)==null,"Return left a cut or graft");
        actor.setGameMode(GameType.SURVIVAL);
        h.assertTrue(pulse(land(toss(actor,bottle)),true,false)==ticks,"Returned dose changed");
        pass("TRANSFER real ground_hit=1 survival_consumed=1 new_bottle=1 poison="+ticks+"/0/"+ticks+" stick="+ticks);
    }

    void mixtures() {
        pulse(land(toss(actor,CloudImpactGameTest.custom(240))),true,true);
        var bottle=CloudImpactGameTest.custom(240);
        h.assertTrue(slot(bottle,POISON).equals(POISON+CloudImpactGameTest.legacyMode()),
                "Existing potion ticket would no longer match");
        slot(bottle,SLOW);
        for (var different:java.util.List.of(poison(),CloudImpactGameTest.custom(360)))
            h.assertTrue(HitEffects.slots(level,different,Part.SHOT_STATUS).stream().noneMatch(k->k.startsWith(SLOW)),
                    "Custom effects leaked to a different dose");
        var paper=cut(bottle);
        actor.setGameMode(GameType.CREATIVE);
        bottle=reload(bottle);
        pulse(land(toss(actor,bottle)),false,true);
        give(h,held(actor,bottle),reload(paper));
        pulse(land(toss(actor,bottle)),true,true);
        pass("MIX real custom_240=1 custom_360=0 plain=0 ticket_035=1 poison=1/0/1 slow=1/1/1");
    }

    void snapshot() {
        pulse(land(toss(actor,poison())),true,false);
        var bottle=poison();
        actor.setGameMode(GameType.CREATIVE);
        var alreadyFlying=toss(actor,bottle);
        var paper=cut(bottle);
        pulse(land(alreadyFlying),true,false);
        var alreadyLanded=land(toss(actor,bottle));
        give(h,held(actor,bottle),paper);
        pulse(alreadyLanded,false,false);
        pulse(land(toss(actor,bottle)),true,false);
        pulse(land(toss(other,slow())),false,true);
        slot(slow(),SLOW);
        h.assertTrue(HitEffects.slots(level,slow(),Part.SHOT_STATUS).stream().noneMatch(key->key.startsWith(POISON))
                && HitEffects.slots(level,poison(),Part.SHOT_STATUS).stream().noneMatch(key->key.startsWith(SLOW)),
                "Lingering recipes shared their observed effects");
        pass("SNAPSHOT real cut_after_throw=1 restore_after_land=0 next=1 slowness=1 distinct_recipes=1");
    }

    private AreaEffectCloud controlled(ServerPlayer owner) {
        var cloud=EntityType.AREA_EFFECT_CLOUD.create(level);
        cloud.setOwner(owner);
        cloud.setPos(actor.position());
        cloud.setWaitTime(10);
        cloud.setRadius(3);
        cloud.addEffect(new MobEffectInstance(MobEffects.POISON,80));
        h.assertTrue(level.addFreshEntity(cloud),"Controlled cloud spawn");
        return cloud;
    }

    void owners() {
        pulse(land(toss(actor,poison())),true,false);
        var bottle=poison();
        var paper=cut(bottle);
        actor.setGameMode(GameType.CREATIVE);
        var shot=toss(actor,bottle);
        // Same callback, coordinates and status. Only one cloud belongs to the projectile's owner.
        var clouds=new AreaEffectCloud[2];
        var previous=ActionMedia.swapEmitter(shot);
        try {
            FlightImpact.tick(shot,()->{
                clouds[0]=controlled(other);
                clouds[1]=controlled(actor);
            });
        } finally {
            ActionMedia.swapEmitter(previous);
            shot.discard();
        }
        pulse(clouds[0],true,false);
        pulse(clouds[1],false,false);
        pulse(land(toss(other,poison())),true,false);
        give(h,held(actor,bottle),paper);
        pass("OWNERS controlled same_tick=1 foreign=1 own=0 real_other_bottle=1");
    }

    private void pass(String result) {
        System.out.println("CLOUD_IMPACT_"+result);
        h.succeed();
    }
}

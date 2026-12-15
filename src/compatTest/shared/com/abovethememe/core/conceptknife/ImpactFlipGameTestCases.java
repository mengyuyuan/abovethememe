package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.HealingGameTest.bottle;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.duration;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** Real splash medicine and Ice and Fire arrows. Each hit gets a new witness,
 * so a previous hit's invulnerability window cannot mask a duplicate. */
final class ImpactFlipGameTestCases {
    private static final String HYDRA="iceandfire:hydra_arrow";
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer owner,user;

    ImpactFlipGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(4,4,3));
        owner=player(h,pos);
        user=player(h,pos.south(5));
        user.setYRot(-90);
        user.setYHeadRot(-90);
        level.setBlockAndUpdate(pos.below(),Blocks.BRICKS.defaultBlockState());
    }

    private void flip(Focus from,String kind,boolean reverse) {
        String prefix=DirectionRules.EDIT+kind+":"+(reverse ? 0 : 1)+":";
        var all=ConceptRules.entries(from);
        var entries=all.stream().filter(e->!e.severed() && e.keyId().startsWith(prefix)).toList();
        h.assertTrue(entries.size()==1,"Expected one "+prefix+" in "+all.stream().map(e->e.keyId()).toList());
        String request=entries.get(0).keyId()+(reverse ? "/1" : "/0");
        h.assertTrue(ActionRoutes.configure(from,request),"Rejected "+request);
        h.assertTrue(!ActionRoutes.configure(from,request),"Stale direction edit accepted twice");
    }

    private ThrownPotion launch(ItemStack potion) {
        owner.setXRot(90);
        owner.setItemInHand(MAIN_HAND,potion);
        potion.use(level,owner,MAIN_HAND);
        var shots=level.getEntitiesOfClass(ThrownPotion.class,owner.getBoundingBox().inflate(2),
                shot->!shot.isRemoved() && shot.getOwner()==owner);
        h.assertTrue(shots.size()==1 && potion.isEmpty()!=owner.getAbilities().instabuild,"Wrong launch or cost");
        var shot=shots.get(0);
        shot.setPos(owner.getX(),owner.getY()+.2,owner.getZ());
        shot.setDeltaMovement(0,-.6,0);
        return shot;
    }

    private void dose(ThrownPotion shot,int delta) {
        var cow=EntityType.COW.create(level);
        cow.moveTo(owner.getX(),owner.getY(),owner.getZ(),0,0);
        cow.setHealth(5);
        var undead=EntityType.ZOMBIE.create(level);
        undead.moveTo(owner.getX()+1,owner.getY(),owner.getZ(),0,0);
        h.assertTrue(level.addFreshEntity(cow) && level.addFreshEntity(undead),"Missing potion witnesses");
        try {
            level.tickNonPassenger(shot);
            h.assertTrue(shot.isRemoved() && cow.getHealth()==5+delta && undead.getHealth()<undead.getMaxHealth(),
                    "Expected splash delta "+delta+" and undead damage, got "+cow.getHealth()+"/"+undead.getHealth());
            if (delta<0) h.assertTrue(cow.getLastHurtByMob()==owner,"Lost splash owner");
            else h.assertTrue(cow.getLastDamageSource()==null,"Splash also damaged living target");
        } finally {
            cow.discard();
            undead.discard();
            if (!shot.isRemoved()) shot.discard();
        }
    }

    private Cow aimed() {
        var cow=EntityType.COW.create(level);
        cow.moveTo(user.getX()+3,user.getEyeY()-cow.getEyeHeight(),user.getZ(),0,0);
        h.assertTrue(level.addFreshEntity(cow) && ConceptKnifeDispatcher.findAimedLiving(level,user,32)==cow,
                "No visible target");
        return cow;
    }

    // Limit simulated eviction to this one record in the isolated test world.
    // The production history deliberately exposes no mutation API.
    private void evict(String key) {
        try {
            var field=HitEffects.History.class.getDeclaredField("values");
            field.setAccessible(true);
            var records=(java.util.Map<?,?>)field.get(ObservedItemUse.get(level).hits);
            h.assertTrue(records.remove(key)!=null,"No stored profile "+key);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    void splash() {
        dose(launch(bottle(Items.SPLASH_POTION)),4);
        var donor=bottle(Items.SPLASH_POTION);
        var from=held(owner,donor);
        owner.setGameMode(GameType.CREATIVE);
        String slot="target/heal"+FlightImpact.suffix(donor,Part.USE_SHOT,"minecraft:potion");
        var old=launch(donor);
        var paper=take(h,from,"shot_heal/item",slot);
        String ticket=ConceptRules.key(paper);
        flip(held(owner,paper),"heal",true);
        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),reload(paper));
        stick=reload(stick);
        user.setItemInHand(MAIN_HAND,stick);
        user.setHealth(8);
        var target=aimed();
        try {
            target.setHealth(6);
            stick.use(level,user,MAIN_HAND);
            h.assertTrue(target.getHealth()==2 && target.getLastHurtByMob()==user && user.getHealth()==8,
                    "Wrong dose or owner after transfer "+target.getHealth());
            flip(held(owner,stick),"heal",false);
            target.setHealth(8);
            stick.use(level,user,MAIN_HAND);
            h.assertTrue(target.getHealth()==target.getMaxHealth() && user.getHealth()==8,"Healing cap or role lost");
            flip(held(owner,stick),"heal",true);
        } finally { target.discard(); }
        dose(old,4);
        var muted=launch(donor);
        var back=take(h,held(owner,stick),"take/shot_heal","");
        h.assertTrue(ConceptRules.key(back).equals(ticket) && MiningGrants.on(stick)==null,"Changed dose ticket");
        give(h,from,reload(back));
        dose(muted,0);
        // Simulate eviction of this profile alone. A flipped cast must still
        // teach the healing channel, not add a second source of damage.
        String key=FlightImpact.profile(donor,Part.SHOT_HEAL)+ReleaseSamples.suffix(slot);
        evict(key);
        dose(launch(donor),-4);
        h.assertTrue(HitEffects.observed(level,donor,Part.SHOT_HEAL,slot)!=null,"Lost reversed splash after re-observation");
        var reversed=launch(donor);
        var again=take(h,from,"shot_heal/item",slot);
        flip(held(owner,again),"heal",false);
        give(h,from,reload(again));
        dose(reversed,-4);
        owner.setGameMode(GameType.SURVIVAL);
        dose(launch(donor),4);
        System.out.println("IMPACT_FLIP_SPLASH native=4/0/-4/4 stick=-4/capped owner=new undead=kept in_flight=4/0/-4 relearn=1");
        h.succeed();
    }

    private float hit(ItemStack bow,int sign) {
        var cow=EntityType.COW.create(level);
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(64);
        cow.setHealth(32);
        cow.moveTo(owner.getX(),owner.getEyeY()-.8,owner.getZ()+2,180,0);
        h.assertTrue(level.addFreshEntity(cow),"Missing arrow witness");
        owner.setHealth(8);
        owner.setItemInHand(MAIN_HAND,bow);
        int ammo=owner.getOffhandItem().getCount(),wear=bow.getDamageValue();
        bow.use(level,owner,MAIN_HAND);
        h.assertTrue(owner.getUseItem()==bow,"Failed to draw");
        bow.releaseUsing(level,owner,duration(bow,owner)-9);
        owner.stopUsingItem();
        h.assertTrue(owner.getOffhandItem().getCount()==ammo-1 && bow.getDamageValue()==wear+1,"Lost bow costs");
        var shots=level.getEntitiesOfClass(AbstractArrow.class,owner.getBoundingBox().inflate(2),
                a->!a.isRemoved() && a.getOwner()==owner && HYDRA.equals(BuiltInRegistries.ENTITY_TYPE.getKey(a.getType()).toString()));
        h.assertTrue(shots.size()==1,"Wrong hydra projectile count");
        var arrow=shots.get(0);
        try {
            // Normalize speed between shots. Vanilla computes arrow damage from velocity at contact.
            arrow.setDeltaMovement(0,0,1.2);
            for (int i=0;i<8 && !arrow.isRemoved();i++) level.tickNonPassenger(arrow);
            float delta=cow.getHealth()-32;
            var poison=cow.getEffect(MobEffects.POISON);
            h.assertTrue(Math.signum(delta)==sign && poison!=null && poison.getDuration()==300
                    && owner.getHealth()==13,"Arrow delta="+delta+" poison="+poison+" shooter="+owner.getHealth());
            var source=cow.getLastDamageSource();
            h.assertTrue(sign<0 ? source!=null && source.is(DamageTypes.ARROW)
                    && source.getDirectEntity()==arrow && source.getEntity()==owner : source==null,
                    "Wrong arrow attribution or extra hurt "+source);
            return delta;
        } finally {
            cow.discard();
            if (!arrow.isRemoved()) arrow.discard();
        }
    }

    void hydra() {
        var ammo=tool(HYDRA);
        ammo.setCount(5);
        owner.setItemInHand(OFF_HAND,ammo);
        // Forge dragonbone bows only accept the mod's own dragonbone arrow tag.
        var bow=tool("iceandfire:dragonbone_bow");
        owner.setItemInHand(MAIN_HAND,bow);
        if (!owner.getProjectile(bow).is(ammo.getItem())) bow=new ItemStack(Items.BOW);
        ConceptRules.write(bow).putString("mode","hydra_flip_"+owner.getStringUUID());
        var from=held(owner,bow);
        float amount=-hit(bow,-1);
        String slot="target/minecraft:arrow"+FlightImpact.suffix(bow,Part.RELEASE_SHOT,HYDRA);
        var paper=take(h,from,"shot_damage/item",slot);
        hit(bow,0);
        flip(held(owner,paper),"harm",true);
        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),reload(paper));
        stick=reload(stick);
        user.setItemInHand(MAIN_HAND,stick);
        user.setHealth(6);
        var target=aimed();
        try {
            target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(64);
            target.setHealth(32);
            stick.use(level,user,MAIN_HAND);
            h.assertTrue(target.getHealth()==32+amount && target.getLastDamageSource()==null
                    && target.getActiveEffects().isEmpty() && user.getHealth()==6,"Wrong detached arrow heal");
            flip(held(owner,stick),"harm",false);
            stick.use(level,user,MAIN_HAND);
            var damage=target.getLastDamageSource();
            h.assertTrue(target.getHealth()==32 && damage!=null && damage.is(DamageTypes.ARROW)
                    && damage.getEntity()==user && target.getActiveEffects().isEmpty(),"Lost arrow type or new wielder");
            flip(held(owner,stick),"harm",true);
        } finally { target.discard(); }
        give(h,from,reload(take(h,held(owner,stick),"take/shot_damage","")));
        String key=FlightImpact.profile(bow,Part.SHOT_DAMAGE)+ReleaseSamples.suffix(slot);
        evict(key);
        h.assertTrue(hit(bow,1)==amount,"Changed arrow dose on reversed return");
        h.assertTrue(HitEffects.observed(level,bow,Part.SHOT_HEAL,"target/heal"+ReleaseSamples.suffix(slot))==null,
                "Learned the replacement heal as a second dose");
        var again=take(h,from,"shot_damage/item",slot);
        flip(held(owner,again),"harm",false);
        give(h,from,reload(again));
        h.assertTrue(hit(bow,-1)==-amount && MiningGrants.on(stick)==null && !ToolRatings.altered(bow),
                "Arrow damage did not restore cleanly");
        System.out.println("IMPACT_FLIP_HYDRA real="+amount+" native=damage/0/heal/damage stick=heal/arrow poison=300 shooter=5 ammo=4 wear=4 relearn=1");
        h.succeed();
    }
}

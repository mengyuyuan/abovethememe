package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.duration;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

final class HydraImpactGameTestCases {
    private static final String HYDRA="iceandfire:hydra_arrow";

    private static LivingEntity target(GameTestHelper h,ServerPlayer p) {
        var cow=h.spawn(EntityType.COW,h.relativePos(p.blockPosition().south(2)));
        cow.moveTo(p.getX(),p.getEyeY()-.8,p.getZ()+2,180,0);
        return cow;
    }

    private static void check(GameTestHelper h,LivingEntity cow,ServerPlayer p,boolean poison,boolean damage) {
        var dose=cow.getEffect(MobEffects.POISON);
        h.assertTrue(poison ? dose!=null && dose.getDuration()==300 && dose.getAmplifier()==0 : dose==null,
                "Expected poison="+poison+", got "+dose);
        var hit=cow.getLastDamageSource();
        h.assertTrue(damage ? cow.getHealth()<cow.getMaxHealth() && hit!=null && hit.is(DamageTypes.ARROW)
                && hit.getEntity()==p : cow.getHealth()==cow.getMaxHealth(),
                "Expected arrow damage="+damage+" from "+p+", got "+hit+" hp="+cow.getHealth());
    }

    private static float shoot(GameTestHelper h,ServerPlayer p,ItemStack item,Part cut) {
        var level=h.getLevel();
        var cow=target(h,p);
        p.setItemInHand(MAIN_HAND,item);
        int ammo=p.getOffhandItem().getCount(),wear=item.getDamageValue();
        item.use(level,p,MAIN_HAND);
        if (!item.is(Items.STICK)) {
            h.assertTrue(p.getUseItem()==item,"Failed to draw "+item);
            // A short draw avoids a lethal critical hit and keeps the status measurable.
            item.releaseUsing(level,p,duration(item,p)-9);
            p.stopUsingItem();
            h.assertTrue(p.getOffhandItem().getCount()==ammo-1 && item.getDamageValue()==wear+1,"Lost native shot costs");
        }
        var shots=level.getEntitiesOfClass(AbstractArrow.class,p.getBoundingBox().inflate(2),
                a->!a.isRemoved() && a.getOwner()==p && HYDRA.equals(BuiltInRegistries.ENTITY_TYPE.getKey(a.getType()).toString()));
        h.assertTrue(shots.size()==1,"Expected a real hydra arrow, got "+shots);
        var shot=shots.get(0);
        for (int i=0;i<8 && !shot.isRemoved();i++) level.tickNonPassenger(shot);
        check(h,cow,p,cut!=Part.SHOT_STATUS,cut!=Part.SHOT_DAMAGE);
        if (cut!=Part.SHOT_DAMAGE)
            h.assertTrue(cow.getLastDamageSource().getDirectEntity()==shot,"Arrow lost direct source");
        float dealt=cow.getMaxHealth()-cow.getHealth();
        cow.discard();
        if (!shot.isRemoved()) shot.discard();
        return dealt;
    }

    private static ItemStack bow(ServerPlayer p,String mode) {
        var ammo=tool(HYDRA);
        ammo.setCount(4);
        p.setItemInHand(OFF_HAND,ammo);
        var bow=tool("iceandfire:dragonbone_bow");
        p.setItemInHand(MAIN_HAND,bow);
        // The Forge 2.1.13 dragon_arrows tag only includes dragonbone arrows.
        if (!p.getProjectile(bow).is(ammo.getItem())) bow=new ItemStack(Items.BOW);
        ConceptRules.write(bow).putString("mode","hydra_"+mode);
        return bow;
    }

    private static ItemStack detach(GameTestHelper h,ServerPlayer p,ItemStack bow,Part part) {
        String prefix="target/minecraft:"+(part==Part.SHOT_STATUS ? "poison" : "arrow")+"@shot/release/"+HYDRA;
        var slots=HitEffects.slots(h.getLevel(),bow,part);
        var matches=slots.stream().filter(slot->slot.equals(prefix) || slot.startsWith(prefix+"#")).toList();
        h.assertTrue(matches.size()==1,"Missing "+prefix+" in "+slots);
        return take(h,held(p,bow),part.name+"/item",matches.get(0));
    }

    private static void healingShot(GameTestHelper h,ServerPlayer owner,ItemStack bow,boolean active) {
        owner.setHealth(8);
        shoot(h,owner,bow,active ? null : Part.SHOT_HEAL);
        h.assertTrue(owner.getHealth()==(active ? 13 : 8),"Hydra heal changed "+owner.getHealth());
    }

    static void healing(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(4,4,2));
        var p=player(h,pos);
        var q=player(h,pos.east(3));
        var bow=bow(p,"heal");
        var from=held(p,bow);
        healingShot(h,p,bow,true);
        var slot="user/heal"+FlightImpact.suffix(bow,Part.RELEASE_SHOT,HYDRA);
        var paper=take(h,from,"shot_heal/item",slot);
        healingShot(h,p,bow,false);
        var stick=new ItemStack(Items.STICK);
        give(h,held(p,stick),reload(paper));
        stick=reload(stick);
        q.setItemInHand(MAIN_HAND,stick);
        q.setHealth(6);
        stick.use(h.getLevel(),q,MAIN_HAND);
        h.assertTrue(q.getHealth()==11 && p.getHealth()==8 && q.getActiveEffects().isEmpty()
                && h.getLevel().getEntitiesOfClass(AbstractArrow.class,q.getBoundingBox().inflate(3)).isEmpty(),
                "Healing followed old owner, applied status, or spawned an arrow");
        give(h,from,take(h,held(p,stick),"take/shot_heal",""));
        stick.use(h.getLevel(),q,MAIN_HAND);
        h.assertTrue(q.getHealth()==11 && !ToolRatings.altered(bow),"Hydra heal remained on stick");
        healingShot(h,p,bow,true);
        // Detach the entire release, then cut its leech while the release
        // stays on the other player's stick. The next shot must see each edit.
        give(h,held(p,stick),take(h,from,"release_shot/item",HYDRA));
        healingShot(h,q,stick,true);
        var dose=take(h,from,"shot_heal/item",slot);
        healingShot(h,q,stick,false);
        give(h,from,dose);
        healingShot(h,q,stick,true);
        give(h,from,take(h,held(p,stick),"take/release_shot",""));
        h.assertTrue(!ToolRatings.altered(bow) && MiningGrants.on(stick)==null,"Stale launcher or heal");
        System.out.println("MOD_HEAL_HYDRA "+HYDRA+" bow="+BuiltInRegistries.ITEM.getKey(bow.getItem())
                +" owner=5/0/5 stick=5/0 launcher=5/0/5 damage=kept poison=300 wear=3 ammo=3");
        h.succeed();
    }

    static void link(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(4,4,2));
        var p=player(h,pos);
        var q=player(h,pos.east(3));
        var bow=bow(p,"link");
        var from=held(p,bow);
        shoot(h,p,bow,null);
        var stick=new ItemStack(Items.STICK);
        give(h,held(p,stick),take(h,from,"release_shot/item",HYDRA));
        stick=reload(stick);
        float initial=shoot(h,q,stick,null);
        // Keep this exact stick installed. Subsequent arrows must follow changes on the original bow.
        var damage=detach(h,p,bow,Part.SHOT_DAMAGE);
        float cut=shoot(h,q,stick,Part.SHOT_DAMAGE);
        give(h,from,damage);
        float returned=shoot(h,q,stick,null);
        give(h,from,take(h,held(p,stick),"take/release_shot",""));
        h.assertTrue(!ToolRatings.altered(bow),"Returning release and damage left a hole");
        shoot(h,p,bow,null);
        System.out.println("HYDRA_IMPACT_LINK bow="+BuiltInRegistries.ITEM.getKey(bow.getItem())
                +" arrow="+HYDRA+" stickDamage="+initial+"/"+cut+"/"+returned+" poison=1/1/1 returned=both");
        h.succeed();
    }

    static void transfer(GameTestHelper h,Part part) {
        boolean poison=part==Part.SHOT_STATUS;
        var pos=h.absolutePos(new BlockPos(4,4,2));
        var p=player(h,pos);
        var q=player(h,pos.east(3));
        var bow=bow(p,part.name);
        var from=held(p,bow);
        float base=shoot(h,p,bow,null);
        var sheet=detach(h,p,bow,part);
        float after=shoot(h,p,bow,part);
        var stick=new ItemStack(Items.STICK);
        give(h,held(p,stick),reload(sheet));
        stick=reload(stick);
        var other=target(h,q);
        q.setItemInHand(MAIN_HAND,stick);
        q.setXRot(-90);
        stick.use(h.getLevel(),q,MAIN_HAND);
        check(h,other,q,false,false);
        q.setXRot(0);
        stick.use(h.getLevel(),q,MAIN_HAND);
        check(h,other,q,poison,!poison);
        if (!poison) h.assertTrue(other.getMaxHealth()-other.getHealth()==base,"Changed detached arrow dose");
        h.assertTrue(!q.hasEffect(MobEffects.POISON) && q.getHealth()==q.getMaxHealth(),"Miss hit the user");
        other.discard();
        give(h,from,take(h,held(p,stick),"take/"+part.name,""));
        h.assertTrue(!ToolRatings.altered(bow),"Shot cut lingered");
        var fresh=target(h,q);
        stick.use(h.getLevel(),q,MAIN_HAND);
        check(h,fresh,q,false,false);
        fresh.discard();
        float restored=shoot(h,p,bow,null);
        System.out.println("HYDRA_IMPACT_"+(poison ? "POISON" : "DAMAGE")+" bow="+BuiltInRegistries.ITEM.getKey(bow.getItem())
                +" arrow="+HYDRA+" damage="+base+"/"+after+"/"+restored+" poison="+(poison ? "1/0/1" : "1/1/1")
                +" stick=miss/new/removed owner=ok wear="+bow.getDamageValue());
        h.succeed();
    }
}

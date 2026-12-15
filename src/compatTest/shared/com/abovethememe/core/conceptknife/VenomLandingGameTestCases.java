package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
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

/** Move the venom of an actual hydra arrow to a dragonbone bow. Turning the
 * shooter away after release separates a new aim check from real contact. */
final class VenomLandingGameTestCases {
    private static final String HYDRA="iceandfire:hydra_arrow";

    private static Cow witness(GameTestHelper h,ServerPlayer player,int x,int z) {
        var cow=EntityType.COW.create(h.getLevel());
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(64);
        cow.setHealth(64);
        cow.moveTo(player.getX()+x,player.getEyeY()-.8,player.getZ()+z,180,0);
        h.assertTrue(h.getLevel().addFreshEntity(cow),"Missing venom witness");
        return cow;
    }

    private static void check(GameTestHelper h,Cow cow,AbstractArrow shot,ServerPlayer user,boolean venom) {
        var damage=cow.getLastDamageSource();
        h.assertTrue(cow.getHealth()<64 && damage!=null && damage.is(DamageTypes.ARROW)
                && damage.getDirectEntity()==shot && damage.getEntity()==user,"Wrong arrow damage or shooter");
        var dose=cow.getEffect(MobEffects.POISON);
        h.assertTrue(venom ? dose!=null && dose.getDuration()==300 && dose.getAmplifier()==0 : dose==null,
                "Expected venom="+venom+" from "+shot.getType()+", got "+dose);
    }

    private static float shoot(GameTestHelper h,ServerPlayer user,ItemStack bow,boolean hydra,boolean venom) {
        var level=h.getLevel();
        var first=witness(h,user,0,2);
        var second=hydra ? null : witness(h,user,0,4);
        var aside=witness(h,user,-2,0);
        user.setItemInHand(MAIN_HAND,bow);
        user.setYRot(0);
        user.setYHeadRot(0);
        user.setXRot(0);
        int ammo=user.getOffhandItem().getCount(),wear=bow.getDamageValue();
        h.assertTrue(ConceptKnifeDispatcher.findAimedLiving(level,user,32)==first,"No target at draw");
        bow.use(level,user,MAIN_HAND);
        h.assertTrue(user.getUseItem()==bow && !first.hasEffect(MobEffects.POISON),"Venom fired on draw");
        bow.releaseUsing(level,user,duration(bow,user)-9);
        user.stopUsingItem();
        h.assertTrue(user.getOffhandItem().getCount()==ammo-1 && bow.getDamageValue()==wear+1,"Shot costs changed");
        h.assertTrue(!first.hasEffect(MobEffects.POISON),"Venom fired on release");
        String type=hydra ? HYDRA : "iceandfire:dragon_arrow";
        var shots=level.getEntitiesOfClass(AbstractArrow.class,user.getBoundingBox().inflate(2),
                a->!a.isRemoved() && a.getOwner()==user && type.equals(BuiltInRegistries.ENTITY_TYPE.getKey(a.getType()).toString()));
        h.assertTrue(shots.size()==1,"Missing projectile "+type);
        var shot=shots.get(0);
        try {
            if (!hydra) {
                // Keep the actual arrow and its payload. The public NBT reader lets
                // both platforms exercise two real collisions with one projectile.
                var tag=new CompoundTag();
                shot.addAdditionalSaveData(tag);
                tag.putByte("PierceLevel",(byte)1);
                shot.readAdditionalSaveData(tag);
                shot.setOwner(user);
                h.assertTrue(shot.getPierceLevel()==1,"Piercing not active");
            }
            user.setYRot(90);
            user.setYHeadRot(90);
            h.assertTrue(ConceptKnifeDispatcher.findAimedLiving(level,user,32)==aside,"No decoy after release");
            shot.setDeltaMovement(0,0,1.2);
            for (int i=0;i<8 && !shot.isRemoved();i++) level.tickNonPassenger(shot);
            check(h,first,shot,user,venom);
            if (second!=null) check(h,second,shot,user,false);
            h.assertTrue(!user.hasEffect(MobEffects.POISON) && !aside.hasEffect(MobEffects.POISON)
                    && aside.getHealth()==64,"Venom followed the shooter or new aim");
            return 64-first.getHealth();
        } finally {
            if (!shot.isRemoved()) shot.discard();
            first.discard();
            if (second!=null) second.discard();
            aside.discard();
        }
    }

    static void transfer(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(4,4,2));
        var owner=player(h,pos);
        var user=player(h,pos.east(3));
        var ammo=tool(HYDRA);
        ammo.setCount(4);
        owner.setItemInHand(OFF_HAND,ammo);
        var donor=tool("iceandfire:dragonbone_bow");
        owner.setItemInHand(MAIN_HAND,donor);
        if (!owner.getProjectile(donor).is(ammo.getItem())) donor=new ItemStack(Items.BOW);
        ConceptRules.write(donor).putString("mode","venom_"+owner.getStringUUID());
        var source=held(owner,donor);
        float base=shoot(h,owner,donor,true,true);
        String slot="target/minecraft:poison"+FlightImpact.suffix(donor,Part.RELEASE_SHOT,HYDRA);
        var paper=take(h,source,"shot_status/item",slot);
        String ticket=ConceptRules.key(paper);
        h.assertTrue(shoot(h,owner,donor,true,false)==base,"Removing venom changed hydra arrow damage");

        var host=tool("iceandfire:dragonbone_bow");
        ConceptRules.write(host).putString("mode","dragon_"+user.getStringUUID());
        var arrows=tool("iceandfire:dragonbone_arrow");
        arrows.setCount(4);
        user.setItemInHand(OFF_HAND,arrows);
        float normal=shoot(h,user,host,false,false);
        var focus=held(user,host);
        give(h,focus,reload(paper));
        String prefix=DirectionRules.EDIT+"landing:0:direct/host/shot_status/";
        var choices=ConceptRules.entries(focus).stream().filter(r->r.keyId().startsWith(prefix)).toList();
        h.assertTrue(choices.size()==1,"Missing venom landing choice");
        String request=choices.get(0).keyId()+"/1";
        h.assertTrue(ActionRoutes.configure(focus,request) && !ActionRoutes.configure(focus,request),
                "Landing selection or stale request check failed");
        host=reload(host);
        h.assertTrue(shoot(h,user,host,false,true)==normal,"Landing altered dragon arrow damage");
        h.assertTrue(HitEffects.slots(h.getLevel(),host,Part.SHOT_STATUS).stream()
                .noneMatch(s->s.startsWith("target/minecraft:poison@")),"Bow learned a duplicate dose");
        var back=take(h,held(user,host),"take/shot_status","");
        h.assertTrue(ticket.equals(ConceptRules.key(back)) && MiningGrants.on(host)==null,"Wrong ticket or stale grant");
        h.assertTrue(shoot(h,user,host,false,false)==normal,"Host damage changed after removal");
        give(h,source,reload(back));
        h.assertTrue(shoot(h,owner,donor,true,true)==base && !ToolRatings.altered(donor),"Venom failed to return");
        System.out.println("LANDING_VENOM_TRANSFER hydra=300/0/300 dragon=0/300/0 damage="+base+"/"+normal
                +" piercing=2 second=0 draw=0 release=0 decoy=0 relearn=0 ticket=1");
        h.succeed();
    }
}

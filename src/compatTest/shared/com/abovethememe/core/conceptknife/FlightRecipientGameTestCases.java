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
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.duration;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** The same arrow can poison its shooter or its victim. The decision travels
 * with the arrow even if the bow is reconfigured before the collision. */
final class FlightRecipientGameTestCases {
    private static final String HYDRA="iceandfire:hydra_arrow";
    private final GameTestHelper h;
    private final ServerPlayer donor,shooter;
    private final BlockPos floor;

    FlightRecipientGameTestCases(GameTestHelper h) {
        this.h=h;
        var start=h.absolutePos(new BlockPos(4,4,2));
        donor=player(h,start);
        shooter=player(h,start.east(3));
        floor=shooter.blockPosition().south(5).below();
        h.getLevel().setBlockAndUpdate(floor,Blocks.STONE.defaultBlockState());
    }

    private void edit(ItemStack bow,String field,int from,int to) {
        var focus=held(shooter,bow);
        String prefix=DirectionRules.EDIT+field+":"+from+":direct/host/shot_status/";
        var choices=ConceptRules.entries(focus).stream().filter(r->!r.severed() && r.keyId().startsWith(prefix)).toList();
        h.assertTrue(choices.size()==1,"Missing venom routing option "+prefix);
        var request=choices.get(0).keyId()+"/"+to;
        h.assertTrue(ActionRoutes.configure(focus,request) && !ActionRoutes.configure(focus,request),
                "Rejected choice or accepted stale request "+request);
    }

    private void dose(LivingEntity who,boolean expected) {
        var effect=who.getEffect(MobEffects.POISON);
        h.assertTrue(expected ? effect!=null && effect.getDuration()==300 && effect.getAmplifier()==0 : effect==null,
                "Expected poison="+expected+" on "+who+", got "+effect);
        if (effect!=null) who.removeEffect(MobEffects.POISON);
    }

    private AbstractArrow release(ServerPlayer actor,ItemStack bow) {
        var level=h.getLevel();
        actor.setItemInHand(MAIN_HAND,bow);
        actor.setYRot(0);
        actor.setYHeadRot(0);
        int ammo=actor.getOffhandItem().getCount(),wear=bow.getDamageValue();
        bow.use(level,actor,MAIN_HAND);
        h.assertTrue(actor.getUseItem()==bow,"No bow draw");
        dose(actor,false);
        bow.releaseUsing(level,actor,duration(bow,actor)-9);
        actor.stopUsingItem();
        dose(actor,false);
        h.assertTrue(bow.getDamageValue()==wear+1 && actor.getOffhandItem().getCount()==ammo-1,"Wrong shot costs");
        String type=actor==donor ? HYDRA : "minecraft:arrow";
        var arrows=level.getEntitiesOfClass(AbstractArrow.class,actor.getBoundingBox().inflate(2),
                e->!e.isRemoved() && e.getOwner()==actor && type.equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString()));
        h.assertTrue(arrows.size()==1,"Missing "+type);
        actor.setYRot(90);
        actor.setYHeadRot(90);
        return arrows.get(0);
    }

    private float hit(ServerPlayer actor,ItemStack bow,boolean self,boolean victim,boolean switchInFlight) {
        var level=h.getLevel();
        var cow=EntityType.COW.create(level);
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(64);
        cow.setHealth(64);
        cow.moveTo(actor.getX(),actor.getEyeY()-.8,actor.getZ()+3,180,0);
        h.assertTrue(level.addFreshEntity(cow),"No recipient target");
        var arrow=release(actor,bow);
        try {
            dose(cow,false);
            if (switchInFlight) edit(bow,"recipient",1,2);
            arrow.setDeltaMovement(0,0,1.2);
            for (int i=0;i<6 && !arrow.isRemoved();i++) level.tickNonPassenger(arrow);
            var source=cow.getLastDamageSource();
            h.assertTrue(cow.getHealth()<64 && source!=null && source.is(DamageTypes.ARROW)
                    && source.getDirectEntity()==arrow && source.getEntity()==actor,"Wrong arrow damage or shooter");
            dose(cow,victim);
            dose(actor,self);
            if (actor!=donor) dose(donor,false);
            return 64-cow.getHealth();
        } finally {
            cow.discard();
            if (!arrow.isRemoved()) arrow.discard();
        }
    }

    private void ground(ItemStack bow,boolean self) {
        var arrow=release(shooter,bow);
        try {
            var top=Vec3.atBottomCenterOf(floor.above());
            arrow.setPos(top.x,top.y+.25,top.z);
            arrow.setDeltaMovement(0,-.75,0);
            h.getLevel().tickNonPassenger(arrow);
            h.assertTrue(!arrow.isRemoved() && arrow.position().distanceToSqr(top)<.04,"Arrow missed floor");
            dose(shooter,self);
            h.getLevel().tickNonPassenger(arrow);
            dose(shooter,false);
            dose(donor,false);
        } finally {
            arrow.discard();
        }
    }

    void run() {
        var hydra=tool(HYDRA);
        hydra.setCount(4);
        donor.setItemInHand(OFF_HAND,hydra);
        var original=tool("iceandfire:dragonbone_bow");
        donor.setItemInHand(MAIN_HAND,original);
        if (!donor.getProjectile(original).is(hydra.getItem())) original=new ItemStack(Items.BOW);
        ConceptRules.write(original).putString("mode","recipient_"+donor.getStringUUID());
        var source=held(donor,original);
        float base=hit(donor,original,false,true,false);
        String slot="target/minecraft:poison"+FlightImpact.suffix(original,Part.RELEASE_SHOT,HYDRA);
        var paper=take(h,source,"shot_status/item",slot);
        String ticket=ConceptRules.key(paper);
        h.assertTrue(hit(donor,original,false,false,false)==base,"Removing venom altered native damage");

        var bow=new ItemStack(Items.BOW);
        shooter.setItemInHand(OFF_HAND,new ItemStack(Items.ARROW,7));
        float normal=hit(shooter,bow,false,false,false);
        give(h,held(shooter,bow),reload(paper));
        edit(bow,"recipient",0,1);
        edit(bow,"landing",0,1);
        bow=reload(bow);
        ground(bow,true);
        h.assertTrue(hit(shooter,bow,true,false,true)==normal,"In-flight change altered damage");
        ground(bow,false);
        h.assertTrue(hit(shooter,bow,false,true,false)==normal,"Victim route altered damage");
        var back=take(h,held(shooter,bow),"take/shot_status","");
        h.assertTrue(ticket.equals(ConceptRules.key(back)) && MiningGrants.on(bow)==null,"Wrong or stale venom ticket");
        h.assertTrue(hit(shooter,bow,false,false,false)==normal && bow.getDamageValue()==6
                && shooter.getOffhandItem().getCount()==1,"Former bow retained venom or lost costs");
        give(h,source,reload(back));
        h.assertTrue(hit(donor,original,false,true,false)==base && !ToolRatings.altered(original),"Donor not restored");
        System.out.println("RECIPIENT_FLIGHT_VENOM hydra=300/0/300 self_ground=1 victim_ground=0 in_flight=self next=victim "
                +"repeated=0 damage="+base+"/"+normal+" cost=6 ticket=1");
        h.succeed();
    }
}

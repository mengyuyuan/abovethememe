package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Controlled stationary effect with synchronized fields and no projectile or launch methods. */
final class PersistentCastGameTestCases {
    abstract static class Cast extends Entity {
        static final EntityDataAccessor<Integer> LIFESPAN=SynchedEntityData.defineId(Cast.class,EntityDataSerializers.INT);
        static final EntityDataAccessor<Float> OFFSET=SynchedEntityData.defineId(Cast.class,EntityDataSerializers.FLOAT);
        static final EntityDataAccessor<Integer> STATE=SynchedEntityData.defineId(Cast.class,EntityDataSerializers.INT);
        private LivingEntity caster;
        private UUID casterUuid;

        Cast(ServerLevel level) { super(EntityType.MARKER,level); }

        @Override protected void addAdditionalSaveData(CompoundTag tag) {
            if (casterUuid!=null) tag.putUUID("Owner",casterUuid);
        }

        @Override protected void readAdditionalSaveData(CompoundTag tag) {
            casterUuid=tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        }
    }

    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer actor,other;
    private final ItemStack tool=new ItemStack(Items.BOW);

    PersistentCastGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(4,4,3));
        actor=player(h,pos);
        other=player(h,pos.east());
        ConceptRules.write(tool).putString("mode","cast_"+actor.getStringUUID());
        actor.setItemInHand(MAIN_HAND,tool);
    }

    private Cast field(ServerPlayer owner) {
        Cast cast=new PersistentCastGameTest.Field(level);
        cast.caster=owner;
        cast.casterUuid=owner.getUUID();
        cast.setPos(actor.position());
        return cast;
    }

    private void binding() {
        var original=field(actor);
        original.getEntityData().set(Cast.LIFESPAN,153);
        original.getEntityData().set(Cast.OFFSET,1.25f);
        original.getEntityData().set(Cast.STATE,2);
        h.assertTrue(ShotOwner.castBy(original,actor) && !ShotOwner.castBy(original,other),"Wrong caster");
        var settings=ProjectileInheritance.capture(original);
        Cast copy=new PersistentCastGameTest.Field(level);
        ProjectileInheritance.apply(copy,settings,Vec3.ZERO);
        h.assertTrue(copy.caster==null && copy.casterUuid==null && !settings.getCompound("nbt").contains("Owner"),
                "Portable state contained the previous owner");
        h.assertTrue(ShotOwner.bind(copy,other) && copy.caster==other && other.getUUID().equals(copy.casterUuid)
                && ShotOwner.castBy(copy,other) && !ShotOwner.castBy(copy,actor),"Missing paired owner");
        h.assertTrue(copy.getEntityData().get(Cast.LIFESPAN)==153 && copy.getEntityData().get(Cast.OFFSET)==1.25f
                && copy.getEntityData().get(Cast.STATE)==2,"Lost timed effect data "+settings);
        copy.caster=actor;
        h.assertTrue(!ShotOwner.castBy(copy,actor) && !ShotOwner.castBy(copy,other),"Conflicting caster accepted");
    }

    private void strike(LivingEntity who,LivingEntity source,int ticks) {
        h.assertTrue(who.hurt(level.damageSources().mobAttack(source),2),"Rejected caster damage");
        who.setRemainingFireTicks(ticks);
    }

    private void pulse(int expected) {
        var cast=field(actor);
        var adjacent=field(other);
        var victim=EntityType.COW.create(level);
        var bystander=EntityType.COW.create(level);
        victim.setPos(actor.position());
        bystander.setPos(other.position());
        try {
            try (var scope=AbilitySource.enter(actor,tool,-1)) {
                UseEmissions.invoke(tool,actor,false,true,()->{
                    h.assertTrue(level.addFreshEntity(adjacent) && level.addFreshEntity(cast),"Lost test fields");
                    return true;
                });
            }
            h.assertTrue(FlightImpact.tracked(cast) && !FlightImpact.tracked(adjacent),"Wrong field tracked");
            // No explicit hit notification. Only the matching caster can establish contact.
            FlightImpact.tick(cast,()->{
                strike(bystander,other,53);
                strike(victim,cast.caster,37);
            });
            h.assertTrue(bystander.getRemainingFireTicks()==53 && bystander.getLastHurtByMob()==other,
                    "Nearby user's damage or fire changed");
            h.assertTrue(victim.getMaxHealth()-victim.getHealth()==2 && victim.getLastHurtByMob()==actor
                    && Math.max(0,victim.getRemainingFireTicks())==expected,
                    "Expected fire="+expected+" got "+victim.getRemainingFireTicks()+" hp="+victim.getHealth());
        } finally {
            cast.discard();
            adjacent.discard();
        }
    }

    void transfer() {
        binding();
        pulse(37);
        var from=held(actor,tool);
        String suffix="@shot/use/minecraft:marker"+ReleaseSamples.mode(ObservedItemUse.heldKey(tool));
        h.assertTrue(HitEffects.slots(level,tool,Part.SHOT_DAMAGE).contains("target/minecraft:mob_attack"+suffix),
                "Missing caster-attributed damage");
        var paper=take(h,from,"shot_fire/item","target/fire"+suffix);
        pulse(0);
        var stick=new ItemStack(Items.STICK);
        give(h,held(actor,stick),reload(paper));
        stick=reload(stick);
        other.setItemInHand(MAIN_HAND,stick);
        var cow=EntityType.COW.create(level);
        cow.moveTo(other.getX(),other.getEyeY()-.8,other.getZ()+2,180,0);
        try {
            h.assertTrue(level.addFreshEntity(cow) && ConceptKnifeDispatcher.findAimedLiving(level,other,32)==cow,
                    "Missing stick target");
            cow.setRemainingFireTicks(83);
            stick.use(level,other,MAIN_HAND);
            h.assertTrue(cow.getRemainingFireTicks()==37 && cow.getHealth()==cow.getMaxHealth(),
                    "Detached raw fire changed or included damage");
        } finally { cow.discard(); }
        give(h,from,take(h,held(actor,stick),"take/shot_fire",""));
        h.assertTrue(!ToolRatings.altered(tool) && MiningGrants.on(stick)==null,"Fire not returned");
        pulse(37);
        System.out.println("PERSISTENT_CAST_TRANSFER controlled paired=1 mismatch=refused sync=153/1.25/2"
                +" fire=37/0/37 foreign=53 damage=2 stick=83->37");
        h.succeed();
    }
}

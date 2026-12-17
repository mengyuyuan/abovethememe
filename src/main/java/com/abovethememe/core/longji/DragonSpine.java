package com.abovethememe.core.longji;

import com.abovethememe.entity.SpineProjection;
import com.abovethememe.photo.Finger;
import com.abovethememe.registry.ModEntities;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static com.abovethememe.core.longji.SpineForm.*;

/** The server simulates one pull or a swept impact. All visual geometry stays on the client. */
public final class DragonSpine {
    private static final String ACTIVE="abovethememe:longji_projection";
    private final LivingEntity actor;
    private final Set<UUID> struck=new HashSet<>();

    private DragonSpine(LivingEntity actor) { this.actor=actor; }

    public static boolean cast(LivingEntity actor,SpineForm form,Vec3 aim) {
        if(!(actor.level() instanceof ServerLevel level) || actor.isSpectator() || !actor.isAlive()
                || Finger.quiet(actor,5) || !(aim.lengthSqr()>1e-7)) return false;
        var data=actor.getPersistentData();
        if(data.hasUUID(ACTIVE) && level.getEntity(data.getUUID(ACTIVE)) instanceof SpineProjection p
                && !p.isRemoved() && p.age()<p.form().duration) return false;
        Vec3 eye=actor.getEyePosition();
        Vec3 origin=eye;
        Vec3 vector=aim.normalize().scale(RANGE);
        if(form==NINE) {
            Vec3 horizontal=new Vec3(aim.x,0,aim.z);
            vector=horizontal.lengthSqr()<1e-6 ? Vec3.directionFromRotation(0,actor.getYRot()) : horizontal.normalize();
            // Keep the bronze coffin in view when aiming down at a nearby mob.
            double rise=Math.min(6,Math.max(0,aim.normalize().y*11));
            origin=actor.position().add(vector.scale(12)).add(0,.22+rise,0);
        } else {
            var hit=level.clip(new ClipContext(eye,eye.add(vector),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,actor));
            if(hit.getType()==HitResult.Type.BLOCK) vector=hit.getLocation().subtract(eye);
        }
        var effect=new SpineProjection(ModEntities.SPINE_PROJECTION.get(),level);
        effect.start(new DragonSpine(actor),form,origin,vector);
        if(!level.addFreshEntity(effect)) return false;
        data.putUUID(ACTIVE,effect.getUUID());
        sound(level,eye,SoundEvents.IRON_GOLEM_REPAIR,.75f,.61f);
        return true;
    }

    public boolean tick(SpineProjection e,int age) {
        ServerLevel level=(ServerLevel)e.level();
        SpineForm form=e.form();
        if(actor.isRemoved() || !actor.isAlive() || actor.isSpectator() || actor.level()!=level
                || age<(form==NINE?PULL:RELEASE) && Finger.quiet(actor,5)) return false;
        if(form==NINE) procession(level,e.position(),age);
        else surge(level,e,age,form==FROG);
        return true;
    }

    public void finish(UUID id) {
        var data=actor.getPersistentData();
        if(data.hasUUID(ACTIVE) && data.getUUID(ACTIVE).equals(id)) data.remove(ACTIVE);
    }

    private boolean target(Entity entity) {
        if(entity==actor || !entity.isAlive() || entity.isSpectator() || entity.isPassengerOfSameVehicle(actor))
            return false;
        if(entity instanceof ItemEntity || entity instanceof FallingBlockEntity) return true;
        if(!(entity instanceof LivingEntity) || entity instanceof ArmorStand || actor.isAlliedTo(entity)) return false;
        return !(actor instanceof Player user && entity instanceof Player victim && !user.canHarmPlayer(victim));
    }

    // Explosion is a direct sound on 1.20.1 and a registered holder on 1.21.1.
    private static SoundEvent unwrap(SoundEvent event) { return event; }
    private static SoundEvent unwrap(net.minecraft.core.Holder<SoundEvent> holder) { return holder.value(); }

    private static void sound(ServerLevel world,Vec3 p,SoundEvent event,float volume,float pitch) {
        world.playSound(null,p.x,p.y,p.z,event,SoundSource.PLAYERS,volume,pitch);
    }

    private void procession(ServerLevel level,Vec3 origin,int age) {
        switch(age) {
            case ARRIVE -> sound(level,origin,SoundEvents.ANVIL_LAND,.94f,.51f);
            case OPEN -> sound(level,origin,SoundEvents.PISTON_EXTEND,1.24f,.62f);
            case RISE -> sound(level,origin,SoundEvents.ENDER_DRAGON_GROWL,1.36f,.71f);
            case GRASP -> sound(level,origin,SoundEvents.CHAIN_PLACE,1.62f,.71f);
            case PULL -> sound(level,origin,SoundEvents.CHAIN_BREAK,1.9f,.61f);
            case SLAM -> sound(level,origin,unwrap(SoundEvents.GENERIC_EXPLODE),1.29f,.62f);
        }
        if(age<PULL || age>SLAM) return;
        Vec3 center=origin.add(0,1.24,0);
        boolean slam=age==SLAM;
        double reach=slam ? 4.85 : RADIUS;
        for(Entity target:level.getEntities(actor,new AABB(center,center).inflate(reach),this::target)) {
            Vec3 delta=center.subtract(target.getBoundingBox().getCenter());
            double distance=delta.length();
            if(distance>reach+target.getBbWidth()*.5) continue;
            if(slam) {
                if(target instanceof LivingEntity living)
                    living.hurt(level.damageSources().indirectMagic(actor,actor),26f);
                target.setDeltaMovement(target.getDeltaMovement().scale(.13).add(0,-.41,0));
            } else {
                double strength=Math.min(1.51,distance*.29);
                Vec3 impulse=delta.normalize().scale(strength);
                if(target.onGround() && distance>2) impulse=impulse.add(0,.26,0);
                target.setDeltaMovement(target.getDeltaMovement().scale(.18).add(impulse));
            }
            target.hurtMarked=true;
        }
    }

    private void surge(ServerLevel level,SpineProjection e,int age,boolean frog) {
        if(age<RELEASE || age>IMPACT) return;
        Vec3 start=e.position(), vector=e.vector();
        if(age==RELEASE) sound(level,start,frog?SoundEvents.FROG_AMBIENT:SoundEvents.ENDER_DRAGON_GROWL,
                frog?1.55f:.86f,frog?.81f:1.32f);
        Vec3 a=start.add(vector.scale(travel(age-1))), b=start.add(vector.scale(travel(age)));
        double r=age==IMPACT?3.1:1.38;
        for(LivingEntity mob:level.getEntitiesOfClass(LivingEntity.class,new AABB(a,b).inflate(r),this::target)) {
            if(struck.contains(mob.getUUID())) continue;
            var expanded=mob.getBoundingBox().inflate(r);
            if(!expanded.contains(a) && expanded.clip(a,b).isEmpty()) continue;
            var wall=level.clip(new ClipContext(start,mob.getBoundingBox().getCenter(),ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,actor));
            if(wall.getType()!=HitResult.Type.MISS) continue;
            struck.add(mob.getUUID());
            if(mob.hurt(level.damageSources().indirectMagic(actor,actor),18f)) {
                var dir=vector.normalize();
                mob.push(dir.x*1.72,.52+Math.max(0,dir.y)*.62,dir.z*1.72);
                mob.hurtMarked=true;
            }
        }
        if(age==IMPACT) sound(level,b,frog?SoundEvents.SLIME_SQUISH:unwrap(SoundEvents.GENERIC_EXPLODE),1.2f,.68f);
    }
}

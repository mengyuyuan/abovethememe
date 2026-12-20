package com.abovethememe.core.longji;

import com.abovethememe.entity.SpineProjection;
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
    private static final String PUNCH_TICK="abovethememe:last_dragon_fist";
    private static final String ACTIVE="abovethememe:longji_projection";
    private final LivingEntity actor;
    private final Set<UUID> struck=new HashSet<>();

    private DragonSpine(LivingEntity actor) { this.actor=actor; }

    public static boolean cast(Player actor,SpineForm form,Vec3 aim) {
        if(!(actor.level() instanceof ServerLevel level)) return false;
        if(form==NINE && actor.getVehicle() instanceof com.abovethememe.entity.DragonCarriage cart)
            cart.dismiss();
        // Test the toggle before the live projection lock, including the last frame on the lid.
        if(form==NINE && SpineBody.cancel(actor)) {
            sound(level,actor.position(),SoundEvents.CHAIN_BREAK,.84f,.78f);
            return true;
        }
        if(!SpineBody.active(actor) || (form!=NINE && form!=DRAGON) || !(aim.lengthSqr()>1e-7)
                || form==DRAGON && SpineCombat.meleeOnly(actor)) return false;
        var data=actor.getPersistentData();
        if(data.hasUUID(ACTIVE) && level.getEntity(data.getUUID(ACTIVE)) instanceof SpineProjection p
                && !p.isRemoved() && p.age()<p.form().duration) return false;
        Vec3 eye=actor.getEyePosition();
        Vec3 origin=eye;
        Vec3 vector=aim.normalize().scale(RANGE);
        if(form==NINE) {
            Vec3 horizontal=new Vec3(aim.x,0,aim.z);
            vector=horizontal.lengthSqr()<1e-6 ? Vec3.directionFromRotation(0,actor.getYRot()) : horizontal.normalize();
            // The player is physically seated at the origin. The chains still strike twelve blocks ahead.
            double rise=Math.min(6,Math.max(0,aim.normalize().y*11));
            origin=actor.position();
            vector=vector.scale(AIM).add(0,rise,0);
        } else {
            var hit=level.clip(new ClipContext(eye,eye.add(vector),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,actor));
            if(hit.getType()==HitResult.Type.BLOCK) vector=hit.getLocation().subtract(eye);
        }
        var effect=new SpineProjection(ModEntities.SPINE_PROJECTION.get(),level);
        effect.start(new DragonSpine(actor),form,actor,origin,vector);
        if(!level.addFreshEntity(effect)) return false;
        if(form==NINE) {
            if(!actor.startRiding(effect,true)) {
                effect.dismiss();
                return false;
            }
            effect.positionRider(actor);
            SpineBody.update(actor);
        }
        data.putUUID(ACTIVE,effect.getUUID());
        sound(level,eye,SoundEvents.IRON_GOLEM_REPAIR,.75f,.61f);
        return true;
    }

    static void awaken(Player actor) {
        ServerLevel level=(ServerLevel)actor.level();
        var e=new SpineProjection(ModEntities.SPINE_PROJECTION.get(),level);
        e.start(new DragonSpine(actor),FUSE,actor,actor.position(),Vec3.directionFromRotation(0,actor.getYRot()));
        level.addFreshEntity(e);
        sound(level,actor.position(),SoundEvents.BEACON_ACTIVATE,.89f,.61f);
    }

    /** The real melee attack is authoritative. The jaw only follows the fist to its contact
     * point. It never sweeps through bystanders, deals a second hit, or captures the camera. */
    public static void punch(Player p,Entity target) {
        if(!(p.level() instanceof ServerLevel level) || !p.getMainHandItem().isEmpty()
                || !SpineBody.giant(p) || !SpineBody.charged(p)) return;
        var data=p.getPersistentData();
        long now=level.getGameTime();
        if(data.contains(PUNCH_TICK) && data.getLong(PUNCH_TICK)==now) return;
        Vec3 eye=p.getEyePosition();
        double reach=SpineEvents.reach(p).getValue()+(p.isCreative()?.5:0);
        Vec3 end=eye.add(p.getLookAngle().scale(Math.min(reach,4.5)));
        if(target!=null) end=target.getBoundingBox().inflate(.08).clip(eye,end).orElse(end);
        var wall=level.clip(new ClipContext(eye,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
        if(wall.getType()==HitResult.Type.BLOCK) end=wall.getLocation();
        var e=new SpineProjection(ModEntities.SPINE_PROJECTION.get(),level);
        e.start(new DragonSpine(p),PUNCH,p,eye,end.subtract(eye));
        if(!level.addFreshEntity(e)) return;
        data.putLong(PUNCH_TICK,now);
        sound(level,eye,SoundEvents.PLAYER_ATTACK_SWEEP,.66f,.57f);
        if(target!=null) sound(level,end,SoundEvents.IRON_GOLEM_ATTACK,.68f,.64f);
    }

    public static boolean stomp(Player actor,float fall) {
        if(!(actor.level() instanceof ServerLevel level) || !SpineBody.charged(actor)) return false;
        DragonSpine cast=new DragonSpine(actor);
        var e=new SpineProjection(ModEntities.SPINE_PROJECTION.get(),level);
        e.start(cast,STOMP,actor,actor.position(),new Vec3(0,0,1));
        if(!level.addFreshEntity(e)) return false;
        sound(level,actor.position(),SoundEvents.ANVIL_LAND,.76f,.58f);
        for(var target:level.getEntitiesOfClass(LivingEntity.class,actor.getBoundingBox().inflate(4,2,4),cast::target)) {
            Vec3 away=target.position().subtract(actor.position());
            if(away.horizontalDistanceSqr()>16) continue;
            if(target.hurt(level.damageSources().indirectMagic(e,actor),Math.min(24,fall*2))) {
                Vec3 impulse=new Vec3(away.x,0,away.z).normalize().scale(.77);
                target.push(impulse.x,.74,impulse.z);
                target.hurtMarked=true;
            }
        }
        return true;
    }

    public boolean tick(SpineProjection e,int age) {
        ServerLevel level=(ServerLevel)e.level();
        if(!(actor instanceof Player p) || p.isRemoved() || p.level()!=level || !SpineBody.active(p)) return false;
        switch(e.form()) {
            case NINE -> {
                if(p.getVehicle()!=e) return false;
                procession(level,e,p,age);
                if(age==NINE.duration-1) SpineBody.complete(p);
            }
            case DRAGON -> surge(level,e,age);
            case FUSE -> {
                if(p.getVehicle() instanceof SpineProjection) return false;
                e.setPos(p.position());
                if(age>=4 && age<=28 && (age-4)%3==0)
                    sound(level,p.position(),SoundEvents.CHAIN_PLACE,.48f,.74f+.014f*age);
                if(age==29) sound(level,p.position(),SoundEvents.IRON_GOLEM_REPAIR,.79f,.69f);
            }
            case STOMP -> { /* The hit was resolved once on landing. */ }
            case PUNCH -> { return SpineBody.giant(p); }
        }
        return true;
    }

    public void finish(UUID id) {
        var data=actor.getPersistentData();
        if(data.hasUUID(ACTIVE) && data.getUUID(ACTIVE).equals(id)) {
            data.remove(ACTIVE);
            if(actor instanceof Player p && !p.isRemoved()) SpineBody.update(p);
        }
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

    private void procession(ServerLevel level,SpineProjection e,Player player,int age) {
        Vec3 origin=e.position(), center=origin.add(e.vector()).add(0,1.46,0);
        if(age>=FIRST && age<=RISE && (age-FIRST)%INTERVAL==0) {
            SpineBody.update(player);
            sound(level,origin,SoundEvents.IRON_GOLEM_REPAIR,.68f,1.13f-.045f*ranks(age));
            if(age<RISE) sound(level,origin,SoundEvents.CHAIN_PLACE,.86f,.79f);
        }
        switch(age) {
            case ARRIVE -> sound(level,origin,SoundEvents.ANVIL_LAND,.94f,.51f);
            case OPEN -> sound(level,origin,SoundEvents.PISTON_EXTEND,1.24f,.62f);
            case RISE -> sound(level,origin,SoundEvents.ENDER_DRAGON_GROWL,1.36f,.71f);
            case GRASP -> sound(level,origin,SoundEvents.CHAIN_PLACE,1.62f,.71f);
            case PULL -> sound(level,origin,SoundEvents.CHAIN_BREAK,1.9f,.61f);
            case SLAM -> sound(level,center,unwrap(SoundEvents.GENERIC_EXPLODE),1.29f,.62f);
        }
        if(age<PULL || age>SLAM) return;
        boolean slam=age==SLAM;
        double reach=slam ? 4.85 : RADIUS;
        for(Entity target:level.getEntities(actor,new AABB(center,center).inflate(reach),this::target)) {
            Vec3 delta=center.subtract(target.getBoundingBox().getCenter());
            double distance=delta.length();
            if(distance>reach+target.getBbWidth()*.5) continue;
            if(slam) {
                if(target instanceof LivingEntity living)
                    living.hurt(level.damageSources().indirectMagic(e,actor),26f);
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

    private void surge(ServerLevel level,SpineProjection e,int age) {
        if(age<RELEASE || age>IMPACT) return;
        Vec3 start=e.position(), vector=e.vector();
        if(age==RELEASE) sound(level,start,SoundEvents.ENDER_DRAGON_GROWL,1f,e.charged()?.79f:1.09f);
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
            if(mob.hurt(level.damageSources().indirectMagic(actor,actor),e.charged()?36f:18f)) {
                var dir=vector.normalize();
                mob.push(dir.x*1.72,.52+Math.max(0,dir.y)*.62,dir.z*1.72);
                mob.hurtMarked=true;
            }
        }
        if(age==IMPACT) sound(level,b,unwrap(SoundEvents.GENERIC_EXPLODE),1.2f,.68f);
    }
}

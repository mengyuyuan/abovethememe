package com.abovethememe.core.madubiao;

import com.abovethememe.port.*;

import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.core.conceptknife.RealModVfxSkillEngine;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;

import static com.abovethememe.core.conceptknife.NativeMobMechanicEngine.*;

/** A transformed host is still the same entity. Use its brain and the current, uncut physiology. */
public final class EquineMemory {
    private EquineMemory() {}
    private static final String NEXT_BLINK="abovethememe:horse_blink_ready";
    private static final String NEXT_BREATH="abovethememe:horse_breath_ready";
    private static final String CLIMB="abovethememe:horse_climb";
    private static final String WINGS="abovethememe:horse_wings";

    static void tick(ServerLevel level,LivingEntity host,int stage) {
        int t=host.tickCount+host.getId();
        if (stage==1 || stage==2) {
            if (host.onGround() && !host.isPassenger() && host.getDeltaMovement().horizontalDistance()>.04
                    && t%(stage==1?12:8)==0) {
                level.playSound(host instanceof Player p?p:null,host.blockPosition(),
                        SoundEvents.HORSE_STEP,SoundSource.NEUTRAL,.42f,.88f);
            }
            if (t%60==0 && host.onGround() && !host.isInvisible()) {
                for (var horse:level.getEntitiesOfClass(Horse.class,host.getBoundingBox().inflate(10))) {
                    if (horse.isTamed() || horse.isVehicle() || horse.isPassenger() || horse.isLeashed()
                            || horse.isNoAi() || horse.isBaby() || horse.getLastHurtByMob()!=null
                            || !horse.hasLineOfSight(host) || horse.distanceToSqr(host)<6.25) continue;
                    horse.getLookControl().setLookAt(host,27f,20f);
                    horse.getNavigation().moveTo(host,.82);
                    break;
                }
            }
            if (stage==2 && t%132==0 && host.onGround() && !host.isPassenger() && !host.isSleeping()
                    && !host.isShiftKeyDown() && !host.isInWater() && !VoidPrisonManager.isImprisoned(host.getUUID())) {
                // A second stride in the old direction only on clear, grounded terrain. Sneaking suppresses it.
                var step=host.getDeltaMovement().multiply(1,0,1);
                if (step.horizontalDistance()>.035 && step.horizontalDistance()<.35) {
                    var dir=step.normalize();
                    var ahead=host.getBoundingBox().move(dir.scale(.85));
                    var support=BlockPos.containing(ahead.getCenter().x,ahead.minY-.1,ahead.getCenter().z);
                    if (level.hasChunkAt(support) && level.getWorldBorder().isWithinBounds(ahead)
                            && level.getBlockState(support).isFaceSturdy(level,support,Direction.UP)
                            && level.noCollision(host,ahead) && !level.containsAnyLiquid(ahead)) {
                        host.push(dir.x*.095,0,dir.z*.095);
                        host.hurtMarked=true;
                    }
                }
            }
            return;
        }
        if (stage!=3) return;
        if (host instanceof Villager worker && !worker.isNoAi() && !worker.isVehicle() && !worker.isPassenger()
                && !worker.isSleeping() && !worker.isLeashed() && t%100==0) {
            long time=level.getDayTime()%24000;
            if (time>=2000 && time<9000) {
                worker.getBrain().getMemory(MemoryModuleType.JOB_SITE).ifPresent(job -> {
                    if (job.dimension().equals(level.dimension()) && level.hasChunkAt(job.pos())
                            && job.pos().closerToCenterThan(worker.position(),40)
                            && !job.pos().closerToCenterThan(worker.position(),2)) {
                        worker.getNavigation().moveTo(job.pos().getX()+.5,job.pos().getY(),job.pos().getZ()+.5,.65);
                    }
                });
            }
        }
        if (host instanceof Creeper c && c.hurtTime==9 && !c.isIgnited()
                && !hasSeveredActiveSkillPrefix(c,"creeper_blast")) {
            // Do not arm a live fuse. The client draws the swelling ribs on the equine silhouette.
            level.playSound(null,host.blockPosition(),SoundEvents.CREEPER_PRIMED,SoundSource.NEUTRAL,.68f,.83f);
        }
        if (host instanceof EnderMan ender && host.hurtTime==9 && host.getFirstPassenger() instanceof ServerPlayer rider) {
            blink(level,ender,rider);
        }
    }

    private static boolean clear(ServerLevel level,LivingEntity e,AABB box) {
        var low=BlockPos.containing(box.minX,box.minY,box.minZ);
        var high=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
        return box.minY>=level.getMinBuildHeight() && box.maxY<level.getMaxBuildHeight()
                && level.hasChunksAt(low,high) && level.getWorldBorder().isWithinBounds(box)
                && !VoidPrisonManager.shouldBlockDirectTeleport(e,box.getCenter().x,box.minY,box.getCenter().z,level.dimension())
                && !VoidPrisonManager.isPosInsideAnyPrison(level,BlockPos.containing(box.getCenter()))
                && level.noCollision(e,box) && !level.containsAnyLiquid(box);
    }

    private static boolean safe(ServerLevel level,EnderMan ender,ServerPlayer rider,Vec3 point) {
        if (!Double.isFinite(point.lengthSqr()) || ender.distanceToSqr(point)>144 || ender.distanceToSqr(point)<9) return false;
        var floor=BlockPos.containing(point).below();
        if (!level.hasChunkAt(floor) || !level.getBlockState(floor).isFaceSturdy(level,floor,Direction.UP)
                || !level.mayInteract(rider,floor)) return false;
        var mountBox=ender.getBoundingBox().move(point.subtract(ender.position()));
        var seated=point.add(ender.getPassengerRidingPosition(rider).subtract(ender.position())).subtract(rider.getVehicleAttachmentPoint(ender));
        return clear(level,ender,mountBox) && clear(level,rider,rider.getBoundingBox().move(seated.subtract(rider.position())));
    }

    public static boolean blink(ServerLevel level,EnderMan ender,ServerPlayer rider) {
        if (rider.getVehicle()!=ender || ender.getPassengers().size()!=1 || rider.isVehicle() || ender.isPassenger()
                || ender.level()!=level || rider.level()!=level || !ender.isAlive() || !rider.isAlive()
                || hasSeveredActiveSkillPrefix(ender,"enderman_tp") || VoidPrisonManager.isImprisoned(ender.getUUID())
                || VoidPrisonManager.isImprisoned(rider.getUUID()) || ender.getPersistentData().getLong(NEXT_BLINK)>level.getGameTime()) return false;
        for (int i=0;i<12;i++) {
            double angle=Math.toRadians(rider.getYRot()+i*137.5);
            double distance=3.5+(i%4);
            var point=Vec3.atBottomCenterOf(BlockPos.containing(ender.getX()-Math.sin(angle)*distance,
                    ender.getY(),ender.getZ()+Math.cos(angle)*distance));
            if (!safe(level,ender,rider,point)) continue;
            var event=new EntityTeleportEvent.EnderEntity(ender,point.x,point.y,point.z);
            if (Port.post(NeoForge.EVENT_BUS, event) || !safe(level,ender,rider,event.getTarget())
                    || rider.getVehicle()!=ender) return false;
            var to=event.getTarget();
            ender.getPersistentData().putLong(NEXT_BLINK,level.getGameTime()+60);
            level.playSound(null,ender.blockPosition(),SoundEvents.ENDERMAN_TELEPORT,SoundSource.NEUTRAL,.9f,1);
            ender.getNavigation().stop();
            ender.moveTo(to.x,to.y,to.z,ender.getYRot(),ender.getXRot());
            ender.positionRider(rider);
            ender.fallDistance=rider.fallDistance=0;
            level.sendParticles(ParticleTypes.PORTAL,to.x,to.y+1,to.z,18,.25,.6,.25,.04);
            return true;
        }
        return false;
    }

    public static double ride(ServerLevel level,LivingEntity mount,Player rider,float forward,boolean jump,double vertical) {
        var data=mount.getPersistentData();
        if (mount instanceof Player || rider.isSpectator() || VoidPrisonManager.isImprisoned(mount.getUUID())
                || VoidPrisonManager.isImprisoned(rider.getUUID())) return vertical;
        // Query gear and the inherited physiology periodically, but check severance every tick.
        if (!data.contains(WINGS) || mount.tickCount%20==0) {
            var traits=NativeMobMechanicEngine.detectBioPassives(mount);
            data.putBoolean(CLIMB,traits.contains(BIO_WALL_CLIMB) || hasBioPassiveOrGrafted(mount,BIO_WALL_CLIMB));
            data.putBoolean(WINGS,traits.contains(BIO_FLIGHT) || hasBioPassiveOrGrafted(mount,BIO_FLIGHT));
        }
        if (rider instanceof ServerPlayer sp && rider.getMainHandItem().is(Items.DRAGON_BREATH)
                && jump && data.getLong(NEXT_BREATH)<=level.getGameTime()) {
            var id=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(mount.getType());
            if (id!=null && id.getNamespace().equals("iceandfire") && id.getPath().endsWith("_dragon")
                    && !hasSeveredActiveSkillPrefix(mount,"dragon_breath")
                    && !hasSeveredActiveSkillPrefix(rider,"dragon_breath")) {
                if (RealModVfxSkillEngine.castIafDragonBreath(level,sp,null,id.toString(),sp.getEyePosition(),sp.getLookAngle())) {
                    data.putLong(NEXT_BREATH,level.getGameTime()+100);
                    sp.displayClientMessage(Component.literal("马的鼻息里还藏着龙息。").withStyle(ChatFormatting.GOLD),true);
                }
            }
        }
        if (data.getBoolean(CLIMB) && !hasSeveredBio(mount,BIO_WALL_CLIMB) && mount.horizontalCollision && forward>.01) {
            mount.fallDistance=rider.fallDistance=0;
            return .29;
        }
        if (data.getBoolean(WINGS) && !hasSeveredBio(mount,BIO_FLIGHT) && (jump || !mount.onGround())) {
            mount.fallDistance=rider.fallDistance=0;
            return jump?.31:rider.getXRot()>32 && forward>.01?-.36:-.08;
        }
        return vertical;
    }
}

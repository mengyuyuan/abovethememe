package com.abovethememe.core.dayun;

import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.dayun.DayunSurfacePath.Tile;
import com.abovethememe.entity.DayunFlatEntity;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.registry.ModSounds;
import com.abovethememe.world.DayunWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;

/** Lives on the wild flat itself. Unloading it cancels just the approach.
 * Only the last, guarded hand-off may create the three-dimensional truck. */
public final class DayunAmbush {
    private static final int NOISE_AFTER = 12;
    private static final int MIN_WARNING = 40;
    private static final int PATIENCE = 120;
    private static final int TIMEOUT = 240;
    private final LivingEntity target;
    private Tile exit;
    private BlockPos lastTarget;
    private List<Tile> path;
    private int index, age, repairs;
    private boolean centered;

    private DayunAmbush(LivingEntity target, List<Tile> path) {
        this.target = target;
        this.lastTarget=target.blockPosition();
        this.exit = path.get(path.size()-1);
        this.path = path;
    }

    private static boolean protectedBody(DayunFlatEntity flat) {
        return flat.isTamed() || flat.getTameProgress()>0 || flat.isVehicle();
    }

    private static boolean protectedNearby(ServerLevel level, Vec3 pos) {
        return !level.getEntitiesOfClass(DayunFlatEntity.class,new AABB(pos,pos).inflate(24),
                flat -> flat.isAlive() && protectedBody(flat)).isEmpty();
    }

    /** Creative players keep vanilla health immunity, but are physical targets for both phases. */
    public static boolean canContact(@Nullable LivingEntity target) {
        return target!=null && target.isAlive() && !target.isRemoved() && !target.isSpectator()
                && (!target.isInvulnerable() || target instanceof ServerPlayer p && p.isCreative());
    }

    private static boolean eligible(ServerLevel level, LivingEntity target) {
        return target.level()==level && canContact(target) && !target.isSleeping();
    }

    /** The debug egg uses the same target and route rules as a natural ambush. */
    public static boolean preview(ServerLevel level, ServerPlayer player, DayunWorldData data) {
        DayunFlatEntity existing = null;
        if (data.getActiveFlatUuid()!=null) {
            if (!(level.getEntity(data.getActiveFlatUuid()) instanceof DayunFlatEntity flat)) return false;
            existing = flat;
        }
        if (!begin(level,player,data,existing)) return false;
        data.setNextTriggerTick(Math.max(level.getGameTime()+1200L,data.getNextTriggerTick()));
        return true;
    }

    public static boolean begin(ServerLevel level, LivingEntity target, DayunWorldData data,
                                @Nullable DayunFlatEntity prior) {
        if (ServerConfig.SPEC.isLoaded() && !ServerConfig.ENABLE_DAYUN_ANOMALY.get()) return false;
        if (!eligible(level,target) || data.isContained() || data.getActiveTruckUuid()!=null
                || DayunHunt.protectedFlat(data,prior) || protectedNearby(level,target.position())) return false;
        if (prior!=null && (prior.level()!=level || !prior.isAlive() || prior.isApproaching()
                || !prior.getUUID().equals(data.getActiveFlatUuid()))) return false;
        Vec3 spot = DayunHunt.choose(level,target,true);
        if (spot==null) return false;
        Tile exit = new Tile(BlockPos.containing(spot),Direction.UP);
        Vec3 base = Vec3.atBottomCenterOf(exit.air());
        if (!canOpen(level,target,base)) return false;
        List<Tile> path;
        if (prior==null) {
            path = DayunSurfacePath.enter(level,target,exit);
        } else {
            Tile start = DayunSurfacePath.under(prior);
            if (prior.position().distanceToSqr(start.point())>2.25) return false;
            path = DayunSurfacePath.route(level,start,exit,target.blockPosition());
        }
        if (path.size()<3) return false;
        DayunFlatEntity flat = prior;
        if (flat==null) {
            flat = ModEntities.DAYUN_FLAT.get().create(level);
            if (flat==null) return false;
            Tile first = path.get(0);
            flat.attachToSurface(first.support(),first.face(),0,0,false);
            flat.setPos(first.point());
        }
        flat.startApproach(new DayunAmbush(target,path));
        if (prior==null && !level.addFreshEntity(flat)) return false;
        data.setActiveFlat(flat.getUUID(),level.dimension().location().toString(),flat.blockPosition());
        return true;
    }

    private static boolean canOpen(ServerLevel level, LivingEntity target, Vec3 at) {
        return DayunHunt.lane(level,at,target.position()) && !DayunHunt.watched(level,at)
                && !protectedNearby(level,at)
                && level.getEntities(target,new AABB(at.x-1.4,at.y,at.z-1.4,at.x+1.4,at.y+3,at.z+1.4),
                    e -> e instanceof LivingEntity && !e.isSpectator()).isEmpty();
    }

    /** False leaves a normal roamable flat, unless the truck was successfully added. */
    public boolean advance(ServerLevel level, DayunFlatEntity flat, DayunWorldData data) {
        if (++age>TIMEOUT || !eligible(level,target) || !flat.getUUID().equals(data.getActiveFlatUuid())
                || data.isContained() || data.getActiveTruckUuid()!=null || data.isFlatTamed()
                || data.getFlatTameProgress()>0 || protectedBody(flat)
                || ServerConfig.SPEC.isLoaded() && !ServerConfig.ENABLE_DAYUN_ANOMALY.get()) return false;
        Tile here = path.get(index);
        if (!here.valid(level)) return false;
        // Replan only from a reached square, never turn in mid-air or teleport
        // a stalking truck behind the player when the exit has moved.
        if (flat.position().distanceToSqr(here.point())<.001 && target.blockPosition().distSqr(lastTarget)>=16) {
            lastTarget=target.blockPosition();
            var spot=DayunHunt.choose(level,target,true);
            if (spot!=null && canOpen(level,target,spot)) {
                Tile candidate=new Tile(BlockPos.containing(spot),Direction.UP);
                var revised=DayunSurfacePath.route(level,here,candidate,lastTarget);
                if (!revised.isEmpty()) {
                    exit=candidate;
                    path=revised;
                    index=0;
                }
            }
        }
        Vec3 base = Vec3.atBottomCenterOf(exit.air());
        if (target.position().distanceToSqr(base)>23*23) return false;
        if (age==NOISE_AFTER || age>NOISE_AFTER && (age-NOISE_AFTER)%17==0 && !here.equals(exit)) {
            level.playSound(null,flat.getX(),flat.getY(),flat.getZ(),ModSounds.DAYUN_TIRES.get(),
                    SoundSource.HOSTILE,1.22f,.84f+.23f*index/(path.size()-1));
        }
        if (!centered) {
            centered = slide(flat,here,here.point());
            return true;
        }
        if (!here.equals(exit)) {
            Tile next = path.get(index+1);
            if (!next.valid(level) || !DayunSurfacePath.connected(level,here,next)) {
                if (++repairs>2) return false;
                path = DayunSurfacePath.route(level,here,exit,target.blockPosition());
                if (path.isEmpty()) return false;
                index = 0;
                centered = false;
                return true;
            }
            if (here.face()!=next.face()) {
                // Turn at the crease instead of cutting diagonally through the air.
                Vec3 crease = here.crease(next);
                if (flat.getAttachedFace()==here.face()) {
                    if (slide(flat,here,crease)) flat.attachToSurface(next.support(),next.face(),flat.getYRot(),0,false);
                    return true;
                }
            }
            if (slide(flat,next,next.point())) index++;
            return true;
        }

        if (age<MIN_WARNING) return true;
        if (!canOpen(level,target,base) || protectedNearby(level,target.position())) return false;
        if (age<PATIENCE && target instanceof ServerPlayer player && !DayunHunt.distracted(player)) return true;
        if (DayunManager.unfold(level,target,data,base)) {
            data.clearActiveFlat();
            flat.discard();
        }
        return false;
    }

    private static boolean slide(DayunFlatEntity flat, Tile tile, Vec3 destination) {
        Vec3 delta = destination.subtract(flat.position());
        double distance = delta.length();
        float yaw = flat.getYRot();
        if (delta.horizontalDistanceSqr()>.00001) yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        flat.attachToSurface(tile.support(),tile.face(),yaw,0,false);
        if (tile.face().getAxis().isHorizontal()) flat.setXRot((float)Math.toDegrees(Math.atan2(-delta.y,delta.horizontalDistance())));
        flat.setPos(distance<=.235 ? destination : flat.position().add(delta.scale(.235/distance)));
        return distance<=.235;
    }
}

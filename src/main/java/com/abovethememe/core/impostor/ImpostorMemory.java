package com.abovethememe.core.impostor;

import com.abovethememe.config.ServerConfig;
import com.abovethememe.entity.ImpostorEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.UUID;

/** Short-lived, server-thread-only sightings shared by the swarm. No inventory, coordinates or messages. */
public final class ImpostorMemory {
    private ImpostorMemory() {}
    private record Sighting(long time, EnumMap<EquipmentSlot,ItemStack> clothes,
                            ImpostorManager.PlayerActivityKind activity, long worked) {}
    private static final LinkedHashMap<UUID,Sighting> SEEN = new LinkedHashMap<>();
    static final long LIFETIME = 20L * 60 * 30;

    public static boolean enabled() {
        return !ServerConfig.SPEC.isLoaded() || ServerConfig.IMPOSTOR_IMMERSIVE.get();
    }

    static void clear() { SEEN.clear(); DoorHabit.clear(); }

    public static boolean sees(LivingEntity observer, LivingEntity other, double range, double cosine) {
        if (observer == other || !observer.isAlive() || !other.isAlive() || observer.level() != other.level()
                || other.isInvisible() || observer.distanceToSqr(other)>range*range) return false;
        Vec3 eyes = observer.getEyePosition(), target = other.getEyePosition();
        Vec3 line = target.subtract(eyes);
        if (cosine > -1 && observer.getLookAngle().dot(line) < cosine * line.length()) return false;
        return observer.hasLineOfSight(other) || observer.level().clip(new ClipContext(
                eyes,target,ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,observer)).getType()==HitResult.Type.MISS;
    }

    /** Called from the existing ten-tick swarm census, only for unexposed witnesses. */
    public static void observe(LivingEntity witness, ServerPlayer subject) {
        if (subject.isSpectator() || !sees(witness,subject,24,0.2)) return;
        long now = subject.level().getGameTime();
        UUID id = subject.getUUID();
        Sighting last = SEEN.get(id);
        if (last != null && last.time == now) return;
        var clothes = new EnumMap<EquipmentSlot,ItemStack>(EquipmentSlot.class);
        for (var slot : EquipmentSlot.values())
            clothes.put(slot,ImpostorEntity.sanitizeCosmeticCopy(subject.getItemBySlot(slot)));
        boolean keep = last!=null && now>=last.worked && now-last.worked<=LIFETIME;
        SEEN.remove(id);
        SEEN.put(id,new Sighting(now,clothes,keep ? last.activity : null,keep ? last.worked : now));
        if (SEEN.size() > 128) SEEN.remove(SEEN.keySet().iterator().next());
    }

    static boolean seesBlock(LivingEntity observer, BlockPos at, double range) {
        Vec3 eyes = observer.getEyePosition(), target = Vec3.atCenterOf(at);
        Vec3 line = target.subtract(eyes);
        if (line.lengthSqr()>range*range || observer.getLookAngle().dot(line)<.2*line.length()) return false;
        var hit = observer.level().clip(new ClipContext(eyes,target,ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,observer));
        return hit.getType()==HitResult.Type.MISS || hit.getBlockPos().equals(at);
    }

    // Never infer work from the global activity log when someone comes back into view.
    static void observeWork(ServerPlayer player, ImpostorManager.PlayerActivityKind activity, BlockPos at) {
        var level = player.serverLevel();
        if (!enabled() || player.isSpectator() || level.getServer().getPlayerCount()<2
                || at.distToCenterSqr(player.position())>=36) return;
        for (var observer : ImpostorManager.collectActiveSwarmWithin(level,player.position(),24)) {
            if (!DoorHabit.witness(observer,player,at,24)) continue;
            observe(observer,player);
            Sighting seen = SEEN.get(player.getUUID());
            SEEN.put(player.getUUID(),new Sighting(seen.time,seen.clothes,activity,level.getGameTime()));
            break;
        }
    }

    private static Sighting recall(ServerPlayer source) {
        Sighting record = SEEN.get(source.getUUID());
        if (record == null) return null;
        long elapsed = source.level().getGameTime() - record.time;
        return elapsed >= 0 && elapsed <= LIFETIME ? record : null;
    }

    public static boolean recognized(ServerPlayer source) { return recall(source) != null; }

    /** One immutable outfit per encounter. An unwitnessed identity starts with empty hands. */
    public static ImpostorManager.PlayerActivityKind disguise(ImpostorEntity imp,ServerPlayer source,String name) {
        var sight = recall(source);
        imp.setMimicIdentity(source.getUUID(),name,
                sight==null ? ItemStack.EMPTY : sight.clothes.get(EquipmentSlot.MAINHAND));
        for (var slot : EquipmentSlot.values()) {
            if (slot != EquipmentSlot.MAINHAND)
                imp.setItemSlot(slot,sight==null ? ItemStack.EMPTY : sight.clothes.get(slot).copy());
            imp.setDropChance(slot,0);
        }
        return sight==null || source.level().getGameTime()-sight.worked>LIFETIME ? null : sight.activity;
    }

    public static boolean canLeaveUnseen(ServerLevel level, ImpostorEntity imp) {
        for (ServerPlayer watcher : level.players()) {
            if (!watcher.isAlive() || watcher.distanceToSqr(imp) > 128*128) continue;
            // Keep the double even at the edge of a wide FOV, through panes, or in a spectator's shot.
            if (watcher.distanceToSqr(imp) < 4 || sees(watcher,imp,128,-1)) return false;
        }
        return true;
    }
}

package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import java.util.Set;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** Match the actual damage callback to the death and share a receipt with 生 and rollback.
 * Never use a name, coordinates, or death time alone to identify a victim. */
final class LifeHistory {
    private LifeHistory() {}
    private record Wound(long tick,DamageSource cause,RealityLogEntry entry) {}
    private record Receipt(long tick,UUID id) {}
    private static final Map<LivingEntity,Wound> LAST=new WeakHashMap<>();
    private static final Map<LivingEntity,Receipt> TICKETS=new WeakHashMap<>();

    static UUID ticket(LivingEntity victim) {
        long tick=victim.level().getGameTime();
        var prior=TICKETS.get(victim);
        if (prior==null || prior.tick!=tick) {
            prior=new Receipt(tick,UUID.randomUUID());
            TICKETS.put(victim,prior);
        }
        return prior.id;
    }

    /** A newly written wall is as real as a wall somebody built after the death.
     * Find a free space before introducing any member of a group. */
    static Vec3 stand(ServerLevel level,LivingEntity body,Vec3 at,Set<BlockPos> repairs) {
        var box=body.getBoundingBox().move(at.subtract(body.position())).deflate(.001);
        for (int radius=0;radius<=3;radius++) for (int dy=0;dy<=3;dy++) {
            for (int x=-radius;x<=radius;x++) for (int z=-radius;z<=radius;z++) {
                if (Math.max(Math.abs(x),Math.abs(z))!=radius) continue;
                var space=box.move(x,dy,z);
                if (!SceneWriting.editable(level,BlockPos.containing(space.minX,space.minY,space.minZ))
                        || !SceneWriting.editable(level,BlockPos.containing(space.maxX,space.maxY,space.maxZ))) continue;
                if (level.noCollision(body,space) && (repairs.isEmpty()
                        || BlockPos.betweenClosedStream(space).noneMatch(repairs::contains))) return at.add(x,dy,z);
            }
        }
        throw InkSentence.error("原来的位置已经被占了，附近没有能站下的空处");
    }
    static CompoundTag snapshot(LivingEntity living) {
        var nbt=new CompoundTag();
        if (living instanceof Player) return nbt;
        try {
            living.saveWithoutId(nbt);
            CalligraphyDeathLedger.sanitizeResurrectNbt(nbt);
        } catch (RuntimeException | LinkageError failure) {
            AboveTheMemeMod.LOGGER.debug("Could not save original body {}",living.getType(),failure);
            return new CompoundTag();
        }
        return nbt;
    }

    static void origin(CompoundTag meta,LivingEntity victim,DamageSource src,boolean death) {
        meta.putString("originalCause",BrushTraces.cause(src));
        var direct=src.getDirectEntity();
        String action=BlastHistory.cause(src);
        if (direct!=null) meta.putUUID("carrier",direct.getUUID());
        if (src.getEntity()!=null) meta.putUUID("author",src.getEntity().getUUID());
        if (direct instanceof Projectile projectile) {
            if (action==null) action=projectile.getUUID().toString();
            LiveScene.describe(projectile,meta);
        }
        if (death) {
            meta.putUUID("inkDeath",ticket(victim));
            InkVillage.remember(victim,meta);
            if (!(victim instanceof Player)) meta.put("body",snapshot(victim));
            var wound=LAST.remove(victim);
            if (wound!=null && wound.cause==src && wound.tick==victim.level().getGameTime()) {
                action=wound.entry.meta().getString("inkAction");
                meta.putInt("wound",wound.entry.id());
            }
        }
        if (action==null) action=UUID.randomUUID().toString();
        meta.putString("inkAction",action);
        if ("fall".equals(src.getMsgId())) LiveScene.remember(victim,action);
    }

    static void measured(LivingEntity victim,DamageSource cause,RealityLogEntry injury) {
        LAST.put(victim,new Wound(victim.level().getGameTime(),cause,injury));
    }
    // Damage and death can be joined only during this tick. Some damage sources
    // keep the victim itself, so weak keys alone do not release old worlds.
    static void finishTick() { LAST.clear(); TICKETS.clear(); }
    static void clear() { finishTick(); }
    static void fell(LivingEntity victim,RealityLogEntry death) {
        var wound=RealityLogLedger.findById(death.meta().getInt("wound"));
        if (wound!=null) {
            wound.meta().putInt("fatal",death.id());
            InkArchive.changed(wound);
        }
        // A player can have many recorded deaths. Only the current life may be restored.
        for (var prior:InkArchive.of(victim.getUUID(),Integer.MAX_VALUE)) {
            if (prior.id()>=death.id() || prior.entityUuids().isEmpty()
                    || !victim.getUUID().equals(prior.entityUuids().get(0))) continue;
            if (prior.category()==RealityLogEntry.Category.DEATH) {
                prior.meta().putBoolean("superseded",true);
                InkArchive.changed(prior);
                break;
            }
            if (prior.category()==RealityLogEntry.Category.DAMAGE) {
                prior.meta().putInt("lifeEnded",death.id());
                InkArchive.changed(prior);
            }
        }
    }
    static void requireSameLife(RealityLogEntry e) {
        if (e.meta().contains("lifeEnded") || e.meta().contains("fatal"))
            throw InkSentence.error("这段伤属于上一条生命，请沿「后来」改写那次死亡");
    }
    static void claim(MinecraftServer server,RealityLogEntry e) {
        if (!e.meta().hasUUID("inkDeath")) return;
        UUID id=e.meta().getUUID("inkDeath");
        CalligraphyDeathLedger.redeem(server,id);
        for (var rec:AuthorRollbackManager.getRecentDeathsSnapshot())
            if (id.equals(rec.inkDeath)) rec.redacted=true;
        e.meta().putBoolean("redeemed",true);
        e.setRedacted(true);
        e.setText("survived");
    }
    static void redeemed(UUID victim,UUID id) {
        if (victim==null || id==null) return;
        var server=InkArchive.server();
        if (server==null) return;
        CalligraphyDeathLedger.redeem(server,id);
        for (var rec:AuthorRollbackManager.getRecentDeathsSnapshot())
            if (id.equals(rec.inkDeath)) rec.redacted=true;
        for (var e:InkArchive.of(victim,Integer.MAX_VALUE)) {
            if (e.category()==RealityLogEntry.Category.DEATH && e.meta().hasUUID("inkDeath")
                    && id.equals(e.meta().getUUID("inkDeath"))) {
                e.meta().putBoolean("redeemed",true);
                e.setRedacted(true);
                e.setText("survived");
                return;
            }
        }
    }
}

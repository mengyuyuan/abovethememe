package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.RelationBook.Edge;
import com.abovethememe.mixin.RelationProjectileMixin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.Comparator;
import java.util.List;

import static com.abovethememe.core.conceptknife.RelationBook.SHOT;

/** Hold one real shot while the player chooses the actor to whom its hit will be attributed. */
@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class RelationShots {
    private RelationShots() {}
    private static final String HOLD = "abovethememe:loose_shot";
    private static final int WINDOW=20*30;

    private static boolean eligible(Projectile shot, ServerPlayer owner) {
        // Teleportation and loyal-trident inventory return are separate relations.
        return (shot instanceof AbstractArrow || shot instanceof ThrowableProjectile || shot instanceof AbstractHurtingProjectile)
                && !(shot instanceof ThrownEnderpearl || shot instanceof ThrownTrident)
                && shot.getOwner()==owner && shot.isAlive() && !shot.getPersistentData().contains(HOLD) && !shot.isPassenger() && !shot.isVehicle()
                && !shot.getPersistentData().contains(HOLD) && shot.getDeltaMovement().lengthSqr()>.00001;
    }

    static String key(ServerPlayer actor,RelationBook book) {
        if (book.current(actor.getUUID(),SHOT)!=null) return null;
        Projectile closest=actor.serverLevel().getEntitiesOfClass(Projectile.class,
                        actor.getBoundingBox().inflate(32),p->eligible(p,actor) && actor.hasLineOfSight(p)).stream()
                .min(Comparator.comparingDouble(p->p.distanceToSqr(actor))).orElse(null);
        return closest==null ? SHOT : "shot:"+closest.getId();
    }

    static Edge cut(ServerPlayer player, RelationBook book, String key) {
        if (!key.equals(key(player,book))) return null;
        ServerLevel level=player.serverLevel();
        CompoundTag data=new CompoundTag();
        data.putLong("Until",level.getGameTime()+WINDOW);
        Edge edge=book.issue(player.getUUID(),SHOT,data);
        if (key.equals(SHOT)) {
            RelationCuts.tell(player,"30 秒内射出一发箭、雪球或火球，归属会自动断开。");
        } else if (level.getEntity(Integer.parseInt(key.substring(5))) instanceof Projectile shot) {
            suspend(shot,player,edge,book);
        } else {
            book.retire(edge);
            return null;
        }
        return edge;
    }

    private static void suspend(Projectile shot, ServerPlayer actor, Edge edge, RelationBook book) {
        CompoundTag hold=new CompoundTag();
        hold.putUUID("Owner",actor.getUUID());
        hold.putUUID("Ticket",edge.id());
        Vec3 motion=shot.getDeltaMovement();
        hold.putDouble("VX",motion.x);
        hold.putDouble("VY",motion.y);
        hold.putDouble("VZ",motion.z);
        hold.putBoolean("Gravity",shot.isNoGravity());
        shot.getPersistentData().put(HOLD,hold);
        var access=(RelationProjectileMixin)shot;
        access.abovethememe$relationOwner(null);
        access.abovethememe$relationCache(null);
        shot.setDeltaMovement(Vec3.ZERO);
        shot.setNoGravity(true);
        shot.hurtMarked=true;
        edge.data().putUUID("Projectile",shot.getUUID());
        edge.data().putString("Dim",actor.level().dimension().location().toString());
        edge.data().putLong("Until",actor.level().getGameTime()+WINDOW);
        book.setDirty();
        RelationCuts.tell(actor,"投射物已悬停。30 秒内用纸右键新发射者，右键空气归还自己。");
    }

    private static boolean held(Projectile shot, Edge edge) {
        CompoundTag hold=shot.getPersistentData().getCompound(HOLD);
        return edge!=null && hold.hasUUID("Ticket") && edge.id().equals(hold.getUUID("Ticket"))
                && edge.data().hasUUID("Projectile") && shot.getUUID().equals(edge.data().getUUID("Projectile"));
    }

    private static void resume(Projectile shot, LivingEntity newOwner) {
        CompoundTag hold=shot.getPersistentData().getCompound(HOLD);
        var access=(RelationProjectileMixin)shot;
        if (newOwner!=null) {
            // AbstractArrow#setOwner can silently give a creative-only arrow a survival pickup.
            var original=shot instanceof AbstractArrow arrow ? arrow.pickup : null;
            shot.setOwner(newOwner);
            if (shot instanceof AbstractArrow arrow) arrow.pickup=original;
        } else if (hold.hasUUID("Owner")) {
            access.abovethememe$relationOwner(hold.getUUID("Owner"));
            access.abovethememe$relationCache(null);
        }
        access.abovethememe$relationLeft(false);
        shot.setNoGravity(hold.getBoolean("Gravity"));
        shot.setDeltaMovement(hold.getDouble("VX"),hold.getDouble("VY"),hold.getDouble("VZ"));
        shot.hurtMarked=true;
        shot.getPersistentData().remove(HOLD);
    }

    static boolean bind(ServerPlayer actor, Edge edge, LivingEntity newOwner) {
        ServerLevel level=actor.serverLevel();
        if (!edge.in(level) || !edge.data().hasUUID("Projectile")
                || level.getGameTime()>=edge.data().getLong("Until")
                || !(level.getEntity(edge.data().getUUID("Projectile")) instanceof Projectile shot)
                || !held(shot,edge) || !shot.isAlive()) return false;
        resume(shot,newOwner);
        return true;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof Projectile shot) || !(event.getLevel() instanceof ServerLevel level)
                || !level.getServer().isSameThread()) return;
        if (shot.getPersistentData().contains(HOLD)) {
            CompoundTag hold=shot.getPersistentData().getCompound(HOLD);
            Edge edge=hold.hasUUID("Owner")?RelationBook.get(level).current(hold.getUUID("Owner"),SHOT):null;
            if (!held(shot,edge) || !edge.in(level) || edge.data().getLong("Until")<=level.getGameTime()) resume(shot,null);
            return;
        }
        if (event.loadedFromDisk() || !(shot.getOwner() instanceof ServerPlayer actor)) return;
        RelationBook book=RelationBook.get(level);
        Edge edge=book.current(actor.getUUID(),SHOT);
        if (edge!=null && !edge.data().hasUUID("Projectile") && edge.data().getLong("Until")>level.getGameTime()
                && eligible(shot,actor)) suspend(shot,actor,edge,book);
    }

    @SubscribeEvent
    public static void expire(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        if (event.getServer().overworld()==null) return;
        ServerLevel root=event.getServer().overworld();
        if (root.getGameTime()%10!=0) return;
        RelationBook book=RelationBook.get(root);
        if (book.forKind(SHOT).isEmpty()) return;
        for (Edge edge : List.copyOf(book.forKind(SHOT).values())) {
            if (root.getGameTime()<edge.data().getLong("Until")) continue;
            if (edge.data().hasUUID("Projectile")) {
                for (ServerLevel level : event.getServer().getAllLevels()) {
                    if (!edge.in(level)) continue;
                    Entity raw=level.getEntity(edge.data().getUUID("Projectile"));
                    if (raw instanceof Projectile shot && held(shot,edge)) resume(shot,null);
                }
            }
            // Unloaded entities also carry their original velocity and owner.
            // onJoin will restore them without loading their chunks here.
            book.retire(edge);
        }
    }
    @SubscribeEvent
    public static void hold(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (event.getEntity() instanceof Projectile shot && shot.getPersistentData().contains(HOLD)) event.setCanceled(true);
    }
}

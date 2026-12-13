package com.abovethememe.core.sin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** Only a real collision, followed by travel along its impulse, establishes a witness.
 * Unfinished observations stay in memory. A logout or dimension change breaks the chain. */
public final class KindnessHistory {
    private KindnessHistory() {}
    private static final String KEY="abovethememe:kindness_history";
    private static final Map<LivingEntity,Push> pending=new WeakHashMap<>();
    private enum Risk { SAFE, HEAT, THORNS, DROP, UNKNOWN }

    private static final class Push {
        final UUID actor;
        final long started;
        final Vec3 start,dir;
        final Risk before;
        final String world;
        Vec3 last;
        boolean contested,fall;
        int clear;
        Push(ServerLevel sl,LivingEntity source,LivingEntity target,Vec3 dir) {
            world=sl.dimension().location().toString();
            actor=source.getUUID();
            started=sl.getGameTime();
            start=last=target.position();
            this.dir=dir;
            before=risk(sl,target);
        }
    }

    public static void gift(LivingEntity receiver,LivingEntity giver,UUID receipt) {
        record(receiver,giver,"return",receipt);
        record(giver,receiver,"received",receipt);
    }

    private static void record(LivingEntity who,LivingEntity other,String kind,UUID ticket) {
        var data=who.getPersistentData();
        var rows=data.getList(KEY,Tag.TAG_COMPOUND);
        for (var element:rows) {
            var entry=(CompoundTag)element;
            if (entry.hasUUID("Ticket") && ticket.equals(entry.getUUID("Ticket"))) return;
        }
        var row=new CompoundTag();
        row.putUUID("Ticket",ticket);
        row.putUUID("Other",other.getUUID());
        row.putString("Action",kind);
        row.putLong("Tick",who.level().getGameTime());
        row.putString("World",who.level().dimension().location().toString());
        while (rows.size()>=16) rows.remove(0);
        rows.add(row);
        data.put(KEY,rows);
    }

    private static Risk risk(ServerLevel sl,LivingEntity e) {
        var pos=e.blockPosition();
        if (!sl.hasChunkAt(pos)) return Risk.UNKNOWN;
        var feet=sl.getBlockState(pos);
        var floor=sl.getBlockState(pos.below());
        if (feet.is(BlockTags.FIRE) || feet.getFluidState().is(FluidTags.LAVA)
                || floor.is(Blocks.MAGMA_BLOCK) || CampfireBlock.isLitCampfire(feet)) return Risk.HEAT;
        if (feet.is(Blocks.SWEET_BERRY_BUSH) || feet.is(Blocks.CACTUS) || floor.is(Blocks.CACTUS))
            return Risk.THORNS;
        if (!e.onGround()) return Risk.DROP;
        return floor.isFaceSturdy(sl,pos.below(),net.minecraft.core.Direction.UP) ? Risk.SAFE : Risk.UNKNOWN;
    }

    /** 'before' is the target's velocity at the actual Entity.push call site. */
    public static void contact(LivingEntity from,LivingEntity to,Vec3 before) {
        if (!(to.level() instanceof ServerLevel sl) || from.level()!=sl || from==to
                || !to.isAlive() || to.isPassenger() || to.isSpectator() || !to.onGround()
                || from.isPassenger() || from.isSpectator() || from.distanceToSqr(to)>9) return;
        var impulse=to.getDeltaMovement().subtract(before).multiply(1,0,1);
        if (impulse.lengthSqr()<.000025) return;
        var existing=pending.get(to);
        if (existing!=null && sl.getGameTime()-existing.started<=20) {
            if (!existing.actor.equals(from.getUUID()) || existing.dir.dot(impulse)<=0) existing.contested=true;
            return;
        }
        if (SinScoreTracker.isExemptEntity(from) || before.horizontalDistanceSqr()>.0064) return;
        var dir=impulse.normalize();
        var approach=from.position().subtract(from.xo,from.yo,from.zo);
        if (approach.horizontalDistanceSqr()>1 || Math.max(approach.dot(dir),from.getDeltaMovement().dot(dir))<.035
                || to.position().subtract(from.position()).dot(dir)<.05) return;
        var push=new Push(sl,from,to,dir);
        if (push.before==Risk.UNKNOWN || push.before==Risk.DROP) return;
        pending.put(to,push);
    }

    private static LivingEntity cause(ServerLevel sl,LivingEntity victim,Push p) {
        var traveled=victim.position().subtract(p.start);
        var step=victim.position().subtract(p.last);
        p.last=victim.position();
        double forward=traveled.dot(p.dir);
        if (sl.getGameTime()-p.started>(p.fall?36:12) || p.contested || victim.isPassenger()
                || !p.world.equals(sl.dimension().location().toString()) || step.y>.32
                || step.horizontalDistanceSqr()>.36 || step.dot(p.dir)<-.045 || forward<-.035
                || forward>2.5 || traveled.horizontalDistanceSqr()-forward*forward>.09
                || !(sl.getEntity(p.actor) instanceof LivingEntity actor) || SinScoreTracker.isExemptEntity(actor)) {
            pending.remove(victim);
            return null;
        }
        if (forward<.025) return null;
        if (!victim.onGround() && traveled.y<-.1) p.fall=true;
        return actor;
    }

    public static void tick(LivingEntity victim) {
        if (!(victim.level() instanceof ServerLevel sl) || pending.isEmpty()) return;
        var p=pending.get(victim);
        if (p==null) return;
        var actor=cause(sl,victim,p);
        if (actor==null || p.before==Risk.SAFE) return;
        if (risk(sl,victim)!=Risk.SAFE || victim.isOnFire()) { p.clear=0; return; }
        if (++p.clear<4) return;
        pending.remove(victim);
        SinScoreTracker.addRedemption(actor,10);
        record(actor,victim,"rescue",UUID.randomUUID());
    }

    public static void damage(LivingEntity victim,DamageSource src) {
        if (!(victim.level() instanceof ServerLevel sl)) return;
        var p=pending.get(victim);
        if (p==null) return;
        if (src.getEntity()!=null) { pending.remove(victim); return; }
        var actor=cause(sl,victim,p);
        if (actor==null || p.before!=Risk.SAFE) return;
        var danger=risk(sl,victim);
        if (!(danger==Risk.HEAT && (src.is(DamageTypes.HOT_FLOOR) || src.is(DamageTypes.LAVA)
                || src.is(DamageTypes.IN_FIRE) || src.getMsgId().equals("campfire"))
                || danger==Risk.THORNS && (src.is(DamageTypes.CACTUS) || src.is(DamageTypes.SWEET_BERRY_BUSH))
                || p.fall && src.is(DamageTypes.FALL) && victim.getY()<p.start.y-3)) return;
        pending.remove(victim);
        SinScoreTracker.addSin(actor,10);
        SinScoreTracker.markHostileAction(actor,sl.getGameTime());
        record(actor,victim,"endanger",UUID.randomUUID());
    }
}

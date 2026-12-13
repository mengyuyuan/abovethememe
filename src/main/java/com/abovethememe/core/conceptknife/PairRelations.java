package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RelationBook.Edge;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.UUID;

/** A paper addresses a single source in a single dimension. Never snapshot an entity or its inventory. */
final class PairRelations {
    static final String AGGRO="pursuit", SEAT="seat", PRICE="discount", JOB="job";
    private static final List<String> KINDS=List.of(AGGRO,SEAT,PRICE,JOB);
    private PairRelations() {}

    static String name(String kind) {
        return switch (kind) {
            case AGGRO -> "此刻的仇恨";
            case SEAT -> "骑手与坐骑";
            case PRICE -> "专属交易折扣";
            case JOB -> "村民与工作站";
            default -> "";
        };
    }

    static String hint(String kind) {
        return switch (kind) {
            case AGGRO -> "30 秒内右键可见的普通盔甲架。新的攻击会打断引诱。";
            case SEAT -> "右键近旁有空位的坐骑、船或普通矿车。成功前保留原座。";
            case PRICE -> "右键潜行同意的玩家。限这位村民，沿用原优惠的剩余时间。";
            case JOB -> "潜行右键同职业的空工作站。接线前保留旧岗位。";
            default -> "";
        };
    }

    static String label(Edge e) {
        return name(e.kind())+" · "+e.data().getString("Label");
    }

    static boolean near(ServerPlayer actor,Entity e) {
        return e!=null && e.isAlive() && !e.isRemoved() && actor.level()==e.level()
                && actor.mayBuild() && actor.distanceToSqr(e)<=100 && !actor.isSpectator()
                && actor.serverLevel().hasChunkAt(e.blockPosition())
                && actor.serverLevel().getWorldBorder().isWithinBounds(e.blockPosition())
                && actor.serverLevel().mayInteract(actor,e.blockPosition())
                && (!(e instanceof LivingEntity living) || RelationCuts.allowed(actor,living));
    }

    private static String action(String kind,Entity from,String end) {
        return kind+":"+from.getUUID()+":"+end;
    }

    private static String show(Entity e) {
        return e.getDisplayName().getString();
    }

    private static String recover(Edge e) { return "recover:"+e.kind()+":"+e.id(); }

    static void list(RelationCuts layer,Focus f,RelationBook book,List<TraitEntry> rows) {
        ServerPlayer actor=f.actor();
        UUID owner=actor.getUUID();
        if (f.self()) {
            for (String kind : KINDS) {
                Edge e=book.current(owner,kind);
                if (e!=null) layer.row(rows,recover(e),"[关系] "+(e.live()?"切回":"补回")+" · "+label(e),
                        "撤销外接并换发关系纸。对空使用可放回原处，不延长时限。");
            }
        }
        if (!(f.target() instanceof LivingEntity from) || !near(actor,from)) return;
        if (from instanceof Mob mob && mob.getTarget()==actor && !mob.isNoAi()
                && book.current(owner,AGGRO)==null && !hasSource(book,AGGRO,from.getUUID())) {
            layer.row(rows,action(AGGRO,mob,owner.toString()),"[关系] "+show(mob)+" → "+show(actor)+" · 此刻的仇恨",hint(AGGRO));
        }
        if (book.current(owner,SEAT)==null && SeatTransfer.eligible(actor,from) && !hasSource(book,SEAT,from.getUUID())) {
            Entity old=from.getVehicle();
            layer.row(rows,action(SEAT,from,old.getUUID().toString()),"[关系] "+show(from)+" → "+show(old)+" · 座位",hint(SEAT));
        }
        if (from instanceof Villager villager) VillagerRelations.list(layer,f,book,villager,rows);
    }

    static boolean hasSource(RelationBook book,String kind,UUID from) {
        return book.forKind(kind).values().stream().anyMatch(e->from.equals(e.data().getUUID("From")));
    }

    static Edge cut(Focus f,RelationBook book,String key) {
        ServerPlayer actor=f.actor();
        if (f.self() && key.startsWith("recover:")) {
            for (String kind : KINDS) {
                var e=book.current(actor.getUUID(),kind);
                if (e==null || !recover(e).equals(key) || !e.in(f.level()) || expired(e,f.level())) continue;
                var data=e.data().copy();
                clear(f.level(),book,e);
                data.remove("To");
                data.remove("Live");
                return book.issue(actor.getUUID(),kind,data);
            }
            return null;
        }
        if (!(f.target() instanceof LivingEntity from) || !near(actor,from)) return null;
        int split=key.indexOf(':');
        if (split<1) return null;
        String kind=key.substring(0,split);
        if (!KINDS.contains(kind) || book.current(actor.getUUID(),kind)!=null) return null;
        CompoundTag d=new CompoundTag();
        d.putString("Dim",f.level().dimension().location().toString());
        d.putUUID("From",from.getUUID());
        d.putString("Label",show(from));
        d.putLong("Until",f.level().getGameTime()+1200);
        switch (kind) {
            case AGGRO -> {
                if (!(from instanceof Mob mob) || mob.getTarget()!=actor || mob.isNoAi()
                        || !key.equals(action(AGGRO,mob,actor.getUUID().toString())) || hasSource(book,AGGRO,mob.getUUID())) return null;
                mob.setTarget(null);
                if (mob.getTarget()!=null) return null;
                d.putInt("HurtAt",mob.getLastHurtByMobTimestamp());
                d.putLong("Until",f.level().getGameTime()+600);
                if (mob.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET)
                        && mob.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null)==actor) {
                    mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
                    d.putBoolean("BrainTarget",true);
                }
                mob.getNavigation().stop();
            }
            case SEAT -> {
                if (!SeatTransfer.eligible(actor,from) || hasSource(book,SEAT,from.getUUID())
                        || !key.equals(action(SEAT,from,from.getVehicle().getUUID().toString()))) return null;
                d.putUUID("Vehicle",from.getVehicle().getUUID());
                d.putString("Label",show(from)+" → "+show(from.getVehicle()));
            }
            case JOB, PRICE -> {
                if (!(from instanceof Villager v) || !VillagerRelations.prepare(actor,book,v,kind,key,d)) return null;
            }
            default -> { return null; }
        }
        return book.issue(actor.getUUID(),kind,d);
    }

    static boolean expired(Edge e,ServerLevel level) {
        return level.getGameTime()>=e.data().getLong("Until");
    }

    static Entity source(ServerLevel level,Edge e) {
        return e.in(level) && e.data().hasUUID("From") ? level.getEntity(e.data().getUUID("From")) : null;
    }

    static boolean bind(Focus f,RelationBook book,Edge e) {
        if (!KINDS.contains(e.kind()) || !e.in(f.level()) || expired(e,f.level())) return false;
        if (f.self()) {
            if (e.kind().equals(PRICE) && source(f.level(),e) instanceof Villager v) VillagerRelations.close(v,e);
            return true; // The caller retires the ticket. Native prices/targeting resume.
        }
        Entity from=source(f.level(),e);
        if (!near(f.actor(),from)) return false;
        return switch (e.kind()) {
            case AGGRO -> from instanceof Mob mob && f.target() instanceof ArmorStand stand
                    && lure(f,book,e,mob,stand);
            case SEAT -> from instanceof LivingEntity rider && SeatTransfer.move(f.actor(),e,rider,f.target());
            case PRICE -> from instanceof Villager v && f.target() instanceof ServerPlayer other
                    && VillagerRelations.lend(f.actor(),book,e,v,other);
            case JOB -> from instanceof Villager v && f.block() && VillagerRelations.move(f.actor(),v,e,f.pos());
            default -> false;
        };
    }

    static void connect(RelationBook book,Edge e,Entity target) {
        e.data().putUUID("To",target.getUUID());
        e.data().putBoolean("Live",true);
        book.setDirty();
    }

    private static boolean lure(Focus f,RelationBook book,Edge e,Mob mob,ArmorStand stand) {
        if (!near(f.actor(),stand) || mob.getTarget()!=null || mob.isNoAi() || !calm(e,mob)
                || mob.isAlliedTo(stand) || stand.isMarker() || stand.isInvisible() || !mob.canAttack(stand)
                || mob.distanceToSqr(stand)>144 || !mob.hasLineOfSight(stand)) return false;
        mob.setTarget(stand);
        if (mob.getTarget()!=stand) return false;
        if (e.data().getBoolean("BrainTarget")) mob.getBrain().setMemory(MemoryModuleType.ATTACK_TARGET,stand);
        mob.getNavigation().moveTo(stand,1.0);
        connect(book,e,stand);
        return true;
    }

    private static boolean chasing(ServerLevel level,Edge e,Mob mob) {
        if (!calm(e,mob) || mob.isNoAi()) return false;
        if (!e.live()) return mob.getTarget()==null;
        var stand=validStand(level,e);
        if (stand==null || mob.distanceToSqr(stand)>576 || !mob.canAttack(stand) || mob.isAlliedTo(stand)) return false;
        // Vanilla target selectors sometimes clear a cached target on stop.
        // Preserve a new provocation or a different target chosen by the mob.
        if (mob.getTarget()==null) mob.setTarget(stand);
        if (mob.getTarget()!=stand) return false;
        if (mob.tickCount%10==0 && mob.getNavigation().isDone() && mob.distanceToSqr(stand)>4)
            mob.getNavigation().moveTo(stand,1.0);
        return true;
    }

    private static boolean calm(Edge e,Mob mob) {
        return e.data().getInt("HurtAt")==mob.getLastHurtByMobTimestamp();
    }

    /** A loose paper blocks only the original target. Once bound, the stand
     * wins passive target scans (e.g. zombies looking for nearby villagers).
     * A fresh provocation immediately restores the mob's own selection. */
    static boolean severed(LivingEntity from,LivingEntity target) {
        if (!(from instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)) return false;
        for (var e : RelationBook.get(level).forKind(AGGRO).values()) {
            if (!from.getUUID().equals(e.data().getUUID("From")) || !e.in(level)) continue;
            if (!calm(e,mob) || expired(e,level)) return false;
            if (!e.live()) return e.owner().equals(target.getUUID());
            var stand=validStand(level,e);
            return stand!=null && target!=stand;
        }
        return false;
    }

    private static ArmorStand validStand(ServerLevel level,Edge e) {
        if (!e.data().hasUUID("To")) return null;
        return level.getEntity(e.data().getUUID("To")) instanceof ArmorStand stand && stand.isAlive()
                && !stand.isMarker() && !stand.isInvisible() ? stand : null;
    }

    private static void clear(ServerLevel level,RelationBook book,Edge e) {
        book.retire(e);
        Entity from=source(level,e);
        if (e.kind().equals(PRICE) && from instanceof Villager v) VillagerRelations.close(v,e);
        if (!e.kind().equals(AGGRO) || !(from instanceof Mob mob) || !e.data().hasUUID("To")) return;
        UUID to=e.data().getUUID("To");
        if (mob.getTarget()!=null && to.equals(mob.getTarget().getUUID())) {
            mob.setTarget(null);
            mob.getNavigation().stop();
        }
        if (e.data().getBoolean("BrainTarget")
                && mob.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).filter(t -> to.equals(t.getUUID())).isPresent())
            mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
    }

    static void leave(ServerPlayer p) {
        MinecraftServer server=p.serverLevel().getServer();
        if (server.overworld()==null) return;
        var book=RelationBook.get(server.overworld());
        for (String kind : KINDS) {
            for (var e : List.copyOf(book.forKind(kind).values())) {
                if (!e.owner().equals(p.getUUID()) && !(e.data().hasUUID("To") && e.data().getUUID("To").equals(p.getUUID()))) continue;
                for (ServerLevel level : server.getAllLevels()) if (e.in(level)) clear(level,book,e);
            }
        }
    }

    static void tick(MinecraftServer server) {
        if (server.overworld()==null) return;
        var book=RelationBook.get(server.overworld());
        for (String kind : KINDS) {
            if (book.forKind(kind).isEmpty()) continue;
            for (Edge e : List.copyOf(book.forKind(kind).values())) {
                ServerLevel level=null;
                for (ServerLevel candidate : server.getAllLevels()) if (e.in(candidate)) { level=candidate; break; }
                if (level==null) { book.retire(e); continue; }
                if (!valid(level,e)) clear(level,book,e);
            }
        }
    }

    private static boolean valid(ServerLevel level,Edge e) {
        var from=source(level,e);
        if (from==null || !from.isAlive() || expired(e,level)) return false;
        if (!(level.getEntity(e.owner()) instanceof ServerPlayer actor) || !actor.isAlive() || actor.isSpectator()) return false;
        CompoundTag d=e.data();
        return switch (e.kind()) {
            case AGGRO -> from instanceof Mob mob && chasing(level,e,mob);
            case PRICE -> from instanceof Villager v && VillagerRelations.valid(level,e,actor,v);
            case SEAT -> from.getVehicle()!=null && d.hasUUID("Vehicle") && d.getUUID("Vehicle").equals(from.getVehicle().getUUID());
            case JOB -> from instanceof Villager v && VillagerRelations.stillEmployed(v,e);
            default -> false;
        };
    }
}

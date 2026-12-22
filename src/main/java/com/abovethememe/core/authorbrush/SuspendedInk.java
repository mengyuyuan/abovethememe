package com.abovethememe.core.authorbrush;

import com.abovethememe.network.ModNetwork;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** No tag and no zero velocity is ever saved on the subject. Losing the editor or reloading
 * the chunk simply stops suppressing this one tick method. Client marks are short lived. */
public final class SuspendedInk {
    private SuspendedInk() {}
    public interface Fuse { void above$extinguish(); }
    public interface Arrow { boolean above$embedded(); }
    private record Hold(ServerPlayer writer,Entity object,long heartbeat) {}
    private record Still(long until,Vec3 at,int fuse) {}
    private static final Map<UUID,Hold> SERVER=new HashMap<>();
    private static final Map<Entity,Still> CLIENT=new WeakHashMap<>();
    private static final String STILL="ink.still", GO="ink.go";

    public static boolean held(Entity e) {
        if (e.level().isClientSide) {
            var s=CLIENT.get(e);
            return s!=null && s.until>=e.level().getGameTime();
        }
        return !SERVER.isEmpty() && SERVER.containsKey(e.getUUID());
    }
    static boolean mine(ServerPlayer author,Entity obj) {
        var h=SERVER.get(obj.getUUID());
        return h!=null && h.writer==author;
    }
    static void check(ServerPlayer author,Entity obj) {
        if (held(obj) && !mine(author,obj)) throw InkSentence.error("另一个人正悬着这一笔");
    }
    static void start(ServerPlayer author,Entity obj) {
        check(author,obj);
        if (!LiveScene.pausable(obj)) throw InkSentence.error("这一刻已经过去，看看它留下的经过");
        if (!mine(author,obj)) {
            release(author,null);
            notify(obj,true);
        }
        SERVER.put(obj.getUUID(),new Hold(author,obj,author.serverLevel().getGameTime()));
    }
    static void release(ServerPlayer author,UUID which) {
        SERVER.values().removeIf(h->{
            if (h.writer!=author || which!=null && !h.object.getUUID().equals(which)) return false;
            notify(h.object,false);
            return true;
        });
    }
    static void tick(MinecraftServer server) {
        if (SERVER.isEmpty()) return;
        SERVER.values().removeIf(h->{
            var e=h.object;
            var p=h.writer;
            long now=p.serverLevel().getGameTime();
            if (e.isRemoved() || !p.isAlive() || p.isRemoved() || p.level()!=e.level() || !BrushTraces.held(p)
                    || p.distanceToSqr(e)>BrushTraces.RANGE*BrushTraces.RANGE || now-h.heartbeat>100
                    || p.connection!=null && server.getPlayerList().getPlayer(p.getUUID())!=p
                    || p.serverLevel().getEntity(e.getUUID())!=e) {
                notify(e,false);
                return true;
            }
            if (now%15==0) notify(e,true);
            return false;
        });
    }
    static void clear() { SERVER.clear(); }
    private static void notify(Entity e,boolean hold) {
        if (!(e.level() instanceof ServerLevel level)) return;
        var v=e.getDeltaMovement();
        String position=e.getUUID()+" "+e.getX()+" "+e.getY()+" "+e.getZ()+" "+v.x+" "+v.y+" "+v.z
                +" "+(e instanceof PrimedTnt t?t.getFuse():0);
        for (var p:level.players()) if (p.connection!=null && p.distanceToSqr(e)<128*128)
            ModNetwork.sendToPlayer(p,new InkReply(-e.getId(),true,hold?STILL:GO,position));
    }
    public static boolean receive(net.minecraft.world.level.Level level,InkReply reply) {
        if (!STILL.equals(reply.message()) && !GO.equals(reply.message())) return false;
        if (level==null) return true;
        var e=level.getEntity(-reply.serial());
        var a=reply.words().split(" ");
        if (e==null || a.length!=8 || !e.getUUID().toString().equals(a[0])) return true;
        if (STILL.equals(reply.message())) {
            CLIENT.put(e,new Still(level.getGameTime()+45,new Vec3(Double.parseDouble(a[1]),Double.parseDouble(a[2]),
                    Double.parseDouble(a[3])),Integer.parseInt(a[7])));
            clientTick(e);
        } else {
            CLIENT.remove(e);
            if (!(e instanceof Creeper)) {
                e.setPos(Double.parseDouble(a[1]),Double.parseDouble(a[2]),Double.parseDouble(a[3]));
                e.setDeltaMovement(Double.parseDouble(a[4]),Double.parseDouble(a[5]),Double.parseDouble(a[6]));
            }
        }
        return true;
    }
    public static boolean clientTick(Entity e) {
        if (CLIENT.isEmpty() || e instanceof Creeper) return false;
        var s=CLIENT.get(e);
        if (s==null) return false;
        if (s.until<e.level().getGameTime()) { CLIENT.remove(e); return false; }
        e.setPos(s.at.x,s.at.y,s.at.z);
        if (e instanceof PrimedTnt tnt) tnt.setFuse(s.fuse);
        return true;
    }
}

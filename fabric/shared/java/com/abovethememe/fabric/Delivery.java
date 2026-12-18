package com.abovethememe.fabric;

import com.abovethememe.network.ModNetwork;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.*;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import java.util.function.*;

public final class Delivery {
    private Delivery() {}
    public record TargetPoint(double x,double y,double z,double distance,ResourceKey<Level> dimension) {}
    public record Route<T>(Function<T,Collection<ServerPlayer>> find) {
        public Collection<ServerPlayer> with(Supplier<T> target) { return find.apply(target.get()); }
        public Collection<ServerPlayer> noArg() { return find.apply(null); }
    }
    public static final Route<Void> ALL=new Route<>(n->PlayerLookup.all(Platform.getCurrentServer()));
    public static final Route<ResourceKey<Level>> DIMENSION=new Route<>(key->{
        ServerLevel level=Platform.getCurrentServer().getLevel(key);
        return level==null?List.of():level.players();
    });
    public static final Route<LevelChunk> TRACKING_CHUNK=new Route<>(chunk->
            PlayerLookup.tracking((ServerLevel)chunk.getLevel(),chunk.getPos()));
    public static final Route<TargetPoint> NEAR=new Route<>(p->{
        ServerLevel level=Platform.getCurrentServer().getLevel(p.dimension);
        return level==null?List.of():PlayerLookup.around(level,new Vec3(p.x,p.y,p.z),p.distance);
    });
    public static void sendToPlayer(ServerPlayer player,Object packet) {
        if(player.connection!=null) ModNetwork.CHANNEL.send(player,packet);
    }
    public static void sendToPlayersTrackingEntityAndSelf(Entity entity,Object packet) {
        var viewers=PlayerLookup.tracking(entity);
        viewers.forEach(p->sendToPlayer(p,packet));
        if(entity instanceof ServerPlayer p && !viewers.contains(p)) sendToPlayer(p,packet);
    }
    public static void sendToPlayersTrackingChunk(ServerLevel level,ChunkPos pos,Object packet) {
        PlayerLookup.tracking(level,pos).forEach(p->sendToPlayer(p,packet));
    }
    public static void sendToPlayersNear(ServerLevel level,ServerPlayer skip,double x,double y,double z,double radius,Object packet) {
        for(var p:PlayerLookup.around(level,new Vec3(x,y,z),radius)) if(p!=skip) sendToPlayer(p,packet);
    }
    public static void sendToAllPlayers(Object packet) {
        if(Platform.getCurrentServer()!=null) ALL.noArg().forEach(p->sendToPlayer(p,packet));
    }
    public static void sendToPlayersInDimension(ServerLevel level,Object packet) {
        level.players().forEach(p->sendToPlayer(p,packet));
    }
}

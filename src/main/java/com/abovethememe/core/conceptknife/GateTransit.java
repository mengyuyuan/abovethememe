package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.core.conceptknife.GateLinks.Link;
import com.abovethememe.network.GateState;
import com.abovethememe.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

final class GateTransit {
    private GateTransit() {}

    static void tick(MinecraftServer server) {
        var book = GateLedger.get(server);
        var links = book.links;
        if (server.getTickCount()%20 == 0 && links.migrate(server)) book.setDirty();
        for (var player : List.copyOf(server.getPlayerList().getPlayers())) {
            Link link = links.host(player.getUUID());
            if (link != null) update(player,links,link);
        }
    }

    static boolean available(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !p.isSleeping() && !p.isPassenger() && !p.isVehicle()
                && !p.isFallFlying() && !p.isSwimming() && !p.isInLava() && !WorldConceptHandler.isActionFrozen(p)
                && !VoidPrisonManager.isImprisoned(p.getUUID()) && !PlayerBlockCaptivityManager.isPlayerBlockified(p)
                && LivingLiquefactionHandler.getLiquidForm(p) == LivingLiquefactionHandler.LIQUID_NONE
                && !Flat2dCapabilityProvider.get(p).map(cap -> cap.is2d()).orElse(false);
    }

    static void show(ServerPlayer p, Link link, int kind) {
        if (link.shown == kind && (kind == 0 || (link.entityId == p.getId() && p.tickCount % 20 != 0))) return;
        link.shown = kind;
        link.entityId = p.getId();
        if (p.connection != null) ModNetwork.sendToTracking(p,new GateState(p.getId(),p.getUUID(),kind));
    }

    static void update(ServerPlayer p, GateLinks links, Link link) {
        if (!available(p)) {
            show(p,link,0);
            return;
        }
        // Closing the passage does not remove the body. Refresh it even during a long crouch.
        show(p,link,link.kind);
        if (p.isShiftKeyDown()) return;
        AABB box = p.getBoundingBox().inflate(1.5,.15,1.5).expandTowards(0,2,0);
        Exit exit = null;
        for (Entity traveller : p.serverLevel().getEntities(p,box,e -> eligible(e,links))) {
            if (!touches(p,traveller,link.kind)) continue;
            // Share a single portal search among the travellers crossing this tick.
            // End return positions, conversely, are specific to the traveller.
            if (exit==null || link.kind==LivingGate.END) exit = destination(p,link,traveller);
            if (exit != null) travel(traveller,exit);
        }
    }

    private static boolean eligible(Entity e, GateLinks links) {
        if (!(e instanceof ServerPlayer || e instanceof Mob || e instanceof ItemEntity)
                || !e.isAlive() || e.isSpectator() || e.isPassenger() || e.isVehicle() || e.isOnPortalCooldown()
                || links.host(e.getUUID()) != null || e.level().getGameTime() < e.getPersistentData().getLong(WorldConceptHandler.TAG_PORTAL_CD)
                || VoidPrisonManager.isImprisoned(e.getUUID())) return false;
        return e instanceof ServerPlayer sp ? !sp.isSleeping() && !WorldConceptHandler.isActionFrozen(sp)
                && !PlayerBlockCaptivityManager.isPlayerBlockified(sp)
                : !WorldConceptHandler.isInsideActiveTimeStop((ServerLevel)e.level(),e);
    }

    private static boolean touches(ServerPlayer p, Entity e, int kind) {
        double x=e.getX()-p.getX(), z=e.getZ()-p.getZ(), y=p.getY();
        AABB bounds=e.getBoundingBox();
        boolean intersects;
        if (kind==LivingGate.END) {
            intersects=bounds.intersects(p.getX()-1.5,y-.05,p.getZ()-1.5,p.getX()+1.5,y+.33,p.getZ()+1.5);
        } else if (kind==LivingGate.GATEWAY) {
            intersects=bounds.intersects(p.getX()-.5,y,p.getZ()-.5,p.getX()+.5,y+1.015,p.getZ()+.5);
        } else {
            double yaw=Math.toRadians(p.getYRot()), sin=Math.sin(yaw), cos=Math.cos(yaw);
            double half=(Math.abs(sin)+Math.abs(cos))*e.getBbWidth()*.5;
            intersects=bounds.maxY>y+.015 && bounds.minY<y+3.015 && Math.abs(z*cos-x*sin)<=.13+half
                    && Math.abs(x*cos+z*sin)<=1+half;
        }
        return intersects && clear(p.serverLevel(),p.position().add(0,kind==LivingGate.END?.18:1,0),bounds.getCenter(),p);
    }

    private static boolean clear(ServerLevel level, Vec3 a, Vec3 b, Entity e) {
        return level.clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,e)).getType() == HitResult.Type.MISS;
    }

    record Exit(ServerLevel level, Vec3 point) {}

    static Exit destination(ServerPlayer host, Link link, Entity traveller) {
        var source = host.serverLevel();
        var server = source.getServer();
        if (link.kind==LivingGate.GATEWAY) {
            var key = WorldConceptSavedData.resolveDimKey(link.dimension);
            ServerLevel end = key==null ? null : server.getLevel(key);
            if (end==null) return null;
            var gateway = new TheEndGatewayBlockEntity(link.base,Blocks.END_GATEWAY.defaultBlockState());
            gateway.setLevel(end);
            GateLedger.restore(gateway,link.gateway);
            var point = GateLedger.gatewayExit(gateway,end,link.base);
            if (point==null) return null;
            var updated = GateLedger.snapshot(gateway);
            if (!updated.equals(link.gateway)) {
                link.gateway = updated;
                GateLedger.get(server).setDirty();
            }
            return new Exit(end,point);
        }
        if (link.kind==LivingGate.END) {
            if (source.dimension()!=Level.END) {
                var end = server.getLevel(Level.END);
                if (end==null) return null;
                GateLedger.platform(end);
                return new Exit(end,Vec3.atBottomCenterOf(ServerLevel.END_SPAWN_POINT.below()));
            }
            var home = server.overworld();
            Vec3 spawn = traveller instanceof ServerPlayer sp ? GateLedger.respawn(sp,home) : null;
            if (spawn==null) spawn = Vec3.atBottomCenterOf(home.getHeightmapPos(
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,home.getSharedSpawnPos()));
            return new Exit(home,spawn);
        }

        return netherExit(host);
    }

    static boolean portableNether(ServerPlayer player) {
        var exit = netherExit(player);
        if (exit == null) return false;
        travel(player, exit);
        return player.serverLevel() == exit.level();
    }

    private static Exit netherExit(ServerPlayer host) {
        var source = host.serverLevel();
        ServerLevel dest = source.getServer().getLevel(source.dimension()==Level.NETHER ? Level.OVERWORLD : Level.NETHER);
        if (dest==null) return null;
        var target = scaled(host,dest);
        BlockPos portal = GateLedger.existing(dest,target);
        if (portal==null || !dest.getBlockState(portal).is(Blocks.NETHER_PORTAL)
                || BlockMechanicManager.hasFlag(dest,portal,BlockMechanicManager.BLOCK_PORTAL)) {
            // Vanilla chooses a buildable site close to the scaled X/Z and creates the frame and portal POIs.
            var built = dest.getPortalForcer().createPortal(target,host.getDirection().getClockWise().getAxis());
            if (built.isEmpty()) return null;
            portal = built.get().minCorner;
        }
        var state = dest.getBlockState(portal);
        if (!state.is(Blocks.NETHER_PORTAL)) return null;
        var rect = net.minecraft.BlockUtil.getLargestRectangleAround(portal,state.getValue(NetherPortalBlock.AXIS),
                21,Direction.Axis.Y,21,pos -> dest.getBlockState(pos)==state);
        var axis = state.getValue(NetherPortalBlock.AXIS);
        double middle = (rect.axis1Size-1)*.5;
        return new Exit(dest,Vec3.atBottomCenterOf(rect.minCorner)
                .add(axis==Direction.Axis.X ? middle : 0,.02,axis==Direction.Axis.Z ? middle : 0));
    }

    static BlockPos scaled(ServerPlayer host, ServerLevel dest) {
        double scale = DimensionType.getTeleportationScale(host.serverLevel().dimensionType(),dest.dimensionType());
        return dest.getWorldBorder().clampToBounds(host.getX()*scale,host.getY(),host.getZ()*scale);
    }

    private static void travel(Entity e, Exit exit) {
        var from = (ServerLevel)e.level();
        var dest = exit.level();
        var to = exit.point();
        if (VoidPrisonManager.shouldBlockDirectTeleport(e,to.x,to.y,to.z,dest.dimension())) return;
        var old = e.position();
        // Newly created portals need the same short ticket as vanilla arrivals.
        // Entity.restoreFrom copies portalCooldown before the destination chunk
        // starts tracking the new entity. An immediate UUID lookup can miss it.
        var arrival = BlockPos.containing(to);
        dest.getChunkSource().addRegionTicket(TicketType.PORTAL,new ChunkPos(arrival),3,arrival);
        int cooldown = e.getPortalCooldown();
        e.setPortalCooldown();
        if (!WorldConceptHandler.moveThroughPortal(from,e,dest,to.x,to.y,to.z)) {
            e.setPortalCooldown(cooldown);
            return;
        }
        pulse(from,old);
        pulse(dest,to);
    }

    private static void pulse(ServerLevel level, Vec3 pos) {
        level.sendParticles(ParticleTypes.REVERSE_PORTAL,pos.x,pos.y+.8,pos.z,24,.23,.48,.23,.06);
        level.playSound(null,BlockPos.containing(pos),SoundEvents.ENDERMAN_TELEPORT,SoundSource.PLAYERS,.6f,1.2f);
    }
}

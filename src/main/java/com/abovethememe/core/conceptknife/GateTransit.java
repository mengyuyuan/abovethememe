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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;

final class GateTransit {
    private static final TicketType<ChunkPos> OPEN = TicketType.create("abovethememe_gate",
            Comparator.comparingLong(ChunkPos::toLong),65);
    private GateTransit() {}

    static void tick(MinecraftServer server) {
        var links = GateLedger.get(server).links;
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
        var key = WorldConceptSavedData.resolveDimKey(link.dimension);
        ServerLevel source = key == null ? null : p.serverLevel().getServer().getLevel(key);
        if (source == null || p.isShiftKeyDown() || !available(p)) {
            show(p,link,0);
            return;
        }
        // A short lease follows the open end. No permanent force-loads for papers, offline or crouching players.
        int now = source.getServer().getTickCount();
        if (now >= link.nextLease) {
            link.cells.stream().map(ChunkPos::new).distinct().forEach(chunk ->
                    source.getChunkSource().addRegionTicket(OPEN,chunk,2,chunk));
            link.nextLease = now + 40;
        }
        for (var cell : link.cells) {
            if (!source.hasChunkAt(cell) || LivingGate.kind(source.getBlockState(cell)) != link.kind
                    || !BlockMechanicManager.hasFlag(source,cell,BlockMechanicManager.BLOCK_PORTAL)) {
                show(p,link,0);
                return;
            }
        }
        show(p,link,link.kind);
        var body = p.serverLevel();
        AABB box = p.getBoundingBox().inflate(1.5,.15,1.5).expandTowards(0,2,0);
        int count = 0;
        for (Entity e : body.getEntities(p,box,e -> eligible(e,links))) {
            if (touches(p,e,link.kind) && travel(e,source,link,p,false) && ++count == 12) break;
        }
        for (Entity e : source.getEntities(p,link.bounds,e -> eligible(e,links))) {
            if (link.cells.stream().anyMatch(pos -> e.getBoundingBox().intersects(LivingGate.surfaceBounds(pos,link.kind)))
                    && travel(e,body,link,p,true) && ++count >= 24) break;
        }
    }

    private static boolean eligible(Entity e, GateLinks links) {
        if (!(e instanceof ServerPlayer || e instanceof Mob || e instanceof ItemEntity)
                || !e.isAlive() || e.isSpectator() || e.isPassenger() || e.isVehicle()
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

    private static boolean travel(Entity e, ServerLevel dest, Link link, ServerPlayer host, boolean inbound) {
        var from = (ServerLevel)e.level();
        BlockPos start = inbound ? host.blockPosition() : link.base;
        Direction front = inbound ? host.getDirection()
                : link.kind == LivingGate.NETHER_Z ? Direction.EAST : Direction.SOUTH;
        Vec3 eye = inbound ? host.position().add(0,1.2,0) : Vec3.atCenterOf(start).add(0,.7,0);
        int steps = link.kind == LivingGate.END && !inbound ? 3 : 2;
        for (int dist = inbound ? steps : 1; dist <= steps; dist++) {
            for (var dir : new Direction[]{front,front.getOpposite(),front.getClockWise(),front.getCounterClockWise()}) {
                BlockPos side = start.relative(dir,dist);
                for (int rise : new int[]{0,1,-1}) {
                    BlockPos feet = side.offset(0,rise,0);
                    Vec3 to = Vec3.atBottomCenterOf(feet).add(0,.02,0);
                    if (!safe(dest,feet,e,to) || !clear(dest,eye,to.add(0,1,0),host)) continue;
                    if (VoidPrisonManager.shouldBlockDirectTeleport(e,to.x,to.y,to.z,dest.dimension())) return false;
                    var old = e.position();
                    if (!WorldConceptHandler.moveThroughPortal(from,e,dest,to.x,to.y,to.z)) return false;
                    pulse(from,old);
                    pulse(dest,to);
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean safe(ServerLevel level, BlockPos feet, Entity e, Vec3 to) {
        var box = e.getBoundingBox().move(to.subtract(e.position()));
        if (!level.getWorldBorder().isWithinBounds(box.minX,box.minZ) || !level.getWorldBorder().isWithinBounds(box.maxX,box.maxZ)
                || !level.hasChunksAt(BlockPos.containing(box.minX,box.minY-1,box.minZ),
                BlockPos.containing(box.maxX,box.maxY,box.maxZ)) || !level.noCollision(e,box)
                || !level.getBlockState(feet.below()).isFaceSturdy(level,feet.below(),Direction.UP)) return false;
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY-1,box.minZ),
                BlockPos.containing(box.maxX,box.maxY,box.maxZ))) {
            var s = level.getBlockState(p);
            if (LivingGate.kind(s) != 0 || !s.getFluidState().isEmpty() || s.is(Blocks.FIRE) || s.is(Blocks.SOUL_FIRE)
                    || s.is(Blocks.MAGMA_BLOCK) || s.is(Blocks.CACTUS) || s.is(Blocks.POWDER_SNOW)
                    || s.is(Blocks.CAMPFIRE) || s.is(Blocks.SOUL_CAMPFIRE)) return false;
        }
        return true;
    }

    private static void pulse(ServerLevel level, Vec3 pos) {
        level.sendParticles(ParticleTypes.REVERSE_PORTAL,pos.x,pos.y+.8,pos.z,24,.23,.48,.23,.06);
        level.playSound(null,BlockPos.containing(pos),SoundEvents.ENDERMAN_TELEPORT,SoundSource.PLAYERS,.6f,1.2f);
    }
}

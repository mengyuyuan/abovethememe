package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.TraitReactions.*;
import static com.abovethememe.core.conceptknife.LivingLiquefactionHandler.*;

/** Same body and collision box throughout. Signed clock: -20..-1 recovery, 1..19 warmup, 20..99 vapor. */
public final class SteamPhase {
    private static final String SAFE = "abovethememe:steam_anchor";
    private static final TagKey<Block> HEAT_SOURCE = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID,"steam_heat"));
    private static final double RISE = .1;
    private SteamPhase() {}

    public static boolean active(ISeveredCapability cap) { return cap != null && cap.getSteamTicks() >= 20; }
    static boolean active(LivingEntity e) { return SeveredCapabilityProvider.get(e).map(SteamPhase::active).orElse(false); }

    static boolean absorbsHeat(LivingEntity e) {
        if (!ServerConfig.ENABLE_STEAM.get() || !isActivelyLiquefied(e)) return false;
        var cap = SeveredCapabilityProvider.get(e).orElse(null);
        return cap != null && (material(e,cap,getLiquidForm(cap)) & AQUEOUS)!=0;
    }

    static void reset(LivingEntity e) {
        e.getPersistentData().remove(SAFE);
        var cap = SeveredCapabilityProvider.get(e).orElse(null);
        if (cap == null || cap.getSteamTicks() == 0) return;
        if (active(cap)) stop(e);
        cap.setSteam(0,false);
        sync(e,cap);
    }

    private static void stop(LivingEntity e) {
        var v = e.getDeltaMovement();
        e.setDeltaMovement(v.x,Math.min(0,v.y),v.z);
        e.fallDistance = 0;
        e.hurtMarked = true;
    }

    private static boolean coldContact(ServerLevel level, LivingEntity e) {
        AABB b = e.getBoundingBox().inflate(.065);
        for (var at : BlockPos.betweenClosed(BlockPos.containing(b.minX,b.minY,b.minZ),BlockPos.containing(b.maxX,b.maxY,b.maxZ))) {
            if (level.hasChunkAt(at) && level.getBlockState(at).is(BlockTags.ICE)) return true;
        }
        return false;
    }

    private static boolean space(ServerLevel level, LivingEntity e, AABB box) {
        return level.getWorldBorder().isWithinBounds(box.minX,box.minZ)
                && level.getWorldBorder().isWithinBounds(box.maxX,box.maxZ)
                && level.hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                // Vanilla movement tolerates tiny overlaps at step edges, especially after repeated 0.1 rises.
                && level.noCollision(e,box.deflate(1.0E-6));
    }

    private static void remember(ServerLevel level, LivingEntity e) {
        var data = e.getPersistentData();
        var anchor = data.getCompound(SAFE);
        anchor.putDouble("X",e.getX());
        anchor.putDouble("Y",e.getY());
        anchor.putDouble("Z",e.getZ());
        anchor.putString("Dim",level.dimension().location().toString());
        data.put(SAFE,anchor);
    }

    /** Only for obstruction from an external block change. A blocked ray must not become a teleport. */
    private static void settle(ServerLevel level, LivingEntity e) {
        if (space(level,e,e.getBoundingBox()) || VoidPrisonManager.isImprisoned(e.getUUID())) return;
        var last = e.getPersistentData().getCompound(SAFE);
        if (!level.dimension().location().toString().equals(last.getString("Dim"))) return;
        var previous = new Vec3(last.getDouble("X"),last.getDouble("Y"),last.getDouble("Z"));
        if (!e.position().closerThan(previous,2.5)) return;
        for (int i=1; i<=10; i++) {
            Vec3 candidate = e.position().lerp(previous,i*.1);
            if (!space(level,e,e.getBoundingBox().move(candidate.subtract(e.position())))) continue;
            if (level.clip(new ClipContext(previous,candidate,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,e))
                    .getType()!=HitResult.Type.MISS) continue;
            if (VoidPrisonManager.shouldBlockDirectTeleport(e,candidate.x,candidate.y,candidate.z,level.dimension())) return;
            if (e instanceof ServerPlayer sp) ModNetwork.safeTeleport(sp,level,candidate.x,candidate.y,candidate.z,sp.getYRot(),sp.getXRot());
            else e.teleportTo(candidate.x,candidate.y,candidate.z);
            return;
        }
    }

    static boolean canStand(ServerLevel level, LivingEntity e) {
        var cap = SeveredCapabilityProvider.get(e).orElse(null);
        if (cap == null || cap.getSteamTicks() == 0) return true;
        var base = e.getType();
        return space(level,e,AABB.ofSize(e.position().add(0,base.getHeight()*.5,0),
                base.getWidth(),base.getHeight(),base.getWidth()));
    }

    static boolean tick(ServerLevel level, LivingEntity e, ISeveredCapability cap, int flags) {
        int t = cap.getSteamTicks();
        boolean steam = active(cap);
        if (t < 0) {
            cap.setSteam(t+1,false);
            if (t == -1) sync(e,cap);
            return false;
        }
        if (t == 0 && (flags & AQUEOUS) == 0) return false;
        boolean usable = ServerConfig.ENABLE_STEAM.get() && (flags & AQUEOUS)!=0 && isActivelyLiquefied(e)
                && !e.isPassenger() && !e.isVehicle() && !e.isSpectator() && !e.isShiftKeyDown()
                && !VoidPrisonManager.isImprisoned(e.getUUID());
        if (usable && (steam || e.onGround()) && level.hasChunkAt(e.blockPosition())) {
            var under = level.getBlockState(e.blockPosition().below());
            if (under.is(HEAT_SOURCE) && e.onGround()) flags |= STRONG_HEAT;
            if ((steam || (flags & STRONG_HEAT)!=0) && (level.isRainingAt(e.blockPosition()) || e.isInWater())) flags |= WET;
            if ((steam || (flags & STRONG_HEAT)!=0) && coldContact(level,e)) flags |= COLD;
        }

        if (steam && (!usable || t >= 99 || (flags & (COLD|WET))!=0 || !space(level,e,e.getBoundingBox()))) {
            settle(level,e);
            e.getPersistentData().remove(SAFE);
            stop(e);
            cap.setSteam(-20,false);
            sync(e,cap);
            level.sendParticles(ParticleTypes.FALLING_WATER,e.getX(),e.getY()+.4,e.getZ(),16,.28,.18,.28,.015);
            return true;
        }
        if (!steam) {
            if (!usable || !Response.EVAPORATE.accepts(flags) || !space(level,e,e.getBoundingBox())) {
                if (t > 0) { cap.setSteam(0,false); sync(e,cap); }
                return false;
            }
            if (t < 19) {
                cap.setSteam(t+1,false);
                if (t == 0) sync(e,cap);
                return false;
            }
            flags |= STEAM;
        }
        remember(level,e);
        boolean heavy = Response.SETTLE.accepts(flags);
        boolean changed = !steam || cap.isHeavySteam() != heavy;
        cap.setSteam(t+1,heavy);
        if (changed) sync(e,cap);
        if ((e.tickCount+e.getId())%4 == 0 && Response.MIST_STAIN.accepts(flags) && cap.getStainTicks() == 0)
            stain(level,e,cap);
        move(e,cap);
        return true;
    }

    /** Predict the same velocity for the local player. The server owns phase transitions. */
    static void move(LivingEntity e, ISeveredCapability cap) {
        if (!active(cap) || cap.getTimeFreezeTicks() > 0 || e.isPassenger() || e.isShiftKeyDown()) return;
        Vec3 v = e.getDeltaMovement();
        double dy = cap.isHeavySteam() ? Math.min(0,Math.max(-.12,v.y)) : RISE;
        AABB box = e.getBoundingBox().expandTowards(v.x,dy,v.z);
        if (!e.level().hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ)))
            e.setDeltaMovement(Vec3.ZERO);
        else e.setDeltaMovement(v.x,dy,v.z);
        e.fallDistance = 0;
    }

    private static void stain(ServerLevel level, LivingEntity e, ISeveredCapability source) {
        int remaining=16;
        for (var other : level.getEntitiesOfClass(LivingEntity.class,e.getBoundingBox().inflate(.25,.46,.25))) {
            if (other==e || !other.isAlive() || other.isSpectator() || !e.hasLineOfSight(other)) continue;
            if (other instanceof Player ? !other.isShiftKeyDown() : !FluidBody.canTouch(e,other)) continue;
            if (WorldConceptHandler.isInsideActiveTimeStop(level,other)) continue;
            if (remaining--<=0) break;
            var cap=SeveredCapabilityProvider.get(other).orElse(null);
            if (cap==null || (cap.getPigment()>=0 && cap.getStainTicks()==0) || cap.getTimeFreezeTicks()>0) continue;
            int rgb=LiquidReactions.mix(source.getPigment(),cap.getPigment());
            if (rgb!=cap.getPigment()) LiquidReactions.tint(other,cap,rgb,300);
        }
    }
}

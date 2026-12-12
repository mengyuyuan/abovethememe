package com.abovethememe.core.dayun;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityEvents;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.authorbrush.RealityLogEntry;
import com.abovethememe.core.authorbrush.RealityLogLedger;
import com.abovethememe.entity.DayunFlatEntity;
import com.abovethememe.entity.DayunTruckEntity;
import com.abovethememe.registry.ModDamageTypes;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.world.DayunWorldData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.List;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class DayunManager {

    private static final String TAG_DAYUN_REHIT_TICK = "abovethememe:dayun_rehit_tick";
    private static int tickCounter = 0;

    private DayunManager() {
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        tickCounter = 0;
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (server == null) {
            return;
        }
        if (ServerConfig.SPEC.isLoaded() && !ServerConfig.ENABLE_DAYUN_ANOMALY.get()) {
            return;
        }
        if (++tickCounter % 40 != 0) {
            return;
        }
        DayunWorldData data = DayunWorldData.get(server);
        if (data.isContained()) {
            return;
        }

        long now = server.overworld() != null ? server.overworld().getGameTime() : 0L;
        if (data.getNextTriggerTick() <= 0L) {
            data.setNextTriggerTick(now + rollNextIntervalTicks(server));
            return;
        }

        // Verify singleton DayunTruck or DayunFlat entity liveness
        UUID truckId = data.getActiveTruckUuid();
        if (truckId != null) {
            Entity existingTruck = findEntityInAnyLevel(server, truckId);
            if (existingTruck != null && existingTruck.isAlive()) {
                return;
            }
            data.setActiveTruckUuid(null);
        }

        UUID flatId = data.getActiveFlatUuid();
        if (flatId != null) {
            Entity existingFlat = findEntityInAnyLevel(server, flatId);
            if (existingFlat instanceof DayunFlatEntity flat && flat.isAlive()) {
                data.updateFlatPosition(flat.level().dimension().location().toString(), flat.blockPosition());
                return;
            }
            // Re-instantiate unloaded DayunFlat near a 2D player if it exists logically in 2D sub-layer
            if (data.hasFlatPos()) {
                ServerPlayer nearest2d = findAny2dPlayer(server);
                if (nearest2d != null && nearest2d.level() instanceof ServerLevel sl) {
                    spawnFlatOnSurface(sl, data, nearest2d.position());
                }
                return;
            }
            data.clearActiveFlat();
        }

        if (now < data.getNextTriggerTick()) {
            return;
        }

        List<ServerPlayer> candidates = new ArrayList<>();
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (sp.isAlive() && !sp.isSpectator() && sp.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
                candidates.add(sp);
            }
        }
        if (candidates.isEmpty()) {
            return;
        }

        ServerPlayer anchorPlayer = candidates.get(server.overworld().random.nextInt(candidates.size()));
        ServerLevel sl = anchorPlayer.serverLevel();
        LivingEntity target = pickAmbushTarget(sl, anchorPlayer);
        if (spawnBlindSpotTruck(sl, target, data)) {
            data.setNextTriggerTick(now + rollNextIntervalTicks(server));
        } else {
            data.setNextTriggerTick(now + 200L);
        }
    }

    private static long rollNextIntervalTicks(MinecraftServer server) {
        int minSec = ServerConfig.SPEC.isLoaded() ? ServerConfig.DAYUN_MIN_INTERVAL_SECONDS.get() : 180;
        int maxSec = ServerConfig.SPEC.isLoaded() ? ServerConfig.DAYUN_MAX_INTERVAL_SECONDS.get() : 480;
        if (maxSec < minSec) {
            maxSec = minSec;
        }
        int sec = minSec + (server.overworld() != null ? server.overworld().random.nextInt(maxSec - minSec + 1) : 0);
        return Math.max(400L, sec * 20L);
    }

    private static LivingEntity pickAmbushTarget(ServerLevel sl, ServerPlayer anchor) {
        boolean targetIs2d = Flat2dCapabilityProvider.get(anchor).map(IFlat2dCapability::is2d).orElse(false);
        if (sl.random.nextFloat() < 0.35f || targetIs2d) {
            List<Mob> visibleMobs = sl.getEntitiesOfClass(Mob.class,
                    anchor.getBoundingBox().inflate(28.0),
                    m -> m.isAlive()
                            && m.distanceToSqr(anchor) >= 64.0
                            && !Flat2dCapabilityProvider.get(m).map(IFlat2dCapability::is2d).orElse(false));
            if (!visibleMobs.isEmpty()) {
                return visibleMobs.get(sl.random.nextInt(visibleMobs.size()));
            }
        }
        return anchor;
    }

    public static boolean spawnBlindSpotTruck(ServerLevel sl, LivingEntity target, @Nullable DayunWorldData data) {
        if (sl == null || target == null || !target.isAlive()) {
            return false;
        }
        float yawRad = (target.getYRot() + 180.0f + (sl.random.nextFloat() * 50.0f - 25.0f)) * ((float) Math.PI / 180.0f);
        double behindX = -Math.sin(yawRad);
        double behindZ = Math.cos(yawRad);

        Vec3 spawnPos = null;
        for (double dist : new double[]{12.0, 14.0, 10.0, 8.0, 6.0}) {
            double cx = target.getX() + behindX * dist;
            double cz = target.getZ() + behindZ * dist;
            BlockPos probe = BlockPos.containing(cx, target.getY() + 1.0, cz);
            for (int dy = 0; dy >= -4; dy--) {
                BlockPos feet = probe.offset(0, dy, 0);
                if (!sl.getBlockState(feet.below()).isAir() && sl.getBlockState(feet).getCollisionShape(sl, feet).isEmpty()) {
                    spawnPos = new Vec3(cx, feet.getY(), cz);
                    break;
                }
            }
            if (spawnPos != null) {
                break;
            }
        }
        if (spawnPos == null) {
            spawnPos = new Vec3(target.getX() + behindX * 10.0, target.getY() + 0.2, target.getZ() + behindZ * 10.0);
        }

        DayunTruckEntity truck = ModEntities.DAYUN_TRUCK.get().create(sl);
        if (truck == null) {
            return false;
        }
        double dx = target.getX() - spawnPos.x;
        double dz = target.getZ() - spawnPos.z;
        float aimYaw = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
        truck.moveTo(spawnPos.x, spawnPos.y, spawnPos.z, aimYaw, 0.0f);
        truck.beginAmbush(target, aimYaw);
        if (!sl.addFreshEntity(truck)) {
            return false;
        }
        if (data != null) {
            data.setContained(false);
            data.setActiveTruckUuid(truck.getUUID());
        }
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, spawnPos.x, spawnPos.y + 1.0, spawnPos.z, 24, 1.0, 0.8, 1.0, 0.06);
        RealityLogLedger.appendEntry(RealityLogEntry.Category.ANOMALY,
                "[DAYUN_AMBUSH] OOB-大运突袭刷新于 " + target.getName().getString() + " 身后",
                false, sl.dimension().location().toString(), truck.blockPosition(),
                List.of(target.getUUID(), truck.getUUID()), null);
        return true;
    }

    public static void toggle2dByBox(ServerLevel sl, ServerPlayer sp) {
        if (sl == null || sp == null || !sp.isAlive() || sp.isSpectator()) {
            return;
        }
        if (sp.isPassenger()) {
            sp.stopRiding();
        }
        IFlat2dCapability cap = Flat2dCapabilityProvider.get(sp).orElse(null);
        if (cap == null) {
            return;
        }
        if (cap.is2d()) {
            restoreEntityTo3d(sl, sp);
            return;
        }
        cap.set2d(true);
        cap.setFlattenedByMech(false);
        cap.setSurfaceMode(IFlat2dCapability.SurfaceMode.STANDING_PAPER);
        cap.setSplatTicks(0);
        cap.setFacingPlaneYaw(sp.getYRot());
        Flat2dPhysicsHandler.clearManagedNoGravity(sp);
        sp.refreshDimensions();
        Flat2dCapabilityEvents.syncToClient(sp);
    }

    public static void flattenEntityTo2d(ServerLevel sl, LivingEntity victim, @Nullable Direction splatFace, boolean fromMech) {
        if (sl == null || victim == null || !victim.isAlive()) {
            return;
        }
        LivingEntity resolved = com.abovethememe.util.EntityUtils.unwrapLiving(victim);
        LivingEntity target = resolved != null ? resolved : victim;
        if (!target.isAlive()) {
            return;
        }
        if (target instanceof ServerPlayer sp && sp.isSpectator()) {
            return;
        }
        if ((Entity) target instanceof DayunTruckEntity || (Entity) target instanceof DayunFlatEntity) {
            return;
        }

        boolean wasAlready2d = Flat2dCapabilityProvider.get(target).map(IFlat2dCapability::is2d).orElse(false);
        double ratio = ServerConfig.SPEC.isLoaded() ? ServerConfig.DAYUN_CRASH_DAMAGE_RATIO.get() : 0.25;
        float rawDmg = (float) Math.max(6.0, Math.min(28.0, target.getMaxHealth() * ratio));
        if (!(target instanceof ServerPlayer sp && sp.isCreative())) {
            float appliedDmg = rawDmg;
            if (!wasAlready2d && !(target instanceof Player)) {
                appliedDmg = Math.min(rawDmg, Math.max(0.0f, target.getHealth() - 1.0f));
            }
            if (appliedDmg >= 0.5f) {
                target.invulnerableTime = 0;
                target.hurt(ModDamageTypes.dayunCrash(sl), appliedDmg);
            }
        }
        if (!target.isAlive()) {
            return;
        }

        Flat2dCapabilityProvider.get(target).ifPresent(cap -> {
            boolean was2d = cap.is2d();
            cap.set2d(true);
            cap.setFlattenedByMech(fromMech);
            if (splatFace != null) {
                cap.setSurfaceMode(IFlat2dCapability.SurfaceMode.WALL_SPLAT);
                cap.setAttachedFace(splatFace);
                cap.setAttachedBlockPos(target.blockPosition().relative(splatFace.getOpposite()));
                cap.setSplatTicks(target instanceof Player ? 24 : (splatFace == Direction.UP ? 36 : 30));
            } else {
                cap.setSurfaceMode(IFlat2dCapability.SurfaceMode.STANDING_PAPER);
                cap.setSplatTicks(0);
            }
            cap.setFacingPlaneYaw(target.getYRot());
            Flat2dCapabilityEvents.syncToClient(target);
            if (!was2d) {
                DayunWorldData.get(sl.getServer()).incrementFlattenedCount();
            }
        });

        if (splatFace == null) {
            Vec3 curVel = target.getDeltaMovement();
            target.setDeltaMovement(curVel.x * 0.65, Math.max(0.45, curVel.y + 0.40), curVel.z * 0.65);
            target.hurtMarked = true;
        }
        sl.sendParticles(ParticleTypes.POOF, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                18, 0.45, 0.35, 0.45, 0.08);
        sl.playSound(null, target.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.9f, 1.35f);
        if (target instanceof ServerPlayer sp
                && com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(sp)) {
            sp.displayClientMessage(Component.literal(fromMech
                            ? "✦ 【MEME-006】你被汽车人拍成了二维纸片！飘落贴在方块表面后可用 WASD 在地面/墙面/天花板自由滑行（Space 弹起飘落）！"
                            : "✦ 【MEME-006】你被 OOB-大运 创成了二维纸片！飘落贴在方块表面后可用 WASD 贴面游走，在二维夹层驯服本体！")
                    .withStyle(ChatFormatting.GOLD), false);
        }
        RealityLogLedger.appendEntry(RealityLogEntry.Category.ANOMALY,
                "[DAYUN_2D_FLATTEN] " + target.getName().getString() + " 被降维为永久二维纸片态",
                true, sl.dimension().location().toString(), target.blockPosition(),
                List.of(target.getUUID()), null);
    }

    public static void reknock2dEntity(ServerLevel sl, LivingEntity victim, Vec3 pushVel, @Nullable Direction wallFace) {
        if (sl == null || victim == null || !victim.isAlive()) {
            return;
        }
        LivingEntity resolved = com.abovethememe.util.EntityUtils.unwrapLiving(victim);
        LivingEntity target = resolved != null ? resolved : victim;
        if ((Entity) target instanceof DayunTruckEntity || (Entity) target instanceof DayunFlatEntity) {
            return;
        }
        long now = sl.getGameTime();
        long last = target.getPersistentData().getLong(TAG_DAYUN_REHIT_TICK);
        if (target.getPersistentData().contains(TAG_DAYUN_REHIT_TICK) && now - last < 12L) {
            return;
        }
        target.getPersistentData().putLong(TAG_DAYUN_REHIT_TICK, now);

        target.setDeltaMovement(pushVel);
        target.hurtMarked = true;
        Flat2dCapabilityProvider.get(target).ifPresent(cap -> {
            if (cap.is2d()) {
                if (wallFace != null) {
                    cap.setSurfaceMode(IFlat2dCapability.SurfaceMode.WALL_SPLAT);
                    cap.setAttachedFace(wallFace);
                    cap.setAttachedBlockPos(target.blockPosition().relative(wallFace.getOpposite()));
                    cap.setSplatTicks(target instanceof Player ? 24 : (wallFace == Direction.UP ? 36 : 30));
                } else if (cap.getSurfaceMode() == IFlat2dCapability.SurfaceMode.SURFACE_CLING) {
                    cap.setSurfaceMode(IFlat2dCapability.SurfaceMode.STANDING_PAPER);
                    cap.setSplatTicks(0);
                }
                Flat2dPhysicsHandler.clearManagedNoGravity(target);
                Flat2dCapabilityEvents.syncToClient(target);
            }
        });
        sl.sendParticles(ParticleTypes.POOF, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                12, 0.35, 0.25, 0.35, 0.06);
        sl.playSound(null, target.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.9f, 1.3f);
        sl.playSound(null, target.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.55f, 1.55f);
    }

    public static boolean restoreEntityTo3d(ServerLevel sl, LivingEntity entity) {
        if (sl == null || entity == null) {
            return false;
        }
        final boolean[] restored = {false};
        Flat2dCapabilityProvider.get(entity).ifPresent(cap -> {
            if (!cap.is2d()) {
                return;
            }
            IFlat2dCapability.SurfaceMode prevMode = cap.getSurfaceMode();
            Direction prevFace = cap.getAttachedFace();
            BlockPos prevSupport = cap.getAttachedBlockPos();
            cap.resetTo3d();
            Flat2dPhysicsHandler.clearManagedNoGravity(entity);
            if (entity.getVehicle() instanceof DayunFlatEntity) {
                entity.stopRiding();
            }
            if (prevMode != IFlat2dCapability.SurfaceMode.STANDING_PAPER && prevSupport != null) {
                double rx = entity.getX();
                double ry = entity.getY();
                double rz = entity.getZ();
                boolean moved = false;
                if (prevFace == Direction.DOWN) {
                    double ny = Math.min(ry, prevSupport.getY() - 1.82);
                    BlockPos feetPos = BlockPos.containing(rx, ny, rz);
                    BlockPos headPos = feetPos.above();
                    if (sl.getBlockState(feetPos).getCollisionShape(sl, feetPos).isEmpty()
                            && sl.getBlockState(headPos).getCollisionShape(sl, headPos).isEmpty()) {
                        ry = ny;
                        moved = true;
                    }
                } else if (prevFace != null && prevFace.getAxis().isHorizontal()) {
                    double tx = prevFace.getAxis() == Direction.Axis.X
                            ? prevSupport.getX() + 0.5 + prevFace.getStepX() * 0.85
                            : rx;
                    double tz = prevFace.getAxis() == Direction.Axis.Z
                            ? prevSupport.getZ() + 0.5 + prevFace.getStepZ() * 0.85
                            : rz;
                    BlockPos feetPos = BlockPos.containing(tx, ry, tz);
                    BlockPos headPos = feetPos.above();
                    if (sl.getBlockState(feetPos).getCollisionShape(sl, feetPos).isEmpty()
                            && sl.getBlockState(headPos).getCollisionShape(sl, headPos).isEmpty()) {
                        rx = tx;
                        rz = tz;
                        moved = true;
                    }
                }
                if (!moved && !sl.getBlockState(entity.blockPosition().above()).getCollisionShape(sl, entity.blockPosition().above()).isEmpty()) {
                    BlockPos base = entity.blockPosition();
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        BlockPos cand = base.relative(d);
                        if (sl.isLoaded(cand)
                                && sl.getBlockState(cand).getCollisionShape(sl, cand).isEmpty()
                                && sl.getBlockState(cand.above()).getCollisionShape(sl, cand.above()).isEmpty()) {
                            rx = cand.getX() + 0.5;
                            ry = cand.getY() + 0.05;
                            rz = cand.getZ() + 0.5;
                            moved = true;
                            break;
                        }
                    }
                }
                if (moved) {
                    if (entity instanceof ServerPlayer sp && sp.connection != null
                            && !(sp instanceof net.minecraftforge.common.util.FakePlayer)) {
                        sp.teleportTo(rx, ry, rz);
                    } else {
                        entity.setPos(rx, ry, rz);
                    }
                }
            }
            Flat2dCapabilityEvents.syncToClient(entity);
            restored[0] = true;
        });
        if (restored[0]) {
            sl.sendParticles(ParticleTypes.END_ROD, entity.getX(), entity.getY() + 1.0, entity.getZ(),
                    20, 0.4, 0.5, 0.4, 0.06);
            sl.playSound(null, entity.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 1.4f);
            RealityLogLedger.appendEntry(RealityLogEntry.Category.ANOMALY,
                    "[DAYUN_3D_RESTORE] " + entity.getName().getString() + " 已恢复三维肉体",
                    false, sl.dimension().location().toString(), entity.blockPosition(),
                    List.of(entity.getUUID()), null);
        }
        return restored[0];
    }

    public static DayunFlatEntity foldTruckInto2d(ServerLevel sl, DayunTruckEntity truck) {
        DayunWorldData data = DayunWorldData.get(sl.getServer());
        data.setActiveTruckUuid(null);
        // Remove any lingering duplicate DayunFlat first
        UUID prevFlatId = data.getActiveFlatUuid();
        if (prevFlatId != null) {
            Entity old = findEntityInAnyLevel(sl.getServer(), prevFlatId);
            if (old != null) {
                old.discard();
            }
        }
        Vec3 pos = truck.position();
        BlockPos bp = BlockPos.containing(pos.x, pos.y + 0.5, pos.z);
        Direction attachFace = Direction.UP;
        BlockPos support = bp.below();
        for (int dy = 0; dy >= -6; dy--) {
            BlockPos check = bp.offset(0, dy, 0);
            if (Flat2dSurfaceMatrix.isAttachableSurface(sl, check)) {
                support = check;
                attachFace = Direction.UP;
                break;
            }
        }

        DayunFlatEntity flat = ModEntities.DAYUN_FLAT.get().create(sl);
        if (flat == null) {
            return null;
        }
        flat.attachToSurface(support, attachFace, truck.getYRot(), data.getFlatTameProgress(), data.isFlatTamed());
        flat.setPos(support.getX() + 0.5, support.getY() + 1.05, support.getZ() + 0.5);
        sl.addFreshEntity(flat);
        data.setActiveFlat(flat.getUUID(), sl.dimension().location().toString(), flat.blockPosition());
        sl.sendParticles(ParticleTypes.SQUID_INK, flat.getX(), flat.getY() + 0.2, flat.getZ(), 20, 0.6, 0.2, 0.6, 0.05);
        sl.playSound(null, flat.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.HOSTILE, 1.2f, 0.6f);
        return flat;
    }

    public static void spawnFlatOnSurface(ServerLevel sl, DayunWorldData data, Vec3 nearPos) {
        BlockPos bp = BlockPos.containing(nearPos.x + 8.0, nearPos.y + 1.0, nearPos.z + 8.0);
        BlockPos support = bp.below();
        for (int dy = 2; dy >= -8; dy--) {
            BlockPos check = bp.offset(0, dy, 0);
            if (Flat2dSurfaceMatrix.isAttachableSurface(sl, check)) {
                support = check;
                break;
            }
        }
        DayunFlatEntity flat = ModEntities.DAYUN_FLAT.get().create(sl);
        if (flat != null) {
            flat.attachToSurface(support, Direction.UP, sl.random.nextFloat() * 360.0f,
                    data.getFlatTameProgress(), data.isFlatTamed());
            flat.setPos(support.getX() + 0.5, support.getY() + 1.05, support.getZ() + 0.5);
            sl.addFreshEntity(flat);
            data.setActiveFlat(flat.getUUID(), sl.dimension().location().toString(), flat.blockPosition());
        }
    }

    @Nullable
    public static DayunFlatEntity releaseWildFlatFromBox(ServerLevel sl, ServerPlayer sp, Vec3 hitPos) {
        DayunWorldData data = DayunWorldData.get(sl.getServer());
        data.setContained(false);
        data.setFlatTamed(false);
        data.setFlatTameProgress(0);
        BlockPos bp = BlockPos.containing(hitPos.x, hitPos.y + 0.5, hitPos.z);
        BlockPos support = bp.below();
        for (int dy = 1; dy >= -4; dy--) {
            BlockPos check = bp.offset(0, dy, 0);
            if (Flat2dSurfaceMatrix.isAttachableSurface(sl, check)) {
                support = check;
                break;
            }
        }
        DayunFlatEntity flat = ModEntities.DAYUN_FLAT.get().create(sl);
        if (flat == null) {
            return null;
        }
        flat.attachToSurface(support, Direction.UP, sp.getYRot(), 0, false);
        flat.setPos(support.getX() + 0.5, support.getY() + 1.05, support.getZ() + 0.5);
        sl.addFreshEntity(flat);
        data.setActiveFlat(flat.getUUID(), sl.dimension().location().toString(), flat.blockPosition());
        data.setNextTriggerTick(sl.getGameTime() + 1200L);
        return flat;
    }

    public static void forceFoldTruckByKnife(ServerLevel sl, DayunTruckEntity truck, @Nullable Player attacker) {
        if (sl == null || truck == null || !truck.isAlive()) {
            return;
        }
        foldTruckInto2d(sl, truck);
        truck.discard();
        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, truck.getX(), truck.getY() + 1.5, truck.getZ(),
                24, 0.8, 0.8, 0.8, 0.2);
        if (attacker instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.literal("✦ 概念刀斩断了大运三维投射的动量，强制将其折回二维夹层！")
                    .withStyle(ChatFormatting.AQUA), true);
        }
    }

    @Nullable
    private static ServerPlayer findAny2dPlayer(MinecraftServer server) {
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (sp.isAlive() && !sp.isSpectator()
                    && Flat2dCapabilityProvider.get(sp).map(IFlat2dCapability::is2d).orElse(false)) {
                return sp;
            }
        }
        return null;
    }

    @Nullable
    private static Entity findEntityInAnyLevel(MinecraftServer server, UUID uuid) {
        for (ServerLevel sl : server.getAllLevels()) {
            Entity e = sl.getEntity(uuid);
            if (e != null) {
                return e;
            }
        }
        return null;
    }

    public static boolean isEntityNearby2dCamouflaged(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide) {
            return false;
        }
        IFlat2dCapability cap = Flat2dCapabilityProvider.get(entity).orElse(null);
        if (cap == null || !cap.is2d() || cap.getSurfaceMode() != IFlat2dCapability.SurfaceMode.SURFACE_CLING) {
            return false;
        }
        BlockPos sup = cap.getAttachedBlockPos();
        return Flat2dSurfaceMatrix.classify(entity.level(), sup, entity.level().getBlockState(sup))
                == Flat2dSurfaceMatrix.SurfaceCategory.ART_FRAME;
    }
}

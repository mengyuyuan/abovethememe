package com.abovethememe.core.dayun;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.Flat2dCapabilityEvents;
import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.dayun.Flat2dSurfaceMatrix.SurfaceCategory;
import com.abovethememe.entity.DayunFlatEntity;
import com.abovethememe.network.Flat2dInputPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WoolCarpetBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.Objects;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class Flat2dPhysicsHandler {

    public static final String TAG_TRAPPED_2D_MOB = "abovethememe:trapped_2d_mob";
    public static final String TAG_TRAPPED_2D_NAME = "abovethememe:trapped_2d_name";

    private static final String TAG_DETACH_GRACE = "abovethememe:flat2d_detach_grace";
    private static final String TAG_MANAGED_NOGRAV = "abovethememe:flat2d_nograv";
    private static final String TAG_WRAP_COOLDOWN = "abovethememe:flat2d_wrap_cd";
    private static final String TAG_PAPER_EDGE_TICKS = "abovethememe:flat2d_paper_edge";
    private static final String TAG_PAPER_DIVE_ACTIVE = "abovethememe:flat2d_paper_dive";
    private static final String TAG_PAPER_DIVE_TICKS = "abovethememe:flat2d_dive_ticks";
    private static final String TAG_PAPER_DIVE_TICK_STAMP = "abovethememe:flat2d_dive_stamp";
    private static final String TAG_PAPER_DIVE_BURST_CD = "abovethememe:flat2d_dive_burst_cd";
    private static final String TAG_PAPER_CUT_CD = "abovethememe:flat2d_cut_cd";
    private static final String TAG_PAINTING_STILL_TICKS = "abovethememe:f2d_painting_still";
    private static final String TAG_PAINTING_WARP_CD = "abovethememe:f2d_painting_warp_cd";
    private static final String TAG_PAINTING_CAMO_INVIS = "abovethememe:f2d_painting_invis";

    private Flat2dPhysicsHandler() {
    }

    public static boolean shouldPaperBoatFloat(boolean is2d, boolean clingingOrSplat, boolean inWater, int wetTicks) {
        return is2d && !clingingOrSplat && inWater;
    }

    public static boolean onPaperWater(LivingEntity living) {
        return !living.isPassenger() && Double.isFinite(PaperWater.surface(living));
    }

    public static void floatPaperBoat(LivingEntity living) {
        PaperWater.floatAt(living,PaperWater.surface(living));
    }

    private static void clearDiveState(LivingEntity living) {
        living.getPersistentData().remove(TAG_PAPER_DIVE_ACTIVE);
        living.getPersistentData().remove(TAG_PAPER_DIVE_TICKS);
    }

    private static boolean canPaperAttack(LivingEntity attacker, LivingEntity target) {
        if (target == null || !target.isAlive() || target == attacker || target.isSpectator()) {
            return false;
        }
        if (target instanceof OwnableEntity oe && attacker.getUUID().equals(oe.getOwnerUUID())) {
            return false;
        }
        if (attacker.isAlliedTo(target)) {
            return false;
        }
        if (attacker instanceof ServerPlayer spAttacker && target instanceof ServerPlayer spTarget) {
            return spAttacker.canHarmPlayer(spTarget);
        }
        return true;
    }

    private static DamageSource buildPaperAttackSource(ServerLevel sl, LivingEntity attacker) {
        return attacker instanceof Player p
                ? sl.damageSources().playerAttack(p)
                : sl.damageSources().mobAttack(attacker);
    }

    static void setManagedNoGravity(LivingEntity living, boolean enable) {
        if (enable) {
            living.getPersistentData().putBoolean(TAG_MANAGED_NOGRAV, true);
            living.setNoGravity(true);
        } else if (living.getPersistentData().getBoolean(TAG_MANAGED_NOGRAV)) {
            living.getPersistentData().remove(TAG_MANAGED_NOGRAV);
            living.setNoGravity(false);
        }
    }

    public static void clearManagedNoGravity(LivingEntity living) {
        if (living == null) {
            return;
        }
        setManagedNoGravity(living, false);
        clearPaintingCamoInvis(living);
        living.getPersistentData().remove(TAG_DETACH_GRACE);
        living.getPersistentData().remove(TAG_WRAP_COOLDOWN);
        living.getPersistentData().remove(TAG_PAPER_EDGE_TICKS);
        clearDiveState(living);
    }

    public static void handleClientInput(ServerPlayer sp, Flat2dInputPacket pkt) {
        if (sp == null || pkt == null || !sp.isAlive() || sp.isSpectator()) {
            return;
        }
        ServerLevel sl = sp.serverLevel();
        if (pkt.action() == Flat2dInputPacket.Action.RODEO_STEADY_PULSE) {
            if (sp.getVehicle() instanceof DayunFlatEntity flat && flat.isAlive()) {
                flat.onRiderSteadyPulse(sp);
            }
            return;
        }
        IFlat2dCapability cap = Flat2dCapabilityProvider.get(sp).orElse(null);
        if (cap == null || !cap.is2d() || cap.getSurfaceMode() == SurfaceMode.WALL_SPLAT) {
            return;
        }

        if (cap.getSurfaceMode() == SurfaceMode.BOUND_BOOK) return;
        if (ShadowRide.active(sp)) {
            if (pkt.action() == Flat2dInputPacket.Action.DETACH_JUMP) ShadowRide.leave(sp);
            return;
        }
        if (pkt.action() == Flat2dInputPacket.Action.DETACH_JUMP) {
            if (cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING) {
                Direction face = cap.getAttachedFace();
                Vec3 n = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
                Vec3 launch = new Vec3(n.x * 0.36, Math.max(0.36, n.y * 0.36 + 0.28), n.z * 0.36);
                cap.setSurfaceMode(SurfaceMode.STANDING_PAPER);
                setManagedNoGravity(sp, false);
                sp.getPersistentData().putInt(TAG_DETACH_GRACE, 12);
                sp.getPersistentData().putInt(TAG_PAPER_EDGE_TICKS, 14);
                sp.setDeltaMovement(launch);
                sp.hurtMarked = true;
                sp.refreshDimensions();
                sl.playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.7f, 1.45f);
                Flat2dCapabilityEvents.syncToClient(sp);
            }
            return;
        }

        if (pkt.action() == Flat2dInputPacket.Action.PAPER_DIVE_TICK) {
            long nowTick = sl.getGameTime();
            if (sp.getPersistentData().getLong(TAG_PAPER_DIVE_TICK_STAMP) == nowTick) {
                return;
            }
            sp.getPersistentData().putLong(TAG_PAPER_DIVE_TICK_STAMP, nowTick);
            if (cap.getSurfaceMode() == SurfaceMode.STANDING_PAPER
                    && !sp.onGround()
                    && !onPaperWater(sp)
                    && !sp.getAbilities().flying
                    && !sp.isPassenger()) {
                Vec3 fwd = new Vec3(pkt.forwardX(), 0.0, pkt.forwardZ());
                fwd = fwd.lengthSqr() > 1.0e-4 ? fwd.normalize() : Vec3.ZERO;
                double curVy = sp.getDeltaMovement().y;
                double nextVy = Math.max(-0.95, Math.min(-0.14, curVy - 0.14));
                sp.setDeltaMovement(fwd.x * 0.42, nextVy, fwd.z * 0.42);
                sp.fallDistance = 0.0f;
                sp.hurtMarked = true;
                sp.getPersistentData().putBoolean(TAG_PAPER_DIVE_ACTIVE, true);
                int prevDiveTicks = sp.getPersistentData().getInt(TAG_PAPER_DIVE_TICKS);
                sp.getPersistentData().putInt(TAG_PAPER_DIVE_TICKS, Math.min(200, prevDiveTicks + 1));
            }
            return;
        }

        if (pkt.action() == Flat2dInputPacket.Action.PAPER_GLIDE_TICK) {
            long nowTick = sl.getGameTime();
            long lastGlide = sp.getPersistentData().getLong("abovethememe:f2d_last_glide_tick");
            if (lastGlide == nowTick) {
                return;
            }
            sp.getPersistentData().putLong("abovethememe:f2d_last_glide_tick", nowTick);
            if (cap.getSurfaceMode() == SurfaceMode.STANDING_PAPER
                    && !sp.onGround()
                    && !onPaperWater(sp)
                    && !sp.getAbilities().flying
                    && !sp.isPassenger()) {
                clearDiveState(sp);
                Vec3 fwd = new Vec3(pkt.forwardX(), 0.0, pkt.forwardZ());
                if (fwd.lengthSqr() > 1e-4) {
                    fwd = fwd.normalize();
                    double nextVy = isAboveHeatUpdraft(sl, sp.blockPosition()) ? 0.20 : -0.032;
                    sp.setDeltaMovement(fwd.x * 0.48, nextVy, fwd.z * 0.48);
                    sp.fallDistance = 0.0f;
                    sp.hurtMarked = true;
                }
            }
            return;
        }

        if (pkt.action() == Flat2dInputPacket.Action.SQUEEZE_GAP) {
            handleGapSqueeze(sl, sp, cap, pkt);
            return;
        }

        BlockPos supportPos = pkt.supportPos();
        if (supportPos.distToCenterSqr(sp.getX(), sp.getY() + sp.getBbHeight() * 0.5, sp.getZ()) > 16.0) {
            return;
        }
        if (!Flat2dSurfaceMatrix.isAttachableSurface(sl, supportPos)) {
            if (cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING) {
                cap.setSurfaceMode(SurfaceMode.STANDING_PAPER);
                setManagedNoGravity(sp, false);
                sp.refreshDimensions();
                Flat2dCapabilityEvents.syncToClient(sp);
            }
            return;
        }

        Direction face = pkt.face();
        if (pkt.action() == Flat2dInputPacket.Action.TOGGLE_CLING) {
            boolean alreadyClingingSame = cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING
                    && face == cap.getAttachedFace()
                    && (face == Direction.UP || supportPos.equals(cap.getAttachedBlockPos()));
            if (alreadyClingingSame) {
                cap.setSurfaceMode(SurfaceMode.STANDING_PAPER);
                setManagedNoGravity(sp, false);
                sp.getPersistentData().putInt(TAG_DETACH_GRACE, 12);
                sp.refreshDimensions();
                Flat2dCapabilityEvents.syncToClient(sp);
            } else {
                if (sp.isPassenger() || sp.getPersistentData().getInt(TAG_DETACH_GRACE) > 0) {
                    return;
                }
                if (!hasClearClingSpace(sl, supportPos, face)) {
                    return;
                }
                Vec3 toPlayer = new Vec3(
                        sp.getX() - (supportPos.getX() + 0.5),
                        (sp.getY() + sp.getBbHeight() * 0.5) - (supportPos.getY() + 0.5),
                        sp.getZ() - (supportPos.getZ() + 0.5));
                double sideDot = toPlayer.x * face.getStepX() + toPlayer.y * face.getStepY() + toPlayer.z * face.getStepZ();
                if (sideDot < -0.15) {
                    return;
                }
                if (face == Direction.DOWN) {
                    SurfaceCategory cat = Flat2dSurfaceMatrix.classify(sl, supportPos, sl.getBlockState(supportPos), face);
                    if (!Flat2dSurfaceMatrix.allowsCeilingHang(cat, cap.getWetTicks() > 0)) {
                        return;
                    }
                }
                cap.setFacingPlaneYaw(pkt.planeYaw());
                enterSurfaceCling(sp, cap, supportPos, face, true);
            }
            return;
        }

        if (pkt.action() == Flat2dInputPacket.Action.SURFACE_MOVE && cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING) {
            long nowTick = sl.getGameTime();
            long lastMove = sp.getPersistentData().getLong("abovethememe:f2d_last_move_tick");
            if (lastMove == nowTick) {
                return;
            }
            sp.getPersistentData().putLong("abovethememe:f2d_last_move_tick", nowTick);
            cap.setFacingPlaneYaw(pkt.planeYaw());
            BlockPos previousSupport=cap.getAttachedBlockPos();
            Direction previousFace=cap.getAttachedFace();
            applyTangentSurfaceStep(sl, sp, cap, pkt.forwardX(), pkt.forwardY(), pkt.forwardZ(), pkt.forward(), pkt.strafe());
            com.abovethememe.photo.PhotoWalk.step(sp,cap,previousSupport,previousFace);
        }
    }

    private static boolean hasClearClingSpace(ServerLevel sl, BlockPos support, Direction face) {
        BlockPos space = support.relative(face);
        if (!sl.isLoaded(space) || !sl.getBlockState(space).getCollisionShape(sl, space).isEmpty()) {
            return false;
        }
        if (face.getAxis().isHorizontal()) {
            BlockPos head = space.above();
            return sl.isLoaded(head) && sl.getBlockState(head).getCollisionShape(sl, head).isEmpty();
        }
        return true;
    }

    /** Check the destination using the new face's dimensions, even when arriving from a photo. */
    public static Vec3 clingLanding(ServerPlayer sp,IFlat2dCapability cap,ServerLevel sl,BlockPos support,Direction face) {
        if (!sp.isAlive() || sp.isSpectator() || sp.isPassenger() || !cap.is2d()
                || ShadowRide.active(sp)
                || !sl.isLoaded(support) || !sl.getWorldBorder().isWithinBounds(support)
                || !sl.mayInteract(sp,support) || !hasClearClingSpace(sl,support,face)
                || !Flat2dSurfaceMatrix.isAttachableSurface(sl,support)) return null;
        var surface = Flat2dSurfaceMatrix.classify(sl,support,sl.getBlockState(support),face);
        if (face == Direction.DOWN && !Flat2dSurfaceMatrix.allowsCeilingHang(surface,cap.getWetTicks()>0)) return null;
        boolean wall = face.getAxis().isHorizontal();
        double height = wall ? sp.getDimensions(sp.getPose()).height() : .35;
        double x = support.getX()+.5+face.getStepX()*.66;
        double z = support.getZ()+.5+face.getStepZ()*.66;
        double y = support.getY() + (wall ? Math.max(.01,.5-height*.4) : face==Direction.UP ? 1.01 : -.38);
        if (com.abovethememe.core.authorbrush.VoidPrisonManager.shouldBlockDirectTeleport(
                sp,x,y,z,sl.dimension())) return null;
        double half = wall ? .14 : .275;
        var bounds = new net.minecraft.world.phys.AABB(x-half,y,z-half,x+half,y+height,z+half);
        if (y < sl.getMinBuildHeight() || y+height > sl.getMaxBuildHeight()
                || !sl.getWorldBorder().isWithinBounds(bounds) || !sl.noCollision(sp,bounds)
                || sl.containsAnyLiquid(bounds)) return null;
        return new Vec3(x,y,z);
    }

    public static boolean landOnFace(ServerPlayer sp,IFlat2dCapability cap,BlockPos support,Direction face) {
        if (cap.getSurfaceMode()!=SurfaceMode.SURFACE_CLING) return false;
        var at=clingLanding(sp,cap,sp.serverLevel(),support,face);
        if (at==null) return false;
        double x=at.x,y=at.y,z=at.z;
        clearDiveState(sp);
        cap.setAttachedFace(face);
        cap.setAttachedBlockPos(support);
        setManagedNoGravity(sp,face!=Direction.UP);
        sp.setDeltaMovement(Vec3.ZERO);
        sp.fallDistance=0;
        sp.getPersistentData().putInt(TAG_WRAP_COOLDOWN,6);
        sp.refreshDimensions();
        Flat2dCapabilityEvents.syncToClient(sp);
        if (sp.connection!=null && !(sp instanceof net.neoforged.neoforge.common.util.FakePlayer)) sp.teleportTo(x,y,z);
        else sp.setPos(x,y,z);
        return true;
    }

    private static void enterSurfaceCling(ServerPlayer sp, IFlat2dCapability cap,
                                          BlockPos supportPos, Direction face, boolean syncTeleport) {
        clearDiveState(sp);
        if (sp.getAbilities().flying) {
            sp.getAbilities().flying = false;
            sp.onUpdateAbilities();
        }
        cap.setSurfaceMode(SurfaceMode.SURFACE_CLING);
        cap.setAttachedFace(face);
        cap.setAttachedBlockPos(supportPos);
        // Sync shrunk dimensions to client BEFORE teleporting so client collision doesn't eject from ceiling/wall
        sp.refreshDimensions();
        Flat2dCapabilityEvents.syncToClient(sp);
        snapEntityToSurface(sp, supportPos, face, syncTeleport);
    }

    private static void snapEntityToSurface(ServerPlayer sp, BlockPos support, Direction face, boolean syncTeleport) {
        double cx = Mth.clamp(sp.getX(), support.getX() + 0.08, support.getX() + 0.92);
        double cy = Mth.clamp(sp.getY(), support.getY() - 0.45, support.getY() + 0.95);
        double cz = Mth.clamp(sp.getZ(), support.getZ() + 0.08, support.getZ() + 0.92);
        if (face == Direction.UP) {
            cy = support.getY() + 1.01;
            setManagedNoGravity(sp, false);
        } else if (face == Direction.DOWN) {
            cy = support.getY() - 0.38;
            setManagedNoGravity(sp, true);
        } else {
            if (face.getAxis() == Direction.Axis.X) {
                cx = support.getX() + 0.5 + face.getStepX() * 0.66;
            } else {
                cz = support.getZ() + 0.5 + face.getStepZ() * 0.66;
            }
            setManagedNoGravity(sp, true);
        }
        sp.setDeltaMovement(Vec3.ZERO);
        sp.fallDistance = 0.0f;
        if (syncTeleport && sp.connection != null && !(sp instanceof net.neoforged.neoforge.common.util.FakePlayer)) {
            sp.teleportTo(cx, cy, cz);
        } else {
            sp.setPos(cx, cy, cz);
        }
    }

    private static void applyTangentSurfaceStep(ServerLevel sl, ServerPlayer sp, IFlat2dCapability cap,
                                                float fx, float fy, float fz, float forwardInput, float strafeInput) {
        BlockPos support = cap.getAttachedBlockPos();
        Direction face = cap.getAttachedFace();
        BlockState supState = sl.getBlockState(support);
        SurfaceCategory cat = Flat2dSurfaceMatrix.classify(sl, support, supState, face);

        if (cat == SurfaceCategory.SLIME) {
            Vec3 n = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
            cap.setSurfaceMode(SurfaceMode.STANDING_PAPER);
            setManagedNoGravity(sp, false);
            sp.getPersistentData().putInt(TAG_DETACH_GRACE, 12);
            sp.setDeltaMovement(n.x * 0.95, Math.max(0.45, n.y * 0.95), n.z * 0.95);
            sp.hurtMarked = true;
            sp.refreshDimensions();
            sl.playSound(null, support, SoundEvents.SLIME_BLOCK_STEP, SoundSource.PLAYERS, 0.9f, 1.3f);
            Flat2dCapabilityEvents.syncToClient(sp);
            return;
        }

        if (cat == SurfaceCategory.HOT_HAZARD) {
            Vec3 n = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
            cap.setCharTicks(30);
            cap.setSurfaceMode(SurfaceMode.STANDING_PAPER);
            setManagedNoGravity(sp, false);
            sp.getPersistentData().putInt(TAG_DETACH_GRACE, 12);
            sp.setDeltaMovement(n.x * 0.55, Math.max(0.28, n.y * 0.55), n.z * 0.55);
            sp.hurtMarked = true;
            sp.igniteForSeconds(2);
            sp.refreshDimensions();
            sl.sendParticles(ParticleTypes.SMOKE, sp.getX(), sp.getY() + 0.5, sp.getZ(), 8, 0.2, 0.2, 0.2, 0.03);
            Flat2dCapabilityEvents.syncToClient(sp);
            return;
        }

        if (face == Direction.DOWN && !Flat2dSurfaceMatrix.allowsCeilingHang(cat, cap.getWetTicks() > 0)) {
            cap.setSurfaceMode(SurfaceMode.STANDING_PAPER);
            setManagedNoGravity(sp, false);
            sp.getPersistentData().putInt(TAG_DETACH_GRACE, 8);
            sp.setDeltaMovement(0.0, -0.15, 0.0);
            sp.hurtMarked = true;
            sp.refreshDimensions();
            Flat2dCapabilityEvents.syncToClient(sp);
            return;
        }

        Vec3 n = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
        Vec3 fVec;
        Vec3 rVec;
        if (face.getAxis() == Direction.Axis.Y) {
            fVec = new Vec3(fx, 0.0, fz);
            if (fVec.lengthSqr() < 1e-4) {
                fVec = new Vec3(0.0, 0.0, 1.0);
            } else {
                fVec = fVec.normalize();
            }
            rVec = fVec.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
        } else {
            fVec = new Vec3(0.0, 1.0, 0.0);
            rVec = fVec.cross(n).normalize();
        }

        Vec3 desiredDir = fVec.scale(forwardInput).add(rVec.scale(strafeInput));
        float mult = Flat2dSurfaceMatrix.getSpeedMultiplier(cat, cap.getWetTicks() > 0);
        double stepSpeed = 0.24 * mult;
        double slip = Flat2dSurfaceMatrix.getWallWetSlipSpeed(cat, cap.getWetTicks() > 0, face);
        if (desiredDir.lengthSqr() > 1e-4) {
            desiredDir = desiredDir.normalize().scale(stepSpeed);
        }

        Vec3 step = new Vec3(desiredDir.x, desiredDir.y - slip, desiredDir.z);
        Vec3 next = sp.position().add(step);
        double probeY = face.getAxis() == Direction.Axis.Y ? next.y + 0.15 : next.y + sp.getBbHeight() * 0.4;
        boolean canWrap = sp.getPersistentData().getInt(TAG_WRAP_COOLDOWN) <= 0 && step.lengthSqr() > 0.001;

        if (desiredDir.lengthSqr() > 0.001 && canWrap && !sp.isPassenger()
                && (SurfaceSeams.cross(sp,cap,support,face,step,next)
                    || FoldBridge.cross(sp,cap,support,face,step,next))) return;

        // 1. Check Wall -> Floor downward wrap when crawling down a wall into solid ground
        if (canWrap && face.getAxis().isHorizontal() && step.y < -0.02) {
            BlockPos floorBelow = BlockPos.containing(next.x, next.y - 0.25, next.z);
            if (!floorBelow.equals(support) && Flat2dSurfaceMatrix.isAttachableSurface(sl, floorBelow)
                    && hasClearClingSpace(sl, floorBelow, Direction.UP)) {
                enterSurfaceCling(sp, cap, floorBelow, Direction.UP, true);
                sp.getPersistentData().putInt(TAG_WRAP_COOLDOWN, 6);
                sl.playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.35f, 1.48f);
                return;
            }
        }

        // 2. Check concave inside-corner (for ceilings only probe below ceiling so we never embed into roof blocks)
        if (canWrap) {
            Direction primaryDir = Direction.getNearest(step.x, step.y, step.z);
            Direction[] tryDirs = primaryDir.getAxis() == Direction.Axis.Y
                    ? new Direction[]{primaryDir}
                    : new Direction[]{primaryDir, Math.abs(step.x) >= Math.abs(step.z) ? (step.x >= 0 ? Direction.EAST : Direction.WEST) : (step.z >= 0 ? Direction.SOUTH : Direction.NORTH)};
            double[] hOffsets = (face == Direction.DOWN) ? new double[]{0.10} : new double[]{0.15, 0.65};
            for (Direction moveDir : tryDirs) {
                for (double hOff : hOffsets) {
                    BlockPos aheadPos = BlockPos.containing(
                            next.x + moveDir.getStepX() * 0.58,
                            next.y + hOff + moveDir.getStepY() * 0.58,
                            next.z + moveDir.getStepZ() * 0.58
                    );
                    Direction newFace = moveDir.getOpposite();
                    if (!aheadPos.equals(support) && Flat2dSurfaceMatrix.isAttachableSurface(sl, aheadPos)
                            && hasClearClingSpace(sl, aheadPos, newFace)) {
                        enterSurfaceCling(sp, cap, aheadPos, newFace, true);
                        sp.getPersistentData().putInt(TAG_WRAP_COOLDOWN, 6);
                        sl.playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.35f, 1.48f);
                        return;
                    }
                }
            }
        }

        // 3. Check surface continuity along current normal
        BlockPos probeCenter = BlockPos.containing(next.x, probeY, next.z);
        BlockPos nextSupport = face == Direction.UP
                ? BlockPos.containing(next.x, next.y - 0.5, next.z)
                : (face == Direction.DOWN
                ? BlockPos.containing(next.x, next.y + 0.55, next.z)
                : probeCenter.relative(face.getOpposite()));
        if (!Flat2dSurfaceMatrix.isAttachableSurface(sl, nextSupport)) {
            // Convex wrap over block edge onto perpendicular side of current support
            if (canWrap && Flat2dSurfaceMatrix.isAttachableSurface(sl, support)) {
                Direction moveDir = Direction.getNearest(step.x, step.y, step.z);
                if (hasClearClingSpace(sl, support, moveDir)) {
                    enterSurfaceCling(sp, cap, support, moveDir, true);
                    sp.getPersistentData().putInt(TAG_WRAP_COOLDOWN, 6);
                    sl.playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.35f, 1.48f);
                    return;
                }
            }
            cap.setSurfaceMode(SurfaceMode.STANDING_PAPER);
            setManagedNoGravity(sp, false);
            sp.getPersistentData().putInt(TAG_DETACH_GRACE, 8);
            sp.refreshDimensions();
            Flat2dCapabilityEvents.syncToClient(sp);
            return;
        }

        if (!nextSupport.equals(support)) {
            cap.setAttachedBlockPos(nextSupport);
            Flat2dCapabilityEvents.syncToClient(sp);
        }
        double clampedX = next.x;
        double clampedY = next.y;
        double clampedZ = next.z;
        if (face == Direction.UP) {
            clampedY = nextSupport.getY() + 1.01;
        } else if (face == Direction.DOWN) {
            clampedY = nextSupport.getY() - 0.38;
        } else if (face.getAxis() == Direction.Axis.X) {
            clampedX = nextSupport.getX() + 0.5 + face.getStepX() * 0.66;
        } else if (face.getAxis() == Direction.Axis.Z) {
            clampedZ = nextSupport.getZ() + 0.5 + face.getStepZ() * 0.66;
        }
        BlockPos destPos = BlockPos.containing(clampedX, clampedY + 0.1, clampedZ);
        if (!sl.isLoaded(destPos) || !sl.getBlockState(destPos).getCollisionShape(sl, destPos).isEmpty()) {
            return;
        }
        sp.fallDistance = 0.0f;
        sp.setDeltaMovement(Vec3.ZERO);
        sp.setPos(clampedX, clampedY, clampedZ);
        if (cat == SurfaceCategory.SHARP_CUTTER && step.lengthSqr() > 0.001
                && (sp.tickCount + sp.getId()) % 10 == 0) {
            triggerSharpCutterDamage(sl, sp);
        }
    }

    private static void triggerSharpCutterDamage(ServerLevel sl, LivingEntity living) {
        if (living.hurt(sl.damageSources().cactus(), 1.5f)) {
            sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.WHITE_WOOL.defaultBlockState()),
                    living.getX(), living.getY() + 0.5, living.getZ(), 8, 0.25, 0.25, 0.25, 0.04);
            sl.playSound(null, living.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 0.7f, 1.6f);
        }
    }

    @SubscribeEvent
    public static void onEntitySize(EntityEvent.Size event) {
        if (!(event.getEntity() instanceof LivingEntity living)) {
            return;
        }
        IFlat2dCapability cap = Flat2dCapabilityProvider.get(living).orElse(null);
        if (cap == null || !cap.is2d()) {
            return;
        }
        if (living instanceof net.minecraft.world.entity.player.Player) {
            if (cap.getSurfaceMode() == SurfaceMode.BOUND_BOOK) {
                event.setNewSize(EntityDimensions.scalable(.14f, .23f));
                event.setNewSize(event.getNewSize().withEyeHeight(.18f));
                return;
            }
            if (cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING && cap.getAttachedFace().getAxis() == Direction.Axis.Y) {
                event.setNewSize(EntityDimensions.scalable(0.55f, 0.35f));
                event.setNewSize(event.getNewSize().withEyeHeight(0.24f));
                return;
            }
            EntityDimensions cur = event.getNewSize();
            float narrowW = cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING
                    ? 0.28f
                    : Mth.clamp(cur.width() * 0.45f, 0.24f, 0.42f);
            if (cur.width() > narrowW + 0.01f) {
                event.setNewSize(EntityDimensions.scalable(narrowW, cur.height()));
            }
            return;
        }
        EntityDimensions cur = event.getNewSize();
        if (cap.getSurfaceMode() == SurfaceMode.WALL_SPLAT && cap.getAttachedFace() == Direction.UP) {
            event.setNewSize(EntityDimensions.scalable(cur.width(), Math.max(0.25f, cur.height() * 0.25f)));
            return;
        }
        float slimW = Math.max(0.26f, cur.width() * 0.65f);
        if (cur.width() > slimW + 0.01f) {
            event.setNewSize(EntityDimensions.scalable(slimW, cur.height()));
        }
    }

    @SubscribeEvent
    public static void onLivingTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity living = Port.living(event);
        Level lvl = living.level();
        if (lvl.isClientSide || !(lvl instanceof ServerLevel sl)) {
            return;
        }
        IFlat2dCapability cap = Flat2dCapabilityProvider.get(living).orElse(null);
        if (cap == null || !cap.is2d()) {
            setManagedNoGravity(living, false);
            clearPaintingCamoInvis(living);
            return;
        }

        if (cap.getSurfaceMode() == SurfaceMode.BOUND_BOOK && living instanceof ServerPlayer reader) {
            BookBinding.tick(reader, cap);
            return;
        }

        int detachGrace = living.getPersistentData().getInt(TAG_DETACH_GRACE);
        if (detachGrace > 0) {
            living.getPersistentData().putInt(TAG_DETACH_GRACE, detachGrace - 1);
        }
        int wrapCd = living.getPersistentData().getInt(TAG_WRAP_COOLDOWN);
        if (wrapCd > 0) {
            living.getPersistentData().putInt(TAG_WRAP_COOLDOWN, wrapCd - 1);
        }

        int edgeTicks = living.getPersistentData().getInt(TAG_PAPER_EDGE_TICKS);
        if (edgeTicks > 0) {
            living.getPersistentData().putInt(TAG_PAPER_EDGE_TICKS, edgeTicks - 1);
            double moveSqr = living.getDeltaMovement().lengthSqr();
            double stepMoveSqr = (living.getX() - living.xo) * (living.getX() - living.xo)
                    + (living.getY() - living.yo) * (living.getY() - living.yo)
                    + (living.getZ() - living.zo) * (living.getZ() - living.zo);
            if (moveSqr > 0.04 || stepMoveSqr > 0.04) {
                DamageSource edgeSrc = buildPaperAttackSource(sl, living);
                for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, living.getBoundingBox().inflate(1.5),
                        e -> canPaperAttack(living, e))) {
                    long cdUntil = target.getPersistentData().getLong(TAG_PAPER_CUT_CD);
                    if (cdUntil <= sl.getGameTime() && target.hurt(edgeSrc, 4.0f)) {
                        target.getPersistentData().putLong(TAG_PAPER_CUT_CD, sl.getGameTime() + 15L);
                        target.setDeltaMovement(target.getDeltaMovement().scale(0.15));
                        target.hurtMarked = true;
                        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()),
                                target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                                6, 0.2, 0.2, 0.2, 0.04);
                        sl.playSound(null, target.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 0.7f, 1.85f);
                    }
                }
            }
        }

        // 1. Wall splat countdown -> seamlessly transitions into cling on that wall or flutter down
        if (cap.getSurfaceMode() == SurfaceMode.WALL_SPLAT) {
            clearPaintingCamoInvis(living);
            int st = cap.getSplatTicks();
            if (st > 0) {
                cap.setSplatTicks(st - 1);
                if (st > 10) {
                    living.setDeltaMovement(Vec3.ZERO);
                } else {
                    living.setDeltaMovement(0.0, -0.04, 0.0);
                }
                living.fallDistance = 0.0f;
                living.hurtMarked = true;
            }
            if (st <= 1) {
                boolean canClingWall = living instanceof ServerPlayer spWall && !spWall.getAbilities().flying
                        && Flat2dSurfaceMatrix.isAttachableSurface(sl, cap.getAttachedBlockPos())
                        && hasClearClingSpace(sl, cap.getAttachedBlockPos(), cap.getAttachedFace());
                cap.setSurfaceMode(canClingWall ? SurfaceMode.SURFACE_CLING : SurfaceMode.STANDING_PAPER);
                if (!canClingWall) {
                    setManagedNoGravity(living, false);
                }
                living.refreshDimensions();
                Flat2dCapabilityEvents.syncToClient(living);
            }
            return;
        }

        // 2. Wet / char timers (water accumulates wetTicks up to 240; drying near heat grants jump boost!)
        int prevWet = cap.getWetTicks();
        boolean wasWet = prevWet > 0;
        boolean wasChar = cap.getCharTicks() > 0;
        boolean afloat = onPaperWater(living);
        boolean inWater = afloat || living.isInWater();
        boolean inWaterOrRain = inWater || living.isInWaterRainOrBubble();
        if (inWater) {
            cap.setWetTicks(Math.min(240, Math.max(prevWet + 2, 2)));
        } else if (inWaterOrRain) {
            if (prevWet < 120) {
                cap.setWetTicks(120);
            }
        } else if (prevWet > 0) {
            BlockPos bp = living.blockPosition();
            int light = sl.isLoaded(bp) ? sl.getBrightness(LightLayer.BLOCK, bp) : 0;
            boolean nearHeat = light >= 10 || isAboveHeatUpdraft(sl, bp);
            int dec = nearHeat ? 4 : 1;
            cap.setWetTicks(prevWet - dec);
            if (nearHeat && living.tickCount % 5 == 0) {
                sl.sendParticles(ParticleTypes.CLOUD, living.getX(), living.getY() + 0.3, living.getZ(),
                        2, 0.15, 0.15, 0.15, 0.02);
            }
            if (cap.getWetTicks() == 0 && nearHeat) {
                living.addEffect(new MobEffectInstance(MobEffects.JUMP, 100, 1, false, true));
                sl.playSound(null, living.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.85f, 1.35f);
                sl.sendParticles(ParticleTypes.CLOUD, living.getX(), living.getY() + 0.4, living.getZ(),
                        10, 0.25, 0.25, 0.25, 0.06);
            }
        }
        if (cap.getCharTicks() > 0) {
            cap.setCharTicks(cap.getCharTicks() - 1);
        }
        int newWet = cap.getWetTicks();
        boolean periodicWetSync = newWet > 0 && (living.tickCount % 10 == 0);
        if (wasWet != (newWet > 0) || wasChar != (cap.getCharTicks() > 0) || periodicWetSync) {
            Flat2dCapabilityEvents.syncToClient(living);
        }

        // 3. Validate cling before chunk-safe surface queries (never force-load unloaded chunks or hang in mid-air)
        if (cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING) {
            BlockPos attached = cap.getAttachedBlockPos();
            boolean invalidCling = afloat || !sl.isLoaded(attached)
                    || attached.distToCenterSqr(living.getX(), living.getY() + living.getBbHeight() * 0.5, living.getZ()) > 9.0
                    || !Flat2dSurfaceMatrix.isAttachableSurface(sl, attached)
                    || (living instanceof ServerPlayer spFly && spFly.getAbilities().flying);
            if (invalidCling) {
                cap.setSurfaceMode(SurfaceMode.STANDING_PAPER);
                setManagedNoGravity(living, false);
                living.refreshDimensions();
                Flat2dCapabilityEvents.syncToClient(living);
            }
        }

        BlockPos matPos = cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING
                ? cap.getAttachedBlockPos()
                : living.blockPosition().below();
        Direction matFace = cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING ? cap.getAttachedFace() : Direction.UP;
        BlockState matState = sl.isLoaded(matPos) ? sl.getBlockState(matPos) : Blocks.AIR.defaultBlockState();
        SurfaceCategory cat = sl.isLoaded(matPos)
                ? Flat2dSurfaceMatrix.classify(sl, matPos, matState, matFace)
                : SurfaceCategory.SOLID;

        if (cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING) {
            setManagedNoGravity(living, cap.getAttachedFace() != Direction.UP);
            living.fallDistance = 0.0f;
            if (living instanceof ServerPlayer sp) {
                if (cat == SurfaceCategory.SLIME) {
                    Vec3 n = new Vec3(matFace.getStepX(), matFace.getStepY(), matFace.getStepZ());
                    cap.setSurfaceMode(SurfaceMode.STANDING_PAPER);
                    setManagedNoGravity(sp, false);
                    sp.getPersistentData().putInt(TAG_DETACH_GRACE, 12);
                    sp.setDeltaMovement(n.x * 0.95, Math.max(0.45, n.y * 0.95), n.z * 0.95);
                    sp.hurtMarked = true;
                    sp.refreshDimensions();
                    sl.playSound(null, matPos, SoundEvents.SLIME_BLOCK_STEP, SoundSource.PLAYERS, 0.9f, 1.3f);
                    Flat2dCapabilityEvents.syncToClient(sp);
                } else if (cat == SurfaceCategory.HOT_HAZARD) {
                    Vec3 n = new Vec3(matFace.getStepX(), matFace.getStepY(), matFace.getStepZ());
                    cap.setCharTicks(30);
                    cap.setSurfaceMode(SurfaceMode.STANDING_PAPER);
                    setManagedNoGravity(sp, false);
                    sp.getPersistentData().putInt(TAG_DETACH_GRACE, 12);
                    sp.setDeltaMovement(n.x * 0.55, Math.max(0.28, n.y * 0.55), n.z * 0.55);
                    sp.hurtMarked = true;
                    sp.igniteForSeconds(2);
                    sp.refreshDimensions();
                    sl.sendParticles(ParticleTypes.SMOKE, sp.getX(), sp.getY() + 0.5, sp.getZ(), 8, 0.2, 0.2, 0.2, 0.03);
                    Flat2dCapabilityEvents.syncToClient(sp);
                } else if (matFace == Direction.DOWN && !Flat2dSurfaceMatrix.allowsCeilingHang(cat, cap.getWetTicks() > 0)) {
                    cap.setSurfaceMode(SurfaceMode.STANDING_PAPER);
                    setManagedNoGravity(sp, false);
                    sp.getPersistentData().putInt(TAG_DETACH_GRACE, 8);
                    sp.setDeltaMovement(0.0, -0.15, 0.0);
                    sp.hurtMarked = true;
                    sp.refreshDimensions();
                    Flat2dCapabilityEvents.syncToClient(sp);
                } else if (matFace.getAxis().isHorizontal()
                        && sp.getPersistentData().getLong("abovethememe:f2d_last_move_tick") < sl.getGameTime() - 1) {
                    double idleSlip = Flat2dSurfaceMatrix.getWallWetSlipSpeed(cat, cap.getWetTicks() > 0, matFace);
                    if (idleSlip > 0.0) {
                        double ny = sp.getY() - idleSlip;
                        BlockPos nextWall = BlockPos.containing(sp.getX(), ny + sp.getBbHeight() * 0.4, sp.getZ())
                                .relative(matFace.getOpposite());
                        BlockPos floorHit = BlockPos.containing(sp.getX(), ny - 0.1, sp.getZ());
                        if (Flat2dSurfaceMatrix.isAttachableSurface(sl, floorHit) && hasClearClingSpace(sl, floorHit, Direction.UP)) {
                            enterSurfaceCling(sp, cap, floorHit, Direction.UP, true);
                        } else if (Flat2dSurfaceMatrix.isAttachableSurface(sl, nextWall) && hasClearClingSpace(sl, nextWall, matFace)) {
                            if (!nextWall.equals(matPos)) {
                                cap.setAttachedBlockPos(nextWall);
                                Flat2dCapabilityEvents.syncToClient(sp);
                            }
                            sp.setPos(sp.getX(), ny, sp.getZ());
                        } else {
                            cap.setSurfaceMode(SurfaceMode.STANDING_PAPER);
                            setManagedNoGravity(sp, false);
                            sp.refreshDimensions();
                            Flat2dCapabilityEvents.syncToClient(sp);
                        }
                    }
                }
            }
        } else {
            setManagedNoGravity(living, false);
            Vec3 vel = living.getDeltaMovement();
            if (living.getPersistentData().getBoolean(TAG_PAPER_DIVE_ACTIVE)) {
                long diveStamp = living.getPersistentData().getLong(TAG_PAPER_DIVE_TICK_STAMP);
                boolean diveStale = sl.getGameTime() - diveStamp > 2L;
                boolean abortDive = inWater || living.isPassenger()
                        || (living instanceof ServerPlayer spFly && spFly.getAbilities().flying)
                        || (!living.onGround() && diveStale);
                if (abortDive) {
                    clearDiveState(living);
                }
            }
            if (shouldPaperBoatFloat(true, false, afloat, cap.getWetTicks())) {
                living.setAirSupply(living.getMaxAirSupply());
                floatPaperBoat(living);
                if (!(living instanceof ServerPlayer)) {
                    double nextY = living.getDeltaMovement().y;
                    double nextX = vel.x * 1.45;
                    double nextZ = vel.z * 1.45;
                    double scaledLen = Math.sqrt(nextX * nextX + nextZ * nextZ);
                    if (scaledLen > 0.46) {
                        double factor = 0.46 / scaledLen;
                        nextX *= factor;
                        nextZ *= factor;
                    }
                    living.setDeltaMovement(nextX, nextY, nextZ);
                    living.hurtMarked = true;
                }
            } else if (!living.onGround()) {
                if (isAboveHeatUpdraft(sl, living.blockPosition())) {
                    double liftY = Math.min(0.28, vel.y + 0.12);
                    living.setDeltaMovement(vel.x, liftY, vel.z);
                    living.fallDistance = 0.0f;
                    living.hurtMarked = true;
                    sl.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, living.getX(), living.getY(), living.getZ(),
                            2, 0.2, 0.05, 0.2, 0.02);
                } else if (vel.y < -0.075 && !living.getPersistentData().getBoolean(TAG_PAPER_DIVE_ACTIVE)) {
                    double swayX = Math.sin((living.tickCount + living.getId()) * 0.25) * 0.022;
                    double swayZ = Math.cos((living.tickCount + living.getId()) * 0.25) * 0.022;
                    living.setDeltaMovement(vel.x * 0.92 + swayX, -0.075, vel.z * 0.92 + swayZ);
                    living.fallDistance = 0.0f;
                }
            } else if (living.getPersistentData().getBoolean(TAG_PAPER_DIVE_ACTIVE)) {
                int diveTicks = living.getPersistentData().getInt(TAG_PAPER_DIVE_TICKS);
                long burstCdUntil = living.getPersistentData().getLong(TAG_PAPER_DIVE_BURST_CD);
                clearDiveState(living);
                living.fallDistance = 0.0f;
                if (diveTicks >= 4 && burstCdUntil <= sl.getGameTime()) {
                    living.getPersistentData().putLong(TAG_PAPER_DIVE_BURST_CD, sl.getGameTime() + 16L);
                    sl.playSound(null, living.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 0.85f);
                    sl.sendParticles(ParticleTypes.CLOUD, living.getX(), living.getY() + 0.2, living.getZ(),
                            18, 0.9, 0.15, 0.9, 0.12);
                    DamageSource diveSrc = buildPaperAttackSource(sl, living);
                    for (LivingEntity target : sl.getEntitiesOfClass(LivingEntity.class, living.getBoundingBox().inflate(4.0),
                            e -> canPaperAttack(living, e) && e.getMaxHealth() < 200.0f)) {
                        if (target.hurt(diveSrc, 3.0f)) {
                            Vec3 away = target.position().subtract(living.position());
                            Vec3 flat = new Vec3(away.x, 0.0, away.z);
                            flat = flat.lengthSqr() < 1.0e-4 ? new Vec3(1.0, 0.0, 0.0) : flat.normalize();
                            target.knockback(0.85, -flat.x, -flat.z);
                            target.setDeltaMovement(target.getDeltaMovement().add(0.0, 0.32, 0.0));
                            target.hurtMarked = true;
                        }
                    }
                }
            }
            if (!afloat && living instanceof ServerPlayer sp && detachGrace <= 0 && !sp.isPassenger() && !sp.getAbilities().flying) {
                WallContact wallHit = !sp.onGround() ? findWallInContact(sl, sp, 0.48) : null;
                BlockPos ceilingHit = (wallHit == null && !sp.onGround() && sp.getDeltaMovement().y > -0.02)
                        ? findCeilingInContact(sl, sp, cap, 0.35)
                        : null;
                if (wallHit != null && hasClearClingSpace(sl, wallHit.pos(), wallHit.face())) {
                    enterSurfaceCling(sp, cap, wallHit.pos(), wallHit.face(), true);
                    sl.playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.45f, 1.3f);
                } else if (ceilingHit != null && hasClearClingSpace(sl, ceilingHit, Direction.DOWN)) {
                    enterSurfaceCling(sp, cap, ceilingHit, Direction.DOWN, true);
                    sl.playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.45f, 1.25f);
                } else if (sp.onGround() && Flat2dSurfaceMatrix.isAttachableSurface(sl, sp.blockPosition().below())) {
                    BlockPos floorPos = sp.blockPosition().below();
                    enterSurfaceCling(sp, cap, floorPos, Direction.UP, false);
                    sl.playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.45f, 1.4f);
                }
            }
        }

        double dxMoved = living.getX() - living.xo;
        double dzMoved = living.getZ() - living.zo;
        if (cat == SurfaceCategory.SHARP_CUTTER && (living.tickCount + living.getId()) % 10 == 0
                && (dxMoved * dxMoved + dzMoved * dzMoved > 0.002 || living.getDeltaMovement().horizontalDistanceSqr() > 0.002)) {
            triggerSharpCutterDamage(sl, living);
        }

        if (cat == SurfaceCategory.ELECTROSTATIC && (living.tickCount + living.getId()) % 8 == 0) {
            sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, living.getX(), living.getY() + 0.4, living.getZ(),
                    3, 0.25, 0.35, 0.25, 0.02);
        }

        // Painting / ItemFrame / Bookshelf / Sign / Carpet stealth: drop non-boss mob aggro
        if (isCamouflaged2d(sl, living, cap, cat, matState) && living instanceof ServerPlayer sp) {
            for (Mob enemy : sl.getEntitiesOfClass(Mob.class, sp.getBoundingBox().inflate(24.0),
                    m -> m.isAlive() && m.getMaxHealth() < 200.0f)) {
                boolean targetingPlayer = enemy.getTarget() == sp
                        || enemy.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null) == sp;
                if (targetingPlayer && enemy.distanceToSqr(sp) > 4.0) {
                    enemy.setTarget(null);
                    if (enemy.getBrain().hasMemoryValue(MemoryModuleType.ATTACK_TARGET)) {
                        enemy.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
                    }
                }
            }
            updatePaintingCamoInvisibility(sl, sp, cap);
        } else if (living instanceof ServerPlayer sp) {
            clearPaintingCamoInvis(sp);
        }

        if (living instanceof Mob mob && (!ServerConfig.SPEC.isLoaded() || ServerConfig.ENABLE_MONSTER_WALL_CLIMB.get())) {
            tick2dMonsterClimb(sl, mob, cap);
        }
    }

    private record WallContact(BlockPos pos, Direction face) {
    }

    @Nullable
    private static BlockPos findCeilingInContact(ServerLevel sl, ServerPlayer sp, IFlat2dCapability cap, double maxGap) {
        BlockPos ceilingPos = BlockPos.containing(sp.getX(), sp.getY() + sp.getBbHeight() + 0.35, sp.getZ());
        if (!Flat2dSurfaceMatrix.isAttachableSurface(sl, ceilingPos)) {
            return null;
        }
        SurfaceCategory cat = Flat2dSurfaceMatrix.classify(sl, ceilingPos, sl.getBlockState(ceilingPos), Direction.DOWN);
        if (!Flat2dSurfaceMatrix.allowsCeilingHang(cat, cap.getWetTicks() > 0)) {
            return null;
        }
        double gap = ceilingPos.getY() - (sp.getY() + sp.getBbHeight());
        return (gap <= maxGap && gap >= -0.45) ? ceilingPos : null;
    }

    @Nullable
    private static WallContact findWallInContact(ServerLevel sl, ServerPlayer sp, double maxGap) {
        BlockPos feet = sp.blockPosition();
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (BlockPos candidate : new BlockPos[]{feet.relative(d), feet.above().relative(d)}) {
                if (Flat2dSurfaceMatrix.isAttachableSurface(sl, candidate)) {
                    Direction face = d.getOpposite();
                    double facePlane = (d.getAxis() == Direction.Axis.X ? candidate.getX() : candidate.getZ())
                            + 0.5 + face.getStepX() * 0.5 + face.getStepZ() * 0.5;
                    double playerCoord = d.getAxis() == Direction.Axis.X ? sp.getX() : sp.getZ();
                    if (Math.abs(playerCoord - facePlane) <= maxGap) {
                        return new WallContact(candidate, face);
                    }
                }
            }
        }
        return null;
    }

    public static boolean isCamouflaged2d(Level level, LivingEntity living) {
        if (level == null || living == null) {
            return false;
        }
        IFlat2dCapability cap = Flat2dCapabilityProvider.get(living).orElse(null);
        if (cap == null || !cap.is2d() || cap.getSurfaceMode() != SurfaceMode.SURFACE_CLING) {
            return false;
        }
        BlockPos matPos = cap.getAttachedBlockPos();
        BlockState matState = level.isLoaded(matPos) ? level.getBlockState(matPos) : Blocks.AIR.defaultBlockState();
        SurfaceCategory cat = level.isLoaded(matPos)
                ? Flat2dSurfaceMatrix.classify(level, matPos, matState, cap.getAttachedFace())
                : SurfaceCategory.SOLID;
        return isCamouflaged2d(level, living, cap, cat, matState);
    }

    private static boolean isCamouflaged2d(Level level, LivingEntity living, IFlat2dCapability cap,
                                           SurfaceCategory cat, BlockState matState) {
        if (cap.getSurfaceMode() != SurfaceMode.SURFACE_CLING) {
            return false;
        }
        BlockPos bp = living.blockPosition();
        BlockState hereState = level.isLoaded(bp) ? level.getBlockState(bp) : Blocks.AIR.defaultBlockState();
        BlockState aboveState = level.isLoaded(bp.above()) ? level.getBlockState(bp.above()) : Blocks.AIR.defaultBlockState();
        boolean nearArtEntity = !level.getEntitiesOfClass(Painting.class, living.getBoundingBox().inflate(1.2)).isEmpty()
                || !level.getEntitiesOfClass(ItemFrame.class, living.getBoundingBox().inflate(1.2)).isEmpty();
        boolean onArtBlock = hereState.getBlock() instanceof WoolCarpetBlock
                || hereState.getBlock() instanceof SignBlock
                || aboveState.getBlock() instanceof SignBlock
                || matState.getBlock() instanceof WoolCarpetBlock
                || matState.is(Blocks.BOOKSHELF)
                || matState.getBlock() instanceof ChiseledBookShelfBlock
                || matState.getBlock() instanceof SignBlock;
        return cat == SurfaceCategory.ART_FRAME || nearArtEntity || onArtBlock;
    }

    @SubscribeEvent
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity mob = event.getEntity();
        LivingEntity newTarget = event.getNewAboutToBeSetTarget();
        if (mob == null || newTarget == null || mob.level().isClientSide || mob.getMaxHealth() >= 200.0f) {
            return;
        }
        if (isCamouflaged2d(mob.level(), newTarget) && mob.distanceToSqr(newTarget) > 4.0) {
            event.setCanceled(true);
        }
    }

    private static void tick2dMonsterClimb(ServerLevel sl, Mob mob, IFlat2dCapability cap) {
        if (cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING
                && mob.getTarget() != null && mob.getTarget().isAlive()
                && mob.getY() >= mob.getTarget().getY() + 1.2
                && mob.distanceToSqr(mob.getTarget()) <= 36.0) {
            Vec3 pounce = mob.getTarget().position().subtract(mob.position()).normalize();
            cap.setSurfaceMode(SurfaceMode.STANDING_PAPER);
            setManagedNoGravity(mob, false);
            mob.setDeltaMovement(pounce.x * 0.58, -0.25, pounce.z * 0.58);
            mob.hurtMarked = true;
            mob.refreshDimensions();
            sl.playSound(null, mob.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.HOSTILE, 0.8f, 1.3f);
            Flat2dCapabilityEvents.syncToClient(mob);
            return;
        }
        boolean alreadyClinging = cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING;
        boolean wantsClimb = mob.getBbWidth() <= 3.5f
                && mob.getTarget() != null && mob.getTarget().isAlive()
                && (alreadyClinging ? mob.getY() < mob.getTarget().getY() + 1.35 : mob.getTarget().getY() > mob.getY() + 1.5)
                && (alreadyClinging || ((mob.tickCount + mob.getId()) % 140 < 60 && mob.horizontalCollision));
        if (wantsClimb) {
            Vec3 delta = mob.getTarget().position().subtract(mob.position());
            Vec3 horiz = new Vec3(delta.x, 0.0, delta.z);
            if (horiz.lengthSqr() > 1e-4 && horiz.lengthSqr() < 256.0) {
                horiz = horiz.normalize();
                mob.setDeltaMovement(horiz.x * 0.14, 0.22, horiz.z * 0.14);
                mob.fallDistance = 0.0f;
                BlockPos feet = mob.blockPosition();
                Direction moveDir = Direction.getNearest(horiz.x, 0.0, horiz.z);
                Direction[] wallOrder = {moveDir, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
                for (Direction d : wallOrder) {
                    BlockPos wallPos = Flat2dSurfaceMatrix.isAttachableSurface(sl, feet.relative(d))
                            ? feet.relative(d)
                            : (Flat2dSurfaceMatrix.isAttachableSurface(sl, feet.above().relative(d)) ? feet.above().relative(d) : null);
                    if (wallPos != null) {
                        Direction face = d.getOpposite();
                        if (cap.getSurfaceMode() != SurfaceMode.SURFACE_CLING
                                || cap.getAttachedFace() != face
                                || !wallPos.equals(cap.getAttachedBlockPos())) {
                            cap.setSurfaceMode(SurfaceMode.SURFACE_CLING);
                            cap.setAttachedFace(face);
                            cap.setAttachedBlockPos(wallPos);
                            mob.refreshDimensions();
                            Flat2dCapabilityEvents.syncToClient(mob);
                        }
                        break;
                    }
                }
                return;
            }
        }
        if (cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING) {
            cap.setSurfaceMode(SurfaceMode.STANDING_PAPER);
            setManagedNoGravity(mob, false);
            mob.refreshDimensions();
            Flat2dCapabilityEvents.syncToClient(mob);
        }
    }

    @SubscribeEvent
    public static void onLivingAttack(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }
        IFlat2dCapability cap = Flat2dCapabilityProvider.get(victim).orElse(null);
        if (cap == null || !cap.is2d()) {
            return;
        }
        // Thin paper side-profile dodge (45% projectile dodge, 25% melee dodge when clinging)
        boolean projDodge = cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING
                && event.getSource().is(DamageTypeTags.IS_PROJECTILE)
                && victim.getRandom().nextFloat() < 0.45f;
        boolean isMeleeAttack = event.getSource().getDirectEntity() instanceof LivingEntity
                && !event.getSource().is(DamageTypeTags.IS_PROJECTILE)
                && !event.getSource().is(DamageTypeTags.IS_EXPLOSION)
                && !event.getSource().is(DamageTypeTags.IS_FIRE)
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY);
        boolean meleeDodge = cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING
                && isMeleeAttack
                && victim.getRandom().nextFloat() < 0.25f;
        if (projDodge || meleeDodge) {
            event.setCanceled(true);
            if (victim.level() instanceof ServerLevel sl) {
                sl.playSound(null, victim.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.7f, 1.7f);
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.WHITE_WOOL.defaultBlockState()),
                        victim.getX(), victim.getY() + 0.4, victim.getZ(), 6, 0.2, 0.2, 0.2, 0.04);
                if (victim instanceof ServerPlayer sp
                        && com.abovethememe.core.conceptknife.ConceptSight.canSee(sp)) {
                    sp.displayClientMessage(net.minecraft.network.chat.Component.literal("✦ 纸片侧身躲开了来袭攻击！")
                            .withStyle(net.minecraft.ChatFormatting.AQUA), true);
                }
            }
        }
    }

    private static boolean isShearsTool(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof ShearsItem
                || stack.canPerformAction(ItemAbilities.SHEARS_HARVEST)
                || stack.is(Tags.Items.TOOLS_SHEAR));
    }

    @SubscribeEvent
    public static void onShearsInteract(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();
        LivingEntity target = com.abovethememe.util.EntityUtils.unwrapLiving(event.getTarget());
        if (!isShearsTool(held)
                || target == null
                || target instanceof Player
                || !target.isAlive()) {
            return;
        }
        IFlat2dCapability cap = Flat2dCapabilityProvider.get(target).orElse(null);
        if (cap == null || !cap.is2d()) {
            return;
        }
        if (player.getCooldowns().isOnCooldown(held.getItem())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (target.level() instanceof ServerLevel sl) {
            if (target.hurt(sl.damageSources().playerAttack(player), 8.0f)) {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
                sl.playSound(null, target.blockPosition(), SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 1.0f, 1.2f);
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.WHITE_WOOL.defaultBlockState()),
                        target.getX(), target.getY() + 0.5, target.getZ(), 14, 0.25, 0.25, 0.25, 0.06);
                player.getCooldowns().addCooldown(held.getItem(), 10);
                if (!player.getAbilities().instabuild) {
                    held.hurtAndBreak(1, player, LivingEntity.getSlotForHand(event.getHand()));
                }
            }
        }
    }

    public static boolean isSqueezableGapBlock(BlockState state) {
        var b = state.getBlock();
        return b instanceof DoorBlock || b instanceof IronBarsBlock || b instanceof FenceBlock
                || b instanceof FenceGateBlock || b instanceof TrapDoorBlock || b instanceof StainedGlassPaneBlock;
    }

    private static void handleGapSqueeze(ServerLevel sl, ServerPlayer sp, IFlat2dCapability cap, Flat2dInputPacket pkt) {
        BlockPos targetGap = pkt.supportPos();
        if (!sl.isLoaded(targetGap) || targetGap.distToCenterSqr(sp.getX(), sp.getY() + 0.5, sp.getZ()) > 2.25) {
            return;
        }
        BlockState st = sl.getBlockState(targetGap);
        if (!isSqueezableGapBlock(st)) {
            return;
        }
        Direction passDir = Direction.getNearest(pkt.forwardX(), 0.0, pkt.forwardZ());
        Vec3 toGap = new Vec3(targetGap.getX() + 0.5 - sp.getX(), 0.0, targetGap.getZ() + 0.5 - sp.getZ());
        if (toGap.lengthSqr() > 0.04) {
            double alignDot = toGap.normalize().x * passDir.getStepX() + toGap.normalize().z * passDir.getStepZ();
            if (alignDot < 0.25) {
                return;
            }
        }
        BlockPos dest = targetGap.relative(passDir);
        if (!sl.isLoaded(dest)
                || !sl.getBlockState(dest).getCollisionShape(sl, dest).isEmpty()
                || !sl.getBlockState(dest.above()).getCollisionShape(sl, dest.above()).isEmpty()) {
            return;
        }
        clearDiveState(sp);
        setManagedNoGravity(sp, false);
        cap.setSurfaceMode(SurfaceMode.STANDING_PAPER);
        sp.getPersistentData().putInt(TAG_DETACH_GRACE, 10);
        if (sp.connection != null && !(sp instanceof net.neoforged.neoforge.common.util.FakePlayer)) {
            sp.teleportTo(dest.getX() + 0.5, dest.getY() + 0.05, dest.getZ() + 0.5);
        } else {
            sp.setPos(dest.getX() + 0.5, dest.getY() + 0.05, dest.getZ() + 0.5);
        }
        sp.refreshDimensions();
        Flat2dCapabilityEvents.syncToClient(sp);
        sl.playSound(null, dest, SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.8f, 1.55f);
        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.WHITE_WOOL.defaultBlockState()),
                dest.getX() + 0.5, dest.getY() + 0.5, dest.getZ() + 0.5, 10, 0.2, 0.3, 0.2, 0.04);
        if (com.abovethememe.core.conceptknife.ConceptSight.canSee(sp)) {
            sp.displayClientMessage(net.minecraft.network.chat.Component.literal("✦ 侧身化作纸刃，直接从缝隙中滑穿了过去！")
                    .withStyle(net.minecraft.ChatFormatting.AQUA), true);
        }
    }

    private static boolean isAboveHeatUpdraft(ServerLevel sl, BlockPos from) {
        for (int dy = 0; dy >= -8; dy--) {
            BlockPos p = from.offset(0, dy, 0);
            BlockState bs = sl.getBlockState(p);
            if (bs.is(Blocks.CAMPFIRE) || bs.is(Blocks.SOUL_CAMPFIRE)
                    || bs.is(Blocks.FIRE) || bs.is(Blocks.SOUL_FIRE)
                    || bs.is(Blocks.LAVA)
                    || (bs.getBlock() instanceof FurnaceBlock && bs.hasProperty(FurnaceBlock.LIT) && bs.getValue(FurnaceBlock.LIT))) {
                return true;
            }
            if (!bs.isAir() && !bs.getCollisionShape(sl, p).isEmpty()) {
                return false;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        IFlat2dCapability cap = Flat2dCapabilityProvider.get(victim).orElse(null);
        if (cap == null || !cap.is2d()) {
            return;
        }
        clearPaintingCamoInvis(victim);
        if (event.getSource().is(DamageTypeTags.IS_FIRE)) {
            event.setAmount(event.getAmount() * 2.0f);
            boolean wasChar = cap.getCharTicks() > 0;
            cap.setCharTicks(40);
            if (!wasChar) {
                Flat2dCapabilityEvents.syncToClient(victim);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingKnockBack(LivingKnockBackEvent event) {
        LivingEntity victim = event.getEntity();
        if (Flat2dCapabilityProvider.get(victim).map(IFlat2dCapability::is2d).orElse(false)) {
            event.setStrength(event.getStrength() * 2.6f);
        }
    }

    @SubscribeEvent
    public static void onLivingFall(LivingFallEvent event) {
        LivingEntity victim = event.getEntity();
        if (Flat2dCapabilityProvider.get(victim).map(IFlat2dCapability::is2d).orElse(false)) {
            event.setDamageMultiplier(event.getDamageMultiplier() * 0.15f);
        }
    }

    private static boolean isOwnPaintingCamoEffect(@Nullable MobEffectInstance eff) {
        return eff != null && eff.getDuration() <= 35 && eff.getAmplifier() == 0
                && eff.isAmbient() && !eff.isVisible() && !eff.showIcon();
    }

    private static void clearPaintingCamoInvis(LivingEntity living) {
        living.getPersistentData().remove(TAG_PAINTING_STILL_TICKS);
        if (living.getPersistentData().getBoolean(TAG_PAINTING_CAMO_INVIS)) {
            living.getPersistentData().remove(TAG_PAINTING_CAMO_INVIS);
            if (isOwnPaintingCamoEffect(living.getEffect(MobEffects.INVISIBILITY))) {
                living.removeEffect(MobEffects.INVISIBILITY);
            }
        }
    }

    private static void updatePaintingCamoInvisibility(ServerLevel sl, ServerPlayer sp, IFlat2dCapability cap) {
        boolean nearPainting = cap.getSurfaceMode() == SurfaceMode.SURFACE_CLING
                && !sl.getEntitiesOfClass(Painting.class, sp.getBoundingBox().inflate(1.2)).isEmpty();
        double movedSqr = (sp.getX() - sp.xo) * (sp.getX() - sp.xo)
                + (sp.getY() - sp.yo) * (sp.getY() - sp.yo)
                + (sp.getZ() - sp.zo) * (sp.getZ() - sp.zo);
        boolean standingStill = sp.getPersistentData().getLong("abovethememe:f2d_last_move_tick") < sl.getGameTime() - 2L
                && movedSqr < 1.0e-4;
        if (!nearPainting || !standingStill) {
            clearPaintingCamoInvis(sp);
            return;
        }
        int stillTicks = sp.getPersistentData().getInt(TAG_PAINTING_STILL_TICKS) + 1;
        sp.getPersistentData().putInt(TAG_PAINTING_STILL_TICKS, stillTicks);
        if (stillTicks >= 20) {
            MobEffectInstance existing = sp.getEffect(MobEffects.INVISIBILITY);
            if (existing == null || isOwnPaintingCamoEffect(existing)) {
                sp.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30, 0, true, false, false));
                boolean newlyInvis = !sp.getPersistentData().getBoolean(TAG_PAINTING_CAMO_INVIS);
                sp.getPersistentData().putBoolean(TAG_PAINTING_CAMO_INVIS, true);
                if (newlyInvis) {
                    sl.playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.5f, 1.6f);
                    if (com.abovethememe.core.conceptknife.ConceptSight.canSee(sp)) {
                        sp.displayClientMessage(Component.literal("✦ [入画隐匿] 已融入画布气息，彻底隐形。")
                                .withStyle(net.minecraft.ChatFormatting.AQUA), true);
                    }
                }
            }
        }
    }

    private static boolean shouldYieldPaintingClick(Player player, ItemStack held) {
        if (com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.isUsingConceptKnife(player)
                || player.getOffhandItem().getItem() instanceof com.abovethememe.item.AuthorBrushItem
                || player.getOffhandItem().getItem() instanceof com.abovethememe.item.ContainmentBoxItem) {
            return true;
        }
        if (held.isEmpty()) {
            return false;
        }
        var item = held.getItem();
        return item instanceof com.abovethememe.item.AuthorBrushItem
                || item instanceof com.abovethememe.item.ConceptKnifeItem
                || item instanceof com.abovethememe.item.ContainmentBoxItem
                || com.abovethememe.core.conceptknife.ConceptBladeAttachment.isConceptBlade(held)
                || com.abovethememe.core.conceptknife.ConceptItemGrafting.hasGraftedItemPower(held)
                || isShearsTool(held)
                || (StackData.hasTag(held) && StackData.getTag(held).contains(TAG_TRAPPED_2D_MOB));
    }

    private static boolean isSamePaintingVariant(Painting a, Painting b) {
        var ka = a.getVariant().unwrapKey();
        var kb = b.getVariant().unwrapKey();
        if (ka.isPresent() || kb.isPresent()) {
            return Objects.equals(ka, kb);
        }
        return a.getVariant().value() == b.getVariant().value();
    }

    private static boolean isSafePaintingDestination(ServerLevel sl, Painting dest) {
        Direction face = dest.getDirection();
        double tx = dest.getX() + face.getStepX() * 0.35;
        double ty = Math.floor(dest.getY() - 0.5);
        double tz = dest.getZ() + face.getStepZ() * 0.35;
        BlockPos feetPos = BlockPos.containing(tx, ty + 0.1, tz);
        BlockPos behindPos = BlockPos.containing(tx, ty + 0.4, tz).relative(face.getOpposite());
        if (!sl.isLoaded(feetPos) || !sl.isLoaded(feetPos.above()) || !sl.isLoaded(behindPos)) {
            return false;
        }
        if (sl.getFluidState(feetPos).is(FluidTags.LAVA) || sl.getFluidState(feetPos.above()).is(FluidTags.LAVA)) {
            return false;
        }
        if (Flat2dSurfaceMatrix.isAttachableSurface(sl, behindPos) && hasClearClingSpace(sl, behindPos, face)) {
            return true;
        }
        return sl.getBlockState(feetPos).getCollisionShape(sl, feetPos).isEmpty()
                && sl.getBlockState(feetPos.above()).getCollisionShape(sl, feetPos.above()).isEmpty();
    }

    @Nullable
    private static Painting findBestWarpDestination(Level level, Painting src) {
        var candidates = level.getEntitiesOfClass(Painting.class, src.getBoundingBox().inflate(64.0),
                p -> p.isAlive() && p != src);
        if (candidates.isEmpty()) {
            return null;
        }
        Painting bestSameVariant = null;
        double bestSameDist = Double.MAX_VALUE;
        Painting bestAny = null;
        double bestAnyDist = Double.MAX_VALUE;
        ServerLevel sl = level instanceof ServerLevel s ? s : null;
        for (Painting p : candidates) {
            if (sl != null && !isSafePaintingDestination(sl, p)) {
                continue;
            }
            double d = p.distanceToSqr(src);
            if (isSamePaintingVariant(p, src) && d < bestSameDist) {
                bestSameDist = d;
                bestSameVariant = p;
            }
            if (d < bestAnyDist) {
                bestAnyDist = d;
                bestAny = p;
            }
        }
        return bestSameVariant != null ? bestSameVariant : bestAny;
    }

    private static boolean tryWarpToOtherPainting(ServerLevel sl, ServerPlayer sp, IFlat2dCapability cap, Painting src) {
        long cdUntil = sp.getPersistentData().getLong(TAG_PAINTING_WARP_CD);
        if (cdUntil > sl.getGameTime()) {
            return false;
        }
        Painting dest = findBestWarpDestination(sl, src);
        if (dest == null) {
            return false;
        }

        clearDiveState(sp);
        clearPaintingCamoInvis(sp);
        Direction face = dest.getDirection();
        double tx = dest.getX() + face.getStepX() * 0.35;
        double ty = Math.floor(dest.getY() - 0.5);
        double tz = dest.getZ() + face.getStepZ() * 0.35;
        BlockPos behindPos = BlockPos.containing(tx, ty + 0.4, tz).relative(face.getOpposite());

        sl.sendParticles(ParticleTypes.PORTAL, src.getX(), src.getY(), src.getZ(), 14, 0.3, 0.4, 0.3, 0.08);
        if (Flat2dSurfaceMatrix.isAttachableSurface(sl, behindPos) && hasClearClingSpace(sl, behindPos, face)) {
            cap.setSurfaceMode(SurfaceMode.SURFACE_CLING);
            cap.setAttachedBlockPos(behindPos);
            cap.setAttachedFace(face);
            setManagedNoGravity(sp, true);
        } else {
            cap.setSurfaceMode(SurfaceMode.STANDING_PAPER);
            setManagedNoGravity(sp, false);
        }
        sp.getPersistentData().putLong(TAG_PAINTING_WARP_CD, sl.getGameTime() + 30L);
        if (sp.connection != null && !(sp instanceof net.neoforged.neoforge.common.util.FakePlayer)) {
            sp.teleportTo(sl, tx, ty, tz, face.toYRot(), sp.getXRot());
        } else {
            sp.setPos(tx, ty, tz);
        }
        sp.refreshDimensions();
        Flat2dCapabilityEvents.syncToClient(sp);
        sl.playSound(null, sp.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.7f, 1.35f);
        sl.playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.8f, 1.45f);
        sl.sendParticles(ParticleTypes.PORTAL, tx, ty + 0.5, tz, 18, 0.3, 0.4, 0.3, 0.1);
        if (com.abovethememe.core.conceptknife.ConceptSight.canSee(sp)) {
            sp.displayClientMessage(Component.literal("✦ [画框穿梭] 已从画中跃迁至另一幅画作！")
                    .withStyle(net.minecraft.ChatFormatting.AQUA), true);
        }
        return true;
    }

    @SubscribeEvent
    public static void onPaintingWarpInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getTarget() instanceof Painting painting)) {
            return;
        }
        Player player = event.getEntity();
        if (player == null || player.isSpectator() || shouldYieldPaintingClick(player, event.getItemStack())) {
            return;
        }
        IFlat2dCapability cap = Flat2dCapabilityProvider.get(player).orElse(null);
        if (cap == null || !cap.is2d()) {
            return;
        }
        if (player instanceof ServerPlayer sp && sp.level() instanceof ServerLevel sl) {
            if (tryWarpToOtherPainting(sl, sp, cap, painting)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
            }
        } else if (findBestWarpDestination(player.level(), painting) != null) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    private static boolean isTrappable2dMob(LivingEntity living, Player actor) {
        if (living == null || !living.isAlive() || living.isInvulnerable()
                || living instanceof Player
                || living instanceof com.abovethememe.entity.ImpostorEntity
                || living.getMaxHealth() >= 200.0f
                || living.getEncodeId() == null) {
            return false;
        }
        if (living instanceof OwnableEntity own
                && own.getOwnerUUID() != null && !own.getOwnerUUID().equals(actor.getUUID())) {
            return false;
        }
        return Flat2dCapabilityProvider.get(living).map(IFlat2dCapability::is2d).orElse(false);
    }

    private static boolean isOnPaintingFrontWithLos(ServerLevel sl, Painting painting, LivingEntity mob) {
        Direction face = painting.getDirection();
        Vec3 frontOrigin = painting.position().add(face.getStepX() * 0.25, 0.0, face.getStepZ() * 0.25);
        Vec3 toMob = mob.position().add(0.0, mob.getBbHeight() * 0.5, 0.0).subtract(painting.position());
        double sideDot = toMob.x * face.getStepX() + toMob.z * face.getStepZ();
        if (sideDot < -0.15) {
            return false;
        }
        HitResult hit = sl.clip(new ClipContext(
                frontOrigin, mob.getEyePosition(),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, painting));
        return hit.getType() == HitResult.Type.MISS;
    }

    @SubscribeEvent
    public static void onAttackPaintingTrap2dMob(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player != null && !player.level().isClientSide) {
            clearPaintingCamoInvis(player);
        }
        if (!(event.getTarget() instanceof Painting painting)) {
            return;
        }
        if (player == null || player.isSpectator() || !player.mayBuild() || painting.isInvulnerable()
                || player.level().isClientSide || !(player.level() instanceof ServerLevel sl)) {
            return;
        }
        var mobs = sl.getEntitiesOfClass(LivingEntity.class, painting.getBoundingBox().inflate(2.8),
                m -> isTrappable2dMob(m, player) && isOnPaintingFrontWithLos(sl, painting, m));
        if (mobs.isEmpty()) {
            return;
        }
        LivingEntity bestMob = mobs.get(0);
        double bestDist = bestMob.distanceToSqr(painting);
        for (int i = 1; i < mobs.size(); i++) {
            double d = mobs.get(i).distanceToSqr(painting);
            if (d < bestDist) {
                bestDist = d;
                bestMob = mobs.get(i);
            }
        }
        bestMob.ejectPassengers();
        bestMob.stopRiding();
        if (bestMob instanceof Mob mobLeashed && mobLeashed.isLeashed()) {
            mobLeashed.dropLeash(true, true);
        }
        CompoundTag mobData = new CompoundTag();
        if (!bestMob.save(mobData)) {
            return;
        }
        String mobName = bestMob.getDisplayName().getString();
        ItemStack trappedPainting = new ItemStack(Items.PAINTING);
        CompoundTag itemTag = StackData.getOrCreateTag(trappedPainting);
        itemTag.put(TAG_TRAPPED_2D_MOB, mobData);
        itemTag.putString(TAG_TRAPPED_2D_NAME, mobName);
        StackData.setHoverName(trappedPainting, Component.literal("画中之物 [" + mobName + "]")
                .withStyle(net.minecraft.ChatFormatting.GOLD));

        event.setCanceled(true);
        bestMob.discard();
        sl.playSound(null, painting.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 0.85f);
        sl.sendParticles(ParticleTypes.CLOUD, painting.getX(), painting.getY(), painting.getZ(),
                12, 0.35, 0.35, 0.35, 0.05);
        painting.discard();
        if (!player.getInventory().add(trappedPainting)) {
            player.drop(trappedPainting, false);
        }
        if (com.abovethememe.core.conceptknife.ConceptSight.canSee(player)) {
            player.displayClientMessage(Component.literal("✦ 已将二维生物【" + mobName + "】封入画框！右键方块即可放出。")
                    .withStyle(net.minecraft.ChatFormatting.GOLD), true);
        }
    }

    @SubscribeEvent
    public static void onRightClickBlockPainting(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Player player = event.getEntity();
        if (player == null || player.isSpectator()) {
            return;
        }
        ItemStack held = event.getItemStack();
        if (held.is(Items.PAINTING) && StackData.hasTag(held) && StackData.getTag(held).contains(TAG_TRAPPED_2D_MOB)) {
            if (!player.mayBuild()) {
                return;
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (player.level() instanceof ServerLevel sl) {
                CompoundTag mobData = StackData.getTag(held).getCompound(TAG_TRAPPED_2D_MOB).copy();
                mobData.remove("UUID");
                String mobName = StackData.getTag(held).getString(TAG_TRAPPED_2D_NAME);
                Direction face = event.getFace() != null ? event.getFace() : Direction.UP;
                BlockPos placePos = event.getPos().relative(face);
                if (!sl.isLoaded(placePos)) {
                    return;
                }
                Entity spawned = EntityType.loadEntityRecursive(mobData, sl, entity -> {
                    double ry = face == Direction.DOWN
                            ? (placePos.getY() + 1.0 - Math.max(0.5, entity.getBbHeight()))
                            : (placePos.getY() + 0.05);
                    entity.moveTo(placePos.getX() + 0.5, ry, placePos.getZ() + 0.5, entity.getYRot(), entity.getXRot());
                    return entity;
                });
                if (spawned instanceof LivingEntity released) {
                    if (!sl.noCollision(released)) {
                        if (com.abovethememe.core.conceptknife.ConceptSight.canSee(player)) {
                            player.displayClientMessage(Component.literal("✦ 释放位置空间不足，【" + mobName + "】无法展开。")
                                    .withStyle(net.minecraft.ChatFormatting.YELLOW), true);
                        }
                        return;
                    }
                    if (sl.addFreshEntity(released)) {
                        clearManagedNoGravity(released);
                        Flat2dCapabilityProvider.get(released).ifPresent(rc -> {
                            rc.set2d(true);
                            rc.setSurfaceMode(SurfaceMode.STANDING_PAPER);
                            released.refreshDimensions();
                            Flat2dCapabilityEvents.syncToClient(released);
                        });
                        sl.playSound(null, released.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 1.3f);
                        sl.sendParticles(ParticleTypes.CLOUD, released.getX(), released.getY() + 0.4, released.getZ(),
                                12, 0.25, 0.35, 0.25, 0.05);
                        if (!player.getAbilities().instabuild) {
                            if (held.getCount() > 1) {
                                held.shrink(1);
                                ItemStack plain = new ItemStack(Items.PAINTING);
                                if (!player.getInventory().add(plain)) {
                                    player.drop(plain, false);
                                }
                            } else {
                                StackData.removeTagKey(held, TAG_TRAPPED_2D_MOB);
                                StackData.removeTagKey(held, TAG_TRAPPED_2D_NAME);
                                if (StackData.hasCustomHoverName(held) && held.getHoverName().getString().startsWith("画中之物 [")) {
                                    StackData.resetHoverName(held);
                                }
                                if (StackData.hasTag(held) && StackData.getTag(held).isEmpty()) {
                                    StackData.setTag(held, null);
                                }
                            }
                        }
                        if (com.abovethememe.core.conceptknife.ConceptSight.canSee(player)) {
                            player.displayClientMessage(Component.literal("✦ 已将【" + mobName + "】从画中放出。")
                                    .withStyle(net.minecraft.ChatFormatting.AQUA), true);
                        }
                    }
                }
            }
            return;
        }

        if (player.isShiftKeyDown() || event.getFace() == null || shouldYieldPaintingClick(player, held)) {
            return;
        }
        IFlat2dCapability cap = Flat2dCapabilityProvider.get(player).orElse(null);
        if (cap == null || !cap.is2d()) {
            return;
        }
        BlockPos frontOfFace = event.getPos().relative(event.getFace());
        AABB box = new AABB(frontOfFace);
        var nearPaintings = player.level().getEntitiesOfClass(Painting.class, box,
                p -> p.isAlive() && p.getDirection() == event.getFace());
        if (nearPaintings.isEmpty()) {
            return;
        }
        Painting srcPainting = nearPaintings.get(0);
        if (player instanceof ServerPlayer sp && sp.level() instanceof ServerLevel sl) {
            if (tryWarpToOtherPainting(sl, sp, cap, srcPainting)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
            }
        } else if (findBestWarpDestination(player.level(), srcPainting) != null) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }
}

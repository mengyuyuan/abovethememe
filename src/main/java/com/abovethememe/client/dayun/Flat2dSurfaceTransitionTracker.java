package com.abovethememe.client.dayun;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.flat2d.IFlat2dCapability;
import com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Endermite;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Quaternionf;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Smooth quaternion SLERP & offset blending across Floor <-> Wall <-> Ceiling <-> Airborne
 * 90-degree corners in MEME-006 2D paper mode.
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class Flat2dSurfaceTransitionTracker {

    private static final float TRANSITION_MS = 200.0f;

    public enum MobPaperStyle {
        PLAYER_FULL_2D,
        HUMANOID_STANDEE,
        QUADRUPED_PROFILE,
        WINGED_GLIDER
    }

    private record StateKey(SurfaceMode mode, Direction face, boolean onGround) {
    }

    private record PoseTarget(Quaternionf q, float tx, float ty, float tz, float centerY, float localZ,
                              float sx, float sy, float sz) {
    }

    private static final class TransitionState {
        StateKey lastKey;
        PoseTarget fromPose;
        PoseTarget lastBlendedPose;
        long startNanos;
    }

    private static final Map<Integer, TransitionState> STATES = new ConcurrentHashMap<>();

    private Flat2dSurfaceTransitionTracker() {
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        STATES.clear();
    }

    @SubscribeEvent
    public static void onClientClone(ClientPlayerNetworkEvent.Clone event) {
        STATES.clear();
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide) {
            STATES.remove(event.getEntity().getId());
        }
    }

    public static void removeEntity(int entityId) {
        STATES.remove(entityId);
    }

    public static MobPaperStyle classifyPaperStyle(LivingEntity living) {
        if (living instanceof Player) {
            return MobPaperStyle.PLAYER_FULL_2D;
        }
        EntityDimensions base = living.getType().getDimensions();
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(living.getType());
        boolean dragonInAir = key != null && key.getPath().contains("dragon") && !living.onGround();
        if (living instanceof Phantom
                || living instanceof Bat
                || living instanceof Bee
                || living instanceof EnderDragon
                || (living instanceof Parrot && !living.onGround())
                || dragonInAir
                || ((living instanceof FlyingMob || living instanceof AmbientCreature) && base.width >= base.height * 1.15f)) {
            return MobPaperStyle.WINGED_GLIDER;
        }
        if (living instanceof Animal
                || living instanceof WaterAnimal
                || living instanceof AbstractFish
                || living instanceof Spider
                || living instanceof Silverfish
                || living instanceof Endermite
                || living instanceof Ravager
                || living instanceof Hoglin
                || living instanceof Guardian
                || (!(living instanceof FlyingMob) && !(living instanceof AmbientCreature)
                && !(living instanceof Slime) && base.width >= base.height * 0.92f)) {
            return MobPaperStyle.QUADRUPED_PROFILE;
        }
        return MobPaperStyle.HUMANOID_STANDEE;
    }

    public static void applySmooth2dTransform(LivingEntity living, IFlat2dCapability flatCap,
                                                PoseStack poseStack, float partialTick) {
        applySmooth2dTransform(living, flatCap, poseStack, partialTick, false);
    }

    public static void applySmooth2dTransform(LivingEntity living, IFlat2dCapability flatCap,
                                                PoseStack poseStack, float partialTick, boolean worldSpace) {
        if (living == null || flatCap == null || !flatCap.is2d()) {
            return;
        }
        if (!worldSpace && SurfaceMesh.capture(living,poseStack)) return;
        MobPaperStyle style = classifyPaperStyle(living);
        if (com.abovethememe.client.gui.TraitSeverScreen.isRenderingEntityPreview()) {
            switch (style) {
                case QUADRUPED_PROFILE -> poseStack.scale(0.06f, 1.0f, 1.0f);
                case WINGED_GLIDER -> poseStack.scale(1.0f, 0.06f, 1.0f);
                default -> poseStack.scale(1.0f, 1.0f, 0.06f);
            }
            return;
        }
        if (worldSpace && style != MobPaperStyle.PLAYER_FULL_2D) {
            applyWorldSpaceMob2dTransform(living, flatCap, style, poseStack, partialTick);
            return;
        }
        if (STATES.size() > 256) {
            STATES.clear();
        }

        StateKey curKey = new StateKey(flatCap.getSurfaceMode(), flatCap.getAttachedFace(), living.onGround());
        PoseTarget liveTarget = (style == MobPaperStyle.PLAYER_FULL_2D)
                ? computePlayerTargetPose(living, flatCap, partialTick)
                : computeMobTargetPose(living, flatCap, style, partialTick);
        // A seek or reverse must not restart a live transition on an old image.
        if (com.abovethememe.photo.Viewer.paperPose(living)!=null) {
            applyPose(poseStack,liveTarget);
            return;
        }
        long now = System.nanoTime();

        TransitionState st = STATES.get(living.getId());
        PoseTarget blended;
        if (st == null) {
            st = new TransitionState();
            st.lastKey = curKey;
            st.fromPose = liveTarget;
            st.lastBlendedPose = liveTarget;
            st.startNanos = now - 1_000_000_000L;
            STATES.put(living.getId(), st);
            blended = liveTarget;
        } else {
            if (!curKey.equals(st.lastKey)) {
                st.fromPose = st.lastBlendedPose != null ? st.lastBlendedPose : liveTarget;
                st.lastKey = curKey;
                st.startNanos = now;
            }
            float elapsedMs = (now - st.startNanos) / 1_000_000.0f;
            float t = Mth.clamp(elapsedMs / TRANSITION_MS, 0.0f, 1.0f);
            float smooth = t * t * (3.0f - 2.0f * t);
            blended = (t >= 1.0f) ? liveTarget : blendPoses(st.fromPose, liveTarget, smooth);
            st.lastBlendedPose = blended;
        }

        applyPose(poseStack,blended);
    }

    private static void applyPose(PoseStack poseStack,PoseTarget blended) {
        poseStack.translate(blended.tx(), blended.ty(), blended.tz());
        poseStack.mulPose(blended.q());
        poseStack.translate(0.0f, blended.centerY(), blended.localZ());
        poseStack.scale(blended.sx(), blended.sy(), blended.sz());
    }

    private static PoseTarget blendPoses(PoseTarget a, PoseTarget b, float s) {
        Quaternionf q = new Quaternionf(a.q()).slerp(b.q(), s);
        float tx = Mth.lerp(s, a.tx(), b.tx());
        float ty = Mth.lerp(s, a.ty(), b.ty());
        float tz = Mth.lerp(s, a.tz(), b.tz());
        float cy = Mth.lerp(s, a.centerY(), b.centerY());
        float lz = Mth.lerp(s, a.localZ(), b.localZ());
        float sx = Mth.lerp(s, a.sx(), b.sx());
        float sy = Mth.lerp(s, a.sy(), b.sy());
        float sz = Mth.lerp(s, a.sz(), b.sz());
        return new PoseTarget(q, tx, ty, tz, cy, lz, sx, sy, sz);
    }

    private static PoseTarget computePlayerTargetPose(LivingEntity living, IFlat2dCapability flatCap, float partialTick) {
        SurfaceMode mode = flatCap.getSurfaceMode();
        boolean free = mode == SurfaceMode.STANDING_PAPER;
        boolean overhead = Flat2dView.rendering() && living == net.minecraft.client.Minecraft.getInstance().player;
        if (free && !living.onGround() && !overhead) {
            float t = living.tickCount + partialTick;
            float roll = Mth.sin(t * .24f) * 24;
            float pitch = 74 + Mth.cos(t * .19f) * 12;
            Quaternionf q = Axis.ZP.rotationDegrees(roll).mul(Axis.XP.rotationDegrees(-pitch));
            return new PoseTarget(q, 0, -.60f, 0, .90f, 0, 1, 1, .01f);
        }

        Direction face = free ? Direction.UP : flatCap.getAttachedFace();
        float bodyRot = Mth.rotLerp(partialTick, living.yBodyRotO, living.yBodyRot);
        if (face.getAxis() == Direction.Axis.Y) {
            // Cancel vanilla's delayed body turn. The head always points along screen-up in F6.
            float heading = overhead ? Flat2dView.heading() : living.getViewYRot(partialTick);
            Quaternionf q = Axis.YP.rotationDegrees(180 + heading - bodyRot)
                    .mul(Axis.XP.rotationDegrees(-90 * face.getStepY()));
            return new PoseTarget(q, 0, face == Direction.UP ? -.04f : -.32f, 0, 1, 0, 1, 1, .01f);
        }
        float wallFacingYaw = switch (face) {
            case SOUTH -> 0.0f;
            case WEST -> 90.0f;
            case NORTH -> 180.0f;
            case EAST -> -90.0f;
            default -> 0.0f;
        };
        Quaternionf q = Axis.YP.rotationDegrees(wallFacingYaw - bodyRot);
        float splatTy = (mode == SurfaceMode.WALL_SPLAT)
                ? Math.max(0, 24 - flatCap.getSplatTicks()) * 0.008f
                : 0.0f;
        return new PoseTarget(q, 0, splatTy, 0, 0, .125f, 1, 1, .01f);
    }

    private static PoseTarget computeMobTargetPose(LivingEntity living, IFlat2dCapability flatCap,
                                                   MobPaperStyle style, float partialTick) {
        SurfaceMode mode = flatCap.getSurfaceMode();
        EntityDimensions base = living.getType().getDimensions();
        float cy = Mth.clamp(base.height * 0.5f, 0.25f, 2.8f);
        Direction face = flatCap.getAttachedFace();

        if ((mode == SurfaceMode.WALL_SPLAT || mode == SurfaceMode.SURFACE_CLING) && face == Direction.UP) {
            return new PoseTarget(new Quaternionf(), 0.0f, -0.025f, 0.0f, 0.0f, 0.0f, 1.22f, 0.03f, 1.22f);
        }

        if ((mode == SurfaceMode.WALL_SPLAT || mode == SurfaceMode.SURFACE_CLING) && face.getAxis().isHorizontal()) {
            float bodyRot = Mth.rotLerp(partialTick, living.yBodyRotO, living.yBodyRot);
            float wallFacingYaw = switch (face) {
                case SOUTH -> 0.0f;
                case WEST -> 90.0f;
                case NORTH -> 180.0f;
                case EAST -> -90.0f;
                default -> 0.0f;
            };
            float splatTy = (mode == SurfaceMode.WALL_SPLAT)
                    ? Math.max(0, 32 - flatCap.getSplatTicks()) * 0.006f
                    : 0.0f;
            if (style == MobPaperStyle.QUADRUPED_PROFILE) {
                Quaternionf q = Axis.YP.rotationDegrees(wallFacingYaw + 90.0f - bodyRot);
                return new PoseTarget(q, 0.0f, splatTy, 0.0f, 0.0f, 0.0f, 0.03f, 1.0f, 1.0f);
            }
            Quaternionf q = Axis.YP.rotationDegrees(wallFacingYaw - bodyRot);
            return new PoseTarget(q, 0.0f, splatTy, 0.0f, 0.0f, 0.08f, 1.0f, 1.0f, 0.03f);
        }

        if (mode == SurfaceMode.SURFACE_CLING && face == Direction.DOWN) {
            boolean sideProfile = style == MobPaperStyle.QUADRUPED_PROFILE;
            return new PoseTarget(Axis.XP.rotationDegrees(90.0f), 0.0f, -cy * 0.35f, 0.0f, cy, 0.0f,
                    sideProfile ? 0.03f : 1.0f, 1.0f, sideProfile ? 1.0f : 0.03f);
        }

        if (!living.onGround()) {
            float t = living.tickCount + partialTick;
            boolean nativeFlyerOrSwimmer = style == MobPaperStyle.WINGED_GLIDER
                    || living instanceof FlyingMob
                    || living instanceof WaterAnimal
                    || living instanceof AbstractFish
                    || living.isInWater()
                    || living.isNoGravity();
            if (nativeFlyerOrSwimmer) {
                float roll = Mth.sin(t * 0.28f) * 9.0f;
                if (style == MobPaperStyle.WINGED_GLIDER) {
                    return new PoseTarget(Axis.ZP.rotationDegrees(roll), 0.0f, -cy, 0.0f, cy, 0.0f, 1.08f, 0.035f, 1.08f);
                }
                boolean sideProfile = style == MobPaperStyle.QUADRUPED_PROFILE;
                return new PoseTarget(Axis.ZP.rotationDegrees(roll), 0.0f, -cy, 0.0f, cy, 0.0f,
                        sideProfile ? 0.035f : 1.0f, 1.0f, sideProfile ? 1.0f : 0.035f);
            }
            float swayRoll = Mth.sin((living.tickCount + partialTick + living.getId()) * 0.22f) * 22.0f;
            float swayPitch = 52.0f + Mth.cos((living.tickCount + partialTick) * 0.17f) * 14.0f;
            Quaternionf q = Axis.ZP.rotationDegrees(swayRoll).mul(Axis.XP.rotationDegrees(-swayPitch));
            boolean sideProfile = style == MobPaperStyle.QUADRUPED_PROFILE;
            return new PoseTarget(q, 0.0f, -cy * 0.35f, 0.0f, cy, 0.0f,
                    sideProfile ? 0.035f : 1.0f, 1.0f, sideProfile ? 1.0f : 0.035f);
        }

        float walkPos = living.walkAnimation.position(partialTick);
        float walkSpd = living.walkAnimation.speed(partialTick);
        float waddleDeg = Mth.sin(walkPos * 0.9f) * Math.min(1.0f, walkSpd) * 7.5f;
        if (style == MobPaperStyle.QUADRUPED_PROFILE || style == MobPaperStyle.WINGED_GLIDER) {
            return new PoseTarget(Axis.XP.rotationDegrees(waddleDeg), 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                    style == MobPaperStyle.WINGED_GLIDER ? 0.035f : 0.03f, 1.0f, 1.0f);
        }
        return new PoseTarget(Axis.ZP.rotationDegrees(waddleDeg), 0.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                1.0f, 1.0f, 0.03f);
    }

    private static void applyWorldSpaceMob2dTransform(LivingEntity living, IFlat2dCapability flatCap,
                                                       MobPaperStyle style, PoseStack poseStack, float partialTick) {
        SurfaceMode mode = flatCap.getSurfaceMode();
        Direction face = flatCap.getAttachedFace();

        if ((mode == SurfaceMode.WALL_SPLAT || mode == SurfaceMode.SURFACE_CLING) && face == Direction.UP) {
            poseStack.translate(0.0f, 0.03f, 0.0f);
            poseStack.scale(1.22f, 0.03f, 1.22f);
            return;
        }
        if ((mode == SurfaceMode.WALL_SPLAT || mode == SurfaceMode.SURFACE_CLING) && face.getAxis().isHorizontal()) {
            float slide = (mode == SurfaceMode.WALL_SPLAT)
                    ? -Math.max(0, 32 - flatCap.getSplatTicks()) * 0.006f
                    : 0.0f;
            poseStack.translate(0.0f, slide, 0.0f);
            if (face.getAxis() == Direction.Axis.Z) {
                poseStack.scale(1.0f, 1.0f, 0.035f);
            } else {
                poseStack.scale(0.035f, 1.0f, 1.0f);
            }
            return;
        }

        EntityDimensions base = living.getType().getDimensions();
        float bodyRot = Mth.rotLerp(partialTick, living.yBodyRotO, living.yBodyRot);
        float rotDeg = 180.0f - bodyRot;
        float cy = Mth.clamp(base.height * 0.5f, 0.25f, 2.8f);

        poseStack.mulPose(Axis.YP.rotationDegrees(rotDeg));
        if (style == MobPaperStyle.WINGED_GLIDER && !living.onGround()) {
            float roll = Mth.sin((living.tickCount + partialTick) * 0.28f) * 9.0f;
            poseStack.translate(0.0f, cy, 0.0f);
            poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
            poseStack.translate(0.0f, -cy, 0.0f);
            poseStack.scale(1.08f, 0.035f, 1.08f);
        } else if (!living.onGround() && !(living instanceof FlyingMob) && !(living instanceof WaterAnimal)) {
            float swayRoll = Mth.sin((living.tickCount + partialTick + living.getId()) * 0.22f) * 20.0f;
            float swayPitch = 45.0f + Mth.cos((living.tickCount + partialTick) * 0.17f) * 12.0f;
            poseStack.translate(0.0f, cy, 0.0f);
            poseStack.mulPose(Axis.ZP.rotationDegrees(swayRoll));
            poseStack.mulPose(Axis.XP.rotationDegrees(swayPitch));
            poseStack.translate(0.0f, -cy, 0.0f);
            if (style == MobPaperStyle.QUADRUPED_PROFILE) {
                poseStack.scale(0.035f, 1.0f, 1.0f);
            } else {
                poseStack.scale(1.0f, 1.0f, 0.035f);
            }
        } else {
            float walkPos = living.walkAnimation.position(partialTick);
            float walkSpd = living.walkAnimation.speed(partialTick);
            float waddleDeg = Mth.sin(walkPos * 0.9f) * Math.min(1.0f, walkSpd) * 7.0f;
            if (style == MobPaperStyle.QUADRUPED_PROFILE || style == MobPaperStyle.WINGED_GLIDER) {
                poseStack.mulPose(Axis.XP.rotationDegrees(waddleDeg));
                poseStack.scale(0.035f, 1.0f, 1.0f);
            } else {
                poseStack.mulPose(Axis.ZP.rotationDegrees(waddleDeg));
                poseStack.scale(1.0f, 1.0f, 0.035f);
            }
        }
        poseStack.mulPose(Axis.YP.rotationDegrees(-rotDeg));
    }
}

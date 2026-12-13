package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

import static com.abovethememe.core.conceptknife.LivingLiquefactionHandler.*;
import static com.abovethememe.core.conceptknife.TraitReactions.*;

final class LiquidReactions {
    private LiquidReactions() {}
    static final float EDGE = .90f;
    private static final int MELT_TICKS = 80;
    private static final int STAIN_TICKS = 300;

    static boolean ice(ISeveredCapability cap) {
        if (cap == null || cap.getLiquidSolidifyTicks() == 0) return false;
        int form = getLiquidForm(cap);
        return form == LIQUID_WATER || form == LIQUID_MODDED;
    }

    /** Return true only while the aqueous phase has taken ownership of the normal fluid tick. */
    static boolean tick(ServerLevel level, LivingEntity entity, ISeveredCapability cap, int form) {
        int flags = material(entity, cap, form);
        if (cap.getTimeFreezeTicks() > 0 || WorldConceptHandler.isInsideActiveTimeStop(level,entity)) return true;
        if (SteamPhase.tick(level,entity,cap,flags)) return true;
        int phase = entity.tickCount + entity.getId();
        if ((flags & AQUEOUS) != 0) {
            int old = cap.getLiquidSolidifyTicks();
            var pos = entity.blockPosition();
            var under = level.getBlockState(pos.below());
            if (under.is(BlockTags.ICE) || under.is(Blocks.POWDER_SNOW)
                    || level.getBlockState(pos).is(Blocks.POWDER_SNOW)) flags |= COLD;
            if (level.dimensionType().ultraWarm() || under.is(Blocks.MAGMA_BLOCK)
                    || level.getBrightness(LightLayer.BLOCK, pos) >= 12) flags |= HEAT;
            if (old > 0 || Response.CRYSTALLISE.accepts(flags)) {
                if (old == 0 && (!isActivelyLiquefied(entity) || !roomForCrystal(level, entity))) return false;
                int next = Response.CRYSTALLISE.accepts(flags) ? MELT_TICKS
                        : Math.max(0, old - ((flags & HEAT) != 0 ? 8 : 1));
                cap.setLiquidSolidifyTicks(next);
                if (old == 0 || next == 0) {
                    entity.refreshDimensions();
                    sync(entity, cap);
                    level.playSound(null, pos, next > 0 ? SoundEvents.GLASS_PLACE : SoundEvents.GLASS_BREAK,
                            SoundSource.NEUTRAL, .85f, next > 0 ? .75f : 1.25f);
                    level.sendParticles(next > 0 ? ParticleTypes.SNOWFLAKE : ParticleTypes.SPLASH,
                            entity.getX(), entity.getY() + .35, entity.getZ(), 26, .32, .25, .32, .05);
                }
                if (next > 0) {
                    if (entity instanceof Mob mob) mob.getNavigation().stop();
                    var v = entity.getDeltaMovement();
                    entity.setDeltaMovement(v.x * .8, Math.min(0, v.y), v.z * .8);
                    if (phase % 8 == 0) level.sendParticles(next < MELT_TICKS
                                    ? ParticleTypes.DRIPPING_WATER : ParticleTypes.SNOWFLAKE,
                            entity.getX(), entity.getY() + .4, entity.getZ(), 2, .3, .33, .3, 0);
                }
                return true;
            }
        }
        if (phase % 4 == 0 && Response.DISPERSE.accepts(flags) && isActivelyLiquefied(entity)
                && cap.getStainTicks() == 0) disperse(level, entity, cap);
        return false;
    }

    private static boolean roomForCrystal(ServerLevel level, LivingEntity entity) {
        return level.noCollision(entity, AABB.ofSize(entity.position().add(0, EDGE / 2, 0), EDGE, EDGE, EDGE));
    }

    /** Both inputs are sampled before either is written, so two touching puddles reach equilibrium once. */
    private static void disperse(ServerLevel level, LivingEntity entity, ISeveredCapability source) {
        int contacts = 0;
        for (var other : level.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(.2),
                e -> e != entity && e.isAlive() && !e.isSpectator())) {
            if (!FluidBody.canTouch(entity, other)) continue;
            if (++contacts > 16) break;
            var target = SeveredCapabilityProvider.get(other).orElse(null);
            if (target == null) continue;
            int a = source.getPigment(), b = target.getPigment();
            boolean permanent = b >= 0 && target.getStainTicks() == 0;
            if (permanent && (!isActivelyLiquefied(other) || !FluidBody.canTouch(other, entity))) continue;
            if (a == b) continue;
            int color = mix(a, b);
            if (permanent) tint(entity, source, color, 0);
            if (color != b) tint(other, target, color, permanent ? 0 : STAIN_TICKS);
        }
    }

    static int mix(int a, int b) {
        if (a < 0 || b < 0) return Math.max(a, b);
        return (a & b) + (((a ^ b) & 0xFEFEFE) >> 1);
    }

    static void tint(LivingEntity entity, ISeveredCapability cap, int rgb, int ticks) {
        cap.setPigment(rgb, ticks);
        sync(entity, cap);
        if (entity.level() instanceof ServerLevel level) {
            Vector3f color = new Vector3f((rgb >> 16) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f);
            level.sendParticles(new DustParticleOptions(color, .85f), entity.getX(),
                    entity.getY() + entity.getBbHeight() * .5, entity.getZ(), 18, .23, .25, .23, .045);
        }
    }

    static void impact(ServerLevel level, LivingEntity body, int form, float distance) {
        if (distance < 1.5f) return;
        var cap = SeveredCapabilityProvider.get(body).orElse(null);
        if (cap == null || !Response.SLAM.accepts(material(body, cap, form))) return;
        PlayerUniversalTraitHandler.releaseImpact(level, body, distance, true);
        // A ring expands from the contact patch, independently of the source's damage event.
        for (int i = 0; i < 32; i++) {
            double a = i * Math.PI / 16;
            level.sendParticles(form == LIQUID_LAVA ? ParticleTypes.FLAME : ParticleTypes.SPLASH,
                    body.getX() + .45 * Math.cos(a), body.getY() + .12, body.getZ() + .45 * Math.sin(a),
                    0, Math.cos(a), .25, Math.sin(a), .48);
        }
    }
}

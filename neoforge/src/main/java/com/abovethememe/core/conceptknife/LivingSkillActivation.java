package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/** Server-side activation for acquired skills. Nothing from equipment is copied into the living capability. */
final class LivingSkillActivation {
    static final String COOLDOWN = "abovethememe:mob_skill_cd";
    private static final String INDEX = "abovethememe:mob_skill_idx";
    private static final String FUSE = "abovethememe:mob_creeper_fuse";
    private static final EquipmentSlot[] SLOTS = EquipmentSlot.values();

    private LivingSkillActivation() {}

    @Nullable
    static UUID ownerOf(LivingEntity host) {
        CompoundTag data = host.getPersistentData();
        if (data.hasUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER)) {
            return data.getUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER);
        }
        return host instanceof OwnableEntity ownable ? ownable.getOwnerUUID() : null;
    }

    static UUID ownerOrSelf(LivingEntity host) {
        UUID linked = ownerOf(host);
        return linked != null ? linked : host.getUUID();
    }

    /** Detached block proxies have no player entity. Resolve their owner only when checking permissions. */
    static boolean protectedByOwner(LivingEntity host, LivingEntity target, UUID ownerId) {
        if (ownerId.equals(target.getUUID()) || ownerId.equals(ownerOf(target))) return true;
        if (!(host.level() instanceof ServerLevel level)) return false;
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(ownerId);
        if (target instanceof Player player && (owner == null || !level.getServer().isPvpAllowed()
                || !owner.canHarmPlayer(player) || player.isSpectator() || player.isCreative())) {
            return true;
        }
        return owner != null && owner.isAlliedTo(target);
    }

    static boolean validTarget(ServerLevel level, LivingEntity caster, @Nullable LivingEntity target) {
        if (target == null || caster == target || target.level() != level || !target.isAlive()
                || target.isSpectator() || target instanceof Player p && p.isCreative()
                || NativeMobMechanicEngine.isAlliedTo(target, caster)) return false;
        if (caster instanceof ServerPlayer player) {
            return ConceptKnifeDispatcher.canPlayerConceptAttack(player, target);
        }
        return target == caster.getLastHurtByMob()
                || !NativeMobMechanicEngine.hasFactionAffinity(target, NativeMobMechanicEngine.detectFactionKey(caster));
    }

    @Nullable
    private static LivingEntity resolveTarget(ServerLevel level, LivingEntity caster) {
        LivingEntity current = caster instanceof Mob mob ? mob.getTarget() : null;
        if (validTarget(level, caster, current) && caster.distanceToSqr(current) <= 576.0) return current;
        LivingEntity last = caster.getLastHurtByMob();
        if (last != null && caster.tickCount - caster.getLastHurtByMobTimestamp() <= 200
                && caster.distanceToSqr(last) <= 324.0 && validTarget(level, caster, last)) return last;

        // Hostile mobs retain their normal aggro. Passive hosts and stands defend against visible enemies.
        if (caster instanceof Enemy && ownerOf(caster) == null) return null;
        double nearest = 256.0;
        LivingEntity best = null;
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class,
                caster.getBoundingBox().inflate(16), e -> e instanceof Enemy)) {
            double distance = caster.distanceToSqr(candidate);
            if (distance <= nearest && validTarget(level, caster, candidate) && caster.hasLineOfSight(candidate)) {
                best = candidate;
                nearest = distance;
            }
        }
        return best;
    }

    private static boolean hasGraft(LivingEntity host) {
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = host.getItemBySlot(slot);
            if (!stack.isEmpty() && StackData.hasTag(stack) && StackData.getTag(stack).contains(ConceptItemGrafting.TAG_GRAFTED_TRAITS)) {
                return true;
            }
        }
        return false;
    }

    static void tick(ServerLevel level, LivingEntity caster) {
        if (caster instanceof Player || !caster.isAlive() || caster.isSpectator()) return;
        CompoundTag data = caster.getPersistentData();
        int fuse = data.getInt(FUSE);
        // Avoid capability, gear and world scans on idle ticks. An active fuse alone needs tick precision.
        if (fuse <= 0 && (caster.tickCount + caster.getId()) % 10 != 0) return;
        if (data.getLong(COOLDOWN) > level.getGameTime()) {
            if (fuse > 0) data.remove(FUSE);
            return;
        }
        var cap = SeveredCapabilityProvider.get(caster).orElse(null);
        if ((cap == null || cap.getBorrowedActiveSkills().isEmpty()) && !hasGraft(caster)) {
            if (fuse > 0) data.remove(FUSE);
            return;
        }
        if ((cap != null && cap.getTimeFreezeTicks() > 0) || WorldConceptHandler.isInsideActiveTimeStop(level, caster)) return;
        List<String> skills = NativeMobMechanicEngine.collectAllAvailableActiveSkills(caster);
        String blast = null;
        for (int i = skills.size() - 1; i >= 0; --i) {
            String skill = skills.get(i);
            if (!NativeMobMechanicEngine.canCastSkillFromHost(skill) || !SkillAssessment.ownTarget(level, caster, skill)) {
                skills.remove(i);
            } else if (skill.startsWith("creeper_blast|")) {
                if (!(caster instanceof Creeper)) blast = skill;
                skills.remove(i);
            }
        }
        if (blast == null && fuse > 0) data.remove(FUSE);
        if (blast == null && skills.isEmpty()) return;
        LivingEntity target = resolveTarget(level, caster);
        if (blast != null && target != null && caster.distanceToSqr(target) <= 11.5) {
            if (fuse <= 0) {
                level.playSound(null, caster.blockPosition(), SoundEvents.CREEPER_PRIMED, SoundSource.HOSTILE, 1f, .5f);
            }
            level.sendParticles(ParticleTypes.FLASH, caster.getX(), caster.getY() + caster.getBbHeight() * .5,
                    caster.getZ(), 1, .1, .1, .1, 0);
            if (fuse < 29) {
                data.putInt(FUSE, fuse + 1);
            } else {
                data.remove(FUSE);
                // The permanent graft retains its original mob sacrifice. Gear alone never forces discard.
                if (NativeMobMechanicEngine.castSkillFromHost(level, caster, target, blast)
                        && caster instanceof Mob && cap != null && cap.getBorrowedActiveSkills().contains(blast)) {
                    caster.discard();
                }
            }
            return;
        }
        if (blast != null && fuse > 0) {
            if (fuse == 1) data.remove(FUSE);
            else data.putInt(FUSE, fuse - 1);
            return;
        }
        if (target == null || skills.isEmpty()) return;
        int index = Math.floorMod(data.getInt(INDEX), skills.size());
        // A missing optional mod or an unsuitable target must not starve the other skills.
        data.putInt(INDEX, (index + 1) % skills.size());
        NativeMobMechanicEngine.castSkillFromHost(level, caster, target, skills.get(index));
    }
}

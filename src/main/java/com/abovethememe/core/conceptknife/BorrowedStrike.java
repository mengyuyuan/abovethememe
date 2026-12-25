package com.abovethememe.core.conceptknife;

import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.StrikeCue;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** A swing belongs to the caster. Recheck position, reach, line of sight and allies on each
 * actual hit frame. A target can dodge, or another can enter the arc during wind-up. */
final class BorrowedStrike {
    private final MotionClips.Clip clip;
    private final LivingEntity caster;
    private final Mob source;
    private final net.minecraft.world.entity.ai.goal.Goal contact;
    private final UUID owner;
    private final float power;
    private final Vec3 direction;
    private final StrikeCue cue;
    private int frame;

    BorrowedStrike(Mob source, ResourceLocation id, MotionClips.Clip clip, LivingEntity caster, Vec3 aim, long start) {
        this.clip = clip;
        this.source = source;
        contact = clip.task().isEmpty() ? null : NativeGoalInheritance.locate(source,clip.task());
        this.caster = caster;
        this.owner = LivingSkillActivation.ownerOrSelf(caster);
        var attack = source.getAttribute(Attributes.ATTACK_DAMAGE);
        double amount = attack == null ? 0 : attack.getValue();
        this.power = Double.isFinite(amount) && amount > 0 ? (float)amount : 4f;
        Vec3 flat = new Vec3(aim.x, 0, aim.z);
        direction = flat.lengthSqr() < 1.0e-6 ? Vec3.directionFromRotation(0, caster.getYRot()) : flat.normalize();
        float yaw = (float)Math.toDegrees(Math.atan2(-direction.x,direction.z));
        cue = new StrikeCue(caster.getId(),id,clip.name(),caster.position(),yaw,start,false);
    }

    void show(ServerLevel level, boolean stop) {
        StrikeCue event = stop ? cue.stop() : cue;
        for (var viewer : level.players()) {
            if (viewer.distanceToSqr(cue.origin()) <= 64 * 64 || viewer.distanceToSqr(caster) <= 64 * 64)
                ModNetwork.sendToPlayer(viewer,event);
        }
    }

    boolean advance(ServerLevel level, int elapsed) {
        while (frame < Math.min(elapsed, clip.length())) {
            ++frame;
            for (var sound : clip.sounds()) if (sound.tick() == frame
                    && (contact == null || clip.hits().stream().noneMatch(h -> h.tick() == frame)))
                level.playSound(null,caster.blockPosition(),sound.event(),SoundSource.PLAYERS,1.15f,1.0f);
            for (var effect : clip.particles()) if (effect.tick() == frame) {
                var tip = caster.position().add(direction.scale(Math.min(2.0,clip.hits().get(0).reach() * .4)));
                if (effect.terrain()) {
                    var block = net.minecraft.core.BlockPos.containing(tip.add(0,-.1,0));
                    if (!level.hasChunkAt(block)) continue;
                    var ground = level.getBlockState(block);
                    if (!ground.isAir()) level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(
                            ParticleTypes.BLOCK,ground),tip.x,tip.y+.1,tip.z,18,.58,.12,.58,.15);
                } else level.sendParticles(effect.type(),tip.x,tip.y+caster.getBbHeight()*.6,tip.z,8,.42,.34,.42,.09);
            }
            int windup = clip.first() - frame;
            if (windup == 4 && clip.thrust()) {
                double step = Math.min(1.25, clip.hits().get(0).reach() * .15);
                Vec3 velocity = direction.scale(step);
                caster.setDeltaMovement(velocity.x, Math.max(0,caster.getDeltaMovement().y), velocity.z);
                caster.hurtMarked = true;
            }
            if (windup > 0 && windup <= 12 && frame % 2 == 0) {
                Vec3 tip = caster.getEyePosition().add(direction.scale(.8)).add(0,-.25,0);
                level.sendParticles(ParticleTypes.REVERSE_PORTAL,tip.x,tip.y,tip.z,3,.22,.18,.22,.02);
            }
            for (var hit : clip.hits()) if (hit.tick() == frame) impact(level,hit);
        }
        return elapsed < clip.length();
    }

    private void impact(ServerLevel level, StrikeFrames.Hit hit) {
        caster.swing(InteractionHand.MAIN_HAND);
        Vec3 p = caster.position();
        double reach = hit.reach();
        double angle = Math.cos(Math.toRadians(hit.arc() * .5));
        var damage = caster instanceof Player player ? caster.damageSources().playerAttack(player)
                : caster.damageSources().mobAttack(caster);
        var targets = level.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(reach));
        if (contact != null) targets.sort(java.util.Comparator.comparingDouble(v -> v.distanceToSqr(p)));
        for (var victim : targets) {
            if (victim == caster || victim.isRemoved() || !LivingSkillActivation.validTarget(level,caster,victim)
                    || victim.isAlliedTo(caster) || caster.isAlliedTo(victim)
                    || LivingSkillActivation.protectedByOwner(caster,victim,owner)) continue;
            Vec3 delta = victim.position().subtract(p);
            double distance = delta.horizontalDistance();
            if (distance > reach + victim.getBbWidth() * .5 || Math.abs(delta.y) > reach
                    || distance > .001 && delta.dot(direction) < angle * distance
                    || !caster.hasLineOfSight(victim)) continue;
            if (contact != null) {
                // An animation-gated single-target goal may contain its own damage calculation,
                // crowd control and sounds. Run that verified tick once, without spawning the mob
                // or sending the donor's start/stop packets for a non-existent network entity.
                source.moveTo(p.x,p.y,p.z,cue.yaw(),0);
                source.setYHeadRot(cue.yaw());
                source.setTarget(victim);
                if (source.getTarget() == victim && MotionClips.pose(source,clip,frame)
                        && contact.canUse() && source.getTarget() == victim) contact.tick();
                break;
            }
            float amount = power * hit.multiplier();
            if (!Float.isFinite(amount) || !victim.hurt(damage, amount)) continue;
            boolean lift = clip.lift();
            double force = hit.launch() || clip.thrust() ? 1.5 : lift ? .25 : .55;
            Vec3 push = (distance > .001 ? new Vec3(delta.x,0,delta.z).normalize() : direction).scale(force);
            victim.push(push.x, lift ? .98 : hit.launch() ? .48 : .15, push.z);
            victim.hurtMarked = true;
            level.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY(.55), victim.getZ(),12,.24,.22,.24,.25);
        }
        Vec3 impact = p.add(direction.scale(Math.min(2.5,reach*.5))).add(0,caster.getBbHeight()*.52,0);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK,impact.x,impact.y,impact.z,1,0,0,0,0);
        // Fan of advancing fronts, centred on the visible limb, without a terrain explosion.
        for (int i = -6; i <= 6; i++) {
            Vec3 v = direction.yRot((float)Math.toRadians(i * hit.arc() / 12));
            Vec3 q = p.add(v.scale(Math.min(3.5,reach*.65))).add(0,.25,0);
            level.sendParticles(ParticleTypes.CLOUD,q.x,q.y,q.z,0,v.x,.12,v.z,clip.thrust() ? .45 : .21);
        }
    }
}

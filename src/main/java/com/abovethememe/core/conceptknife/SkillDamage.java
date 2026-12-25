package com.abovethememe.core.conceptknife;

import net.minecraft.nbt.Tag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** A cast ends synchronously. Detached attacks and later waves keep the factor they launched with. */
final class SkillDamage implements AutoCloseable {
    private static final String SHOT = "abovethememe:skill_shot";
    private static final ThreadLocal<SkillDamage> CURRENT = new ThreadLocal<>();
    private final SkillDamage previous;
    private final LivingEntity caster;
    private final double factor;

    SkillDamage(LivingEntity caster, double factor) {
        this.previous = CURRENT.get();
        this.caster = caster;
        this.factor = SkillInk.valid(factor);
        CURRENT.set(this);
    }

    static double current() {
        var cast = CURRENT.get();
        return cast == null ? 1 : cast.factor;
    }

    @Override public void close() {
        if (previous == null) CURRENT.remove();
        else CURRENT.set(previous);
    }

    private boolean owns(Entity source) {
        // A borrowed vanilla attack may use a detached mob or item user as its direct source.
        return source == caster || (source instanceof LivingEntity living && living.level() == caster.level()
                && living.level() instanceof net.minecraft.server.level.ServerLevel level
                && !living.isRemoved() && level.getEntity(living.getId()) != living);
    }

    static void launched(Entity attack, LivingEntity owner) {
        var cast = CURRENT.get();
        if (cast != null && owner != null && cast.owns(owner) && cast.factor != 1 && !(attack instanceof LivingEntity))
            attack.getPersistentData().putDouble(SHOT, cast.factor);
    }

    static float amount(DamageSource source, float amount) {
        if (!(amount > 0) || !Float.isFinite(amount)) return amount;
        Entity direct = source.getDirectEntity();
        double multiplier = 1;
        if (direct != null && !(direct instanceof LivingEntity) && direct.getPersistentData().contains(SHOT, Tag.TAG_DOUBLE)) {
            multiplier = SkillInk.valid(direct.getPersistentData().getDouble(SHOT));
        } else {
            var cast = CURRENT.get();
            if (cast != null && (cast.owns(source.getEntity()) || cast.owns(direct))) multiplier = cast.factor;
        }
        return (float)Math.min(Float.MAX_VALUE, multiplier * amount);
    }
}

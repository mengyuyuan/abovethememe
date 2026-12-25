package com.abovethememe.core.conceptknife;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Optional Ars spell bridge. A water jet's registry constructor is only for network/load;
 * its delayed damage needs a live resolver, stats, target IDs and a wrapped caster. */
final class ArsSpellCast {
    static final String WATER_JET = "ars_elemental:water_jet";
    private static final String API = "com.hollingsworth.arsnouveau.api.spell.";

    private ArsSpellCast() {}

    static void waterJet(ServerLevel level, LivingEntity caster, LivingEntity target, Vec3 point)
            throws ReflectiveOperationException {
        Class<?> glyph = Class.forName("alexthw.ars_elemental.common.glyphs.EffectWaterJet");
        Object effect = glyph.getField("INSTANCE").get(null);
        Class<?> spell = Class.forName(API + "Spell");
        Class<?> wrapped = Class.forName(API + "wrapped_caster.IWrappedCaster");
        Class<?> context = Class.forName(API + "SpellContext");
        Class<?> resolver = Class.forName(API + "SpellResolver");
        Class<?> stats = Class.forName(API + "SpellStats");
        Object user = Class.forName(API + "wrapped_caster.LivingCaster")
                .getMethod("from", LivingEntity.class).invoke(null, caster);
        Object cast = context.getConstructor(Level.class, spell, LivingEntity.class, wrapped)
                .newInstance(level, spell.getConstructor(List.class).newInstance(List.of(effect)), caster, user);
        Object resolution = resolver.getConstructor(context).newInstance(cast);
        Class<?> builder = Class.forName(API + "SpellStats$Builder");
        Object values = builder.getMethod("build").invoke(builder.getConstructor().newInstance());
        HitResult hit = target != null && target.isAlive() && target.level() == level
                ? new EntityHitResult(target)
                : new BlockHitResult(point, Direction.UP, BlockPos.containing(point), false);
        glyph.getMethod("onResolve", HitResult.class, Level.class, LivingEntity.class, stats, context, resolver)
                .invoke(effect, hit, level, caster, values, cast, resolution);
    }
}

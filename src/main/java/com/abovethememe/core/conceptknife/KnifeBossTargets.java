package com.abovethememe.core.conceptknife;

import com.abovethememe.core.sin.SinScoreTracker;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.player.Player;

/** Body parts resolve to their parent before this check. A summoned fighter is its own target. */
final class KnifeBossTargets {
    private KnifeBossTargets() {}

    static boolean isBoss(LivingEntity target) {
        return !(target instanceof Player) && (target instanceof WitherBoss || target instanceof EnderDragon
                || SinScoreTracker.isBossEntity(target) || ModEntityDeepInspector.isWitherStorm(target)
                || (target instanceof Enemy && target.getMaxHealth() >= 200.0f));
    }

    static boolean executes(LivingEntity target) {
        if (target instanceof Player) return false;
        if (isBoss(target)) return true;
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        // The storm also spawns standalone enemies without a boss bar or an owner reference.
        if ("witherstormmod".equals(id.getNamespace())) {
            if (id.getPath().startsWith("sickened_")) return true;
            return switch (id.getPath()) {
                case "wither_storm_segment", "wither_storm_head", "withered_symbiont", "command_block",
                     "tentacle", "tentacle_spike", "tainted_slime" -> true;
                default -> false;
            };
        }
        LivingEntity owner;
        if (target instanceof Vex vex) owner = vex.getOwner();
        else if (target instanceof OwnableEntity pet) owner = pet.getOwner();
        else if (!"minecraft".equals(id.getNamespace())) owner = NativeMobMechanicEngine.resolveReflectiveAttackOwner(target);
        else return false;
        return owner != null && owner != target && isBoss(owner);
    }
}

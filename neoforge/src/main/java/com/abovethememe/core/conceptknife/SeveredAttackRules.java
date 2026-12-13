package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** Match the emitted attack itself. A single severed projectile must never silence every attack of its owner. */
final class SeveredAttackRules {
    private static final String PREFIX = "active_skill:";

    private SeveredAttackRules() {}

    static boolean blocks(LivingEntity owner, Entity attack) {
        var cap = SeveredCapabilityProvider.get(owner).orElse(null);
        if (cap == null || cap.getSeveredKeys().isEmpty()) return false;
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(attack.getType());
        if (id == null) return false;
        String emitted = id.toString();
        for (String key : cap.getSeveredKeys()) {
            if (!key.startsWith(PREFIX)) continue;
            int separator = key.indexOf('|', PREFIX.length());
            if (separator < 0) continue;
            int end = key.indexOf('|', separator + 1);
            String origin = key.substring(separator + 1, end < 0 ? key.length() : end);
            boolean blocked = switch (key.substring(PREFIX.length(), separator)) {
                // Observed volleys have independent variants; the sniffer checks the
                // final projectile state once at LOW priority, including legacy papers.
                case "mod_proj", "mod_vfx_entity" -> emitted.equals(origin);
                case "ranged" -> NativeRangedAttack.blocks(owner, origin, attack);
                case "mod_vfx" -> nativeAttack(owner, origin, id);
                case "blaze_fireball" -> emitted.equals("minecraft:small_fireball");
                case "ghast_fireball" -> emitted.equals("minecraft:fireball");
                case "wither_skull" -> emitted.equals("minecraft:wither_skull");
                case "shulker_bullet" -> emitted.equals("minecraft:shulker_bullet");
                case "witch_rain" -> emitted.equals("minecraft:potion");
                case "evoker_fangs" -> emitted.equals("minecraft:evoker_fangs");
                case "hydra_acid" -> emitted.equals("iceandfire:hydra_breath");
                case "dragon_breath" -> emitted.equals("minecraft:dragon_fireball")
                        || emitted.equals("minecraft:area_effect_cloud")
                        || id.getNamespace().equals("iceandfire") && id.getPath().contains("dragon_breath");
                case "dragon_charge" -> id.getNamespace().equals("iceandfire") && id.getPath().endsWith("_dragon_charge");
                case "wither_storm_flaming_skull" -> emitted.equals("witherstormmod:flaming_wither_skull")
                        || emitted.equals("witherstormmod:blue_flaming_wither_skull");
                case "wither_storm_tractor" -> emitted.equals("witherstormmod:tractor_beam");
                case "wither_storm_devour" -> emitted.equals("witherstormmod:block_cluster");
                case "obliterator_laser" -> id.getNamespace().equals("legendary_monsters")
                        && (id.getPath().contains("laser") || id.getPath().contains("beam"));
                default -> false;
            };
            if (blocked) return true;
        }
        return false;
    }

    private static boolean nativeAttack(LivingEntity owner, String source, ResourceLocation shot) {
        ResourceLocation species = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(owner.getType());
        if (species == null || !species.toString().equals(source)) return false;
        if (!"minecraft".equals(species.getNamespace())) {
            // The same registry-backed discovery used by the skill picker, including cross-mod emissions.
            return RealModVfxSkillEngine.discoverAttackEntitiesFor(owner).contains(shot);
        }
        if (!"minecraft".equals(shot.getNamespace())) return false;
        String path = shot.getPath();
        return switch (species.getPath()) {
            case "skeleton", "stray", "wither_skeleton", "illusioner" -> path.equals("arrow") || path.equals("spectral_arrow");
            case "pillager", "piglin" -> path.equals("arrow") || path.equals("spectral_arrow") || path.equals("firework_rocket");
            case "drowned" -> path.equals("trident");
            case "snow_golem" -> path.equals("snowball");
            case "llama", "trader_llama" -> path.equals("llama_spit");
            case "wither" -> path.equals("wither_skull");
            case "witch" -> path.equals("potion");
            default -> false;
        };
    }
}

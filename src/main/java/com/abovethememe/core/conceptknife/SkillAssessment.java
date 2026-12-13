package com.abovethememe.core.conceptknife;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/** Re-evaluate when using a sheet. Missing registries must never erase saved data. */
public final class SkillAssessment {
    private SkillAssessment() {}

    private static final String RAW = "dragon_breath|iceandfire:";
    private static final String CUES = SkillChannels.FORM + "|dragon_breath/";
    private static final String EFFECT = SkillChannels.EFFECT + "|dragon_breath/";

    static boolean breath(String key) {
        return key.startsWith(RAW) || key.startsWith(CUES) || key.startsWith(EFFECT);
    }

    public static boolean originalBreath(String key, LivingEntity target) {
        if (!key.startsWith(RAW) || !ready(key)) return false;
        return key.startsWith("dragon_breath|" + BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()) + "|");
    }

    static boolean installedDragon(String id) {
        return id != null && switch (id) {
            case "iceandfire:fire_dragon", "iceandfire:ice_dragon", "iceandfire:lightning_dragon" ->
                    BuiltInRegistries.ENTITY_TYPE.containsKey(ResourceLocation.tryParse(id));
            default -> false;
        };
    }

    static boolean ready(String key) {
        if (!SkillLedger.valid(key)) return false;
        if (!breath(key)) return true;
        int start = key.startsWith(RAW) ? key.indexOf('|') + 1 : key.indexOf('/') + 1;
        int end = key.indexOf('|',start);
        return end > start && installedDragon(key.startsWith(RAW) ? key.substring(start,end) : SkillPairBook.plain(key.substring(start,end)));
    }

    public static boolean available(CompoundTag paper) {
        if (ItemPowerActivation.isPower(paper)) {
            return PlacementPower.paper(paper) ? PlacementPower.available(paper) : ItemPowerActivation.source(paper) != null;
        }
        return ready(paper.getString(TAG_KEY_ID));
    }

    static boolean directional(BlockState state) {
        return state.hasProperty(BlockStateProperties.FACING) || state.hasProperty(BlockStateProperties.HORIZONTAL_FACING);
    }

    static boolean blockCue(String key) {
        return key.startsWith(CUES) && ready(key);
    }

    static boolean inRange(LivingEntity caster, LivingEntity target, boolean lightning) {
        int range = lightning ? 28 : 22;
        return target != null && caster.distanceToSqr(target) <= range * range && caster.hasLineOfSight(target);
    }

    static boolean ownTarget(ServerLevel level, LivingEntity caster, String skill) {
        if (!breath(skill)) return true;
        return caster instanceof Mob mob && inRange(caster,mob.getTarget(),skill.contains(":lightning_dragon"))
                && LivingSkillActivation.validTarget(level,caster,mob.getTarget());
    }

    public static String describe(String key) {
        if (!breath(key)) return "";
        if (!ready(key)) return "继续观察 · 龙息来源未加载或标识无效，保留原纸";
        if (key.startsWith(CUES)) return "仅表现 · 不造成伤害。朝向方块可用红石上升沿回放首波";
        return key.startsWith(EFFECT) ? "实测部分可用 · 仅元素实效，未继承原龙的资源与地形破坏"
                : "实测部分可用 · 重建吐息与声画，原龙前摇、消耗与冷却未知";
    }
}

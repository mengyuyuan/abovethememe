package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/** Re-evaluate when using a sheet. Missing registries must never erase saved data. */
public final class SkillAssessment {
    private SkillAssessment() {}

    private static final String RAW = "dragon_breath|iceandfire:";
    private static final String CUES = SkillChannels.FORM + "|dragon_breath/";
    private static final String EFFECT = SkillChannels.EFFECT + "|dragon_breath/";

    private static final String SOUND = SkillChannels.FORM + "|sound/dragon_breath/";
    private static final String VISUAL = SkillChannels.FORM + "|particles/dragon_breath/";

    static boolean breath(String key) {
        return key.startsWith(RAW) || key.startsWith(CUES) || key.startsWith(EFFECT)
                || key.startsWith(SOUND) || key.startsWith(VISUAL);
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
        boolean track=key.startsWith(SOUND) || key.startsWith(VISUAL);
        int start=key.startsWith(RAW) ? key.indexOf('|')+1 : key.indexOf("dragon_breath/")+"dragon_breath/".length();
        int end=key.indexOf(track ? '/' : '|',start);
        if (end<=start) return false;
        String value=key.substring(start,end);
        return installedDragon(track || key.startsWith(RAW) ? value : SkillPairBook.plain(value));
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

    static String blockHint(BlockState state,CompoundTag tag) {
        String key=tag.getString(TAG_KEY_ID);
        if (!ready(key)) return "来源未加载或拆分纸已失效，可切回检查";
        String outlet=directional(state) ? "方块正面" : "贴纸面";
        String mode=key.startsWith(SOUND) ? "仅声音" : key.startsWith(VISUAL) ? "仅画面"
                : key.startsWith(CUES) ? "仅声画" : key.startsWith(EFFECT) ? "仅实效" : "声画和实效";
        return "空手使用或红石上升沿 · 沿"+outlet+"喷出一波龙息 · "+mode;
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

    /** Animals without an attack target can aim with their own head at a physical event.
     * Never borrow nearby targets, keys from equipment or the source dragon's own abilities. */
    static void natural(LivingEntity host,boolean landing) {
        if (!(host instanceof Animal animal) || animal.getTarget()!=null || (host instanceof Chicken)==landing
                || !(animal.level() instanceof ServerLevel level)) return;
        var cap=SeveredCapabilityProvider.get(host).orElse(null);
        if (cap==null) return;
        for (var key:cap.getBorrowedActiveSkills()) {
            if (breath(key) && NativeMobMechanicEngine.castSkillFromHost(level,animal,null,key)) return;
        }
    }

    public static String describe(String key) {
        if (!breath(key)) return "";
        if (!ready(key)) return "继续观察 · 龙息来源未加载或标识无效，保留原纸";
        if (key.startsWith(SOUND)) return "只播放龙息声，无画面、无伤害";
        if (key.startsWith(VISUAL)) return "只显示龙息，无声音、无伤害";
        if (key.startsWith(CUES)) return "仅表现 · 可以再切声音或画面，不造成伤害";
        return key.startsWith(EFFECT) ? "实测部分可用 · 仅元素实效，未继承原龙的资源与地形破坏"
                : "实测部分可用 · 重建吐息与声画，原龙前摇、消耗与冷却未知";
    }
}

package com.abovethememe.core.conceptknife;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.abovethememe.capability.sever.ISeveredCapability.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

/** Read-only index of the original rows. A category is a search aid, never a new action or a paper. */
public final class ConceptDirectory {
    public enum Group {
        FX("特效"), TEXTURE("材质"), MODEL("模型"), ANIMATION("动画"), SOUND("声音"), RENDER("渲染"),
        AI("AI"), SKILL("技能"), INTERACTION("交互"), SENSE("感知"), PHYSICS("物理"), MATERIAL("物质"),
        FORM("形态"), MOTION("运动"), DATA("数据"), ENERGY("能源"), STORAGE("容器"), FUNCTION("功能"),
        UI("界面"), TIME("时间"), SPACE("空间"), RELATION("关系"), CAUSE("因果"), IDENTITY("存在与身份"),
        UNKNOWN("未知概念"), REDSTONE("红石与机械"), CONDITION("条件"), CHANCE("概率"), COUNT("数量"),
        RANGE("范围"), SPREAD("传播"), STRUCTURE("结构"), LIFE("生命周期"), EXCEPTION("例外与豁免");

        public final String label;
        public final String number;
        Group(String label) {
            this.label = label;
            number = String.format(Locale.ROOT,"%02d",ordinal()+1);
        }
    }

    private final Map<TraitEntry,Set<Group>> groups = new IdentityHashMap<>();
    private final Map<Group,Integer> counts = new EnumMap<>(Group.class);

    public ConceptDirectory(List<TraitEntry> entries) {
        for (var row : entries) {
            var tags = classify(row);
            groups.put(row,tags);
            for (Group tag : tags) counts.merge(tag,1,Integer::sum);
        }
    }

    public int count(Group g) { return g == null ? groups.size() : counts.getOrDefault(g,0); }
    public List<Group> available() { return List.copyOf(counts.keySet()); }
    public boolean includes(TraitEntry e, Group g) { return g == null || groups.getOrDefault(e,Set.of()).contains(g); }
    public String labels(TraitEntry row) {
        return groups.getOrDefault(row,Set.of()).stream().map(g->g.label).collect(Collectors.joining(" · "));
    }
    public boolean matches(TraitEntry row, String q) {
        for (var tag : groups.getOrDefault(row,Set.of())) {
            if (tag.label.toLowerCase(Locale.ROOT).contains(q) || q.equals("#"+tag.number)) return true;
        }
        return false;
    }

    private static void addCore(Set<Group> tags,int bit) {
        switch (bit) {
            case TRAIT_IMMUNITIES -> tags.add(Group.EXCEPTION);
            case TRAIT_PHYSICS -> tags.add(Group.PHYSICS);
            case TRAIT_ATTRIBUTES, TRAIT_DAMAGE_CAP -> tags.add(Group.DATA);
            case TRAIT_LOOT_TABLE -> tags.addAll(EnumSet.of(Group.CHANCE,Group.COUNT));
            case TRAIT_MODEL_TEXTURE -> tags.addAll(EnumSet.of(Group.TEXTURE,Group.MODEL));
            case TRAIT_AI_GOALS -> tags.add(Group.AI);
            case TRAIT_TRUE_DAMAGE -> tags.add(Group.SKILL);
            case TRAIT_INFECTION_AURA -> tags.addAll(EnumSet.of(Group.SPREAD,Group.RANGE));
            case TRAIT_REBIRTH_SUMMON, TRAIT_REGEN_COLONY -> tags.add(Group.LIFE);
            case TRAIT_BLOCK_HARDNESS, TRAIT_BLOCK_BLAST -> tags.add(Group.MATERIAL);
            case TRAIT_BLOCK_PHASE -> tags.add(Group.PHYSICS);
            case TRAIT_BLOCK_LIGHT -> tags.add(Group.RENDER);
        }
    }

    static EnumSet<Group> classify(TraitEntry row) {
        if (ConceptBranch.flatBody(row)) return EnumSet.of(Group.FORM, Group.PHYSICS);
        var tags = EnumSet.noneOf(Group.class);
        switch (row.kind()) {
            case KIND_CORE_JSON, KIND_SELF_BORROWED, KIND_BLOCK_TRAIT -> addCore(tags,row.traitBit());
            case KIND_MOD_ATTRIBUTE, KIND_MOD_NBT_TRAIT, KIND_ITEM_ATTR, KIND_ITEM_DURABILITY -> tags.add(Group.DATA);
            case KIND_MOD_AI_GOAL -> tags.add(Group.AI);
            case KIND_FACTION_AFFINITY -> tags.add(Group.RELATION);
            case KIND_EQUIPMENT, KIND_ITEM_FOOD -> tags.add(Group.INTERACTION);
            case KIND_NATIVE_ON_HIT -> tags.addAll(EnumSet.of(Group.SKILL,Group.CAUSE));
            case KIND_NATIVE_ACTIVE_SKILL, KIND_ACTIVE_EFFECT, KIND_BIO_PASSIVE, KIND_ITEM_ENCHANT -> tags.add(Group.SKILL);
            case KIND_HUD_TRAIT -> tags.add(Group.UI);
            case KIND_WORLD_TRAIT -> tags.add(Group.SPACE);
        }
        // Match stable action families only. Never infer effects from an item's display name or namespace.
        String key = row.keyId()==null ? "" : row.keyId();
        if (key.startsWith("active_skill:")) key=key.substring(13);
        if (key.startsWith("skill:")) key=key.substring(6);
        String family=key.split("[:|]",2)[0];
        if (key.startsWith(DirectionRules.PREFIX) || key.startsWith(DirectionRules.EDIT)) {
            if (key.startsWith(DirectionRules.EDIT+"landing:") || key.startsWith(DirectionRules.EDIT+"blockedge:")
                    || key.startsWith(DirectionRules.EDIT+"recipient:")) tags.addAll(EnumSet.of(Group.CAUSE,Group.INTERACTION));
            else if (key.startsWith(DirectionRules.EDIT+"wear:")) tags.addAll(EnumSet.of(Group.DATA,Group.ENERGY));
            else if (key.startsWith(DirectionRules.EDIT+"heal:") || key.startsWith(DirectionRules.EDIT+"harm:"))
                tags.addAll(EnumSet.of(Group.SKILL,Group.LIFE));
            else tags.addAll(EnumSet.of(Group.PHYSICS,Group.MOTION,Group.RELATION));
        }
        if (key.startsWith(BatchRules.EDIT) || key.startsWith("batch:chance/")) tags.add(Group.CHANCE);
        if (key.startsWith("batch:count/")) tags.add(Group.COUNT);
        if (key.startsWith("batch:range/")) tags.add(Group.RANGE);
        if (key.startsWith(PowerLinks.EDIT)) tags.add(Group.ENERGY);
        switch (family) {
            case "wave" -> {
                var fields=key.split("/");
                if (fields.length>1) {
                    if (fields[1].equals("1") || fields[1].equals("3")) tags.add(Group.SOUND);
                    if (fields[1].equals("2") || fields[1].equals("3")) tags.add(Group.FX);
                }
            }
            case "arrow_rule" -> {
                tags.add(Group.SKILL);
                if (key.contains(":cost/")) tags.addAll(EnumSet.of(Group.COUNT,Group.ENERGY));
                else if (key.contains(":create/") || key.contains(":quiver/")) tags.addAll(EnumSet.of(Group.FUNCTION,Group.STORAGE));
                else tags.add(Group.CONDITION);
            }
            case "mining_exception" -> tags.addAll(EnumSet.of(Group.EXCEPTION,Group.FUNCTION,Group.MATERIAL));
            case "fluid_body" -> tags.addAll(EnumSet.of(Group.FORM,Group.MATERIAL,Group.MOTION));
            case "open_chest", "open_ender_chest" -> tags.addAll(EnumSet.of(Group.UI,Group.STORAGE));
            case "gate" -> tags.addAll(EnumSet.of(Group.FORM,Group.SPACE,Group.RELATION));
            case "redstone", "switch" -> tags.add(Group.REDSTONE);
            case "supply" -> tags.addAll(EnumSet.of(Group.ENERGY,Group.RELATION,Group.CAUSE));
            case "trigger" -> tags.addAll(EnumSet.of(Group.RELATION,Group.CAUSE,Group.INTERACTION,Group.SKILL));
            case "wiring", "relay" -> tags.addAll(EnumSet.of(Group.SKILL,Group.INTERACTION,Group.CAUSE,Group.LIFE));
            case "circuit" -> {
                tags.add(Group.REDSTONE);
                if (key.contains("/delay/") || key.contains("/pulse/")) tags.add(Group.TIME);
                if (key.contains("/eye/")) tags.add(Group.SENSE);
                if (key.contains("/lock/") || key.contains("/compare/") || key.contains("/subtract/")) tags.add(Group.CONDITION);
            }
            case "adhesion" -> tags.addAll(EnumSet.of(Group.REDSTONE,Group.PHYSICS,Group.RELATION));
            case "piston" -> {
                tags.add(Group.REDSTONE);
                tags.add(switch (key) {
                    case "piston:sound" -> Group.SOUND;
                    case "piston:head" -> Group.ANIMATION;
                    default -> Group.MOTION;
                });
            }
            case "block_ui", "ui_graft" -> tags.addAll(EnumSet.of(Group.UI,Group.STORAGE));
            case "wait", "brew", "part" -> {
                tags.add(Group.FUNCTION);
                if (family.equals("wait") || family.equals("brew") || key.contains("time") || key.contains("cycle")) tags.add(Group.TIME);
                if (key.contains("fuel")) tags.add(Group.ENERGY);
                if (key.contains("input")) tags.add(Group.CONDITION);
                if (key.contains("output")) tags.add(Group.COUNT);
                if (key.equals("part:display") || key.equals("part:display/2")) tags.add(Group.SOUND);
                if (key.equals("part:display") || key.equals("part:display/1")) tags.add(Group.FX);
            }
            case "relation", "egg", "anomaly" -> {
                tags.add(Group.RELATION);
                if (key.equals(OrbRelations.KEY) || key.startsWith("relation:recall:xp:")) tags.add(Group.PHYSICS);
                if (key.startsWith("relation:chest") || key.equals("relation:pair")) tags.add(Group.STRUCTURE);
            }
            case "process" -> {
                tags.addAll(EnumSet.of(Group.TIME,Group.CAUSE));
                if (key.startsWith("process:death") || key.startsWith("process:growth")) tags.add(Group.LIFE);
                if (key.startsWith("process:landing")) tags.add(Group.MOTION);
            }
            case "blade" -> tags.add(Group.IDENTITY);
            case "gravity", "slippery_ice", "bounce_slime", "sticky_honey" -> tags.add(Group.PHYSICS);
            case "reaction" -> {
                tags.add(Group.MATERIAL);
                if (key.startsWith("reaction:mass")) tags.add(Group.PHYSICS);
                if (key.startsWith("reaction:pigment:")) tags.add(Group.TEXTURE);
            }
            case "item_power", "item_power_cast", "placement", "native_meal" ->
                    tags.addAll(EnumSet.of(Group.FUNCTION, Group.INTERACTION));
            case "ingredient", "upgrade_part", "armor_shell", "mount_armor" -> tags.add(Group.FUNCTION);
            case "loom_pattern" -> tags.add(Group.TEXTURE);
            case "channel", "skill_cues" -> {
                tags.add(Group.SKILL);
                if (key.equals("channel:sound") || key.startsWith("skill_cues|sound/")) tags.add(Group.SOUND);
                else if (key.equals("channel:particles") || key.startsWith("skill_cues|particles/")) tags.add(Group.FX);
                else if (!key.equals("channel:effect")) tags.addAll(EnumSet.of(Group.SOUND,Group.FX));
            }
            case "item_prop" -> {
                if (key.equals("item_prop:foil")) tags.add(Group.RENDER);
                else if (key.startsWith("item_prop:burn_time:")) tags.add(Group.ENERGY);
                else if (key.equals("item_prop:fire_resistant")) tags.add(Group.EXCEPTION);
                else if (key.startsWith("item_prop:max_stack:")) tags.add(Group.COUNT);
                else tags.add(Group.DATA);
            }
            case "native_block" -> {
                tags.add(Group.FUNCTION);
                if (key.startsWith("native_block:music:") || key.startsWith("native_block:ambient:")) tags.add(Group.SOUND);
                if (key.startsWith("native_block:ambient:")) tags.add(Group.FX);
                if (key.startsWith("native_block:contact:")) tags.add(Group.INTERACTION);
            }
            case "food_effect", "stew_effect", "potion" -> tags.addAll(EnumSet.of(Group.INTERACTION,Group.SKILL));
            case "observed_volley" -> tags.addAll(EnumSet.of(Group.COUNT,Group.TIME));
            case "observed_strike" -> tags.add(Group.CAUSE);
            case "observed_cloud" -> tags.add(Group.RANGE);
            case "appearance" -> tags.addAll(EnumSet.of(Group.RENDER,
                    key.startsWith("appearance:item/pose/") || key.startsWith("appearance:take/pose/")
                            ? Group.ANIMATION : Group.TEXTURE));
            case "tool_rating" -> tool(tags,key.substring(ToolRatings.PREFIX.length()));
            case "animation" -> tags.add(Group.ANIMATION);
            case "sense" -> tags.add(Group.SENSE);
            case "follow" -> {
                if (!key.startsWith("follow:native/step/") && !key.startsWith("follow:take/step/")) tags.add(Group.SENSE);
                if (!key.startsWith("follow:native/sense/") && !key.startsWith("follow:take/sense/")) tags.add(Group.AI);
            }
        }
        if (key.startsWith("transfer_skill|") || key.startsWith("skill:")) tags.add(Group.SKILL);
        if (tags.isEmpty()) tags.add(Group.UNKNOWN);
        return tags;
    }

    private static void tool(EnumSet<Group> tags,String key) {
        if (key.startsWith(PulseRuns.CUT)) {
            tags.addAll(EnumSet.of(Group.SKILL,Group.TIME,Group.CAUSE));
            return;
        }
        if (key.startsWith("take/")) key=key.substring(5);
        if (key.startsWith("cadence/")) key=key.substring(8);
        var part=ToolRatings.Part.parse(key);
        if (part==null) return;
        if (part.sampled() || part==ToolRatings.Part.HIT) {
            tags.add(Group.SKILL);
            if (part.activeUse()) tags.add(Group.INTERACTION);
            if (part.flight()) tags.add(Group.CAUSE);
            if (part.continuous() || part.release()) tags.add(Group.TIME);
            if (part.continuous()) tags.add(Group.COUNT);
            switch (part.channel()) {
                case USE_BLINK -> tags.addAll(EnumSet.of(Group.SPACE,Group.MOTION));
                case USE_WEAR -> tags.addAll(EnumSet.of(Group.DATA,Group.ENERGY));
                case USE_COOLDOWN -> tags.addAll(EnumSet.of(Group.TIME,Group.CONDITION));
                case SOUND -> tags.add(Group.SOUND);
                case PARTICLE -> tags.addAll(EnumSet.of(Group.FX,Group.RENDER));
                case MOTION, KNOCKBACK, USE_PUSH -> tags.addAll(EnumSet.of(Group.MOTION,Group.PHYSICS));
                case SPAWN, STATUS, IGNITE, USE_FIRE, USE_DAMAGE, HEAL -> tags.add(Group.LIFE);
                default -> tags.add(Group.CAUSE);
            }
        } else {
            tags.add(Group.FUNCTION);
            if (part.wearable()) tags.add(Group.EXCEPTION);
            if (part.action()) tags.add(Group.INTERACTION);
            if (part==ToolRatings.Part.SPEED) tags.add(Group.DATA);
            if (part==ToolRatings.Part.DROPS) tags.add(Group.CONDITION);
        }
    }
}

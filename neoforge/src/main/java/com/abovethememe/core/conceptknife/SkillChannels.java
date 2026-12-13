package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.core.resonance.ActionMedia;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/** Both products are ordinary transferable native skills. Dispatch the selected half only,
 * even for delayed waves and repeated breath ticks. Do not simulate unsupported callbacks. */
public final class SkillChannels implements RuleLayer {
    static final String FORM="skill_cues", EFFECT="skill_effect";
    enum Mode { BOTH, CUES, EFFECT }
    @Override public String prefix() { return "channel:"; }

    private static String[] parts(ItemStack sheet) {
        if (sheet.getCount()!=1 || !(sheet.getItem() instanceof JsonTraitPaperItem) || !StackData.hasTag(sheet)
                || !KIND_NATIVE_SKILL.equals(StackData.getTag(sheet).getString(TAG_PAPER_KIND))) return null;
        var parts=ConceptRules.key(sheet).split("\\|",3);
        if (parts.length!=3 || parts[1].length()>294) return null;
        if ("dragon_breath".equals(parts[0]) && dragon(parts[1])) return parts;
        if (!KnifeCombatMemory.STRIKE.equals(parts[0]) && !KnifeCombatMemory.VOLLEY.equals(parts[0])) return null;
        var recording=parts[1].split("~",-1);
        return recording.length==3 && ActionMedia.validId(recording[1])?parts:null;
    }

    private static boolean dragon(String id) {
        return id.equals("iceandfire:fire_dragon") || id.equals("iceandfire:ice_dragon") || id.equals("iceandfire:lightning_dragon");
    }

    @Override public void list(Focus focus,List<TraitEntry> rows) {
        if (!focus.item()) return;
        var spec=parts(focus.stack());
        if (spec==null) return;
        row(rows,"cues","[技能拆分] 声音与表现","取走音效和可重放的画面，原纸保留实际效果。实体自身的渲染仍由原模组控制。");
        row(rows,"effect","[技能拆分] 实际效果","原纸只播放表现。新纸发动原效果，不附带录下的声画。两张都能独立嫁接。");
    }

    @Override public ItemStack cut(Focus focus,String key) {
        var spec=parts(focus.stack());
        if (spec==null || !"cues".equals(key) && !"effect".equals(key)) return ItemStack.EMPTY;
        String name=StackData.getTag(focus.stack()).getString(TAG_SOURCE_NAME);
        var cues=JsonTraitPaperItem.createNativeSkillPaper(FORM+"|"+spec[0]+"/"+spec[1]+"|声画 · "+spec[2],name);
        var effect=JsonTraitPaperItem.createNativeSkillPaper(EFFECT+"|"+spec[0]+"/"+spec[1]+"|实效 · "+spec[2],name);
        boolean takeCues="cues".equals(key);
        var rest=takeCues?effect:cues;
        for (String field:List.of(TAG_KEY_ID,TAG_DISPLAY_LABEL))
            StackData.getTag(focus.stack()).putString(field,StackData.getTag(rest).getString(field));
        return takeCues?cues:effect;
    }

    static boolean split(String kind) { return FORM.equals(kind) || EFFECT.equals(kind); }

    static boolean cast(ServerLevel level, LivingEntity caster, LivingEntity target,
                        String kind, String param, Vec3 eye, Vec3 look) {
        int p=param.indexOf('/');
        if (p<1 || !split(kind)) return false;
        var type=param.substring(0,p);
        var value=param.substring(p+1);
        Mode mode=FORM.equals(kind)?Mode.CUES:Mode.EFFECT;
        return switch (type) {
            case "dragon_breath" -> dragon(value) && RealModVfxSkillEngine.castBreathChannel(level,caster,target,value,eye,look,mode);
            case KnifeCombatMemory.STRIKE -> KnifeCombatMemory.castStrike(level,caster,target,value,mode);
            case KnifeCombatMemory.VOLLEY -> KnifeCombatMemory.fireWave(level,caster,target,value,eye,look,-1,mode);
            default -> false;
        };
    }
}

package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.core.resonance.ActionMedia;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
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
    enum Mode {
        BOTH, CUES, EFFECT, SOUND, PARTICLES;
        boolean presentation() { return this==CUES || this==SOUND || this==PARTICLES; }
        ActionMedia.Track track() {
            return this==SOUND ? ActionMedia.Track.SOUND
                    : this==PARTICLES ? ActionMedia.Track.PARTICLES : ActionMedia.Track.BOTH;
        }
    }
    @Override public String prefix() { return "channel:"; }

    private static String[] parts(ItemStack sheet) {
        if (!plainPaper(sheet)) return null;
        var parts=ConceptRules.key(sheet).split("\\|",3);
        if (parts.length!=3 || parts[1].length()>294) return null;
        if ("dragon_breath".equals(parts[0]) && SkillAssessment.installedDragon(parts[1])) return parts;
        if (!KnifeCombatMemory.STRIKE.equals(parts[0]) && !KnifeCombatMemory.VOLLEY.equals(parts[0])) return null;
        var recording=parts[1].split("~",-1);
        return recording.length==3 && ActionMedia.validId(recording[1])?parts:null;
    }

    private static boolean plainPaper(ItemStack stack) {
        return stack.getCount()==1 && stack.getItem() instanceof JsonTraitPaperItem && StackData.hasTag(stack)
                && KIND_NATIVE_SKILL.equals(StackData.getTag(stack).getString(TAG_PAPER_KIND))
                && !ConceptBladeAttachment.isAttached(stack) && !ConceptItemGrafting.hasAnyGraft(stack);
    }

    public static String pairHint(String key) {
        var parts=key.split("\\|",3);
        if (parts.length!=3 || !split(parts[0])) return "";
        String serial=SkillPairBook.serial(parts[1]);
        return serial.length()==36 ? "配对 "+serial.substring(0,8)+" · 双手各持一半，潜行对空右键合并"
                : "旧版独立纸 · 无配对记录，可单独施放";
    }

    /** Reserve the gesture even on a mismatch. A failed join must not accidentally teach one half. */
    public static boolean joining(Player player) {
        if (!player.isShiftKeyDown()) return false;
        var a=player.getMainHandItem();
        var b=player.getOffhandItem();
        return a.getItem() instanceof JsonTraitPaperItem && b.getItem() instanceof JsonTraitPaperItem
                && (!pairHint(ConceptRules.key(a)).isEmpty() || !pairHint(ConceptRules.key(b)).isEmpty());
    }

    public static boolean join(ServerPlayer player) {
        var main=player.getMainHandItem();
        var off=player.getOffhandItem();
        if (!joining(player) || !player.isAlive() || player.isSpectator() || main==off || !plainPaper(main) || !plainPaper(off))
            return false;
        String a=ConceptRules.key(main), b=ConceptRules.key(off);
        var book=SkillLedger.get(player.serverLevel().getServer());
        var tracks=book.tracks(a,b);
        if (tracks!=null) {
            var combined=JsonTraitPaperItem.createNativeSkillPaper(tracks.key(true),tracks.source);
            if (combined.isEmpty() || !book.reunite(tracks)) return false;
            off.shrink(1);
            player.setItemInHand(InteractionHand.MAIN_HAND,combined);
            player.getInventory().setChanged();
            player.containerMenu.broadcastChanges();
            ConceptSight.tell(player,Component.literal("声音和粒子已合回声画纸，原冷却保留。"),true);
            return true;
        }
        var pair=book.match(a,b);
        if (pair==null || !SkillAssessment.ready(pair.original)) {
            ConceptSight.tell(player,Component.literal("需要同次拆分的两半和可用来源。两张纸均保留。"),true);
            return false;
        }
        long now=player.serverLevel().getGameTime();
        if (pair.remaining(now)>0) {
            ConceptSight.tell(player,Component.literal("技能冷却还剩 "+pair.remaining(now)+" 刻，两张纸均保留。"),true);
            return false;
        }
        var whole=JsonTraitPaperItem.createNativeSkillPaper(pair.original,pair.source);
        if (parts(whole)==null || !book.consume(pair,now)) return false;
        SkillInk.copy(ConceptRules.data(a.startsWith(EFFECT+"|") ? main : off), ConceptRules.write(whole));
        off.shrink(1);
        player.setItemInHand(InteractionHand.MAIN_HAND,whole);
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        ConceptSight.tell(player,Component.literal("已合并 · "+NativeMobMechanicEngine.extractSkillLabel(pair.original)),true);
        return true;
    }

    private static SkillPairBook.Pair separable(Focus focus) {
        if (!focus.item() || !plainPaper(focus.stack())) return null;
        var key=ConceptRules.key(focus.stack());
        if (!key.startsWith(FORM+"|")) return null;
        var pair=SkillLedger.get(focus.level().getServer()).composite(key);
        if (pair==null) return null;
        String[] skill=pair.original.split("\\|",3);
        if ("dragon_breath".equals(skill[0])) return SkillAssessment.installedDragon(skill[1]) ? pair : null;
        if (!KnifeCombatMemory.STRIKE.equals(skill[0]) && !KnifeCombatMemory.VOLLEY.equals(skill[0])) return null;
        String[] recording=skill[1].split("~",-1);
        if (recording.length!=3) return null;
        var id=net.minecraft.resources.ResourceLocation.tryParse(recording[0].split(";",2)[0]);
        return id!=null && ActionMedia.hasBothTracks(focus.level(),id,recording[1]) ? pair : null;
    }

    @Override public void list(Focus focus,List<TraitEntry> rows) {
        var pair=separable(focus);
        if (pair!=null) {
            if (pair.original.startsWith("dragon_breath|")) {
                row(rows,"sound","[声画再切] 龙息声","取走声音，原纸只留下无声的画面。两者都不伤人。");
                row(rows,"particles","[声画再切] 龙息画面","取走火焰、冰雾或电弧，原纸只留下声音。两者都不伤人。");
                return;
            }
            row(rows,"sound","[声画再切] 声音","取走录下的动作声，原纸留下粒子。两者都不发动实效。");
            row(rows,"particles","[声画再切] 粒子","取走录下的粒子，原纸留下声音。双手各持一张可合回声画。");
            return;
        }
        if (!focus.item()) return;
        var spec=parts(focus.stack());
        if (spec==null) return;
        row(rows,"cues","[仅表现] 声音与表现","取走音效和可重放的画面，原纸保留实际效果。实体自身的渲染仍由原模组控制。");
        row(rows,"effect","[技能拆分] 实际效果","原纸只播放表现。新纸发动原效果，不附带录下的声画。两张都能独立嫁接。");
    }

    private static ItemStack replace(ItemStack sheet,ItemStack keep,ItemStack take) {
        if (ConceptRules.key(take).startsWith(EFFECT+"|")) {
            SkillInk.copy(ConceptRules.data(sheet), ConceptRules.write(take));
            ConceptRules.write(sheet).remove(SkillInk.FACTOR);
        }
        for (String field:List.of(TAG_KEY_ID,TAG_DISPLAY_LABEL))
            StackData.getTag(sheet).putString(field,StackData.getTag(keep).getString(field));
        return take;
    }

    // A split changes the existing sheet in place and returns its complement.
    @Override public ItemStack cut(Focus focus,String key) {
        if ("sound".equals(key) || "particles".equals(key)) {
            var pair=separable(focus);
            if (pair==null || !SkillLedger.get(focus.level().getServer()).separate(pair)) return ItemStack.EMPTY;
            boolean sound="sound".equals(key);
            return replace(focus.stack(),JsonTraitPaperItem.createNativeSkillPaper(pair.trackKey(!sound),pair.source),
                    JsonTraitPaperItem.createNativeSkillPaper(pair.trackKey(sound),pair.source));
        }
        var spec=parts(focus.stack());
        if (spec==null || !"cues".equals(key) && !"effect".equals(key)) return ItemStack.EMPTY;
        String name=StackData.getTag(focus.stack()).getString(TAG_SOURCE_NAME);
        var pair=SkillLedger.get(focus.level().getServer()).create(ConceptRules.key(focus.stack()),name);
        if (pair==null) return ItemStack.EMPTY;
        var cues=JsonTraitPaperItem.createNativeSkillPaper(pair.key(true),name);
        var effect=JsonTraitPaperItem.createNativeSkillPaper(pair.key(false),name);
        boolean takeCues="cues".equals(key);
        return replace(focus.stack(),takeCues?effect:cues,takeCues?cues:effect);
    }

    static boolean split(String kind) { return FORM.equals(kind) || EFFECT.equals(kind); }

    static boolean cast(ServerLevel level, LivingEntity caster, LivingEntity target,
                        String kind, String param, Vec3 eye, Vec3 look) {
        int p=param.indexOf('/');
        if (p<1 || !split(kind)) return false;
        var type=param.substring(0,p);
        boolean blockBreath=!caster.isAddedToLevel() && (type.equals("dragon_breath")
                || param.startsWith("sound/dragon_breath/") || param.startsWith("particles/dragon_breath/"));
        int cooldown=caster instanceof Player || blockBreath ? 20 : 60;
        if (type.equals("sound") || type.equals("particles")) {
            if (!FORM.equals(kind)) return false;
            boolean sound=type.equals("sound");
            Mode track=sound ? Mode.SOUND : Mode.PARTICLES;
            return SkillLedger.get(level.getServer()).playTrack(param,sound,level.getGameTime(),
                    cooldown,original->{
                int separator=original.indexOf('/');
                if (separator<1) return false;
                String payload=original.substring(separator+1);
                return switch(original.substring(0,separator)) {
                    case "dragon_breath" -> RealModVfxSkillEngine.castBreathChannel(level,caster,target,payload,eye,look,track);
                    case KnifeCombatMemory.STRIKE -> KnifeCombatMemory.castStrike(level,caster,target,payload,track);
                    case KnifeCombatMemory.VOLLEY -> KnifeCombatMemory.fireWave(level,caster,target,payload,eye,look,-1,track);
                    default -> false;
                };
            });
        }
        var value=SkillPairBook.plain(param.substring(p+1));
        Mode mode=FORM.equals(kind)?Mode.CUES:Mode.EFFECT;
        return SkillPairBook.cast(level,param,mode==Mode.CUES,cooldown,()-> switch (type) {
            case "dragon_breath" -> SkillAssessment.installedDragon(value) && RealModVfxSkillEngine.castBreathChannel(level,caster,target,value,eye,look,mode);
            case KnifeCombatMemory.STRIKE -> KnifeCombatMemory.castStrike(level,caster,target,value,mode);
            case KnifeCombatMemory.VOLLEY -> KnifeCombatMemory.fireWave(level,caster,target,value,eye,look,-1,mode);
            default -> false;
        });
    }
}

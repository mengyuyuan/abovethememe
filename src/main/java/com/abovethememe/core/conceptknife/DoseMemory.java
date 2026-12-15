package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/** The existing permanent-effect map controls renewal. Keep the original
 * dose separately so a later cut or change of trigger can recover it. */
public final class DoseMemory {
    private static final String KEY="abovethememe:borrowed_doses";
    // A renewal is a temporary projection of one paper. The recipient may
    // have no paper of its own. Keep provenance across a chunk reload and
    // distinguish a new potion instance of the same type while loaded.
    private static final String MARKS="abovethememe:dose_renewals";
    private static final Map<LivingEntity,Map<String,WeakReference<MobEffectInstance>>> LIVE=new WeakHashMap<>();
    private DoseMemory() {}

    public static boolean install(LivingEntity target,String id,CompoundTag paper,MobEffectInstance initial) {
        var cap=SeveredCapabilityProvider.get(target).orElse(null);
        if (cap==null || cap.getBorrowedPermanentEffects().containsKey(id)) return false;
        cap.putBorrowedPermanentEffect(id,initial.getAmplifier());
        remember(target,id,paper);
        renew(target,id,initial);
        SeveredCapabilityProvider.syncToPersistentData(target,cap);
        ConceptKnifeDispatcher.syncSever(target);
        return true;
    }

    private static UUID source(LivingEntity target,String id,MobEffectInstance active) {
        if (active==null || !active.isAmbient() || active.isVisible() || active.showIcon()
                || active.getDuration()<=0 || active.getDuration()>120) return null;
        var mark=target.getPersistentData().getCompound(MARKS).getCompound(id);
        if (mark.hasUUID("source")) {
            if (mark.getInt("amp")!=active.getAmplifier()) return null;
            var live=LIVE.get(target);
            if (live!=null && live.containsKey(id) && live.get(id).get()!=active) return null;
            return mark.getUUID("source");
        }
        // Pre-upgrade saves have only the amplifier, with no paper or source mark.
        var data=FollowRules.body(target,false);
        if (data!=null && data.getCompound(KEY).contains(id)) return null;
        var cap=SeveredCapabilityProvider.get(target).orElse(null);
        var amp=cap==null ? null : cap.getBorrowedPermanentEffects().get(id);
        return amp!=null && amp==active.getAmplifier() ? target.getUUID() : null;
    }

    static boolean renewal(LivingEntity target,String id,MobEffectInstance active) {
        return source(target,id,active)!=null;
    }

    static void renew(LivingEntity target,String id,MobEffectInstance sample) {
        var to=recipient(target,id);
        if (to==null) return;
        var current=to.getEffect(sample.getEffect());
        if (current!=null && current.getAmplifier()>=sample.getAmplifier()) {
            // Do not extend or hide an independent potion and then sell it as a renewal.
            if (current.getAmplifier()>sample.getAmplifier() || !renewal(to,id,current)) return;
        }
        if (!to.addEffect(sample)) return;
        var active=to.getEffect(sample.getEffect());
        if (active==null || active.getAmplifier()!=sample.getAmplifier()) return;
        var data=to.getPersistentData();
        var marks=data.getCompound(MARKS);
        var mark=marks.getCompound(id);
        if (!mark.hasUUID("source") || !target.getUUID().equals(mark.getUUID("source"))
                || mark.getInt("amp")!=active.getAmplifier()) {
            mark.putUUID("source",target.getUUID());
            mark.putInt("amp",active.getAmplifier());
            marks.put(id,mark);
            data.put(MARKS,marks);
        }
        var live=LIVE.computeIfAbsent(to,ignored->new HashMap<>());
        if (!live.containsKey(id) || live.get(id).get()!=active) live.put(id,new WeakReference<>(active));
    }

    private static void clearRenewal(LivingEntity target,String id,int amp) {
        releaseRecipient(target,id,memory(target,id));
        clearRenewal(target,id,amp,target.getUUID());
    }

    private static void clearRenewal(LivingEntity target,String id,int amp,UUID owner) {
        var sample=CarrierEffects.read(new CompoundTag(),id);
        if (sample==null) return;
        var active=target.getEffect(sample.getEffect());
        if (active!=null && active.getAmplifier()==amp && owner.equals(source(target,id,active)))
            target.removeEffect(sample.getEffect());
        var marks=target.getPersistentData().getCompound(MARKS);
        var mark=marks.getCompound(id);
        if (!mark.hasUUID("source") || !owner.equals(mark.getUUID("source"))) return;
        marks.remove(id);
        if (marks.isEmpty()) target.getPersistentData().remove(MARKS);
        var live=LIVE.get(target);
        if (live!=null) live.remove(id);
    }

    public static void remember(LivingEntity target,String id,CompoundTag paper) {
        // FollowRules.body uses Player.PERSISTED_NBT_TAG for death and dimension clones.
        var data=FollowRules.body(target,true);
        var doses=data.getCompound(KEY);
        var tag=BlockSkillGrafts.sanitize(paper);
        RecipientRoutes.set(tag,RecipientRoutes.mode(paper));
        if (EffectRoutes.isEffect(tag) && id.equals(tag.getString(TAG_EFFECT_ID))) doses.put(id,tag);
        else doses.remove(id);
        if (doses.isEmpty()) data.remove(KEY);
        else data.put(KEY,doses);
    }

    private static CompoundTag original(LivingEntity target,String id,int amp) {
        var key=ResourceLocation.tryParse(id);
        if (key==null) return null;
        var data=FollowRules.body(target,false);
        if (data!=null && data.contains(KEY)) {
            var tag=BlockSkillGrafts.sanitize(data.getCompound(KEY).getCompound(id));
            if (EffectRoutes.isEffect(tag) && id.equals(tag.getString(TAG_EFFECT_ID))
                    && amp==tag.getInt(TAG_EFFECT_AMP)) return tag;
        }
        // Saves made before the dose record only stored the amplifier.
        return ConceptRules.data(createEffectTraitPaper(key,amp,400,target.getDisplayName().getString()));
    }

    private static void remove(LivingEntity target,ISeveredCapability cap,CompoundTag tag) {
        String id=tag.getString(TAG_EFFECT_ID);
        clearRenewal(target,id,tag.getInt(TAG_EFFECT_AMP));
        cap.removeBorrowedPermanentEffect(id);
        var data=FollowRules.body(target,false);
        if (data!=null && data.contains(KEY)) {
            var doses=data.getCompound(KEY);
            doses.remove(id);
            if (doses.isEmpty()) data.remove(KEY);
        }
    }

    static ItemStack take(LivingEntity target,ISeveredCapability cap,String id) {
        var amp=cap.getBorrowedPermanentEffects().get(id);
        if (amp==null) return ItemStack.EMPTY;
        var tag=original(target,id,amp);
        if (tag==null) return ItemStack.EMPTY;
        var paper=new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        ConceptRules.replace(paper,tag);
        remove(target,cap,tag);
        return paper;
    }

    private static CompoundTag memory(LivingEntity holder,String id) {
        var data=FollowRules.body(holder,false);
        return data==null ? null : data.getCompound(KEY).getCompound(id);
    }

    private static CompoundTag editable(LivingEntity holder,String id,int amp) {
        var tag=original(holder,id,amp);
        var stored=memory(holder,id);
        if (tag!=null && stored!=null) RecipientRoutes.set(tag,RecipientRoutes.mode(stored));
        return tag;
    }

    private static LivingEntity recipient(LivingEntity holder,String id) {
        var tag=memory(holder,id);
        if (tag==null) return holder;
        int role=RecipientRoutes.mode(tag);
        if (role==RecipientRoutes.ORIGINAL || role==RecipientRoutes.SELF) return holder;
        var other=role==RecipientRoutes.OTHER || role==RecipientRoutes.OWNER ? RecipientRoutes.opponent(holder) : null;
        var to=RecipientRoutes.resolve(role,holder,other,null);
        if (!EffectRoutes.allowed(holder,to,tag)) to=null;
        if (tag.hasUUID("recipient") && (to==null || !tag.getUUID("recipient").equals(to.getUUID())))
            releaseRecipient(holder,id,tag);
        if (to!=null && to!=holder && !tag.hasUUID("recipient")) tag.putUUID("recipient",to.getUUID());
        return to;
    }

    private static void releaseRecipient(LivingEntity holder,String id,CompoundTag tag) {
        if (tag==null || !tag.hasUUID("recipient")
                || !(holder.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        if (level.getEntity(tag.getUUID("recipient")) instanceof LivingEntity other)
            clearRenewal(other,id,tag.getInt(TAG_EFFECT_AMP),holder.getUUID());
        tag.remove("recipient");
    }

    private static MobEffectInstance initial(CompoundTag paper) {
        var sample=CarrierEffects.read(paper,"");
        return sample==null ? null : new MobEffectInstance(sample.getEffect(),120,sample.getAmplifier(),true,false);
    }

    static boolean restore(LivingEntity holder,CompoundTag paper) {
        var sample=initial(paper);
        return sample!=null && install(holder,paper.getString(TAG_EFFECT_ID),paper,sample);
    }

    private static String token(String id,CompoundTag tag) {
        return "body/"+id.replace(':','.')+"/"+Integer.toUnsignedString(tag.hashCode(),36);
    }

    static void listDoses(Focus f,List<EffectRoutes.Source> out) {
        if (!(f.target() instanceof LivingEntity target) || !ConceptKnifeDispatcher.canConceptKnifeCut(f.actor(),target)) return;
        SeveredCapabilityProvider.get(target).ifPresent(cap->cap.getBorrowedPermanentEffects().forEach((id,amp)->{
            var tag=editable(target,id,amp);
            if (tag!=null && CarrierEffects.read(tag,id)!=null) out.add(new EffectRoutes.Source(token(id,tag),tag,-3));
        }));
    }

    static boolean rerouteDose(Focus f,String token,CompoundTag tag) {
        if (!(f.target() instanceof LivingEntity target) || !ConceptKnifeDispatcher.canConceptKnifeCut(f.actor(),target)
                || !EffectRoutes.isEffect(tag)) return false;
        var cap=SeveredCapabilityProvider.get(target).orElse(null);
        String id=tag.getString(TAG_EFFECT_ID);
        var amp=cap==null ? null : cap.getBorrowedPermanentEffects().get(id);
        if (amp==null) return false;
        var source=editable(target,id,amp);
        if (source==null || !token(id,source).equals(token)
                || !BlockSkillGrafts.sanitize(source).equals(BlockSkillGrafts.sanitize(tag))) return false;
        if (TriggerRoutes.mode(tag)==TriggerRoutes.DEFAULT) {
            var sample=initial(tag);
            if (sample==null) return false;
            // Only the destination changed. Keep the original permanent grant and its renewal clock.
            clearRenewal(target,id,amp);
            remember(target,id,tag);
            renew(target,id,sample);
            return true;
        }
        if (!EffectRoutes.migrate(f,tag,true,null)) return false;
        remove(target,cap,source);
        SeveredCapabilityProvider.syncToPersistentData(target,cap);
        ConceptKnifeDispatcher.syncSever(target);
        return true;
    }
}

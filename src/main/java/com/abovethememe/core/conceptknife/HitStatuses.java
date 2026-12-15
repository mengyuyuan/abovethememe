package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/** Identify effects by registry name and participant, never by a numeric ID,
 * entity UUID or display name. One callback may apply the same effect to both. */
public final class HitStatuses {
    private HitStatuses() {}

    static String slot(boolean self,String id) { return (self ? "user/" : "target/")+id; }

    static String slot(ListTag rows) {
        if (rows.isEmpty()) return "";
        var row=rows.getCompound(0);
        return slot(row.getBoolean("self"),row.getString(TAG_EFFECT_ID));
    }

    static String title(String slot) {
        String id=slot.substring(slot.indexOf('/')+1);
        return (slot.startsWith("user/") ? "自身" : "目标")+" · ["+id+"]";
    }

    // The server's language may differ from the player's. Resolve only our
    // bracketed registry token at display/search time, including detached sheets.
    public static String localTitle(String key,String title) {
        if (key==null || !key.startsWith(ToolRatings.PREFIX)) return title;
        String path=key.substring(ToolRatings.PREFIX.length());
        if (key.startsWith(ToolRatings.EDIT)) path=key.substring(ToolRatings.EDIT.length());
        var part=Part.parse(path.startsWith("take/") ? path.substring(5) : path);
        if (part==null || part.channel()!=Part.STATUS) return title;
        int start=title.indexOf(" · [");
        if (start<0) return title;
        start+=3;
        int end=title.indexOf(']',start);
        if (end<0) return title;
        String id=title.substring(start+1,end);
        var location=ResourceLocation.tryParse(id);
        var effect=location==null ? null : BuiltInRegistries.MOB_EFFECT.get(location);
        String name=effect==null ? id : effect.getDisplayName().getString();
        if (effect!=null && name.equals(effect.getDescriptionId())) name=id;
        return title.substring(0,start)+name+title.substring(end+1);
    }

    static String describe(ListTag rows) {
        var row=rows.getCompound(0);
        var effect=CarrierEffects.read(row,"");
        if (effect==null) return row.getString(TAG_EFFECT_ID)+" 暂时缺少对应模组，仍可取回。";
        return (effect.getAmplifier()+1)+" 级 · "+CarrierEffects.durationLabel(effect)
                +(rows.size()>1 ? "，共 "+rows.size()+" 次" : "")+"。"+row.getString(TAG_EFFECT_ID)+"。";
    }

    static void record(CompoundTag sample,String slot,boolean self,String id,
                       MobEffectInstance effect,boolean forced,Entity source,LivingEntity user) {
        var row=new CompoundTag();
        row.putString(TAG_EFFECT_ID,id);
        row.putInt(TAG_EFFECT_DUR,effect.getDuration());
        row.putInt(TAG_EFFECT_AMP,effect.getAmplifier());
        CarrierEffects.appearance(row,effect);
        if (self) row.putBoolean("self",true);
        if (forced) row.putBoolean("forced",true);
        if (source!=null) row.putString("source",source==user ? "user" : "target");
        var bySlot=sample.getCompound(Part.STATUS.name);
        var actions=bySlot.getList(slot,Tag.TAG_COMPOUND);
        actions.add(row);
        bySlot.put(slot,actions);
        sample.put(Part.STATUS.name,bySlot);
    }

    static boolean valid(ListTag rows) {
        var first=rows.getCompound(0);
        String id=first.getString(TAG_EFFECT_ID);
        var key=ResourceLocation.tryParse(id);
        if (key==null || !id.equals(key.toString())) return false;
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            if (!id.equals(row.getString(TAG_EFFECT_ID)) || row.getBoolean("self")!=first.getBoolean("self")
                    || row.getInt(TAG_EFFECT_DUR)<MobEffectInstance.INFINITE_DURATION || row.getInt(TAG_EFFECT_DUR)==0
                    || row.getInt(TAG_EFFECT_AMP)<0 || row.getInt(TAG_EFFECT_AMP)>255) return false;
        }
        return true;
    }

    static boolean apply(ListTag rows,LivingEntity user,LivingEntity target,boolean directed) {
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            var effect=CarrierEffects.read(row,"");
            if (effect==null) return false; // Keep the paper recoverable when a registry entry is missing.
            var recipient=!directed && row.getBoolean("self") ? user : target;
            if (EffectRoutes.isEffect(row)) {
                // Instant effects have a different native callback. Never queue them for a second tick.
                if (!EffectRoutes.allowed(user,recipient,row)) return false;
                CarrierEffects.apply(user,recipient,effect);
                continue;
            }
            Entity from=switch (row.getString("source")) {
                case "user" -> user;
                case "target" -> target;
                default -> null;
            };
            if (row.getBoolean("forced")) recipient.forceAddEffect(effect,from);
            else recipient.addEffect(effect,from);
        }
        return true;
    }
}

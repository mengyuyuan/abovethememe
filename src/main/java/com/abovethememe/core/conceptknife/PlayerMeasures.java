package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/** An exact match can teach a reversible operation instead of paying for an
 * identical value. Keep the original measure on the skill for later removal. */
public final class PlayerMeasures {
    private static final String DOWN="gravity_flip|down|重力翻面";
    private static final String UP="gravity_flip|up|重力翻面";
    private static final String HEIGHT="height_recall|normal|恢复标准身高";

    private PlayerMeasures() {}

    static boolean skill(String key) { return DOWN.equals(key) || UP.equals(key) || HEIGHT.equals(key); }

    static boolean learnDirection(ServerPlayer player,ItemStack paper,int direction) {
        return learn(player,direction==0?DOWN:UP,ConceptRules.data(paper));
    }

    public static boolean rememberHeight(ServerPlayer player,CompoundTag paper) {
        return learn(player,HEIGHT,paper);
    }

    private static boolean learn(ServerPlayer player,String key,CompoundTag paper) {
        var cap=SeveredCapabilityProvider.get(player).orElse(null);
        if (cap==null || cap.getBorrowedActiveSkills().contains(key)) return false;
        if (!HEIGHT.equals(key) && (cap.getBorrowedActiveSkills().contains(UP)
                || cap.getBorrowedActiveSkills().contains(DOWN))) return false;
        EntityReturn.lend(cap,"active_skill:"+key,paper);
        cap.addBorrowedActiveSkill(key);
        ConceptKnifeDispatcher.syncAndPersist(player,cap);
        return true;
    }

    private static boolean canFlip(LivingEntity player,ISeveredCapability cap) {
        return !cap.hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS)
                && !cap.hasBorrowedTrait(ISeveredCapability.TRAIT_PHYSICS)
                && !player.isNoGravity() && GravityAxis.attribute(player)!=null
                && GravityAxis.state(player)!=DirectionRules.MISSING;
    }

    static boolean cast(ServerPlayer player,String key) {
        var cap=SeveredCapabilityProvider.get(player).orElse(null);
        if (cap==null || !cap.getBorrowedActiveSkills().contains(key) || !skill(key)) return false;
        if (HEIGHT.equals(key)) {
            float before=cap.getCustomScaleFactor();
            if (Math.abs(before-1f)<.0001f || cap.hasSeveredKey("bio:"+EntityConceptRulesHandler.BIO_SCALE)) return false;
            EntityConceptRulesHandler.applyCustomScale(player,1f);
            return cap.getCustomScaleFactor()!=before;
        }
        if (!canFlip(player,cap)) return false;
        GravityAxis.set(player,GravityAxis.state(player)==0 ? DirectionRules.REVERSE : 0);
        return true;
    }

    static ItemStack take(LivingEntity player,ISeveredCapability cap,String key,String source) {
        if (HEIGHT.equals(key)) return JsonTraitPaperItem.createScaleConceptPaper(1f,
                EntityConceptRulesHandler.getUnscaledHeight(player),source);
        int original=UP.equals(key) ? DirectionRules.REVERSE : 0;
        if (canFlip(player,cap)) GravityAxis.set(player,original);
        return DirectionRules.vertical(original);
    }
}

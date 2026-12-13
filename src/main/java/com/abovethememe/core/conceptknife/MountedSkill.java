package com.abovethememe.core.conceptknife;

import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static com.abovethememe.core.conceptknife.NativeMobMechanicEngine.*;

/** Mounted triggers use the same species check, cast path and cooldown as an inherited ability. */
public final class MountedSkill {
    private MountedSkill() {}
    private static final String NEXT="abovethememe:horse_breath_ready";

    public static boolean breath(ServerLevel level,LivingEntity mount,ServerPlayer rider) {
        long now=level.getGameTime();
        var payment=rider.getMainHandItem();
        if (!payment.is(Items.DRAGON_BREATH) || payment.isEmpty() || rider.getVehicle()!=mount
                || rider.level()!=level || rider.isSpectator() || !rider.isAlive() || mount.level()!=level
                || !mount.isAlive() || mount.isSpectator() || mount.getFirstPassenger()!=rider
                || mount.getPersistentData().getLong(NEXT)>now
                || rider.getPersistentData().getLong(TAG_SKILL_COOLDOWN)>now
                || mount.getPersistentData().getLong(LivingSkillActivation.COOLDOWN)>now
                || WorldConceptHandler.isInsideActiveTimeStop(level,rider)
                || WorldConceptHandler.isInsideActiveTimeStop(level,mount)
                || SeveredCapabilityProvider.get(mount).map(cap->cap.getTimeFreezeTicks()>0).orElse(false)
                || com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider.get(rider)
                        .map(cap->cap.isFullyTransformed()).orElse(false)
                || SeveredCapabilityProvider.get(rider).map(cap->cap.getTimeFreezeTicks()>0).orElse(false)
                || VoidPrisonManager.isImprisoned(mount.getUUID()) || VoidPrisonManager.isImprisoned(rider.getUUID())
                || hasSeveredActiveSkillPrefix(mount,"dragon_breath")
                || hasSeveredActiveSkillPrefix(rider,"dragon_breath")) return false;
        String spec="dragon_breath|"+BuiltInRegistries.ENTITY_TYPE.getKey(mount.getType())+"|骑乘吐息";
        // Fully transformed mounts cannot attack. The rider aims and owns the cast,
        // so ordinary player combat and team checks still apply to every wave.
        if (!SkillAssessment.originalBreath(spec,mount) || !castSkillFromHost(level,rider,null,spec)) return false;

        mount.getPersistentData().putLong(LivingSkillActivation.COOLDOWN,now+100);
        mount.getPersistentData().putLong(NEXT,now+100);
        rider.getPersistentData().putLong(TAG_SKILL_COOLDOWN,now+100);
        if (!rider.getAbilities().instabuild) {
            payment.shrink(1);
            var empty=new ItemStack(Items.GLASS_BOTTLE);
            if (payment.isEmpty()) rider.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,empty);
            else if (!rider.getInventory().add(empty)) rider.drop(empty,false);
            rider.getInventory().setChanged();
        }
        return true;
    }
}

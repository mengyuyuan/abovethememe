package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class ToolWorkHooks {
    private ToolWorkHooks() {}

    static boolean supports(ItemStack source,String name) {
        return source.getItem().canPerformAction(source,ToolAction.get(name));
    }

    static net.minecraft.resources.ResourceLocation statusId(net.minecraft.world.effect.MobEffectInstance effect) {
        return net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect());
    }

    @SubscribeEvent(priority=EventPriority.LOW)
    public static void hitSound(PlayLevelSoundEvent event) {
        var media=HitEffects.media();
        if (media==null || event.isCanceled() || event.getLevel()!=media.level()
                || event.getSound()==null || !event.getSound().isBound()) return;
        var actor=event instanceof PlayLevelSoundEvent.AtEntity at ? at.getEntity() : null;
        var point=event instanceof PlayLevelSoundEvent.AtPosition at ? at.getPosition()
                : actor==null ? null : actor.position();
        if (media.sound(actor,point,event.getSound().value(),event.getSource(),
                event.getNewVolume(),event.getNewPitch())) event.setCanceled(true);
    }

    static void ignite(LivingEntity victim,float seconds) {
        victim.setSecondsOnFire((int)seconds);
    }

    static void hit(ItemStack stack,LivingEntity target,LivingEntity attacker) {
        HitEffects.call(stack,attacker,target,false,()->stack.getItem().hurtEnemy(stack,target,attacker));
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void modify(BlockEvent.BlockToolModificationEvent event) {
        if (ToolWork.deny(event.getHeldItemStack(),event.getToolAction().name())) event.setCanceled(true);
    }
}

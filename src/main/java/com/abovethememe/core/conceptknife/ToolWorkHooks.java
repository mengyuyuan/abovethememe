package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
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

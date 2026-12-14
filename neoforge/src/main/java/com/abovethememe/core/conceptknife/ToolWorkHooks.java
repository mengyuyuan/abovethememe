package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class ToolWorkHooks {
    private ToolWorkHooks() {}

    static boolean supports(ItemStack source,String name) {
        return source.getItem().canPerformAction(source,ItemAbility.get(name));
    }

    // 1.21 moved normal tool wear into a second callback. A virtual item has
    // no outer Player.attack to finish that step for us.
    static void wholeHit(ItemStack stack,LivingEntity target,LivingEntity attacker) {
        if (attacker instanceof net.minecraft.world.entity.player.Player player) {
            if (stack.hurtEnemy(target,player) && !stack.isEmpty()) stack.postHurtEnemy(target,player);
        } else hit(stack,target,attacker);
    }

    static net.minecraft.resources.ResourceLocation statusId(net.minecraft.world.effect.MobEffectInstance effect) {
        return net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect().value());
    }

    static void ignite(LivingEntity victim,float seconds) {
        victim.igniteForSeconds(seconds);
    }

    static void hit(ItemStack stack,LivingEntity target,LivingEntity attacker) {
        var item=stack.getItem();
        if (HitEffects.call(stack,attacker,target,false,()->item.hurtEnemy(stack,target,attacker)) && !stack.isEmpty() && stack.is(item))
            item.postHurtEnemy(stack,target,attacker);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void modify(BlockEvent.BlockToolModificationEvent event) {
        if (ToolWork.deny(event.getHeldItemStack(),event.getItemAbility().name())) event.setCanceled(true);
    }
}

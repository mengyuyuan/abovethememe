package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class ToolWorkHooks {
    private ToolWorkHooks() {}

    static void wear(ItemStack stack,int amount,LivingEntity actor,net.minecraft.world.entity.EquipmentSlot slot) {
        stack.hurtAndBreak(amount,actor,slot);
    }

    static final Class<?> PARTICLE_HOLDER=net.neoforged.neoforge.registries.DeferredHolder.class;

    static Object particleValue(Object value) {
        return value instanceof net.neoforged.neoforge.registries.DeferredHolder<?,?> entry
                && entry.getClass()==PARTICLE_HOLDER && entry.isBound() ? entry.value() : null;
    }

    @SubscribeEvent
    public static void track(net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking e) {
        if (e.getEntity() instanceof net.minecraft.server.level.ServerPlayer p) FlightVisuals.tracking(p,e.getTarget());
    }

    static boolean borrowedSwing(ItemStack item,LivingEntity user,net.minecraft.world.InteractionHand hand) {
        return UseEmissions.gesture(item,user,UseEmissions.Gesture.SWING,null,null,
                ()->item.onEntitySwing(user,hand));
    }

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

    // These doses already have their own chance, component or potion paper.
    // Do not turn a lucky roll into an extra guaranteed effect.
    static java.util.Set<String> listedDoses(ItemStack stack,LivingEntity eater) {
        var ids=new java.util.HashSet<String>();
        java.util.function.Consumer<net.minecraft.world.effect.MobEffectInstance> add=effect->{
            var id=effect==null ? null : statusId(effect);
            if (id!=null) ids.add(id.toString());
        };
        var food=stack.getFoodProperties(eater);
        if (food!=null) for (var pair:food.effects()) add.accept(pair.effect());
        com.abovethememe.port.PotionUtils.getMobEffects(stack).forEach(add);
        return ids;
    }

    static net.minecraft.resources.ResourceLocation statusId(net.minecraft.world.effect.MobEffectInstance effect) {
        return net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect().value());
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void projectileLaunch(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide && !event.loadedFromDisk() && !event.isCanceled()
                && event.getEntity() instanceof net.minecraft.world.entity.projectile.Projectile shot)
            LandingGrants.launched(shot);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void projectileImpact(ProjectileImpactEvent event) {
        var shot=event.getProjectile();
        if (shot.level().isClientSide || event.isCanceled()) return;
        FlightImpact.collision(shot,event.getRayTraceResult());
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

    static double meleeReach(LivingEntity user) {
        return user instanceof net.minecraft.world.entity.player.Player p ? p.entityInteractionRange() : 3.0;
    }

    static void ignite(LivingEntity victim,float seconds) {
        victim.igniteForSeconds(seconds);
    }

    static void hit(ItemStack stack,LivingEntity target,LivingEntity attacker) {
        var item=stack.getItem();
        HitEffects.call(stack,attacker,target,false,()->{
            boolean hit=item.hurtEnemy(stack,target,attacker);
            if (hit && !stack.isEmpty() && stack.is(item)) item.postHurtEnemy(stack,target,attacker);
            return hit;
        });
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void modify(BlockEvent.BlockToolModificationEvent event) {
        if (ToolWork.deny(event.getHeldItemStack(),event.getItemAbility().name())) event.setCanceled(true);
    }
}

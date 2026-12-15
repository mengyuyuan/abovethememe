package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.common.ToolAction;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class ToolWorkHooks {
    private ToolWorkHooks() {}

    static void wear(ItemStack stack,int amount,LivingEntity actor,net.minecraft.world.entity.EquipmentSlot slot) {
        stack.hurtAndBreak(amount,actor,living->living.broadcastBreakEvent(slot));
    }

    static final Class<?> PARTICLE_HOLDER=net.minecraftforge.registries.RegistryObject.class;

    static Object particleValue(Object value) {
        return value instanceof net.minecraftforge.registries.RegistryObject<?> entry && entry.isPresent()
                ? entry.get() : null;
    }

    @SubscribeEvent
    public static void track(net.minecraftforge.event.entity.player.PlayerEvent.StartTracking e) {
        if (e.getEntity() instanceof net.minecraft.server.level.ServerPlayer p) FlightVisuals.tracking(p,e.getTarget());
    }

    static boolean borrowedSwing(ItemStack item,LivingEntity user,net.minecraft.world.InteractionHand hand) {
        return UseEmissions.gesture(item,user,UseEmissions.Gesture.SWING,null,null,
                ()->item.onEntitySwing(user));
    }

    static boolean supports(ItemStack source,String name) {
        return source.getItem().canPerformAction(source,ToolAction.get(name));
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
        if (food!=null) for (var pair:food.getEffects()) add.accept(pair.getFirst());
        net.minecraft.world.item.alchemy.PotionUtils.getMobEffects(stack).forEach(add);
        return ids;
    }

    static net.minecraft.resources.ResourceLocation statusId(net.minecraft.world.effect.MobEffectInstance effect) {
        return net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect());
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
        // Only arrows still run onHit when Forge stops a piercing shot here.
        var result=event.getImpactResult();
        if (result==ProjectileImpactEvent.ImpactResult.DEFAULT
                || result==ProjectileImpactEvent.ImpactResult.STOP_AT_CURRENT && shot instanceof AbstractArrow)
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
        return user instanceof net.minecraft.world.entity.player.Player p ? p.getEntityReach() : 3.0;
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

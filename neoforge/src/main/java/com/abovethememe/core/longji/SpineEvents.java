package com.abovethememe.core.longji;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.registry.ModEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.EventPriority;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import com.abovethememe.port.Port;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import java.util.UUID;

@EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class SpineEvents {
    private SpineEvents() {}

    static CompoundTag pack(ItemStack item) {
        return (CompoundTag)item.save(Port.registries());
    }

    static ItemStack unpack(CompoundTag tag) {
        return ItemStack.parseOptional(Port.registries(),tag);
    }

    static boolean present(AttributeInstance stat,UUID id) {
        return stat!=null && Port.getModifier(stat,id)!=null;
    }

    static boolean amount(AttributeInstance stat,UUID id,double amount) {
        return modifier(stat,id,amount,amount!=0);
    }

    static boolean modifier(AttributeInstance stat,UUID id,double amount,boolean enabled) {
        if(stat==null) return false;
        var current=Port.getModifier(stat,id);
        if(current==null ? !enabled : enabled && current.amount()==amount) return false;
        if(current!=null) Port.removeModifier(stat,id);
        if(enabled) stat.addTransientModifier(Port.modifier(id,"Dragon Spine",amount,AttributeModifier.Operation.ADD_VALUE));
        return true;
    }

    @SubscribeEvent public static void tick(PlayerTickEvent.Post e) {
        Player player=e.getEntity();
        if(player instanceof ServerPlayer p) SpineBody.tick(p);
        else if(player.level().isClientSide) SpineBody.syncSize(player);
    }

    @SubscribeEvent public static void join(PlayerEvent.PlayerLoggedInEvent e) {
        if(e.getEntity() instanceof ServerPlayer p) SpineBody.update(p);
    }

    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if(e.getEntity() instanceof ServerPlayer p) SpineBody.update(p);
    }

    @SubscribeEvent public static void leave(PlayerEvent.PlayerLoggedOutEvent e) {
        if(e.getEntity() instanceof ServerPlayer p) SpineBody.leave(p);
    }

    @SubscribeEvent public static void clone(PlayerEvent.Clone e) {
        if(e.getEntity() instanceof ServerPlayer p) SpineBody.clone(e.getOriginal(),p,e.isWasDeath());
    }

    @SubscribeEvent public static void departed(EntityLeaveLevelEvent e) {
        if(!e.getLevel().isClientSide) SpineDuel.depart(e.getEntity());
    }

    @SubscribeEvent public static void jump(LivingEvent.LivingJumpEvent e) {
        if(e.getEntity() instanceof Player p && SpineBody.giant(p))
            p.setDeltaMovement(p.getDeltaMovement().add(0,.48,0));
    }

    @SubscribeEvent public static void land(LivingFallEvent e) {
        if(e.getDistance()>=4 && e.getEntity() instanceof ServerPlayer p && SpineBody.charged(p)
                && !p.isPassenger() && DragonSpine.stomp(p,e.getDistance())) e.setCanceled(true);
    }

    static AttributeInstance reach(Player p) {
        return p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ENTITY_INTERACTION_RANGE);
    }

    static boolean mindless(Player p) {
        return p.hasEffect(ModEffects.MINDLESS);
    }

    static void frenzy(Player p,boolean active) {
        if(active) p.addEffect(new MobEffectInstance(ModEffects.MINDLESS,-1,0,false,false,true));
        else p.removeEffect(ModEffects.MINDLESS);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void size(EntityEvent.Size event) {
        if(event.getEntity() instanceof Player p && SpineBody.enlarged(p)) {
            var size=event.getNewSize();
            event.setNewSize(size.scale(SpineForm.BODY_SCALE).withEyeHeight(size.eyeHeight()*SpineForm.BODY_SCALE));
        }
    }

    @SubscribeEvent public static void hit(AttackEntityEvent e) {
        if(e.getEntity() instanceof ServerPlayer p) DragonSpine.punch(p,e.getTarget());
    }

    @SubscribeEvent public static void block(PlayerInteractEvent.LeftClickBlock e) {
        if(e.getAction()==PlayerInteractEvent.LeftClickBlock.Action.START && e.getEntity() instanceof ServerPlayer p)
            DragonSpine.punch(p,null);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void item(PlayerInteractEvent.RightClickItem e) {
        if(SpineCombat.meleeOnly(e.getEntity()) && SpineCombat.ranged(e.getItemStack())) {
            e.setCancellationResult(InteractionResult.FAIL);
            e.setCanceled(true);
        }
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void useOn(PlayerInteractEvent.RightClickBlock e) {
        if(SpineCombat.meleeOnly(e.getEntity()) && SpineCombat.ranged(e.getItemStack()))
            e.setUseItem(net.neoforged.neoforge.common.util.TriState.FALSE);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void draw(LivingEntityUseItemEvent.Start e) {
        if(e.getEntity() instanceof Player p && SpineCombat.meleeOnly(p) && SpineCombat.ranged(e.getItem()))
            e.setCanceled(true);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void projectile(EntityJoinLevelEvent e) {
        if(!e.getLevel().isClientSide && !e.loadedFromDisk() && e.getEntity() instanceof Projectile shot
                && SpineCombat.denyLaunch(shot)) e.setCanceled(true);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void attacks(LivingIncomingDamageEvent e) {
        if(SpineCombat.denyDamage(e.getEntity(),e.getSource())) e.setCanceled(true);
    }
}

package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.authorbrush.FutureBook.Event;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.inventory.ChestMenu;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import static com.abovethememe.core.authorbrush.FutureLine.When.*;

@EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class FutureEvents {
    private FutureEvents() {}
    @SubscribeEvent public static void join(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) new Event(IN,p).fire();
    }
    @SubscribeEvent public static void leave(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) new Event(OUT,p).fire();
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) new Event(RESPAWN,p).fire();
    }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) new Event(DIM,p).fire();
    }
    @SubscribeEvent public static void jump(LivingEvent.LivingJumpEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && FutureBook.watching(p)) new Event(JUMP,p).fire();
    }
    @SubscribeEvent public static void opened(PlayerContainerEvent.Open e) {
        if (e.getEntity() instanceof ServerPlayer p && e.getContainer() instanceof ChestMenu)
            new Event(CHEST,p).with(e.getContainer()).fire();
    }
    @SubscribeEvent public static void closed(PlayerContainerEvent.Close e) {
        if (e.getEntity() instanceof ServerPlayer p && e.getContainer() instanceof ChestMenu)
            new Event(CLOSE,p).with(e.getContainer()).fire();
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void attack(LivingDamageEvent.Pre e) {
        LivingEntity source=e.getSource().getEntity() instanceof LivingEntity living?living:null;
        float amount=e.getNewDamage();
        if (amount<=0) return;
        if (source instanceof ServerPlayer p && source!=e.getEntity() && FutureBook.watching(p)) {
            var hit=new Event(ATTACK,p).with(e.getEntity()).hit(amount,e.getSource().getMsgId());
            amount=hit.fire()?0:hit.amount;
        }
        if (amount>0 && e.getEntity() instanceof ServerPlayer p && FutureBook.watching(p)) {
            var hit=new Event(HURT,p).with(source).hit(amount,e.getSource().getMsgId());
            amount=hit.fire()?0:hit.amount;
        }
        if (amount!=e.getNewDamage()) e.setNewDamage(amount);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void death(LivingDeathEvent e) {
        LivingEntity source=e.getSource().getEntity() instanceof LivingEntity living?living:null;
        if (e.getEntity() instanceof ServerPlayer p && FutureBook.watching(p)) {
            var end=new Event(DEATH,p).with(source).hit(0,e.getSource().getMsgId());
            if (end.fire()) {
                if (p.getHealth()<=0) p.setHealth(Math.min(1,p.getMaxHealth()));
                p.deathTime=0;
                e.setCanceled(true);
                return;
            }
        }
        if (source instanceof ServerPlayer p && source!=e.getEntity() && FutureBook.watching(p))
            new Event(KILL,p).with(e.getEntity()).hit(0,e.getSource().getMsgId()).fire();
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void dig(BlockEvent.BreakEvent e) {
        if (e.getPlayer() instanceof ServerPlayer p && FutureBook.watching(p)
                && new Event(BREAK,p).at(e.getPos(),e.getState()).with(p.getMainHandItem()).fire()) e.setCanceled(true);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void place(BlockEvent.EntityPlaceEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && FutureBook.watching(p)
                && new Event(PLACE,p).at(e.getPos(),e.getPlacedBlock()).with(p.getMainHandItem()).fire()) e.setCanceled(true);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void shoot(EntityJoinLevelEvent e) {
        if (e.loadedFromDisk() || !(e.getLevel() instanceof net.minecraft.server.level.ServerLevel)
                || !(e.getEntity() instanceof Projectile shot)
                || !(shot.getOwner() instanceof ServerPlayer p) || !FutureBook.watching(p)) return;
        if (new Event(shot instanceof AbstractArrow?SHOOT:CAST,p).shot(shot).fire()) e.setCanceled(true);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void use(PlayerInteractEvent.RightClickItem e) {
        if (e.getEntity() instanceof ServerPlayer p && FutureBook.watching(p) && !e.getItemStack().isEmpty()
                && new Event(USE,p).with(e.getItemStack()).fire()) e.setCanceled(true);
    }
    @SubscribeEvent public static void eat(LivingEntityUseItemEvent.Finish e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !FutureBook.watching(p)) return;
        String animation=e.getItem().getUseAnimation().name();
        if (animation.equals("EAT") || animation.equals("DRINK")) new Event(EAT,p).with(e.getItem()).fire();
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void toss(ItemTossEvent e) {
        if (e.getPlayer() instanceof ServerPlayer p && FutureBook.watching(p)) new Event(THROW,p).with(e.getEntity().getItem()).fire();
    }
    @SubscribeEvent public static void craft(PlayerEvent.ItemCraftedEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && FutureBook.watching(p)) new Event(CRAFT,p).with(e.getCrafting()).fire();
    }
    @SubscribeEvent public static void pickup(net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Post e) {
        if (e.getPlayer() instanceof ServerPlayer p && FutureBook.watching(p)) new Event(PICK,p).with(e.getOriginalStack()).fire();
    }
}

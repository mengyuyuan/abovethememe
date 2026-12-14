package com.abovethememe.core.egg;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.item.QuantumEggItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraftforge.event.entity.living.MobSpawnEvent.AllowDespawn;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class EggEvents {
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void ritual(PlayerInteractEvent.RightClickItem e) {
        var p = e.getEntity();
        var eggs = e.getItemStack();
        if (e.getHand() != InteractionHand.MAIN_HAND || !eggs.is(Items.EGG)
                || eggs.getCount() < 2 || !p.getOffhandItem().is(Items.ECHO_SHARD)) return;
        if (p instanceof ServerPlayer sp) EggBond.awaken(sp, eggs, p.getOffhandItem());
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
        e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void contact(PlayerInteractEvent.EntityInteract e) {
        if (!(e.getTarget() instanceof LivingEntity host) || !(e.getItemStack().getItem() instanceof QuantumEggItem)) return;
        if (e.getEntity() instanceof ServerPlayer sp) EggBond.place(sp, host, e.getItemStack());
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
        e.setCanceled(true);
    }

    @SubscribeEvent public static void mouth(LivingEntityUseItemEvent.Start event) {
        var animation = event.getItem().getUseAnimation();
        if ((animation == UseAnim.EAT || animation == UseAnim.DRINK) && EggBond.wearing(event.getEntity()))
            event.setCanceled(true);
    }

    @SubscribeEvent public static void keepHost(AllowDespawn event) {
        if (EggBond.wearing(event.getEntity())) event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
    }

    @SubscribeEvent public static void drop(EntityJoinLevelEvent e) {
        if (e.getEntity() instanceof ItemEntity item && item.getItem().getItem() instanceof QuantumEggItem)
            item.setUnlimitedLifetime();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void died(LivingDropsEvent event) { EggBond.died(event.getEntity()); }

    @SubscribeEvent public static void watch(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof LivingEntity host
                && EggBond.wearing(host))
            com.abovethememe.network.ModNetwork.sendToPlayer(viewer,
                    new com.abovethememe.network.EggMouthPacket(host.getId(),host.getUUID(),true));
    }

    @SubscribeEvent public static void arrived(PlayerEvent.PlayerLoggedInEvent event) { refresh(event); }
    @SubscribeEvent public static void moved(PlayerEvent.PlayerChangedDimensionEvent event) { refresh(event); }
    private static void refresh(PlayerEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && EggBond.wearing(p)) EggBond.mouth(p,true);
    }

    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!event.isEndConquered() && event.getEntity() instanceof ServerPlayer p) EggBond.died(p);
        refresh(event);
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) EggBond.left(sp);
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase == TickEvent.Phase.END) EggBond.tick(e.getServer());
    }
}

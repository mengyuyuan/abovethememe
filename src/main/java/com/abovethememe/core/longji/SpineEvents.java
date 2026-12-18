package com.abovethememe.core.longji;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.entity.SpineProjection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

@Mod.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID)
public final class SpineEvents {
    private SpineEvents() {}

    static CompoundTag pack(ItemStack item) {
        return item.save(new CompoundTag());
    }

    static ItemStack unpack(CompoundTag tag) {
        return ItemStack.of(tag);
    }

    static boolean present(AttributeInstance stat,UUID id) {
        return stat!=null && stat.getModifier(id)!=null;
    }

    static boolean amount(AttributeInstance stat,UUID id,double amount) {
        if(stat==null) return false;
        var current=stat.getModifier(id);
        if(current==null ? amount==0 : current.getAmount()==amount) return false;
        if(current!=null) stat.removeModifier(id);
        if(amount!=0) stat.addTransientModifier(new AttributeModifier(id,"Dragon Spine",amount,AttributeModifier.Operation.ADDITION));
        return true;
    }

    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent e) {
        if(e.phase==TickEvent.Phase.END && e.player instanceof ServerPlayer p) SpineBody.tick(p);
    }

    @SubscribeEvent public static void join(PlayerEvent.PlayerLoggedInEvent e) {
        if(e.getEntity() instanceof ServerPlayer p) SpineBody.update(p);
    }

    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if(e.getEntity() instanceof ServerPlayer p) SpineBody.update(p);
    }

    @SubscribeEvent public static void leave(PlayerEvent.PlayerLoggedOutEvent e) {
        if(e.getEntity() instanceof ServerPlayer p && p.getVehicle() instanceof SpineProjection seat) {
            p.stopRiding();
            seat.dismiss();
        }
    }

    @SubscribeEvent public static void land(LivingFallEvent e) {
        if(e.getDistance()>=4 && e.getEntity() instanceof ServerPlayer p && SpineBody.charged(p)
                && !p.isPassenger() && DragonSpine.stomp(p,e.getDistance())) e.setCanceled(true);
    }
}

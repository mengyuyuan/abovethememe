package com.abovethememe.core.longji;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.entity.SpineProjection;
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
        if(stat==null) return false;
        var current=Port.getModifier(stat,id);
        if(current==null ? amount==0 : current.amount()==amount) return false;
        if(current!=null) Port.removeModifier(stat,id);
        if(amount!=0) stat.addTransientModifier(Port.modifier(id,"Dragon Spine",amount,AttributeModifier.Operation.ADD_VALUE));
        return true;
    }

    @SubscribeEvent public static void tick(PlayerTickEvent.Post e) {
        if(e.getEntity() instanceof ServerPlayer p) SpineBody.tick(p);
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

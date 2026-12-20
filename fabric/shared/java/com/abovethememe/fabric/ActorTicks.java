package com.abovethememe.fabric;

import com.abovethememe.fabric.Events.*;
import com.abovethememe.fabric.Events.TickEvent.Phase;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;

public final class ActorTicks {
    private static final Bus BUS=Platform.EVENT_BUS;
    private ActorTicks() {}
    public static boolean before(Entity e) {
        if (GameVersion.MODERN) {
            if (BUS.post(new EntityTickEvent.Pre(e))) return true;
        } else {
            if (e instanceof Projectile && e.oob$tag().contains("abovethememe:loose_shot")) return true;
            if (e instanceof LivingEntity living && BUS.post(new LivingEvent.LivingTickEvent(living))) return true;
            if (e instanceof Player p) BUS.post(new TickEvent.PlayerTickEvent(p,Phase.START));
        }
        return false;
    }
    public static void after(Entity e) {
        if (e instanceof Player p) BUS.post(new TickEvent.PlayerTickEvent(p,Phase.END));
        if (GameVersion.MODERN) BUS.post(new EntityTickEvent.Post(e));
    }
}

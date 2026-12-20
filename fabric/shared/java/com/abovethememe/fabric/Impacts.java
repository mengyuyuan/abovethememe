package com.abovethememe.fabric;

import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;

public final class Impacts {
    private Impacts() {}
    public static boolean skip(Projectile projectile,HitResult hit) {
        if(hit==null || hit.getType()==HitResult.Type.MISS) return false;
        var event=Platform.EVENT_BUS.fire(new Events.ProjectileImpactEvent(projectile,hit));
        if(event.isCanceled() || projectile.isRemoved()) return true;
        return switch(event.getImpactResult()) {
            case STOP_AT_CURRENT_NO_DAMAGE -> {
                projectile.discard();
                yield true;
            }
            case SKIP_ENTITY -> hit.getType()==HitResult.Type.ENTITY;
            default -> false;
        };
    }
}

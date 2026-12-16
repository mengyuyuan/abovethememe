package com.abovethememe.photo;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.*;

/** Scalar appearance only. No potion ingredients, effect ids or executable stacks travel with these visuals. */
final class PhotoAlchemy {
    static final String AURA="Aura";
    static final int AMBIENT=1<<25, RGB=0xffffff;
    static boolean bottle(ItemStack stack) {
        return stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION) || stack.is(Items.POTION);
    }
    static int color(Entity entity) {
        if (entity instanceof AreaEffectCloud cloud) return cloud.getParticle().getType()==ParticleTypes.ENTITY_EFFECT?PhotoPort.mist(cloud):RGB;
        if (entity instanceof ThrownPotion potion) return PhotoPort.bottle(potion.getItem());
        if (entity instanceof ItemEntity drop && bottle(drop.getItem())) return PhotoPort.bottle(drop.getItem());
        return -1;
    }

    // A negative value marks the small waiting cloud. Keep the actual radius even while it waits.
    static int radius(AreaEffectCloud cloud) {
        int radius=Math.round(Mth.clamp(cloud.getRadius(),0,32)*1024);
        return cloud.tickCount<cloud.getWaitTime()?~radius:radius;
    }
    static String emitter(AreaEffectCloud cloud) {
        var id=net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.getKey(cloud.getParticle().getType());
        return id!=null && id.getNamespace().equals("minecraft")?id.getPath():"";
    }
    static boolean supported(Entity entity) {
        return entity instanceof AreaEffectCloud cloud && cloud.getType()==EntityType.AREA_EFFECT_CLOUD &&
                PhotoCues.known(emitter(cloud));
    }

    // Keep a sparse change point for a mob. The high word advances on the same clock as the body.
    static long capture(LivingEntity actor) {
        if (actor.getActiveEffects().isEmpty() || actor.isInvisible()) return 0;
        boolean visible=false,ambient=true;
        for (var effect:actor.getActiveEffects()) if (effect.isVisible()) {
            visible=true;
            if (!effect.isAmbient()) { ambient=false; break; }
        }
        return visible?((long)actor.tickCount<<32) | (1<<24) | (ambient?AMBIENT:0) | PhotoPort.visibleColor(actor):0;
    }
    static long advance(long state,long ticks) {
        return state==0?0:state+(ticks<<32);
    }
    static void put(CompoundTag row,long state) {
        if (state!=0) row.putLong(AURA,state);
    }
}

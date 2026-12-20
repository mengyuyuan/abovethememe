package com.abovethememe.fabric;

import java.util.ArrayList;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;

/** Intercept only the dying actor's own item spawns. A drop listener can kill
 * another mob or spawn a separate item without it becoming part of this list. */
public final class DropCapture {
    private static final ThreadLocal<DropCapture> ACTIVE=new ThreadLocal<>();
    private final LivingEntity actor;
    private final ArrayList<ItemEntity> items=new ArrayList<>();

    private DropCapture(LivingEntity actor) { this.actor=actor; }

    public static boolean accept(Entity source,Entity spawn) {
        var current=ACTIVE.get();
        if(current==null || current.actor!=source || !(spawn instanceof ItemEntity item)) return false;
        current.items.add(item);
        return true;
    }

    public static void run(LivingEntity actor,DamageSource source,Runnable generate) {
        var parent=ACTIVE.get();
        var current=new DropCapture(actor);
        ACTIVE.set(current);
        try {
            generate.run();
        } finally {
            if(parent==null) ACTIVE.remove();
            else ACTIVE.set(parent);
        }
        if(Platform.EVENT_BUS.post(new Events.LivingDropsEvent(actor,source,current.items))) return;
        for(var item:current.items) if(!item.isRemoved() && !item.getItem().isEmpty())
            item.level().addFreshEntity(item);
    }
}

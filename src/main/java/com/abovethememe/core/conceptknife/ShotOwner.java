package com.abovethememe.core.conceptknife;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** Some mod projectiles are plain entities. Read only an explicit, typed
 * owner identifier. Never infer an owner from distance or run mod methods. */
final class ShotOwner {
    private ShotOwner() {}
    private static final Set<String> FIELDS=Set.of("owneruuid","shooteruuid","casteruuid","throweruuid");

    private static final ClassValue<java.util.List<Field>> SOURCES=new ClassValue<>() {
        @Override protected java.util.List<Field> computeValue(Class<?> type) {
            var result=new java.util.ArrayList<Field>();
            for (Class<?> c=type;c!=null && c!=Entity.class;c=c.getSuperclass()) {
                for (var f:c.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType()!=UUID.class) continue;
                    String name=f.getName().replace("_","").toLowerCase(Locale.ROOT);
                    if (FIELDS.contains(name) && f.trySetAccessible()) result.add(f);
                }
            }
            return java.util.List.copyOf(result);
        }
    };

    static boolean belongs(Entity entity,UUID id) {
        if (entity instanceof Projectile shot) {
            var owner=shot.getOwner();
            return owner!=null && owner.getUUID().equals(id);
        }
        if (entity instanceof LivingEntity || entity instanceof ItemEntity || entity instanceof ExperienceOrb)
            return false;
        try {
            boolean matched=false;
            for (var source:SOURCES.get(entity.getClass())) {
                var candidate=source.get(entity);
                if (candidate==null) continue;
                if (!id.equals(candidate)) return false;
                matched=true;
            }
            return matched;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError missing) {
            return false;
        }
    }
}

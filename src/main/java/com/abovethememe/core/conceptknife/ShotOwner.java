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

    // Some mods implement the same shooting contract on plain entities.
    // Resolve its shape once. Inspecting an item never fires a probe shot.
    private record Binding(Field owner,Field network,Field actor,boolean effect) {}
    private static final ClassValue<java.util.Optional<Binding>> PLAIN=new ClassValue<>() {
        @Override protected java.util.Optional<Binding> computeValue(Class<?> type) {
            try {
                var fields=SOURCES.get(type);
                if (fields.size()!=1) return java.util.Optional.empty();
                Field owner=fields.get(0);
                if (Modifier.isFinal(owner.getModifiers())) return java.util.Optional.empty();
                boolean launch=false;
                Field network=null,actor=null;
                String prefix=owner.getName().replace("_","").toLowerCase(Locale.ROOT);
                prefix=prefix.substring(0,prefix.length()-4);
                for (Class<?> c=type;c!=null && c!=Entity.class;c=c.getSuperclass()) {
                    for (var method:c.getDeclaredMethods()) {
                        if (Modifier.isStatic(method.getModifiers()) || method.getReturnType()!=void.class) continue;
                        String name=method.getName();
                        if (name.equals("shoot") && java.util.Arrays.equals(method.getParameterTypes(),
                                new Class<?>[]{double.class,double.class,double.class,float.class,float.class})
                                || name.equals("shootFromRotation") && java.util.Arrays.equals(method.getParameterTypes(),
                                new Class<?>[]{Entity.class,float.class,float.class,float.class,float.class,float.class}))
                            launch=true;
                    }
                    for (var f:c.getDeclaredFields()) {
                        if (Modifier.isStatic(f.getModifiers())) continue;
                        String name=f.getName().replace("_","").toLowerCase(Locale.ROOT);
                        // A persistent spell often has no shoot() at all. Its cached
                        // caster and the matching UUID must travel as a single pair.
                        if (name.equals(prefix) && LivingEntity.class.isAssignableFrom(f.getType())) {
                            if (actor!=null || Modifier.isFinal(f.getModifiers()) || !f.trySetAccessible())
                                return java.util.Optional.empty();
                            actor=f;
                        }
                        if (f.getType()!=int.class || !name.equals(prefix+"networkid") && !name.equals(prefix+"id")) continue;
                        if (network!=null || Modifier.isFinal(f.getModifiers()) || !f.trySetAccessible())
                            return java.util.Optional.empty();
                        network=f;
                    }
                }
                if (!launch && actor==null && ReturningCast.supported(type)) launch=true;
                if (launch || actor!=null && ProjectileInheritance.hasEffectState(type))
                    return java.util.Optional.of(new Binding(owner,network,actor,!launch));
            } catch (RuntimeException | LinkageError unavailable) {
                // Leave an unsupported callback on its original item.
            }
            return java.util.Optional.empty();
        }
    };

    static boolean plain(Entity entity) {
        return !(entity instanceof Projectile || entity instanceof LivingEntity
                || entity instanceof ItemEntity || entity instanceof ExperienceOrb)
                && PLAIN.get(entity.getClass()).isPresent();
    }

    static boolean effect(Entity entity) {
        if (!plain(entity)) return false;
        return PLAIN.get(entity.getClass()).orElseThrow().effect;
    }

    static boolean castBy(Entity shot,LivingEntity user) {
        return plain(shot) && (effect(shot) ? owner(shot)==user : belongs(shot,user.getUUID()));
    }

    static LivingEntity owner(Entity shot) {
        if (!(shot.level() instanceof net.minecraft.server.level.ServerLevel level) || !plain(shot)) return null;
        try {
            var binding=PLAIN.get(shot.getClass()).orElseThrow();
            var id=(UUID)binding.owner.get(shot);
            if (binding.actor!=null && binding.actor.get(shot) instanceof LivingEntity caster)
                return caster.level()==level && caster.getUUID().equals(id) ? caster : null;
            return id!=null && level.getEntity(id) instanceof LivingEntity living ? living : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    // Bind only the newly created entity. Never persist or restore the old
    // player's identity or numeric entity ID.
    static boolean bind(Entity shot,LivingEntity owner) {
        var binding=PLAIN.get(shot.getClass()).orElse(null);
        if (binding==null) return false;
        try {
            if (binding.actor!=null) binding.actor.set(shot,owner);
            binding.owner.set(shot,owner.getUUID());
            if (binding.network!=null) binding.network.setInt(shot,owner.getId());
            return castBy(shot,owner);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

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

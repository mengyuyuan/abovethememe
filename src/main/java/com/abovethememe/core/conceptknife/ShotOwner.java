package com.abovethememe.core.conceptknife;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.syncher.EntityDataAccessor;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** Some mod projectiles are plain entities. Read only an explicit, typed
 * owner identifier. Never infer an owner from distance or run mod methods. */
final class ShotOwner {
    private ShotOwner() {}
    // Some launchers only publish their shooter through SynchedEntityData. Use the
    // actual UUID type, never an arbitrary Optional or a nearby entity's position.
    private record Identity(String role,Field field,EntityDataAccessor<?> channel,boolean optional) {
        static Identity inspect(Field f) throws IllegalAccessException {
            String role=f.getName().replace("_","").toLowerCase(Locale.ROOT);
            if (role.endsWith("uuid")) role=role.substring(0,role.length()-4);
            if (!ROLES.contains(role)) return null;
            if (!Modifier.isStatic(f.getModifiers()))
                return f.getType()==UUID.class && f.trySetAccessible() ? new Identity(role,f,null,false) : null;
            if (f.getType()!=EntityDataAccessor.class || !(f.getGenericType() instanceof ParameterizedType data)) return null;
            var value=data.getActualTypeArguments()[0];
            boolean optional=value instanceof ParameterizedType box && box.getRawType()==Optional.class
                    && box.getActualTypeArguments()[0]==UUID.class;
            if ((!optional && value!=UUID.class) || !f.trySetAccessible()) return null;
            return f.get(null) instanceof EntityDataAccessor<?> channel ? new Identity(role,null,channel,optional) : null;
        }

        UUID get(Entity shot) throws IllegalAccessException {
            if (field!=null) return (UUID)field.get(shot);
            Object value=shot.getEntityData().get(channel);
            return (UUID)(optional ? ((Optional<?>)value).orElse(null) : value);
        }

        @SuppressWarnings("unchecked")
        void set(Entity shot,UUID id) throws IllegalAccessException {
            if (field!=null) field.set(shot,id);
            else shot.getEntityData().set((EntityDataAccessor<Object>)channel,optional ? Optional.of(id) : id);
        }
    }

    private static final Set<String> ROLES=Set.of("owner","shooter","caster","thrower");
    private static final ClassValue<List<Identity>> SOURCES=new ClassValue<>() {
        @Override protected List<Identity> computeValue(Class<?> type) {
            var result=new java.util.ArrayList<Identity>();
            try {
                for (Class<?> c=type;c!=null && c!=Entity.class;c=c.getSuperclass()) {
                    for (var field:c.getDeclaredFields()) {
                        var source=Identity.inspect(field);
                        if (source!=null) result.add(source);
                    }
                }
            } catch (IllegalAccessException | RuntimeException | LinkageError unavailable) {
                return List.of();
            }
            return List.copyOf(result);
        }
    };

    // Some mods implement the same shooting contract on plain entities.
    // Resolve its shape once. Inspecting an item never fires a probe shot.
    private record Binding(List<Identity> owners,Field network,Field actor,boolean effect) {}
    private static final ClassValue<Optional<Binding>> PLAIN=new ClassValue<>() {
        @Override protected Optional<Binding> computeValue(Class<?> type) {
            try {
                var fields=SOURCES.get(type);
                if (fields.isEmpty()) return Optional.empty();
                String prefix=fields.get(0).role;
                for (var id:fields) {
                    if (!id.role.equals(prefix) || id.field!=null && Modifier.isFinal(id.field.getModifiers()))
                        return Optional.empty();
                }
                boolean launch=false;
                Field network=null,actor=null;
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
                                return Optional.empty();
                            actor=f;
                        }
                        if (f.getType()!=int.class || !name.equals(prefix+"networkid") && !name.equals(prefix+"id")) continue;
                        if (network!=null || Modifier.isFinal(f.getModifiers()) || !f.trySetAccessible())
                            return Optional.empty();
                        network=f;
                    }
                }
                if (!launch && actor==null && ReturningCast.supported(type)) launch=true;
                if (launch || actor!=null && ProjectileInheritance.hasEffectState(type))
                    return Optional.of(new Binding(fields,network,actor,!launch));
            } catch (RuntimeException | LinkageError unavailable) {
                // Leave an unsupported callback on its original item.
            }
            return Optional.empty();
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
            var id=identity(binding.owners,shot);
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
            for (var source:binding.owners) source.set(shot,owner.getUUID());
            if (binding.network!=null) binding.network.setInt(shot,owner.getId());
            return castBy(shot,owner);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    private static UUID identity(List<Identity> sources,Entity entity) throws IllegalAccessException {
        UUID id=null;
        for (var source:sources) {
            var value=source.get(entity);
            if (value==null) continue;
            if (id!=null && !id.equals(value)) return null;
            id=value;
        }
        return id;
    }

    static boolean belongs(Entity entity,UUID id) {
        if (entity instanceof Projectile shot) {
            var owner=shot.getOwner();
            return owner!=null && owner.getUUID().equals(id);
        }
        if (entity instanceof LivingEntity || entity instanceof ItemEntity || entity instanceof ExperienceOrb)
            return false;
        try {
            return id!=null && id.equals(identity(SOURCES.get(entity.getClass()),entity));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError missing) {
            return false;
        }
    }
}

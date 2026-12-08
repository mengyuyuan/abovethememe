package com.abovethememe.util;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.entity.PartEntity;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class EntityUtils {
    private static final ConcurrentHashMap<Class<?>, Optional<Method>> CUSTOM_PARENT_METHOD_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, Optional<Method>> CUSTOM_PARENT_ID_METHOD_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, Optional<Method>> MODEL_DEAD_METHOD_CACHE = new ConcurrentHashMap<>();

    private EntityUtils() {
    }

    @Nullable
    public static Entity unwrapPart(@Nullable Entity target) {
        int guard = 0;
        while (target != null && guard++ < 8) {
            if (target instanceof PartEntity<?> part) {
                Entity next = part.getParent();
                if (next == null || next == target) {
                    break;
                }
                target = next;
                continue;
            }
            if (!(target instanceof LivingEntity)) {
                Method getter = findCustomParentMethod(target.getClass());
                if (getter != null) {
                    try {
                        Object nextObj = getter.invoke(target);
                        if (nextObj instanceof Entity next && next != target) {
                            target = next;
                            continue;
                        }
                    } catch (Throwable ignored) {
                    }
                }
                Method idGetter = findCustomParentIdMethod(target.getClass());
                if (idGetter != null && target.level() != null) {
                    try {
                        Object uuidObj = idGetter.invoke(target);
                        if (uuidObj instanceof UUID parentUuid) {
                            Entity cur = target;
                            List<Entity> matches = cur.level().getEntities(
                                    cur,
                                    cur.getBoundingBox().inflate(32.0),
                                    e -> e != cur && parentUuid.equals(e.getUUID()));
                            if (!matches.isEmpty()) {
                                target = matches.get(0);
                                continue;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            break;
        }
        return target;
    }

    @Nullable
    public static LivingEntity unwrapLiving(@Nullable Entity target) {
        Entity unwrapped = unwrapPart(target);
        return unwrapped instanceof LivingEntity living ? living : null;
    }

    public static boolean isModelDeadCorpse(@Nullable Entity entity) {
        if (entity == null) {
            return false;
        }
        Method m = MODEL_DEAD_METHOD_CACHE.computeIfAbsent(entity.getClass(), cls -> {
            try {
                Method found = cls.getMethod("isModelDead");
                Class<?> rt = found.getReturnType();
                if (rt == boolean.class || rt == Boolean.class) {
                    found.setAccessible(true);
                    return Optional.of(found);
                }
            } catch (Throwable ignored) {
            }
            return Optional.empty();
        }).orElse(null);
        if (m == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(m.invoke(entity));
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Nullable
    private static Method findCustomParentMethod(Class<?> cls) {
        return CUSTOM_PARENT_METHOD_CACHE.computeIfAbsent(cls, c -> {
            try {
                Method found = c.getMethod("getParent");
                if (Entity.class.isAssignableFrom(found.getReturnType())) {
                    found.setAccessible(true);
                    return Optional.of(found);
                }
            } catch (Throwable ignored) {
            }
            return Optional.empty();
        }).orElse(null);
    }

    @Nullable
    private static Method findCustomParentIdMethod(Class<?> cls) {
        return CUSTOM_PARENT_ID_METHOD_CACHE.computeIfAbsent(cls, c -> {
            try {
                Method found = c.getMethod("getParentId");
                if (UUID.class.isAssignableFrom(found.getReturnType())) {
                    found.setAccessible(true);
                    return Optional.of(found);
                }
            } catch (Throwable ignored) {
            }
            return Optional.empty();
        }).orElse(null);
    }
}

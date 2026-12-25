package com.abovethememe.util;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Registry presence alone does not guarantee that a third-party entity can be instantiated. */
public final class EntityFactory {
    private static final Set<EntityType<?>> WARNED = ConcurrentHashMap.newKeySet();

    private EntityFactory() {}

    @Nullable
    public static Entity create(EntityType<?> type, Level level) {
        try {
            return type.create(level);
        } catch (RuntimeException | LinkageError | StackOverflowError failure) {
            warn(type, failure);
            return null;
        }
    }

    public static void warn(EntityType<?> type, Throwable failure) {
        if (type!=null && WARNED.add(type))
            AboveTheMemeMod.LOGGER.warn("Entity unavailable for reconstruction: {}", type, failure);
    }
}

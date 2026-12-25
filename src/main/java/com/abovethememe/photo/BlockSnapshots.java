package com.abovethememe.photo;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

import javax.annotation.Nullable;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** A block can still be ticking while its owner, capabilities or container are unavailable. */
public final class BlockSnapshots {
    private static final Map<String,Long> LAST_WARNING = new LinkedHashMap<>();
    private static final ThreadLocal<IdentityHashMap<BlockEntity,Boolean>> SAVING =
            ThreadLocal.withInitial(() -> new IdentityHashMap<>(2));

    private BlockSnapshots() {}

    /** Reading a pending block entity can invoke its mod's constructor. */
    @Nullable
    public static BlockEntity find(net.minecraft.server.level.ServerLevel level,BlockPos pos) {
        try {
            return level.getBlockEntity(pos);
        } catch (RuntimeException | LinkageError | StackOverflowError failure) {
            warn(level.getBlockState(pos).getBlock().getClass().getName(),pos,"lookup",failure);
            return null;
        }
    }

    @Nullable
    static CompoundTag capture(BlockEntity block) {
        var active = SAVING.get();
        if (active.put(block,Boolean.TRUE)!=null) return null;
        try {
            return PhotoPort.encodeBlock(block);
        } catch (RuntimeException | LinkageError | StackOverflowError failure) {
            warn(block,"save",failure);
            return null;
        } finally {
            active.remove(block);
        }
    }

    static void warn(BlockEntity block,String operation,Throwable failure) {
        warn(block.getClass().getName(),block.getBlockPos(),operation,failure);
    }

    static void warn(String type,BlockPos pos,String operation,Throwable failure) {
        long now = System.nanoTime();
        String key = operation + "/" + type;
        synchronized (LAST_WARNING) {
            Long previous = LAST_WARNING.get(key);
            if (previous!=null && now-previous < 60_000_000_000L) return;
            LAST_WARNING.put(key,now);
            if (LAST_WARNING.size()>128) LAST_WARNING.remove(LAST_WARNING.keySet().iterator().next());
        }
        AboveTheMemeMod.LOGGER.warn("Block snapshot {} skipped for {} at {}",operation,type,pos,failure);
    }
}

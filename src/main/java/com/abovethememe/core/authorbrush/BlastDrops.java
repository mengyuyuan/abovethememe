package com.abovethememe.core.authorbrush;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

/** A normal explosion coalesces several block drops into one stack. Keep the individual
 * sources while vanilla does that work. A nearby item of the same type is never proof. */
public final class BlastDrops {
    private BlastDrops() {}
    private static final String LEFT="abovethememe:brush_fragments";
    private static final ThreadLocal<Map<Object,RealityLogEntry>> WAITING=ThreadLocal.withInitial(IdentityHashMap::new);
    private static final ThreadLocal<Batch> ACTIVE=new ThreadLocal<>();

    static void watch(Object explosion,RealityLogEntry event) { WAITING.get().put(explosion,event); }
    static void endTick() { WAITING.get().clear(); }

    private static final class Batch {
        final Map<BlockPos,CompoundTag> blocks=new HashMap<>();
        final Map<Item,Deque<BlockPos>> drops=new IdentityHashMap<>();
        final Set<Item> unknown=Collections.newSetFromMap(new IdentityHashMap<>());
        ItemStack emitting;
        BlockPos origin;

        Batch(RealityLogEntry event) {
            var cells=event.meta().getList("explosionBlocks",Tag.TAG_COMPOUND);
            for (int i=0;i<cells.size();i++) {
                var cell=cells.getCompound(i);
                blocks.put(BlastHistory.pos(cell),cell);
            }
        }
    }

    public static void during(Object explosion,Runnable run) {
        var prior=ACTIVE.get();
        var event=WAITING.get().remove(explosion);
        if (event==null && prior==null) { run.run(); return; }
        try {
            if (event==null) ACTIVE.remove(); else ACTIVE.set(new Batch(event));
            run.run();
        } finally {
            if (prior==null) ACTIVE.remove(); else ACTIVE.set(prior);
        }
    }

    public static void source(ItemStack stack,BlockPos at) {
        var batch=ACTIVE.get();
        if (batch==null || !(stack.getItem() instanceof BlockItem item) || batch.unknown.contains(item)) return;
        // Keep item components, atypical loot tables and unknown cells out of the accounting.
        if (!batch.blocks.containsKey(at) || !QuillPort.identical(stack,new ItemStack(item))) {
            batch.unknown.add(item);
            return;
        }
        batch.drops.computeIfAbsent(item,k->new ArrayDeque<>()).add(at.immutable());
    }

    public static void emit(BlockPos at,ItemStack stack,Runnable run) {
        var batch=ACTIVE.get();
        if (batch==null || batch.unknown.contains(stack.getItem())) { run.run(); return; }
        var from=batch.drops.get(stack.getItem());
        if (from==null || from.size()<stack.getCount() || !Objects.equals(at,from.peek())) {
            if (from!=null) batch.unknown.add(stack.getItem());
            run.run();
            return;
        }
        batch.emitting=stack;
        batch.origin=at;
        try { run.run(); }
        finally {
            if (batch.emitting!=null) batch.unknown.add(stack.getItem());
            batch.emitting=null;
        }
    }

    public static void spawned(ItemEntity entity) {
        var batch=ACTIVE.get();
        if (batch==null || batch.emitting==null || !entity.blockPosition().equals(batch.origin)
                || !QuillPort.identical(batch.emitting,entity.getItem())) return;
        var from=batch.drops.get(batch.emitting.getItem());
        int count=batch.emitting.getCount();
        batch.emitting=null;
        for (int i=0;i<count;i++) {
            var row=batch.blocks.get(from.removeFirst());
            row.putUUID("fragment",entity.getUUID());
        }
        entity.getPersistentData().putInt(LEFT,count);
    }

    /** Only a plain, still identifiable fragment on the ground may be put back. Merged,
     * moved to another dimension, customised, picked up, and inventory stacks are untouched. */
    static void reclaim(ServerLevel sl,CompoundTag row,BlockState target) {
        if (!row.hasUUID("fragment") || !(sl.getEntity(row.getUUID("fragment")) instanceof ItemEntity drop)
                || !drop.isAlive()) return;
        var stack=drop.getItem();
        int left=drop.getPersistentData().getInt(LEFT);
        if (left<=0 || !QuillPort.identical(stack,new ItemStack(target.getBlock(),left))) return;
        row.remove("fragment");
        if (left==1) drop.discard();
        else {
            drop.getPersistentData().putInt(LEFT,left-1);
            var rest=stack.copy();
            rest.shrink(1);
            drop.setItem(rest);
        }
    }
}

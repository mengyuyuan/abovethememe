package com.abovethememe.core.conceptknife;

import com.abovethememe.fabric.BlockSnapshot;
import com.abovethememe.fabric.Events.BlockEvent;
import com.abovethememe.fabric.Platform;
import com.abovethememe.fabric.StackAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Supplier;

/** Isolate a borrowed use from the surrounding real item's transaction. */
public final class PlacementSnapshots {
    private static final ThreadLocal<PlacementSnapshots> ACTIVE=new ThreadLocal<>();
    private static final ThreadLocal<ItemStack> BORROWED=new ThreadLocal<>();
    private final LinkedHashMap<BlockPos,BlockSnapshot> before=new LinkedHashMap<>();
    private final Level level;
    private boolean restoring;
    private PlacementSnapshots(Level level) { this.level=level; }

    static boolean restoring(Level level) {
        var capture=ACTIVE.get();
        return capture!=null && capture.level==level && capture.restoring;
    }
    static boolean active(Level level) {
        var capture=ACTIVE.get();
        return capture!=null && capture.level==level;
    }
    public static void beforeWrite(Level level,BlockPos pos) {
        var capture=ACTIVE.get();
        if (capture==null || capture.restoring || capture.level!=level || capture.before.containsKey(pos)) return;
        capture.before.put(pos.immutable(),BlockSnapshot.create(level.dimension(),level,pos));
    }
    static InteractionResult invoke(ItemStack proxy,UseOnContext context) {
        if (context.getLevel().isClientSide) return proxy.useOn(context);
        if (BORROWED.get()!=null) return InteractionResult.FAIL;
        BORROWED.set(proxy);
        try { return proxy.useOn(context); }
        finally { BORROWED.remove(); }
    }
    public static InteractionResult wrap(UseOnContext context, Supplier<InteractionResult> nativeUse) {
        var world=context.getLevel();
        var stack=context.getItemInHand();
        boolean borrowed=BORROWED.get()==stack;
        if (world.isClientSide || !borrowed && !(stack.getItem() instanceof BlockItem)) return nativeUse.get();
        return BlockPlacement.use(context,()-> {
            var prev=ACTIVE.get();
            var capture=new PlacementSnapshots(world);
            var initial=stack.copy();
            ACTIVE.set(capture);
            try {
                var result=nativeUse.get();
                var changes=capture.before.values().stream()
                        .filter(s->s.getCurrentBlock()!=s.getReplacedBlock()).toList();
                if (changes.isEmpty()) return borrowed && result.consumesAction()?InteractionResult.FAIL:result;
                if (result.consumesAction()) {
                    var actor=context.getPlayer();
                    var first=changes.get(0);
                    var event=changes.size()==1
                            ?new BlockEvent.EntityPlaceEvent(actor,first,first.getCurrentBlock())
                            :new BlockEvent.EntityMultiPlaceEvent(actor,changes);
                    var after=stack.copy();
                    StackAccess.copy(stack,initial);
                    if (!Platform.EVENT_BUS.post(event)) {
                        StackAccess.copy(stack,after);
                        return result;
                    }
                }
                capture.rollback(null);
                StackAccess.copy(stack,initial);
                return InteractionResult.FAIL;
            } catch (RuntimeException | Error failure) {
                capture.rollback(failure);
                StackAccess.copy(stack,initial);
                throw failure;
            } finally {
                if (prev==null) ACTIVE.remove(); else ACTIVE.set(prev);
            }
        });
    }
    private void rollback(Throwable failure) {
        if (restoring) return;
        restoring=true;
        var changes=List.copyOf(before.values());
        for (int i=changes.size()-1;i>=0;i--) {
            try { changes.get(i).restore(true,false); }
            catch (RuntimeException | Error problem) {
                if (failure==null) throw problem;
                if (failure!=problem) failure.addSuppressed(problem);
            }
        }
    }
}

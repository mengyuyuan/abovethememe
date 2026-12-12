package com.abovethememe.core.conceptknife;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.BlockSnapshot;

import java.util.ArrayList;
import java.util.List;

/** Isolate a borrowed placement from Forge's level-wide snapshot buffer. */
final class PlacementSnapshots {
    private PlacementSnapshots() {}

    // Exceptional rollback runs after BlockPlacement has unwound its own frame.
    static boolean restoring(Level level) {
        return level.restoringBlockSnapshots && level.capturedBlockSnapshots instanceof Capture;
    }

    static InteractionResult invoke(ItemStack proxy, UseOnContext context) {
        var level = context.getLevel();
        if (level.isClientSide) return proxy.useOn(context);

        var previous = level.capturedBlockSnapshots;
        if (level.captureBlockSnapshots || level.restoringBlockSnapshots
                || previous instanceof Capture || !previous.isEmpty()) return InteractionResult.FAIL;

        var own = new Capture();
        level.capturedBlockSnapshots = own;
        try {
            var result = proxy.useOn(context);
            // Using an edible plant, opening a menu or handling a mod-specific
            // interaction can consume the click without ever placing a block.
            return result.consumesAction() && !own.observed ? InteractionResult.FAIL : result;
        } catch (RuntimeException | Error failure) {
            level.captureBlockSnapshots = false;
            level.restoringBlockSnapshots = true;
            own.rollback(failure);
            throw failure;
        } finally {
            level.capturedBlockSnapshots = previous;
            level.captureBlockSnapshots = false;
            level.restoringBlockSnapshots = false;
        }
    }

    private static final class Capture extends ArrayList<BlockSnapshot> {
        private List<BlockSnapshot> pending = List.of();
        private boolean observed;

        // Forge 47.4.10 clears the buffer once just before posting the placement
        // event, then again after committing or undoing it. A listener can throw
        // in between. Forget the backup on the final clear to avoid undoing a
        // completed placement if a subsequent callback fails.
        @Override public void clear() {
            if (!isEmpty()) observed = true;
            pending = isEmpty() ? List.of() : List.copyOf(this);
            super.clear();
        }

        void rollback(Throwable failure) {
            // Restore newer changes first, including repeated writes to one position.
            restore(this, failure);
            restore(pending, failure);
        }

        private static void restore(List<BlockSnapshot> changes, Throwable failure) {
            for (int i = changes.size() - 1; i >= 0; i--) {
                try {
                    changes.get(i).restore(true, false);
                } catch (RuntimeException | Error undoError) {
                    if (undoError != failure) failure.addSuppressed(undoError);
                }
            }
        }
    }
}

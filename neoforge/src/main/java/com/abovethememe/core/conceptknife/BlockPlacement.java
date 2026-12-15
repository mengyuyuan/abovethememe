package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Supplier;

/** Forge temporarily restores the input while posting the placement event. Resolve the real
 * hand once and wait for the final result, including cancellation by later event listeners. */
public final class BlockPlacement {
    private static final ThreadLocal<BlockPlacement> CURRENT = new ThreadLocal<>();
    private final ServerLevel level;
    private final ServerPlayer player;
    private final ItemStack source;
    private final Set<BlockPos> changes = new LinkedHashSet<>();
    private BlockPos target;
    private boolean merging;

    private BlockPlacement(ServerLevel level, ServerPlayer player, ItemStack source) {
        this.level = level;
        this.player = player;
        this.source = source.copyWithCount(1);
    }

    public static InteractionResult use(UseOnContext context, Supplier<InteractionResult> action) {
        var previous = CURRENT.get();
        ItemStack stack = context.getItemInHand();
        var frame = context.getLevel() instanceof ServerLevel sl && context.getPlayer() instanceof ServerPlayer sp
                && stack.getItem() instanceof BlockItem ? new BlockPlacement(sl,sp,stack) : null;
        if (frame == null && previous == null) return action.get();
        int count = stack.getCount();
        CURRENT.set(frame);
        InteractionResult result;
        try {
            result = action.get();
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
        }
        if (frame != null && result.consumesAction()) frame.commit(stack.getCount() < count,stack,context.getClickedFace());
        return result;
    }

    static boolean capture(BlockEvent.EntityPlaceEvent event) {
        BlockPlacement frame = CURRENT.get();
        if (frame == null || event.getEntity() != frame.player || event.getLevel() != frame.level) return false;
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
            for (var snapshot : multi.getReplacedBlockSnapshots()) frame.consider(snapshot);
        } else frame.consider(event.getBlockSnapshot());
        return true;
    }

    private void consider(BlockSnapshot snapshot) {
        BlockPos pos = snapshot.getPos();
        BlockState state = level.getBlockState(pos);
        if (target == null && matches(source,state)) {
            target = pos.immutable();
            merging = snapshot.getState().is(state.getBlock());
        }
    }

    static boolean matches(ItemStack source, BlockState state) {
        return !state.isAir() && source.getItem() instanceof BlockItem bi
                && (state.is(bi.getBlock()) || state.getBlock().asItem() == bi);
    }

    public static boolean defer(ServerLevel level, BlockPos pos) {
        if (!level.captureBlockSnapshots && !level.restoringBlockSnapshots) return false;
        if (PlacementSnapshots.restoring(level)) return true;
        var frame = CURRENT.get();
        if (frame == null || frame.level != level) return false;
        frame.changes.add(pos.immutable());
        return true;
    }

    private void commit(boolean consumed,ItemStack held,net.minecraft.core.Direction face) {
        for (BlockPos pos : changes) {
            BlockState actual = level.getBlockState(pos);
            BlockSkillGrafts.replaced(level,pos,actual);
            BlockUiGraftManager.replaced(level,pos,actual);
        }
        if (target == null || !matches(source,level.getBlockState(target))) return;
        boolean creative = player.getAbilities().instabuild;
        if (consumed || creative) {
            MiningGrants.placed(level,target,source);
            BlockSurfaces.placed(level,target,source,held,creative);
        }
        BlockMechanicManager.installPlaced(level,target,player,
                consumed || creative ? source : ItemStack.EMPTY,merging,consumed && !creative);
        if (consumed || creative) SignalGrants.placed(player,target,face,source,held,creative);
    }
}

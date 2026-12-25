package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import javax.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;

/**
 * One player removal, including its own loot calculation. A Forge BreakEvent is only a request:
 * another listener, a tool or the block can still refuse the operation. Never claim a nearby
 * item entity by position or extend the request into the next tick.
 */
public final class BlockHarvest {
    private static final ThreadLocal<BlockHarvest> CURRENT = new ThreadLocal<>();
    private final ServerPlayer player;
    private final ServerLevel level;
    private final BlockPos pos;
    private final boolean survival;
    private final List<ItemStack> papers = new ArrayList<>();
    private final List<Runnable> unclaimedMachines = new ArrayList<>();
    private BlockState state;
    private BlockPos partner;
    private boolean removing;
    private boolean removed;
    private boolean claimed;
    private boolean forceDrop;
    private final net.minecraft.nbt.CompoundTag cuts = new net.minecraft.nbt.CompoundTag();
    private int severed;
    private int materialCuts;
    private final java.util.Deque<net.minecraft.nbt.CompoundTag> surfaces=new java.util.ArrayDeque<>();
    private BorrowedMining mining;
    private ItemStack lootTool;

    /** The mining tool and pre-break loot snapshot belong to this one removal only.
     * Area miners may enter destroyBlock again before their outer call returns. */
    public static boolean startTool(ServerPlayer player, BlockPos pos) {
        var h = CURRENT.get();
        if (h == null || h.player != player || !h.pos.equals(pos)) return false;
        h.mining = BorrowedMining.find(player,h.level.getBlockState(pos));
        return h.mining != null && h.mining.start(pos);
    }

    public static boolean mine(ServerPlayer player, BlockState state, BlockPos pos, ItemStack hand) {
        var h = CURRENT.get();
        if (h == null || h.player != player || !h.pos.equals(pos)) return false;
        var chosen = h.mining;
        if (chosen != null && chosen.mine(pos,state)) {
            h.lootTool = chosen.lootTool();
            return true;
        }
        if (ConceptItemGrafting.hasGraftedItemPower(hand)) {
            var grafted = ConceptItemGrafting.graftedTool(hand,state);
            if (!grafted.isEmpty()) h.lootTool = EnchantmentInheritance.combine(grafted,hand);
        }
        return false;
    }

    public static ItemStack lootTool(ServerPlayer player, ItemStack original) {
        var h = CURRENT.get();
        return h != null && h.player == player && h.lootTool != null ? h.lootTool : original;
    }

    private BlockHarvest(ServerPlayer player, BlockPos pos) {
        this.player = player;
        level = player.serverLevel();
        this.pos = pos.immutable();
        survival = !player.getAbilities().instabuild && !player.isCreative() && !player.isSpectator();
    }

    public static boolean run(ServerPlayer player, BlockPos pos, BooleanSupplier action) {
        BlockHarvest previous = CURRENT.get();
        var harvest = new BlockHarvest(player,pos);
        CURRENT.set(harvest);
        try {
            return action.getAsBoolean();
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
            harvest.finish();
        }
    }

    /** Entered only at the actual removal call, after all Forge and item vetoes. */
    public static boolean remove(ServerPlayer player, BlockPos pos, BooleanSupplier action) {
        BlockHarvest h = CURRENT.get();
        if (h == null || h.player != player || !h.pos.equals(pos) || h.removing) return action.getAsBoolean();
        return h.remove(action);
    }

    private boolean remove(BooleanSupplier action) {
        state = level.getBlockState(pos);
        partner = getBedPartnerPos(state, pos);
        if (partner != null && !level.getBlockState(partner).is(state.getBlock())) partner = null;
        if (partner != null && !BlockUiGraftManager.canHarvest(level,partner,player)) return false;
        if (survival) {
            int mask = getMask(level,pos);
            severed = mask & ALL_DROPPABLE_SEVER_BITS;
            var graft = getGraft(level,pos);
            forceDrop = ((mask & BLOCK_HARDNESS) != 0 || graft != null && (graft.graftMask() & GRAFT_HARDNESS) != 0)
                    && state.getBlock().defaultDestroyTime() < 0;
            snapshot(pos);
            if (partner != null) {
                severed |= getMask(level,partner) & ALL_DROPPABLE_SEVER_BITS;
                snapshot(partner);
            }
        }
        removing = true;
        try {
            return action.getAsBoolean();
        } finally {
            removing = false;
            removed = !level.getBlockState(pos).is(state.getBlock());
            if (removed) clearBlockMaskSingle(level,pos,false);
            if (partner != null && !level.getBlockState(partner).is(state.getBlock())) clearBlockMaskSingle(level,partner,false);
        }
    }

    private void snapshot(BlockPos at) {
        if (at.equals(pos)) BlockSeverSavedData.get(level).returns.save(at.asLong(), cuts);
        BlockSurfaces.snapshot(level,at,surfaces);
        materialCuts += BlockSkillGrafts.harvestPapers(level,at,papers);
        papers.addAll(BlockPhysicalTraits.sheets(level,at).values());
    }

    static boolean removing(ServerLevel level, BlockPos pos) {
        BlockHarvest h = CURRENT.get();
        return h != null && h.removing && h.level == level && (h.pos.equals(pos) || pos.equals(h.partner));
    }

    public static boolean survival(ServerLevel level, BlockPos pos) {
        return removing(level,pos) && CURRENT.get().survival;
    }

    // These attachments are unmounted by their own removal callbacks. Let pistons, explosions
    // and explicit cuts keep their normal handling outside this player's removal.
    static void drop(ServerLevel level, BlockPos pos, ItemStack paper) {
        drop(level,pos,paper,null);
    }

    static void drop(ServerLevel level, BlockPos pos, ItemStack paper, @Nullable Direction face) {
        if (paper.isEmpty()) return;
        if (!removing(level,pos)) {
            Block.popResource(level,pos,paper);
            return;
        }
        if (!CURRENT.get().survival) return;
        if (ConceptRules.special(paper) || MagneticBlocks.supports(paper))
            ConceptRules.write(paper).putString(ConceptRules.MOUNT,face==null ? "" : face.getSerializedName());
        CURRENT.get().papers.add(paper);
    }

    /** Capture a mounted inventory after viewers close, before the host is cleared. */
    static void machine(ItemStack paper, Runnable spill) {
        var h = CURRENT.get();
        h.papers.add(0,paper);
        h.unclaimedMachines.add(spill);
    }

    /** Prefer the exact host, then its placeable replacement, then a real item from this loot roll.
     * Missing native parts and their return identities belong to the original block type only. */
    @Nullable private Item carrier(List<ItemStack> drops) {
        Item original = state.getBlock().asItem();
        Item replacement = null;
        for (var drop : drops) {
            if (drop.isEmpty()) continue;
            if (drop.is(original)) return original;
            if (drop.getItem() instanceof com.abovethememe.item.JsonTraitPaperItem) continue;
            if (replacement == null || !(replacement instanceof BlockItem) && drop.getItem() instanceof BlockItem)
                replacement = drop.getItem();
        }
        if (replacement == null || forceDrop) return null;
        // A cut in stone does not remove the corresponding native part of cobblestone.
        surfaces.removeIf(unit -> {
            unit.remove(Adhesion.HOLE);
            return unit.isEmpty();
        });
        if (papers.isEmpty() && surfaces.isEmpty()) return null;
        materialCuts = 0;
        return replacement;
    }

    /** One carrier per break, even if the loot table produced a stack (e.g. a double slab). */
    public static List<ItemStack> loot(List<ItemStack> drops, BlockState state, ServerLevel level, BlockPos pos,
                                       @Nullable Entity miner) {
        BlockHarvest h = CURRENT.get();
        if (h == null || h.claimed || !h.removed || !h.survival || h.level != level || h.player != miner
                || !h.pos.equals(pos) || !state.is(h.state.getBlock())
                || h.severed == 0 && h.materialCuts == 0 && h.papers.isEmpty() && h.surfaces.isEmpty() && !h.forceDrop) return drops;
        Item carrier = h.carrier(drops);
        if (carrier == null) return drops;
        if (!h.surfaces.isEmpty()) {
            var separated=new ArrayList<ItemStack>();
            for (var drop:drops) {
                if (h.surfaces.isEmpty() || !drop.is(carrier)) {
                    separated.add(drop);
                    continue;
                }
                int count=drop.getCount();
                while (count>0 && !h.surfaces.isEmpty()) {
                    var item=drop.copyWithCount(1);
                    BlockSurfaces.attach(item,h.surfaces.removeFirst());
                    separated.add(item);
                    count--;
                }
                if (count>0) separated.add(drop.copyWithCount(count));
            }
            drops=separated;
        }
        // Preserve the original order and single-carrier path in the usual
        // case. Only independently cut, merged blocks require redistribution.
        if (h.materialCuts<2) {
            for (int i=0;i<drops.size();i++) {
                ItemStack stack=drops.get(i);
                if (stack.isEmpty() || !stack.is(carrier)) continue;
                var result=new ArrayList<>(drops);
                result.set(i,h.attach(stack.copyWithCount(1)));
                if (stack.getCount()>1) result.add(stack.copyWithCount(stack.getCount()-1));
                return result;
            }
            return drops;
        }
        var result = new ArrayList<ItemStack>(drops.size());
        for (ItemStack stack : drops) {
            if (stack.isEmpty() || !stack.is(carrier) || (h.claimed && h.materialCuts==0)) {
                result.add(stack);
                continue;
            }
            int left=stack.getCount();
            if (!h.claimed) {
                result.add(h.attach(stack.copyWithCount(1)));
                --left;
            }
            // Multiple severed slabs can merge into one block. Mark each real
            // matching unit once, without duplicating the physical grafts.
            if (left>0 && h.materialCuts>0) {
                int take=Math.min(left,h.materialCuts);
                var cut=stack.copyWithCount(take);
                StackData.getOrCreateTag(cut).putBoolean(IngredientPower.CUT,true);
                result.add(cut);
                left-=take;
                h.materialCuts-=take;
            }
            if (left>0) result.add(stack.copyWithCount(left));
        }
        return h.claimed ? result : drops;
    }

    /** A successful physical slice has one deferred drop. Never copy the block entity or its slots. */
    @Nullable static ItemStack sliceDrop(ServerLevel level, BlockPos pos, BlockState state, BooleanSupplier remove) {
        var h=CURRENT.get();
        var stack=new ItemStack(state.getBlock().asItem());
        boolean harvesting=survival(level,pos) && h.pos.equals(pos) && state.is(h.state.getBlock());
        if (!harvesting && !stack.isEmpty()) {
            // Direct and creative cuts refund installed papers at removal. Only retain missing parts.
            var cuts = new net.minecraft.nbt.CompoundTag();
            BlockSeverSavedData.get(level).returns.save(pos.asLong(), cuts);
            ItemReturn.carry(stack, cuts);
            int mask=getMask(level,pos) & ALL_DROPPABLE_SEVER_BITS;
            if (mask!=0) writeSevered(ConceptRules.write(stack),mask);
            if (BlockSkillGrafts.ingredientCut(level,pos)) ConceptRules.write(stack).putBoolean(IngredientPower.CUT,true);
            var unit=BlockSurfaces.adhesion(level,pos,state);
            if (unit!=null && unit.hasUUID(Adhesion.HOLE))
                ConceptRules.write(stack).putUUID(Adhesion.HOLE,unit.getUUID(Adhesion.HOLE));
        }
        if (!remove.getAsBoolean()) return null;
        if (!harvesting || stack.isEmpty()) return stack;
        if (!h.surfaces.isEmpty()) BlockSurfaces.attach(stack,h.surfaces.removeFirst());
        return h.attach(stack);
    }

    private ItemStack attach(ItemStack target) {
        claimed = true;
        if (target.is(state.getBlock().asItem())) {
            if (materialCuts>0) {
                ConceptRules.write(target).putBoolean(IngredientPower.CUT,true);
                --materialCuts;
            }
            if (severed != 0) writeSevered(ConceptRules.write(target),severed);
            ItemReturn.carry(target, cuts);
        }
        for (var paper : papers) ConceptItemGrafting.carryBlockTrait(target,paper);
        if (!unclaimedMachines.isEmpty()) {
            PaperCargo.archive(level,target);
            unclaimedMachines.clear();
        }
        papers.clear();
        return target;
    }

    private void finish() {
        if (!survival || !removed) return;
        if (forceDrop && !claimed) {
            var stack = new ItemStack(state.getBlock().asItem());
            if (!stack.isEmpty()) {
                if (!surfaces.isEmpty()) BlockSurfaces.attach(stack,surfaces.removeFirst());
                Block.popResource(level,pos,attach(stack));
            }
        }
        // No loot (e.g. glass without Silk Touch): never manufacture a block or a paper.
        // The machine's real inventory is still owed to the player.
        unclaimedMachines.forEach(Runnable::run);
    }
}

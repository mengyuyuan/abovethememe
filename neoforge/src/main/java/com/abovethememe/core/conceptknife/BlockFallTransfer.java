package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.function.Supplier;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;

/** Natural and grafted gravity share the same trip. Bind the state to the actual entity so
 * that a saved in-flight block can resolve exactly once as either a block or loose loot. */
public final class BlockFallTransfer {
    private static final String KEY = "abovethememe:falling_rules";
    private record Origin(ServerLevel level, BlockPos pos) {}
    private static final ThreadLocal<Origin> MOVING = new ThreadLocal<>();

    private BlockFallTransfer() {}

    public static boolean moving(ServerLevel level, BlockPos pos) {
        Origin origin = MOVING.get();
        return origin != null && level == origin.level && pos.equals(origin.pos);
    }

    public static FallingBlockEntity fall(ServerLevel level, BlockPos pos, BlockState state,
                                            Supplier<FallingBlockEntity> original) {
        if (!level.getBlockState(pos).is(state.getBlock()) || moving(level,pos)) return original.get();
        var physical = snapshot(level,pos);
        var appearance = BlockSurfaces.payload(level,pos);
        var abilities = BlockSkillGrafts.beforeFall(level,pos);
        var previous = MOVING.get();
        MOVING.set(new Origin(level,pos.immutable()));
        FallingBlockEntity falling;
        try {
            falling = original.get();
        } finally {
            if (previous == null) MOVING.remove();
            else MOVING.set(previous);
        }
        if (level.getBlockState(pos).is(state.getBlock())) return falling;
        if (physical != null) {
            clearBlockMaskSingle(level,pos,false);
            physical.putUUID("carrier",falling.getUUID());
            physical.putString("dimension",level.dimension().location().toString());
            falling.getPersistentData().put(KEY,physical);
        }
        if (abilities != null) BlockSkillGrafts.carry(level,pos,falling,abilities);
        BlockSurfaces.carry(falling,appearance);
        BlockUiGraftManager.carryFalling(level,pos,falling);
        if (!falling.isAddedToLevel() || falling.isRemoved()) {
            // A mod refused the entity after the origin was already removed. Pay back only
            // the transferable attachments, never mint an extra copy of the source block.
            drop(level,falling,pos,ItemStack.EMPTY);
        }
        return falling;
    }

    @Nullable
    private static CompoundTag snapshot(ServerLevel level, BlockPos pos) {
        int mask = getMask(level,pos) & ~(BLOCK_PORTAL | BLOCK_FLOW_CLONE);
        var ge = getGraft(level,pos);
        int flags = ge == null ? 0 : ge.graftMask() & ~(GRAFT_PORTAL_LINK | GRAFT_ABILITY);
        if (mask == 0 && flags == 0) return null;
        var tag = new CompoundTag();
        BlockSeverSavedData.get(level).returns.save(pos.asLong(), tag);
        BlockSeverSavedData.get(level).returns.saveLoans(pos.asLong(), tag);
        tag.putInt("lost",mask);
        if (flags != 0) {
            tag.putInt("flags",flags);
            tag.putInt("creative",BlockSeverSavedData.get(level).creative(pos) & flags);
            tag.putFloat("hardness",ge.hardness());
            tag.putInt("light",ge.light());
            tag.putString("crop",ge.cropBlockId() == null ? "" : ge.cropBlockId());
            tag.putInt("flow",ge.flowLevel());
            if ((flags & GRAFT_SOUND_TRAP) != 0) tag.putString("sound",getBlockSoundTrap(level,pos));
            if ((flags & GRAFT_GRAVITY) != 0) tag.putString("gravity",getBlockGravityKind(level,pos));
            if ((flags & GRAFT_EDIBLE) != 0) {
                var food = getBlockEdibleData(level,pos);
                if (food != null) tag.put("food",food.copy());
            }
        }
        return tag;
    }

    @Nullable
    private static CompoundTag take(ServerLevel level, FallingBlockEntity falling) {
        CompoundTag pd = falling.getPersistentData();
        if (!pd.contains(KEY,Tag.TAG_COMPOUND)) return null;
        CompoundTag tag = pd.getCompound(KEY);
        pd.remove(KEY);
        if (!tag.hasUUID("carrier") || !falling.getUUID().equals(tag.getUUID("carrier"))
                || !level.dimension().location().toString().equals(tag.getString("dimension"))) return null;
        return tag;
    }

    public static void landed(ServerLevel level, FallingBlockEntity falling, BlockPos pos) {
        if (!level.getBlockState(pos).is(falling.getBlockState().getBlock())) return;
        CompoundTag tag = take(level,falling);
        if (tag != null) {
            if (tag.contains("gravity")) setBlockGravityKind(level,pos,tag.getString("gravity"));
            if (tag.contains("sound")) setBlockSoundTrap(level,pos,tag.getString("sound"));
            if (tag.contains("food")) setBlockEdibleData(level,pos,tag.getCompound("food").copy());
            setBlockMaskAndGraft(level,pos,tag.getInt("lost"),tag.getInt("flags"),tag.getFloat("hardness"),
                    tag.getInt("light"),tag.getString("crop"),tag.getInt("flow"));
            var sources = BlockSeverSavedData.get(level).returns;
            sources.load(pos.asLong(), tag.getInt("lost"), tag);
            sources.loadLoans(pos.asLong(), tag);
            if (tag.getInt("creative") != 0) BlockSeverSavedData.get(level).creative(pos,tag.getInt("creative"));
        } else if (falling.getPersistentData().getBoolean(BlockPhysicsTraitHandler.TAG_GRAFTED_GRAVITY)) {
            BlockPhysicsTraitHandler.onGraftedFallingBlockPlaced(level,falling,pos);
            falling.getPersistentData().remove(BlockPhysicsTraitHandler.TAG_GRAFTED_GRAVITY);
        }
        BlockSurfaces.land(level,pos,falling,null);
        BlockSkillGrafts.landed(level,falling,pos);
        BlockUiGraftManager.landFalling(level,falling,pos);
    }

    public static void drop(ServerLevel level, FallingBlockEntity falling, BlockPos pos, ItemStack item) {
        CompoundTag tag = take(level,falling);
        if (tag != null) {
            ItemReturn.carry(item, tag);
            int lost = tag.getInt("lost") & ALL_DROPPABLE_SEVER_BITS;
            if (!item.isEmpty() && lost != 0) writeSevered(StackData.getOrCreateTag(item),lost);
            var ge = new GraftEntry(tag.getInt("flags"),tag.getFloat("hardness"),tag.getInt("light"),
                    tag.getString("crop"),tag.getInt("flow"));
            var papers = new LinkedHashMap<Integer,ItemStack>();
            collectPhysicalPapers(papers,ge,tag.getString("gravity"),tag.getString("sound"),
                    tag.contains("food") ? tag.getCompound("food") : null,falling.getBlockState().getBlock().getName().getString());
            var sources = new BlockReturn.Book();
            sources.loadLoans(pos.asLong(), tag);
            sources.reissue(pos.asLong(), papers);
            for (var entry : papers.entrySet()) {
                if ((entry.getKey() & tag.getInt("creative")) != 0) continue;
                ItemStack paper = entry.getValue();
                if (item.isEmpty() || !ConceptItemGrafting.graftTraitOntoItem(item,paper)) Block.popResource(level,pos,paper);
            }
        }
        BlockSkillGrafts.dropFalling(level,falling,pos,item);
        BlockSurfaces.land(level,pos,falling,item);
        BlockUiGraftManager.dropFalling(level,falling,pos);
    }
}

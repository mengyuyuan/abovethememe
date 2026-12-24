package com.abovethememe.core.conceptknife;

import com.abovethememe.core.authorbrush.AuthorBlockAnnotationManager;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** Only the normal mining calculation reads this override. All other hardness queries stay native. */
public final class MiningException implements RuleLayer {
    static final String PREFIX="mining_exception:";
    static final String IMMUNE="bio:mining_exemption";
    private static final String TITLE="普通采掘豁免";
    private static final String HINT="贴给方块后普通挖掘不再积累进度。玩家可免疫镐、锹的直接挖击，方块化后也挖不走。";

    @Override public String prefix() { return PREFIX; }

    private static String ticket(BlockState state) { return "take/"+BuiltInRegistries.BLOCK.getKey(state.getBlock()); }
    private static boolean changed(Focus f) { return hasGraftFlag(f.level(),f.pos(),GRAFT_MINING_EXCEPTION); }
    private static boolean present(Focus f,BlockState state) {
        return state.is(Blocks.BEDROCK) ^ changed(f);
    }

    @Override public void list(Focus f,List<TraitEntry> entries) {
        if (!f.block()) return;
        var state=f.level().getBlockState(f.pos());
        if (state.isAir() || !state.is(Blocks.BEDROCK) && !changed(f)) return;
        boolean nativeRule=state.is(Blocks.BEDROCK);
        boolean missing=!present(f,state);
        String note;
        if (missing) {
            note="只移除了本格的普通采掘豁免。无其他硬度改写时，以黑曜石硬度计算挖掘进度。";
        } else if (nativeRule) {
            note="取走后只允许本格积累挖掘进度，保留原硬度。旧的硬度切割仍能独立使用。";
        } else note=HINT;
        float progress=state.getDestroyProgress(f.actor(),f.level(),f.pos());
        entries.add(new TraitEntry(KIND_RULE,0,PREFIX+ticket(state),
                (nativeRule ? "[例外] " : "[已嫁接] ")+TITLE,note+"\n原始硬度 "+state.getBlock().defaultDestroyTime()
                +" · 当前工具每刻进度 "+String.format(java.util.Locale.ROOT,"%.3f%%",progress*100),missing));
    }

    @Override public ItemStack cut(Focus f,String key) {
        if (!f.block()) return ItemStack.EMPTY;
        var state=f.level().getBlockState(f.pos());
        if (state.isAir() || !key.equals(ticket(state)) || !present(f,state)) return ItemStack.EMPTY;
        toggle(f);
        return sheet();
    }

    static ItemStack sheet() { return ConceptRules.paper(PREFIX+"mine",TITLE,HINT); }

    @Override public boolean apply(Focus f,ItemStack sheet,String key) {
        if (!key.equals("mine")) return false;
        if (f.target() instanceof net.minecraft.server.level.ServerPlayer player) {
            if (!ConceptKnifeDispatcher.canPlayerConceptAttack(f.actor(),player)) return false;
            var cap=com.abovethememe.capability.sever.SeveredCapabilityProvider.get(player).orElse(null);
            if (cap==null || cap.getBorrowedBioPassives().contains(IMMUNE)) return false;
            cap.addBorrowedBioPassive(IMMUNE);
            ConceptKnifeDispatcher.syncAndPersist(player,cap);
            return true;
        }
        if (!f.block()) return false;
        var state=f.level().getBlockState(f.pos());
        if (state.isAir() || present(f,state)) return false;
        toggle(f);
        return true;
    }

    private static void toggle(Focus f) {
        if (changed(f)) clearSpecificGraftFlag(f.level(),f.pos(),GRAFT_MINING_EXCEPTION);
        else applyBlockGraft(f.level(),f.pos(),GRAFT_MINING_EXCEPTION,1.5f,0);
    }

    public static float miningTime(BlockState state,BlockGetter level,BlockPos pos,float time) {
        if (!hasGraftFlag(level,pos,GRAFT_MINING_EXCEPTION)) return time;
        if (!state.is(Blocks.BEDROCK)) return -1;
        if (time!=-1 || hasGraftFlag(level,pos,GRAFT_HARDNESS) || AuthorBlockAnnotationManager.isIndestructible(level,pos))
            return time;
        // Bedrock only declares the -1 sentinel. Borrow a finite work value for this one calculation.
        return Blocks.OBSIDIAN.defaultDestroyTime();
    }

    public static void removed(ServerLevel level,BlockPos pos,BlockState old) {
        if (!level.getServer().isSameThread() || !hasGraftFlag(level,pos,GRAFT_MINING_EXCEPTION)) return;
        clearSpecificGraftFlag(level,pos,GRAFT_MINING_EXCEPTION);
        if (!old.is(Blocks.BEDROCK))
            Block.popResource(level,pos,ConceptRules.paper(PREFIX+"mine",TITLE,HINT));
    }
}

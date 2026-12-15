package com.abovethememe.core.conceptknife;

import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.core.conceptknife.RuleLayer.Focus;

/** Capture the serving before vanilla's call. A last bite removes the block
 * synchronously, so recovery must wait until consumption has been decided. */
record CakeBreath(ServerLevel level, BlockPos pos, BreathBook.Serving serving, int bites) {
    private static final String CUT="cake/", RETURN="return_cake/";

    static boolean isCake(BlockState state) {
        return state.is(Blocks.CAKE) || state.getBlock() instanceof CandleCakeBlock;
    }

    static boolean toolsFirst(Player player) {
        var hand=player.getMainHandItem();
        String key=ConceptRules.key(hand);
        return OrbRelations.KEY.equals(key) || "process:death".equals(key) || "process:death_meal".equals(key)
                || ConceptBladeAttachment.isConceptBlade(hand);
    }

    static boolean bind(Focus f, UUID id, boolean held) {
        var level=f.level();
        if (!isCake(level.getBlockState(f.pos()))) return false;
        var book=BreathLedger.get(level.getServer());
        if (book.bind(id,held,BreathBook.Seat.at(level,f.pos()),f.actor().getUUID())==null) return false;
        applyBlockGraft(level,f.pos(),GRAFT_LAST_BREATH,1.5f,0);
        return true;
    }

    static void list(ProcessCuts layer, Focus f, List<TraitEntry> rows) {
        if (!(f.block() || f.self()) || !ConceptSight.canSee(f.actor())) return;
        var book=BreathLedger.get(f.level().getServer());
        if (f.self()) {
            UUID id=book.next(f.actor().getUUID());
            if (id!=null) layer.row(rows,RETURN+id,"[过程] 领回最后一息","蛋糕已经被拆。领回一份尚未被吃掉的死亡。");
        } else if (isCake(f.level().getBlockState(f.pos()))) {
            var serving=book.cake(BreathBook.Seat.at(f.level(),f.pos()));
            if (serving!=null) layer.row(rows,CUT+serving.id(),"[过程] 取回死亡 · 最后一息","下一口致死。切走后，余下的蛋糕可以正常食用。");
        }
    }

    static ItemStack cut(Focus f,String key) {
        if (!ConceptSight.canSee(f.actor())) return ItemStack.EMPTY;
        var book=BreathLedger.get(f.level().getServer());
        if (f.self() && key.startsWith(RETURN)) {
            UUID owner=f.actor().getUUID(), id=book.next(owner);
            if (id!=null && key.equals(RETURN+id)) return DeathMeal.paper(book.collect(id,owner));
        }
        if (f.block() && key.startsWith(CUT) && f.actor().mayBuild() && f.level().hasChunkAt(f.pos())
                && f.level().mayInteract(f.actor(),f.pos()) && f.pos().distToCenterSqr(f.actor().position())<=100
                && isCake(f.level().getBlockState(f.pos()))) {
            var seat=BreathBook.Seat.at(f.level(),f.pos());
            var old=book.cake(seat);
            if (old!=null && key.equals(CUT+old.id())) {
                var paper=DeathMeal.paper(book.detach(seat,old));
                clearSpecificGraftFlag(f.level(),f.pos(),GRAFT_LAST_BREATH);
                return paper;
            }
        }
        return ItemStack.EMPTY;
    }

    static CakeBreath before(ServerLevel level,BlockPos pos,BlockState state) {
        if (!isCake(state)) return null;
        var serving=BreathLedger.get(level.getServer()).cake(BreathBook.Seat.at(level,pos));
        if (serving==null) return null;
        return new CakeBreath(level,pos.immutable(),serving,state.is(Blocks.CAKE) ? state.getValue(CakeBlock.BITES) : 0);
    }

    void eaten(Player player) {
        BlockState after=level.getBlockState(pos);
        if (bites==CakeBlock.MAX_BITES ? !after.isAir()
                : !after.is(Blocks.CAKE) || after.getValue(CakeBlock.BITES)!=bites+1) return;
        if (!BreathLedger.get(level.getServer()).take(BreathBook.Seat.at(level,pos),serving)) return;
        clearSpecificGraftFlag(level,pos,GRAFT_LAST_BREATH);
        DeathMeal.endLife(player);
    }

    static void replaced(ServerLevel level, BlockPos pos, BlockState state) {
        if (isCake(state) || !hasAnyGraftInLevel(level,GRAFT_LAST_BREATH)
                || !hasGraftFlag(level,pos,GRAFT_LAST_BREATH) || FoodBlockEffects.biting(level,pos)) return;
        BreathLedger.get(level.getServer()).broken(BreathBook.Seat.at(level,pos));
        clearSpecificGraftFlag(level,pos,GRAFT_LAST_BREATH);
    }
}

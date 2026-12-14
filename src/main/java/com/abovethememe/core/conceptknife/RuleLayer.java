package com.abovethememe.core.conceptknife;

import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

/** Server-authoritative extensions to the knife's existing dissection UI. */
public interface RuleLayer {
    record Focus(ServerPlayer actor, int mode, Entity target, BlockPos pos, ItemStack stack, Direction face) {
        public Focus(ServerPlayer actor,int mode,Entity target,BlockPos pos,ItemStack stack) {
            this(actor,mode,target,pos,stack,null);
        }
        public Focus on(Direction side) { return new Focus(actor,mode,target,pos,stack,side); }
        public ServerLevel level() { return actor.serverLevel(); }
        public boolean self() { return mode == MODE_SELF; }
        public boolean block() { return mode == MODE_BLOCK; }
        public boolean world() { return mode == MODE_WORLD; }
        public boolean item() { return !stack.isEmpty(); }
    }

    String prefix();
    default void list(Focus focus, List<TraitEntry> entries) {}
    default ItemStack cut(Focus focus, String key) { return ItemStack.EMPTY; }
    default boolean apply(Focus focus, ItemStack paper, String key) { return false; }
    default void row(List<TraitEntry> entries, String key, String title, String hint) {
        entries.add(new TraitEntry(KIND_RULE, 0, prefix()+key, title, hint, false));
    }
    default ItemStack paper(String key, String title, String hint) {
        return ConceptRules.paper(prefix()+key, title, hint);
    }
}

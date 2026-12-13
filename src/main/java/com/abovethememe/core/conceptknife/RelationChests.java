package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RelationBook.Edge;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

import java.util.Comparator;

import static com.abovethememe.core.conceptknife.RelationBook.PAIR;
import static com.abovethememe.core.conceptknife.RelationBook.STAMP;

/**
 * The slots always belong to two real chests. A mobile endpoint opens the
 * original pair from the animal, without ever storing inventory in mob NBT.
 * This also makes capture, death and replacement of the animal loot-neutral.
 */
final class RelationChests {
    private RelationChests() {}
    private static final String ON_MOB = "abovethememe:chest_link";
    private static final TicketType<ChunkPos> MENU = TicketType.create("atm_chest_visit",
            Comparator.comparingLong(ChunkPos::toLong),60);

    private static boolean supported(BlockState state) {
        return state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST);
    }

    private static boolean single(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return supported(state) && state.getValue(ChestBlock.TYPE) == ChestType.SINGLE;
    }

    // Only positions from the server's book may load distant chunks. A ticket
    // lasts three seconds and is renewed only by a still-open, verified menu.
    private static void visit(ServerLevel level, BlockPos pos) {
        ChunkPos chunk = new ChunkPos(pos);
        level.getChunkSource().addRegionTicket(MENU,chunk,1,chunk);
        if (!level.hasChunkAt(pos)) level.getChunkAt(pos);
    }

    private static ChestBlockEntity chest(ServerLevel level, BlockPos pos) {
        return level.hasChunkAt(pos) && supported(level.getBlockState(pos))
                && level.getBlockEntity(pos) instanceof ChestBlockEntity box ? box : null;
    }

    private static boolean permitted(ServerPlayer actor, ChestBlockEntity box) {
        if (box == null || box.isRemoved() || !actor.mayBuild() || actor.isSpectator()) return false;
        ServerLevel level = actor.serverLevel();
        BlockPos at = box.getBlockPos();
        return level.mayInteract(actor,at) && !MachineAutomation.closed(level,at)
                && !ChestBlock.isChestBlockedAt(level,at) && box.canOpen(actor);
    }

    private static Edge stamped(RelationBook book, ServerLevel level, ChestBlockEntity box) {
        if (box == null) return null;
        Edge edge = book.stamped(box.getPersistentData());
        if (edge == null || !PAIR.equals(edge.kind()) || !edge.in(level)) return null;
        long pos = box.getBlockPos().asLong();
        return pos == edge.data().getLong("A") || pos == edge.data().getLong("B") ? edge : null;
    }

    private static Edge mobile(RelationBook book, Mob host) {
        Edge edge = book.stamped(host.getPersistentData().getCompound(ON_MOB));
        return edge != null && PAIR.equals(edge.kind()) && edge.live() && edge.data().hasUUID("Mob")
                && host.getUUID().equals(edge.data().getUUID("Mob")) ? edge : null;
    }

    private static void stamp(ChestBlockEntity box, Edge edge) {
        if (edge == null) box.getPersistentData().remove(STAMP);
        else box.getPersistentData().putUUID(STAMP,edge.id());
        box.setChanged();
    }

    private static Edge at(Focus f, RelationBook book) {
        if (f.block()) return stamped(book,f.level(),chest(f.level(),f.pos()));
        return f.target() instanceof Mob mob ? mobile(book,mob) : null;
    }

    static String key(Focus f, RelationBook book) {
        Edge known = at(f,book);
        if (known != null)
            return known.in(f.level()) && known.signed(f.actor().getUUID(),PAIR) ? "chest:" + known.id() : null;
        if (!f.block()) return null;
        BlockState state = f.level().getBlockState(f.pos());
        return supported(state) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE ? PAIR : null;
    }

    private record Pair(ChestBlockEntity a, ChestBlockEntity b) {
        static Pair load(ServerPlayer p, RelationBook book, Edge edge) {
            ServerLevel level=p.serverLevel();
            if (!edge.in(level) || !edge.signed(p.getUUID(),PAIR)) return null;
            var a=BlockPos.of(edge.data().getLong("A"));
            var b=BlockPos.of(edge.data().getLong("B"));
            if (a.equals(b)) return null;
            visit(level,a);
            visit(level,b);
            var first=chest(level,a);
            var second=chest(level,b);
            if (stamped(book,level,first)!=edge || stamped(book,level,second)!=edge
                    || !single(level,a) || !single(level,b)) return null;
            return new Pair(first,second);
        }

        boolean permitted(ServerPlayer player) {
            return RelationChests.permitted(player,a) && RelationChests.permitted(player,b);
        }

        void stampBoth(Edge edge) { stamp(a,edge); stamp(b,edge); }
    }

    static Edge cut(Focus f, RelationBook book, String key) {
        if (!key.equals(key(f,book))) return null;
        ServerLevel level=f.level();
        var owner=f.actor().getUUID();
        Edge old=at(f,book);
        if (old != null) {
            Pair pair=Pair.load(f.actor(),book,old);
            if (pair == null) {
                book.retire(old);
                RelationCuts.tell(f.actor(),"一端已被替换或重新并箱，旧联系已解除。原物资仍在各自的箱子里。");
                return null;
            }
            if (!pair.permitted(f.actor())) return null;
            book.retire(old);
            var data=old.data().copy();
            data.remove("Live");
            data.remove("Mob");
            Edge loose=book.issue(owner,PAIR,data);
            pair.stampBoth(loose);
            return loose;
        }
        if (!f.block()) return null;
        BlockPos a=f.pos();
        BlockState first=level.getBlockState(a);
        BlockPos b=a.relative(ChestBlock.getConnectedDirection(first));
        if (!level.hasChunkAt(b)) return null;
        BlockState second=level.getBlockState(b);
        if (!second.is(first.getBlock()) || second.getValue(ChestBlock.TYPE)!=first.getValue(ChestBlock.TYPE).getOpposite()
                || !b.relative(ChestBlock.getConnectedDirection(second)).equals(a)) return null;

        Pair pair=new Pair(chest(level,a),chest(level,b));
        if (!pair.permitted(f.actor()) || stamped(book,level,pair.b)!=null) return null;
        if (!setPair(level,pair,first.setValue(ChestBlock.TYPE,ChestType.SINGLE),
                second.setValue(ChestBlock.TYPE,ChestType.SINGLE))) return null;
        CompoundTag data=new CompoundTag();
        data.putString("Dim",level.dimension().location().toString());
        data.putLong("A",a.asLong());
        data.putLong("B",b.asLong());
        data.putBoolean("Right",first.getValue(ChestBlock.TYPE)==ChestType.RIGHT);
        Edge loose=book.issue(owner,PAIR,data);
        pair.stampBoth(loose);
        return loose;
    }

    private static boolean setPair(ServerLevel level, Pair pair, BlockState first, BlockState second) {
        BlockPos a=pair.a.getBlockPos(), b=pair.b.getBlockPos();
        BlockState oldA=level.getBlockState(a), oldB=level.getBlockState(b);
        int flags=Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        // No intermediate neighbor update may turn the other half back into a double chest.
        boolean ok=level.setBlock(a,first,flags) && level.setBlock(b,second,flags)
                && chest(level,a)==pair.a && chest(level,b)==pair.b;
        if (!ok) {
            if (chest(level,a)==pair.a) level.setBlock(a,oldA,flags);
            if (chest(level,b)==pair.b) level.setBlock(b,oldB,flags);
        }
        MachineAutomation.changed(level,a);
        MachineAutomation.changed(level,b);
        return ok;
    }

    static boolean connect(Focus f, RelationBook book, Edge loose) {
        if (!f.block() && !(f.target() instanceof Mob)) return false;
        Pair pair=Pair.load(f.actor(),book,loose);
        if (pair==null || !pair.permitted(f.actor())) return false;
        ServerLevel level=f.level();
        CompoundTag data=loose.data().copy();
        if (f.block()) {
            ChestBlockEntity dest=chest(level,f.pos());
            if (dest==null || dest==pair.a || !single(level,f.pos()) || !permitted(f.actor(),dest)) return false;
            if (dest!=pair.b) {
                if (stamped(book,level,dest)!=null) return false;
                // The unused donor remains a completely normal 27-slot chest.
                stamp(pair.b,null);
                pair=new Pair(pair.a,dest);
                data.putLong("B",f.pos().asLong());
            } else {
                BlockState a=level.getBlockState(pair.a.getBlockPos()), b=level.getBlockState(f.pos());
                ChestType side=data.getBoolean("Right") ? ChestType.RIGHT : ChestType.LEFT;
                var first=a.setValue(ChestBlock.TYPE,side);
                if (a.is(b.getBlock()) && a.getValue(ChestBlock.FACING)==b.getValue(ChestBlock.FACING)
                        && pair.a.getBlockPos().relative(ChestBlock.getConnectedDirection(first)).equals(f.pos())) {
                    if (!setPair(level,pair,first,b.setValue(ChestBlock.TYPE,side.getOpposite()))) return false;
                    pair.stampBoth(null);
                    book.retire(loose);
                    RelationCuts.tell(f.actor(),"两半已重新拼回原版大箱子。");
                    return true;
                }
            }
        } else {
            Mob mob=(Mob) f.target();
            if (mobile(book,mob)!=null) return false;
            data.putUUID("Mob",mob.getUUID());
        }
        data.putBoolean("Live",true);
        book.retire(loose);
        Edge edge=book.issue(f.actor().getUUID(),PAIR,data);
        pair.stampBoth(edge);
        if (f.target() instanceof Mob host) {
            CompoundTag mark=new CompoundTag();
            mark.putUUID(STAMP,edge.id());
            host.getPersistentData().put(ON_MOB,mark);
        }
        RelationCuts.tell(f.actor(),"已接通 54 格。空手右键任一端查看，两个真实箱子都要保留。");
        return true;
    }

    static boolean open(ServerPlayer player, BlockPos pos, Mob mobileEnd) {
        ServerLevel level=player.serverLevel();
        if (mobileEnd==null && !supported(level.getBlockState(pos))) return false;
        if (mobileEnd!=null && !mobileEnd.getPersistentData().contains(ON_MOB)) return false;
        RelationBook book=RelationBook.get(level);
        Edge edge=mobileEnd==null ? stamped(book,level,chest(level,pos)) : mobile(book,mobileEnd);
        if (edge==null || !edge.live() || !edge.signed(player.getUUID(),PAIR) || !edge.in(level)) return false;
        Pair pair=Pair.load(player,book,edge);
        if (pair==null) {
            book.retire(edge);
            RelationCuts.tell(player,"远端已被替换或重新并箱，联系解除。");
            return true;
        }
        if (!pair.permitted(player)) {
            RelationCuts.tell(player,"有一端被遮挡、锁住或禁止访问。");
            return true;
        }
        boolean right=edge.data().getBoolean("Right");
        CompoundContainer inventory=new CompoundContainer(right?pair.a:pair.b,right?pair.b:pair.a) {
            @Override
            public boolean stillValid(Player viewer) {
                if (viewer!=player || player.serverLevel()!=level || !player.isAlive() || player.isSpectator()) return false;
                boolean local=mobileEnd!=null
                        ? mobileEnd.isAlive() && mobileEnd.level()==level && mobile(book,mobileEnd)==edge
                            && mobileEnd.distanceToSqr(viewer)<=64
                        : pos.distToCenterSqr(viewer.position())<=64;
                if (!local || !valid(pair.a) || !valid(pair.b)) return false;
                if (level.getGameTime()%20==0) {
                    visit(level,pair.a.getBlockPos());
                    visit(level,pair.b.getBlockPos());
                }
                return true;
            }

            private boolean valid(ChestBlockEntity box) {
                BlockPos at=box.getBlockPos();
                return chest(level,at)==box && stamped(book,level,box)==edge && single(level,at)
                        && !box.isRemoved() && !MachineAutomation.closed(level,at);
            }
        };
        if (!inventory.stillValid(player)) return false;
        player.openMenu(new SimpleMenuProvider((id,inv,user)->ChestMenu.sixRows(id,inv,inventory),
                ConceptSight.canSee(player)
                        ? Component.literal("相连的箱子 · " + (mobileEnd==null ? "远端" : mobileEnd.getName().getString()))
                        : Component.translatable("container.chestDouble")));
        return true;
    }
}

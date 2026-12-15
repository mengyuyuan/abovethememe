package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.GateLinks.Link;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;

/** The sheet carries the surface. Its old coordinates are only for recovery and restoration. */
public final class LivingGate implements RuleLayer {
    public static final int NETHER_X = 1, NETHER_Z = 2, END = 3, GATEWAY = 4;
    private static final int MASK = BLOCK_PORTAL | BLOCK_SPECIAL;

    @Override public String prefix() { return "gate:"; }

    /** Only the visible surface belongs in a photograph. Never copy the ticket or exit. */
    public static int visibleKind(ServerPlayer player) {
        var link=GateLedger.get(player.serverLevel().getServer()).links.host(player.getUUID());
        return link!=null && GateTransit.available(player) ? link.kind : 0;
    }

    static int kind(BlockState s) {
        if (s.is(Blocks.NETHER_PORTAL)) return s.getValue(NetherPortalBlock.AXIS) == Direction.Axis.X ? NETHER_X : NETHER_Z;
        if (s.is(Blocks.END_PORTAL)) return END;
        return s.is(Blocks.END_GATEWAY) ? GATEWAY : 0;
    }

    private static boolean allowed(ServerPlayer actor, BlockPos pos) {
        var level = actor.serverLevel();
        return actor.mayBuild() && level.hasChunkAt(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.mayInteract(actor,pos);
    }

    // Vanilla may skip a portal's outline and report the block behind it.
    // Search only the visible part of that ray, using the actual portal slab.
    static BlockPos aimed(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        var eye = player.getEyePosition();
        var end = eye.add(player.getLookAngle().scale(6.5));
        var hit = level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.ANY,player));
        var limit = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : end;
        return BlockGetter.traverseBlocks(eye,limit,level,(world,pos) -> {
            if (!world.hasChunkAt(pos)) return null;
            int type = kind(world.getBlockState(pos));
            if (type == 0) return null;
            AABB slab = surfaceBounds(pos,type);
            return slab.contains(eye) || slab.clip(eye,limit).isPresent() ? pos.immutable() : null;
        }, world -> hit.getType() == HitResult.Type.BLOCK && kind(world.getBlockState(hit.getBlockPos())) != 0
                ? hit.getBlockPos() : null);
    }

    static AABB surfaceBounds(BlockPos pos, int kind) {
        var cell = new AABB(pos);
        return switch (kind) {
            case NETHER_X -> cell.deflate(0,0,.375);
            case NETHER_Z -> cell.deflate(.375,0,0);
            case END -> cell.contract(0,.25,0);
            default -> cell;
        };
    }

    private static Link inspect(Focus f, GateLinks links) {
        ServerLevel level = f.level();
        if (!allowed(f.actor(),f.pos()) || f.pos().distToCenterSqr(f.actor().position()) > 100) return null;
        BlockPos start = f.pos();
        int type = kind(level.getBlockState(start));
        if (type == 0) return null;
        String dim = level.dimension().location().toString();
        var cells = new LinkedHashSet<BlockPos>();
        var pending = new ArrayDeque<BlockPos>();
        pending.add(start);
        while (!pending.isEmpty()) {
            BlockPos p = pending.remove();
            if (!level.hasChunkAt(p)) return null;
            if (kind(level.getBlockState(p)) != type || !cells.add(p)) continue;
            if (cells.size() > GateLinks.MAX_CELLS || !allowed(f.actor(),p) || hasFlag(level,p,MASK)
                    || hasGraftFlag(level,p,GRAFT_PORTAL_LINK) || links.occupied(dim,p)) return null;
            if (type == GATEWAY) break;
            for (Direction d : Direction.values()) {
                if (d.getAxis() == (type == END ? Direction.Axis.Y : type == NETHER_X ? Direction.Axis.Z : Direction.Axis.X)) continue;
                pending.add(p.relative(d));
            }
        }
        return new Link(dim,type,List.copyOf(cells),f.actor().getUUID());
    }

    static void withdraw(ServerLevel level, Link link) {
        for (var pos : link.cells) {
            // Never remove a replacement block or a newly lit door during migration.
            if (link.legacy && !hasFlag(level,pos,BLOCK_PORTAL)) continue;
            if (kind(level.getBlockState(pos)) == link.kind) {
                if (level.getBlockEntity(pos) instanceof TheEndGatewayBlockEntity gateway)
                    link.gateway = GateLedger.snapshot(gateway);
                level.setBlock(pos,Blocks.AIR.defaultBlockState(),18);
            }
            if (link.legacy) clearSpecificBlockFlag(level,pos,MASK);
        }
    }

    private static boolean restore(ServerLevel level, Link link) {
        BlockState state = switch (link.kind) {
            case END -> Blocks.END_PORTAL.defaultBlockState();
            case GATEWAY -> Blocks.END_GATEWAY.defaultBlockState();
            default -> Blocks.NETHER_PORTAL.defaultBlockState().setValue(NetherPortalBlock.AXIS,
                    link.kind==NETHER_Z ? Direction.Axis.Z : Direction.Axis.X);
        };
        for (var pos : link.cells) {
            BlockState current = level.getBlockState(pos);
            if (!current.isAir() && kind(current)!=link.kind) return false;
        }
        for (var pos : link.cells) {
            if (level.isEmptyBlock(pos)) {
                level.setBlock(pos,state,18);
                if (level.getBlockEntity(pos) instanceof TheEndGatewayBlockEntity gateway) {
                    GateLedger.restore(gateway,link.gateway);
                    gateway.setChanged();
                }
            }
            if (link.legacy) clearSpecificBlockFlag(level,pos,MASK);
        }
        return true;
    }

    private static boolean inReach(Focus f, ServerPlayer target) {
        return target == f.actor() || target.level() == f.level()
                && target.distanceToSqr(f.actor()) <= 25 && f.actor().hasLineOfSight(target)
                && ConceptKnifeDispatcher.canConceptKnifeCut(f.actor(),target);
    }

    private static Link lost(Focus f, GateLinks links) {
        if (!f.block() || !allowed(f.actor(),f.pos()) || f.pos().distToCenterSqr(f.actor().position()) > 100) return null;
        Link link = links.at(f.level(),f.pos());
        return link != null && link.host == null && link.owner.equals(f.actor().getUUID())
                && link.cells.stream().allMatch(p -> allowed(f.actor(),p)) ? link : null;
    }

    @Override public void list(Focus f, List<TraitEntry> rows) {
        if (!f.block() && !(f.target() instanceof ServerPlayer)) return;
        GateLinks links = GateLedger.get(f.level().getServer()).links;
        if (f.block()) {
            if (lost(f,links) != null)
                row(rows,"recover","[门身] 补取门身纸","在原门框补取未嫁接的门身纸，原纸失效。");
            else if (inspect(f,links) != null)
                row(rows,"surface","[形态] 门身 · 化身传送门","切走门面。别人穿过你时，下界门按你的当前位置换算出口，末地门保留去向。");
        } else if (f.target() instanceof ServerPlayer p && links.host(p.getUUID()) != null && inReach(f,p)) {
            row(rows,"body","[形态] 切回门身","恢复人形。可将纸转给别人，或贴回原框复原。");
        }
    }

    @Override public ItemStack cut(Focus f, String key) {
        var book = GateLedger.get(f.level().getServer());
        Link link;
        if (f.block() && "surface".equals(key)) {
            link = inspect(f,book.links);
            if (link == null) return ItemStack.EMPTY;
            book.links.register(link);
            withdraw(f.level(),link);
        } else if (f.block() && "recover".equals(key)) {
            link = lost(f,book.links);
            if (link == null) return ItemStack.EMPTY;
            book.links.reissue(link);
        } else if ("body".equals(key) && f.target() instanceof ServerPlayer p && inReach(f,p)) {
            link = book.links.host(p.getUUID());
            if (link == null) return ItemStack.EMPTY;
            GateTransit.show(p,link,0);
            book.links.reissue(link);
            link.owner = f.actor().getUUID();
        } else return ItemStack.EMPTY;
        book.setDirty();
        String label = link.kind == END ? "末地传送门" : link.kind == GATEWAY ? "末地折跃门" : "下界传送门";
        return paper(link.ticket.toString(),"[门身] " + label + " · " + link.base.toShortString(),
                "对空右键化身，或右键其他玩家。潜行时门面保持、暂停通行，松开重开。持刀 X 切回，贴回原框复原。");
    }

    @Override public boolean apply(Focus f, ItemStack paper, String key) {
        if (!f.block() && !(f.target() instanceof ServerPlayer)) return false;
        var book = GateLedger.get(f.level().getServer());
        UUID ticket;
        try { ticket = UUID.fromString(key); }
        catch (IllegalArgumentException invalid) { return false; }
        Link link = book.links.ticket(ticket);
        if (link == null || link.host != null) return false;
        if (f.block()) {
            if (book.links.at(f.level(),f.pos()) != link || !link.cells.stream().allMatch(p -> allowed(f.actor(),p))) return false;
            if (!restore(f.level(),link)) return false;
            book.links.remove(link);
        } else if (f.target() instanceof ServerPlayer p) {
            if (!inReach(f,p)) {
                f.actor().displayClientMessage(Component.literal("请靠近目标再使用。"),true);
                return false;
            }
            if (book.links.host(p.getUUID()) != null || !GateTransit.available(p)) return false;
            book.links.bind(link,p.getUUID());
            GateTransit.update(p,book.links,link);
        } else return false;
        book.setDirty();
        return true;
    }
}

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
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;

/** Cut a live surface once. The fixed end stays in the world while the moving end changes hands. */
public final class LivingGate implements RuleLayer {
    public static final int NETHER_X = 1, NETHER_Z = 2, END = 3, GATEWAY = 4;
    private static final int MASK = BLOCK_PORTAL | BLOCK_SPECIAL;

    @Override public String prefix() { return "gate:"; }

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

    private static boolean consent(Focus f, ServerPlayer target) {
        return target == f.actor() || target.isShiftKeyDown() && target.level() == f.level()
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
                row(rows,"recover","[门身] 补取门身纸","仅限未嫁接的原门。补取会使旧纸失效。");
            else if (inspect(f,links) != null)
                row(rows,"surface","[形态] 门身 · 化身传送门","切下整扇门的通行权。嫁接后，原门与玩家身体双向相通。");
        } else if (f.target() instanceof ServerPlayer p && links.host(p.getUUID()) != null && consent(f,p)) {
            row(rows,"body","[形态] 切回门身","恢复人形，原门暂停。可将纸转给别人，或贴回原门恢复它的去向。");
        }
    }

    @Override public ItemStack cut(Focus f, String key) {
        var book = GateLedger.get(f.level().getServer());
        Link link;
        if (f.block() && "surface".equals(key)) {
            link = inspect(f,book.links);
            if (link == null) return ItemStack.EMPTY;
            book.links.register(link);
            for (var cell : link.cells) setBlockFlag(f.level(),cell,MASK);
        } else if (f.block() && "recover".equals(key)) {
            link = lost(f,book.links);
            if (link == null) return ItemStack.EMPTY;
            book.links.reissue(link);
        } else if ("body".equals(key) && f.target() instanceof ServerPlayer p && consent(f,p)) {
            link = book.links.host(p.getUUID());
            if (link == null) return ItemStack.EMPTY;
            GateTransit.show(p,link,0);
            book.links.reissue(link);
            link.owner = f.actor().getUUID();
        } else return ItemStack.EMPTY;
        book.setDirty();
        String label = link.kind == END ? "末地传送门" : link.kind == GATEWAY ? "末地折跃门" : "下界传送门";
        return paper(link.ticket.toString(),"[门身] " + label + " · " + link.base.toShortString(),
                "对空右键化身，或右键潜行玩家。潜行合门，持刀 X 切回，贴回原址复原。");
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
            book.links.remove(link);
            for (var cell : link.cells) clearSpecificBlockFlag(f.level(),cell,MASK);
        } else if (f.target() instanceof ServerPlayer p) {
            if (!consent(f,p)) {
                f.actor().displayClientMessage(Component.literal("请让对方在身边潜行，接受门身。"),true);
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

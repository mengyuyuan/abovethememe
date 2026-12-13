package com.abovethememe.core.conceptknife;

import com.abovethememe.block.MinedEntityBlock;
import com.abovethememe.block.MinedEntityBlockEntity;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import static com.abovethememe.core.conceptknife.TraitReactions.*;

/** Move the whole statue, including its one live captivity token, by exactly one cell.
 * Never hand a block entity to a vanilla moving piston or falling sand entity. */
public final class MovingBody {
    private MovingBody() {}
    private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    static boolean unattached(ServerLevel level, BlockPos at) {
        // An external machine inventory or other location-bound power must be cut back first.
        return BlockMechanicManager.getMask(level, at) == 0 && BlockMechanicManager.getGraftMask(level, at) == 0
                && BlockUiGraftManager.getServerGraft(level, at) == null;
    }

    public static void fall(ServerLevel level, BlockPos from) {
        if (!(level.getBlockEntity(from) instanceof MinedEntityBlockEntity body) || !body.isLoose()) return;
        if (!move(level, from, Direction.DOWN, false) && body.isSolidCollision()
                && level.isInWorldBounds(from.below()) && level.getBlockState(from.below()).isAir()
                && unattached(level, from) && level.getWorldBorder().isWithinBounds(from)) {
            // A living body temporarily blocking the shaft can leave without a block update.
            level.scheduleTick(from, body.getBlockState().getBlock(), 10);
        }
    }

    public static boolean canPush(ServerLevel level, BlockPos from, Direction direction) {
        return ready(level, from, direction, true);
    }

    private static boolean ready(ServerLevel level, BlockPos from, Direction direction, boolean piston) {
        BlockPos to = from.relative(direction);
        if (!level.isLoaded(from) || !level.isLoaded(to) || !level.isInWorldBounds(to)
                || !level.getWorldBorder().isWithinBounds(to) || !level.getBlockState(to).isAir()
                || !(level.getBlockState(from).getBlock() instanceof MinedEntityBlock)
                || !(level.getBlockEntity(from) instanceof MinedEntityBlockEntity body)
                || !unattached(level, from) || !unattached(level, to)) return false;
        int flags = (body.isSolidCollision() ? SOLID : 0) | (body.isLoose() ? LOOSE : 0) | (piston ? THRUST : 0);
        if (!(piston ? Response.SLIDE : Response.FALL).accepts(flags)) return false;
        if (body.getCapturedPlayerToken() != null) {
            var rec = PlayerBlockCaptivityManager.getRecord(body.getPlayerUuid());
            if (rec == null || !rec.token.equals(body.getCapturedPlayerToken()) || !from.equals(rec.blockPos)
                    || rec.hostKind != PlayerBlockCaptivityManager.HostKind.PLACED_BLOCK
                    || !rec.dimension.equals(level.dimension())) return false;
        }
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(to).deflate(.001),
                other -> other.isAlive() && !other.noPhysics && !other.isSpectator()).isEmpty();
    }

    public static boolean move(ServerLevel level, BlockPos from, Direction direction, boolean piston) {
        if (!ready(level, from, direction, piston)) return false;
        BlockPos to = from.relative(direction);
        BlockState state = level.getBlockState(from);
        var original = (MinedEntityBlockEntity) level.getBlockEntity(from);
        var saved = original.saveWithoutMetadata(com.abovethememe.port.Port.registries());
        BlockState previous = level.getBlockState(to);
        // Keep the original intact until the new, initially empty block entity exists.
        if (!level.setBlock(to, state, QUIET)) return false;
        if (!(level.getBlockEntity(to) instanceof MinedEntityBlockEntity moved)
                || level.getBlockEntity(from) != original || !level.setBlock(from, Blocks.AIR.defaultBlockState(), QUIET)) {
            if (level.getBlockState(to).is(state.getBlock())) level.setBlock(to, previous, QUIET);
            return false;
        }
        moved.loadWithComponents(saved,com.abovethememe.port.Port.registries());
        moved.beginSlide(direction);
        moved.setChanged();
        if (moved.getCapturedPlayerToken() != null)
            PlayerBlockCaptivityManager.onTokenPlacedAsBlock(level, to, moved, false);
        level.sendBlockUpdated(to, previous, state, Block.UPDATE_CLIENTS);
        level.getChunkSource().getLightEngine().checkBlock(to);
        level.updateNeighbourForOutputSignal(from, state.getBlock());
        level.updateNeighbourForOutputSignal(to, state.getBlock());
        if (moved.isLoose()) level.scheduleTick(to, state.getBlock(), 2);
        // On extension vanilla will notify the old cell when installing its moving head.
        // An intermediate air notification could make the powered base enqueue a second push.
        if (!piston || !level.getBlockState(from.relative(direction.getOpposite())).is(Blocks.PISTON)
                && !level.getBlockState(from.relative(direction.getOpposite())).is(Blocks.STICKY_PISTON))
            level.updateNeighborsAt(from, state.getBlock());
        level.updateNeighborsAt(to, state.getBlock());
        level.sendParticles(ParticleTypes.END_ROD, from.getX() + .5, from.getY() + .45, from.getZ() + .5,
                6, .18, .15, .18, .01);
        return true;
    }

    public static void refund(ServerLevel level, BlockPos pos, MinedEntityBlockEntity body) {
        String kind = body.getAddedGravity();
        if (kind.isEmpty()) return;
        body.setAddedGravity("");
        Block.popResource(level, pos, JsonTraitPaperItem.createBlockTraitPaper(
                ISeveredCapability.TRAIT_BLOCK_SPECIAL, "gravity:" + kind, "方块化身"));
    }
}

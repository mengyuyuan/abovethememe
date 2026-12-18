package com.abovethememe.yulong;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HALF;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN;

/** No ticking block entities. Doors and temporary portals schedule their own close. */
public class StationBlock extends StationUse {
    private static final VoxelShape PANEL_X = box(6, 0, 0, 10, 16, 16);
    private static final VoxelShape PANEL_Z = box(0, 0, 6, 16, 16, 10);
    private static final VoxelShape DESK = box(0, 0, 0, 16, 13, 16);
    private static final VoxelShape PAD = box(0, 0, 0, 16, 8, 16);
    private static final VoxelShape COLUMN = box(3, 0, 3, 13, 16, 13);
    private static final VoxelShape SCREEN = box(1, 0, 1, 15, 16, 15);
    public final ModuleType type;

    private static Properties properties(ModuleType type) {
        Properties p = BlockBehaviour.Properties.of().strength(2.4F, 8F)
                .sound(type == ModuleType.GLASS ? SoundType.GLASS : SoundType.METAL)
                .lightLevel(s -> type.light());
        if (type.portal() || type==ModuleType.FILM) p.noCollission().noLootTable();
        if (type==ModuleType.STAIR || type==ModuleType.TITANIUM_STAIR || type==ModuleType.BRACE
                || type==ModuleType.PLANTER || type==ModuleType.COFFER) p.noOcclusion();
        if (type==ModuleType.COFFER || type==ModuleType.SILL || type==ModuleType.FROST
                || type==ModuleType.BLUE || type==ModuleType.SUN) p.emissiveRendering((s,l,pos)->true);
        if (type==ModuleType.LEAF) p.sound(SoundType.GRASS).strength(.3f);
        if (type==ModuleType.FIN || type==ModuleType.SLAB || type==ModuleType.LENS
                || type == ModuleType.GLASS || type == ModuleType.BEACON || type == ModuleType.CAPSULE
                || type == ModuleType.BENCH || type == ModuleType.SEAT || type.interactive()) p.noOcclusion();
        return p;
    }

    private StationBlock(ModuleType type) {
        super(properties(type));
        this.type = type;
        registerDefaultState(defaultBlockState().setValue(HORIZONTAL_FACING, Direction.NORTH));
    }

    public static StationBlock create(ModuleType type) {
        return switch (type) {
            case GATE -> new Gate();
            case HATCH -> new Hatch();
            case STAIR, TITANIUM_STAIR -> new Step(type);
            default -> new StationBlock(type);
        };
    }

    @Override public void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(HORIZONTAL_FACING);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override public BlockState rotate(BlockState s, Rotation rotation) {
        return s.setValue(HORIZONTAL_FACING, rotation.rotate(s.getValue(HORIZONTAL_FACING)));
    }

    @Override public BlockState mirror(BlockState s, Mirror mirror) {
        return s.rotate(mirror.getRotation(s.getValue(HORIZONTAL_FACING)));
    }

    @Override public VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (type) {
            case GATE -> s.getValue(OPEN) ? Shapes.empty()
                    : s.getValue(HORIZONTAL_FACING).getAxis() == Direction.Axis.X ? PANEL_X : PANEL_Z;
            case HATCH -> s.getValue(OPEN) ? box(0,0,0,16,2,16) : Shapes.block();
            case FILM -> box(0,0,0,16,2,16);
            case RETURN_GATE, CITY_GATE, HALL_GATE, SUMMIT_GATE ->
                    s.getValue(HORIZONTAL_FACING).getAxis()==Direction.Axis.X ? PANEL_X : PANEL_Z;
            case SEAT, CAPSULE, SLAB -> PAD;
            case BRACE -> s.getValue(HORIZONTAL_FACING).getAxis()==Direction.Axis.Z
                    ? box(0,0,1,16,16,15) : box(1,0,0,15,16,16);
            case PLANTER -> Shapes.block();
            case COFFER -> box(0,3,0,16,16,16);
            case FIN -> box(0,8,0,16,16,16);
            case LENS -> box(1,4,1,15,12,15);
            case BENCH -> DESK;
            case BEACON -> COLUMN;
            case RECEIVER, RECORDER, SCANNER, MEDIC -> SCREEN;
            default -> Shapes.block();
        };
    }

    @Override public boolean skipRendering(BlockState s, BlockState other, Direction side) {
        return (type == ModuleType.GLASS || type.portal()) && other.is(this) || super.skipRendering(s, other, side);
    }

    @Override protected InteractionResult operate(BlockState state, Level level, BlockPos pos, Player player,
                                            InteractionHand hand, BlockHitResult hit) {
        if (!type.interactive()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p && !p.isSpectator()) {
            if (type == ModuleType.GATE) Gate.lift(p.serverLevel(), pos);
            else if (type==ModuleType.HATCH) {
                if (!state.getValue(OPEN)) {
                    level.setBlockAndUpdate(pos,state.setValue(OPEN,true));
                    level.scheduleTick(pos,this,160);
                    Xiaoshi.hint(p,"3614 号临时传送门。请进入。");
                } else Transit.cross(p,pos,type);
            } else if (type.portal() || type==ModuleType.FILM || type==ModuleType.LIFT) Transit.cross(p,pos,type);
            else Xiaoshi.use(p, pos, type);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (type == ModuleType.MAT && entity instanceof Player p && !p.isSpectator() && level instanceof ServerLevel sl) {
            var near = pos.above().relative(state.getValue(HORIZONTAL_FACING));
            if (sl.hasChunkAt(near)) Gate.lift(sl, near);
        }
    }

    @Override public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!(level instanceof ServerLevel) || level!=entity.level() || !entity.isAlive()) return;
        if ((type.portal() || type==ModuleType.FILM || type==ModuleType.HATCH && state.getValue(OPEN))
                && (type!=ModuleType.FILM || entity.getY()<=pos.getY()+.3))
            Transit.cross(entity,pos,type);
    }

    @Override public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (type==ModuleType.FILM) level.removeBlock(pos,false);
    }

    /** Fixed straight treads also serve as inverted cornices. Facing denotes
     * the lower edge. Use the same state for player placement and generation. */
    private static final class Step extends StationBlock {
        private static final VoxelShape[] TREADS=new VoxelShape[8];
        static {
            for(Direction d:Direction.Plane.HORIZONTAL) for(Half half:Half.values()) {
                boolean upper=half==Half.TOP;
                int x=d==Direction.WEST?8:0, z=d==Direction.NORTH?8:0;
                int width=d.getAxis()==Direction.Axis.X?8:16;
                int depth=d.getAxis()==Direction.Axis.Z?8:16;
                TREADS[2*d.get2DDataValue()+half.ordinal()]=Shapes.or(
                        upper?box(0,8,0,16,16,16):PAD,box(x,0,z,x+width,16,z+depth));
            }
        }
        Step(ModuleType kind) {
            super(kind);
            registerDefaultState(defaultBlockState().setValue(HALF,Half.BOTTOM));
        }
        @Override public void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(HALF);
        }
        @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
            Direction face=ctx.getClickedFace();
            boolean upper=face==Direction.DOWN || (face!=Direction.UP &&
                    ctx.getClickLocation().y-ctx.getClickedPos().getY()>.5);
            return super.getStateForPlacement(ctx).setValue(HALF,upper?Half.TOP:Half.BOTTOM);
        }
        @Override public VoxelShape getShape(BlockState s,BlockGetter level,BlockPos pos,CollisionContext ctx) {
            return TREADS[2*s.getValue(HORIZONTAL_FACING).get2DDataValue()+s.getValue(HALF).ordinal()];
        }
    }

    private static final class Hatch extends StationBlock {
        Hatch() {
            super(ModuleType.HATCH);
            registerDefaultState(defaultBlockState().setValue(OPEN,false));
        }
        @Override public void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(OPEN);
        }
        @Override public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (!state.getValue(OPEN)) return;
            if (level.getEntitiesOfClass(LivingEntity.class,new AABB(pos)).isEmpty())
                level.setBlockAndUpdate(pos,state.setValue(OPEN,false));
            else level.scheduleTick(pos,this,20);
        }
    }

    private static final class Gate extends StationBlock {
        Gate() {
            super(ModuleType.GATE);
            registerDefaultState(defaultBlockState().setValue(OPEN, false));
        }

        @Override public void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(OPEN);
        }

        static void lift(ServerLevel level, BlockPos at) {
            BlockState root = level.getBlockState(at);
            if (!(root.getBlock() instanceof Gate) || root.getValue(OPEN)) return;
            var width = root.getValue(HORIZONTAL_FACING).getClockWise();
            for (int i=-2; i<=2; i++) for (int j=-2; j<=2; j++) {
                var pos = at.relative(width,i).above(j);
                if (!level.hasChunkAt(pos)) continue;
                var s = level.getBlockState(pos);
                if (!s.is(root.getBlock()) || s.getValue(HORIZONTAL_FACING) != root.getValue(HORIZONTAL_FACING)) continue;
                level.setBlock(pos,s.setValue(OPEN,true),Block.UPDATE_ALL);
                level.scheduleTick(pos,s.getBlock(),48);
            }
            level.playSound(null,at,com.abovethememe.registry.ModSounds.YULONG_GATE.get(),
                    net.minecraft.sounds.SoundSource.BLOCKS,.58F,1F);
        }

        @Override public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (!state.getValue(OPEN)) return;
            if (!level.getEntitiesOfClass(LivingEntity.class,new AABB(pos).inflate(.9,2,.9)).isEmpty())
                level.scheduleTick(pos,this,12);
            else level.setBlock(pos,state.setValue(OPEN,false),Block.UPDATE_ALL);
        }
    }
}

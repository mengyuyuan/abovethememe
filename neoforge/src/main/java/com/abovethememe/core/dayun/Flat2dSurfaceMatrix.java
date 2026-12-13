package com.abovethememe.core.dayun;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.HayBlock;
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.MagmaBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.RedStoneOreBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RedstoneWallTorchBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.StonecutterBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.WoolCarpetBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.Tags;

import javax.annotation.Nullable;

public final class Flat2dSurfaceMatrix {

    public enum SurfaceCategory {
        SOLID,
        ICE,
        GLASS,
        HONEY,
        SLIME,
        ART_FRAME,
        GAP_FRAME,
        WATER_RAIN,
        HOT_HAZARD,
        SHARP_CUTTER,
        POWDER_SNOW,
        SOFT_SILENT,
        ELECTROSTATIC,
        GRAVITY_SAND
    }

    private Flat2dSurfaceMatrix() {
    }

    public static SurfaceCategory classify(@Nullable Level level, BlockPos pos, BlockState state) {
        return classify(level, pos, state, null);
    }

    public static SurfaceCategory classify(@Nullable Level level, BlockPos pos, BlockState state,
                                           @Nullable Direction face) {
        if (state == null || state.isAir()) {
            return SurfaceCategory.SOLID;
        }
        var blk = state.getBlock();
        if (blk instanceof HoneyBlock || state.is(Blocks.HONEY_BLOCK)) {
            return SurfaceCategory.HONEY;
        }
        if (blk instanceof SlimeBlock || state.is(Blocks.SLIME_BLOCK)) {
            return SurfaceCategory.SLIME;
        }
        if (blk instanceof IceBlock || state.is(BlockTags.ICE)) {
            return SurfaceCategory.ICE;
        }
        if (blk instanceof PowderSnowBlock || state.is(Blocks.POWDER_SNOW)) {
            return SurfaceCategory.POWDER_SNOW;
        }
        if (blk instanceof BaseFireBlock || blk instanceof MagmaBlock
                || (blk instanceof CampfireBlock && state.hasProperty(CampfireBlock.LIT) && state.getValue(CampfireBlock.LIT))
                || !state.getFluidState().isEmpty() && state.getFluidState().getType().getFluidType().getTemperature() >= 1000) {
            return SurfaceCategory.HOT_HAZARD;
        }
        if (!state.getFluidState().isEmpty()
                || (level != null && (face == null || face == Direction.UP) && level.isRainingAt(pos.above()))) {
            return SurfaceCategory.WATER_RAIN;
        }
        if (blk instanceof CactusBlock || blk instanceof SweetBerryBushBlock
                || blk instanceof PointedDripstoneBlock || blk instanceof StonecutterBlock) {
            return SurfaceCategory.SHARP_CUTTER;
        }
        if (blk instanceof WoolCarpetBlock || state.is(BlockTags.WOOL) || state.is(BlockTags.WOOL_CARPETS)
                || blk instanceof HayBlock) {
            return SurfaceCategory.SOFT_SILENT;
        }
        if (state.is(Blocks.REDSTONE_BLOCK) || blk instanceof RedStoneOreBlock || blk instanceof LightningRodBlock
                || blk instanceof RedStoneWireBlock || blk instanceof RedstoneWallTorchBlock) {
            return SurfaceCategory.ELECTROSTATIC;
        }
        if (state.is(Blocks.BOOKSHELF) || blk instanceof ChiseledBookShelfBlock || blk instanceof WallSignBlock) {
            return SurfaceCategory.ART_FRAME;
        }
        if (level != null && !level.getEntitiesOfClass(Painting.class, new AABB(pos).inflate(1.5)).isEmpty()) {
            return SurfaceCategory.ART_FRAME;
        }
        if (blk instanceof TransparentBlock || state.is(Tags.Blocks.GLASS_BLOCKS)) {
            return SurfaceCategory.GLASS;
        }
        if (blk instanceof IronBarsBlock || blk instanceof StainedGlassPaneBlock || blk instanceof FenceBlock
                || blk instanceof DoorBlock || blk instanceof TrapDoorBlock || blk instanceof SlabBlock) {
            return SurfaceCategory.GAP_FRAME;
        }
        if (blk instanceof FallingBlock) {
            return SurfaceCategory.GRAVITY_SAND;
        }
        return SurfaceCategory.SOLID;
    }

    public static boolean isAttachableSurface(Level level, BlockPos pos) {
        if (level == null || !level.isLoaded(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.getBlock() instanceof BaseFireBlock) {
            return false;
        }
        return !state.getCollisionShape(level, pos).isEmpty()
                || state.getBlock() instanceof TransparentBlock
                || state.getBlock() instanceof PowderSnowBlock;
    }

    public static float getSpeedMultiplier(SurfaceCategory cat, boolean wet) {
        float base = switch (cat) {
            case ICE -> 1.48f;
            case GLASS -> 1.35f;
            case POWDER_SNOW -> 1.28f;
            case ELECTROSTATIC -> 1.15f;
            case HONEY -> 0.25f;
            case WATER_RAIN -> 0.45f;
            default -> 1.0f;
        };
        if (wet && cat != SurfaceCategory.WATER_RAIN && cat != SurfaceCategory.HONEY && cat != SurfaceCategory.ELECTROSTATIC) {
            base *= 0.45f;
        }
        return base;
    }

    public static float getFriction(SurfaceCategory cat) {
        return switch (cat) {
            case ICE -> 0.982f;
            case GLASS, POWDER_SNOW -> 0.92f;
            case HONEY -> 0.45f;
            default -> 0.78f;
        };
    }

    public static boolean blocksSculkVibration(Level level, BlockPos pos) {
        if (level == null || pos == null || !level.isLoaded(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        return classify(level, pos, state) == SurfaceCategory.SOFT_SILENT;
    }

    public static boolean allowsCeilingHang(SurfaceCategory cat, boolean wet) {
        if (cat == SurfaceCategory.HONEY || cat == SurfaceCategory.ELECTROSTATIC) {
            return true;
        }
        return !wet && cat != SurfaceCategory.WATER_RAIN;
    }

    public static float getWallWetSlipSpeed(SurfaceCategory cat, boolean wet, Direction face) {
        if (face == null || face.getAxis() == Direction.Axis.Y) {
            return 0.0f;
        }
        if (cat == SurfaceCategory.HONEY || cat == SurfaceCategory.ELECTROSTATIC) {
            return 0.0f;
        }
        if (wet || cat == SurfaceCategory.WATER_RAIN) {
            return 0.045f;
        }
        return 0.0f;
    }
}

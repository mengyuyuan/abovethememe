package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.config.ServerConfig;
import com.abovethememe.entity.slice.SlicedBlockEntity;
import com.abovethememe.network.ConceptSlashPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.level.BlockEvent;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class BlockSliceProcessor {
    private BlockSliceProcessor() {
    }

    public static Vec3 computeCutNormal(ServerPlayer player, ConceptKnifeDispatcher.BorrowedForm form) {
        if (form == ConceptKnifeDispatcher.BorrowedForm.PAPER_WIDE) {
            return new Vec3(0.0, 1.0, 0.0);
        }
        Vec3 look = player.getLookAngle().normalize();
        Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
        if (right.lengthSqr() < 1e-4) {
            right = new Vec3(1.0, 0.0, 0.0);
        } else {
            right = right.normalize();
        }
        Vec3 up = right.cross(look).normalize();
        // Diagonal 35-degree slash normal
        Vec3 normal = up.scale(0.82).add(right.scale(0.57)).normalize();
        if (normal.y < 0.0) {
            normal = normal.scale(-1.0);
        }
        return normal;
    }

    public static int sliceBlocksAlongPlane(ServerLevel level, ServerPlayer player, BlockPos origin,
                                            ConceptKnifeDispatcher.BorrowedForm form, boolean charged) {
        int maxBlocks = charged ? ServerConfig.SLICE_CHARGED_MAX_BLOCKS.get() : ServerConfig.SLICE_NORMAL_MAX_BLOCKS.get();
        boolean allowUnbreakable = ServerConfig.SLICE_ALLOW_BEDROCK_AND_UNBREAKABLE.get();
        boolean sculptureMode = ServerConfig.SLICE_KEEP_SCULPTURE_HALF_BLOCKS.get()
                || form == ConceptKnifeDispatcher.BorrowedForm.SHEARS_PRECISE;

        Vec3 normal = computeCutNormal(player, form);
        Vec3 look = player.getLookAngle().normalize();
        Vec3 planeCenter = Vec3.atCenterOf(origin);

        int depth = charged ? 6 : 3;
        int radius = charged ? 3 : 1;
        Set<BlockPos> candidates = new LinkedHashSet<>();

        for (int step = 0; step <= depth; step++) {
            BlockPos base = BlockPos.containing(planeCenter.add(look.scale(step)));
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dy = -radius; dy <= radius; dy++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        BlockPos pos = base.offset(dx, dy, dz);
                        Vec3 rel = Vec3.atCenterOf(pos).subtract(planeCenter);
                        if (Math.abs(rel.dot(normal)) <= 0.85) {
                            candidates.add(pos);
                        }
                    }
                }
            }
        }

        List<BlockPos> toSlice = new ArrayList<>();
        if (player.mayBuild()) {
            for (BlockPos pos : candidates) {
                if (toSlice.size() >= maxBlocks) {
                    break;
                }
                if (!level.getWorldBorder().isWithinBounds(pos) || !level.mayInteract(player, pos)) {
                    continue;
                }
                BlockState state = level.getBlockState(pos);
                if (state.isAir() || !state.getFluidState().isEmpty()) {
                    continue;
                }
                float speed = state.getDestroySpeed(level, pos);
                if (speed < 0.0f && !allowUnbreakable) {
                    continue;
                }
                if (Port.post(NeoForge.EVENT_BUS, new BlockEvent.BreakEvent(level, pos, state, player))) {
                    continue;
                }
                toSlice.add(pos);
            }
        }

        if (toSlice.isEmpty()) {
            return 0;
        }

        for (BlockPos pos : toSlice) {
            BlockHarvest.run(player, pos, () -> BlockHarvest.remove(player,pos,
                    () -> sliceSingleBlock(level, pos, normal, sculptureMode)));
        }

        ModNetwork.sendToTracking(player, new ConceptSlashPacket(
                planeCenter.x, planeCenter.y, planeCenter.z,
                (float) look.x, (float) look.y, (float) look.z,
                (float) normal.x, (float) normal.y, (float) normal.z,
                charged ? 4.4f : 2.6f,
                0xFF66EEFF
        ));
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, planeCenter.x, planeCenter.y, planeCenter.z, 3, 0.4, 0.4, 0.4, 0.0);
        level.playSound(null, origin, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 1.4f);
        return toSlice.size();
    }

    public static boolean sliceSingleBlock(ServerLevel level, BlockPos pos, Vec3 normal, boolean sculptureMode) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return false;
        }
        BlockEntity be = state.hasBlockEntity() ? level.getChunkAt(pos).getBlockEntity(pos) : null;
        if (be instanceof Container container) {
            Containers.dropContents(level, pos, container);
            container.clearContent();
        } else if (be instanceof SpawnerBlockEntity) {
            ExperienceOrb.award(level, Vec3.atCenterOf(pos), 20);
        } else if (be != null) {
            Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK).ifPresent(handler -> {
                for (int i = 0; i < handler.getSlots(); i++) {
                    ItemStack cur = handler.getStackInSlot(i);
                    if (!cur.isEmpty()) {
                        ItemStack extracted = handler.extractItem(i, cur.getCount(), false);
                        if (!extracted.isEmpty()) {
                            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, extracted);
                        }
                    }
                }
            });
        }

        var drop=BlockHarvest.sliceDrop(level,pos,state,()->level.setBlock(pos,Blocks.AIR.defaultBlockState(),3));
        if (drop==null) return false;

        SlicedBlockEntity upper = new SlicedBlockEntity(ModEntities.SLICED_BLOCK.get(), level);
        upper.configure(state, normal, 1, sculptureMode);
        upper.carryDrop(drop);
        upper.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        if (!level.addFreshEntity(upper)) upper.releaseDrop(level);

        SlicedBlockEntity lower = new SlicedBlockEntity(ModEntities.SLICED_BLOCK.get(), level);
        lower.configure(state, normal, -1, sculptureMode);
        lower.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        level.addFreshEntity(lower);

        level.sendParticles(ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 4, 0.2, 0.2, 0.2, 0.02);
        return true;
    }
}

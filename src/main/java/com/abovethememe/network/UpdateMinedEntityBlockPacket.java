package com.abovethememe.network;

import com.abovethememe.block.MinedEntityBlock;
import com.abovethememe.block.MinedEntityBlockEntity;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class UpdateMinedEntityBlockPacket {
    private final BlockPos pos;
    private final boolean showBase;
    private final float modelScale;
    private final float facingYaw;
    private final int poseIndex;
    private final float yOffset;
    private final boolean solidCollision;
    private final boolean releaseEntity;

    public UpdateMinedEntityBlockPacket(BlockPos pos, boolean showBase, float modelScale,
                                        float facingYaw, int poseIndex, float yOffset,
                                        boolean solidCollision, boolean releaseEntity) {
        this.pos = pos;
        this.showBase = showBase;
        this.modelScale = modelScale;
        this.facingYaw = facingYaw;
        this.poseIndex = poseIndex;
        this.yOffset = yOffset;
        this.solidCollision = solidCollision;
        this.releaseEntity = releaseEntity;
    }

    public static void encode(UpdateMinedEntityBlockPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeBoolean(msg.showBase);
        buf.writeFloat(msg.modelScale);
        buf.writeFloat(msg.facingYaw);
        buf.writeInt(msg.poseIndex);
        buf.writeFloat(msg.yOffset);
        buf.writeBoolean(msg.solidCollision);
        buf.writeBoolean(msg.releaseEntity);
    }

    public static UpdateMinedEntityBlockPacket decode(FriendlyByteBuf buf) {
        return new UpdateMinedEntityBlockPacket(
                buf.readBlockPos(),
                buf.readBoolean(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readInt(),
                buf.readFloat(),
                buf.readBoolean(),
                buf.readBoolean()
        );
    }

    public static void handle(UpdateMinedEntityBlockPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp == null || !sp.isAlive() || sp.isSpectator() || !sp.mayBuild()
                    || msg.pos.distToCenterSqr(sp.position()) > 64.0) {
                return;
            }
            ServerLevel sl = sp.serverLevel();
            long now = sl.getGameTime();
            if (now - sp.getPersistentData().getLong("abovethememe:update_mined_be_tick") < 4L) {
                return;
            }
            sp.getPersistentData().putLong("abovethememe:update_mined_be_tick", now);
            if (!sl.isLoaded(msg.pos) || !sl.mayInteract(sp, msg.pos)
                    || !(sl.getBlockEntity(msg.pos) instanceof MinedEntityBlockEntity be)) {
                return;
            }
            if (msg.releaseEntity) {
                if (!ConceptKnifeDispatcher.isUsingConceptKnife(sp)
                        && !ConceptKnifeDispatcher.hasConceptKnifeInInventory(sp)) {
                    return;
                }
                MinedEntityBlock.tryReleaseEntity(sl, msg.pos, be, sp);
                return;
            }
            float safeScale = Float.isFinite(msg.modelScale) ? msg.modelScale : be.getModelScale();
            float safeYaw = Float.isFinite(msg.facingYaw) ? msg.facingYaw : be.getFacingYaw();
            float safeYOffset = Float.isFinite(msg.yOffset) ? msg.yOffset : be.getYOffset();
            be.setShowBase(msg.showBase);
            be.setModelScale(safeScale);
            be.setFacingYaw(safeYaw);
            be.setPoseIndex(msg.poseIndex);
            be.setYOffset(safeYOffset);
            be.setSolidCollision(msg.solidCollision);
            be.setChanged();
            BlockState state = sl.getBlockState(msg.pos);
            sl.updateNeighbourForOutputSignal(msg.pos, state.getBlock());
            sl.sendBlockUpdated(msg.pos, state, state, 3);
        });
        ctx.get().setPacketHandled(true);
    }
}

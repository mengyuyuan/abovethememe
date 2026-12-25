package com.abovethememe.network;

import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.BlockSurfaces;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class SyncBlockSeverPacket {
    private final BlockPos pos;
    private final int mask;
    private final int graftMask;
    private final float graftedHardness;
    private final int graftedLight;
    private final String cropBlockId;
    private final int flowLevel;
    private final boolean clearAll;
    private final boolean clearChunk;
    private final String dimId;
    private int clientHints;
    private BlockSurfaces.View surface;
    private int[] ambience = com.abovethememe.core.conceptknife.BlockAmbience.EMPTY;

    public SyncBlockSeverPacket withAmbience(net.minecraft.server.level.ServerLevel level) {
        surface = BlockSurfaces.view(level,pos);
        if ((graftMask & BlockMechanicManager.GRAFT_ABILITY) != 0) {
            ambience = com.abovethememe.core.conceptknife.BlockSkillGrafts.ambienceAt(level,pos);
            clientHints = com.abovethememe.core.conceptknife.BlockSkillGrafts.clientHints(level,pos);
        }
        return this;
    }

    public SyncBlockSeverPacket(BlockPos pos, int mask) {
        this(pos, mask, 0, 1.5f, 0, "", 0, false, false, "");
    }

    public SyncBlockSeverPacket(BlockPos pos, int mask, int graftMask, float graftedHardness, int graftedLight) {
        this(pos, mask, graftMask, graftedHardness, graftedLight, "", 0, false, false, "");
    }

    public SyncBlockSeverPacket(BlockPos pos, int mask, int graftMask, float graftedHardness, int graftedLight, String cropBlockId) {
        this(pos, mask, graftMask, graftedHardness, graftedLight, cropBlockId, 0, false, false, "");
    }

    public SyncBlockSeverPacket(BlockPos pos, int mask, int graftMask, float graftedHardness, int graftedLight, String cropBlockId, int flowLevel) {
        this(pos, mask, graftMask, graftedHardness, graftedLight, cropBlockId, flowLevel, false, false, "");
    }

    public SyncBlockSeverPacket(BlockPos pos, int mask, int graftMask, float graftedHardness, int graftedLight, String cropBlockId, int flowLevel, String dimId) {
        this(pos, mask, graftMask, graftedHardness, graftedLight, cropBlockId, flowLevel, false, false, dimId);
    }

    private SyncBlockSeverPacket(BlockPos pos, int mask, int graftMask, float graftedHardness, int graftedLight, String cropBlockId, int flowLevel, boolean clearAll, boolean clearChunk, String dimId) {
        this.pos = pos;
        this.mask = mask;
        this.graftMask = graftMask;
        this.graftedHardness = graftedHardness;
        this.graftedLight = graftedLight;
        this.cropBlockId = cropBlockId == null ? "" : cropBlockId;
        this.flowLevel = Math.max(0, Math.min(8, flowLevel));
        this.clearAll = clearAll;
        this.clearChunk = clearChunk;
        this.dimId = dimId == null ? "" : dimId;
    }

    public static SyncBlockSeverPacket clearAll() {
        return new SyncBlockSeverPacket(BlockPos.ZERO, 0, 0, 1.5f, 0, "", 0, true, false, "");
    }

    public static SyncBlockSeverPacket clearChunk(net.minecraft.world.level.ChunkPos cp) {
        return clearChunk(cp, "");
    }

    public static SyncBlockSeverPacket clearChunk(net.minecraft.world.level.ChunkPos cp, String dimId) {
        return new SyncBlockSeverPacket(new BlockPos(cp.x, 0, cp.z), 0, 0, 1.5f, 0, "", 0, false, true, dimId);
    }

    public static void encode(SyncBlockSeverPacket msg, FriendlyByteBuf buf) {
        buf.writeBlockPos(msg.pos);
        buf.writeInt(msg.mask);
        buf.writeInt(msg.graftMask | msg.clientHints);
        buf.writeFloat(msg.graftedHardness);
        buf.writeInt(msg.graftedLight);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.cropBlockId, 128), 128);
        buf.writeVarInt(msg.flowLevel);
        buf.writeBoolean(msg.clearAll);
        buf.writeBoolean(msg.clearChunk);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.dimId, 128), 128);
        buf.writeVarIntArray(msg.ambience);
        buf.writeBoolean(msg.surface!=null);
        if (msg.surface!=null) {
            buf.writeUtf(msg.surface.host());
            buf.writeUtf(msg.surface.paint());
        }
    }

    public static SyncBlockSeverPacket decode(FriendlyByteBuf buf) {
        var msg = new SyncBlockSeverPacket(buf.readBlockPos(), buf.readInt(), buf.readInt(), buf.readFloat(),
                buf.readInt(), buf.readUtf(128), buf.readVarInt(), buf.readBoolean(), buf.readBoolean(), buf.readUtf(128));
        msg.ambience = buf.readVarIntArray(64);
        if (buf.readBoolean()) msg.surface=new BlockSurfaces.View(buf.readUtf(),buf.readUtf());
        return msg;
    }

    public static void handle(SyncBlockSeverPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHandler.handle(msg)));
        ctx.get().setPacketHandled(true);
    }

    private static final class ClientHandler {
        private static void handle(SyncBlockSeverPacket msg) {
            if (msg.clearAll) {
                BlockMechanicManager.clearClientCaches();
                com.abovethememe.client.vfx.NativeBlockDisplay.clear();
                return;
            }
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.level == null) {
                return;
            }
            if (!msg.dimId.isEmpty() && !mc.level.dimension().location().toString().equals(msg.dimId)) {
                return;
            }
            if (msg.clearChunk) {
                BlockMechanicManager.clearClientChunkCache(msg.pos.getX(), msg.pos.getZ());
                com.abovethememe.client.vfx.NativeBlockDisplay.forget(msg.pos.getX(),msg.pos.getZ());
                return;
            }
            boolean repainted=BlockSurfaces.update(msg.pos,msg.surface);
            var prevGraft = BlockMechanicManager.getClientGraft(msg.pos);
            int prevMask = BlockMechanicManager.getMask(mc.level, msg.pos);
            int prevFlowMask = prevGraft != null ? (prevGraft.graftMask() & (BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA)) : 0;
            int prevFlowLvl = prevGraft != null ? prevGraft.flowLevel() : 0;
            int prevVisMask = prevMask & (BlockMechanicManager.BLOCK_OPACITY | BlockMechanicManager.BLOCK_TRANSPARENCY);
            int prevGraftVisMask = prevGraft != null ? (prevGraft.graftMask() & (BlockMechanicManager.GRAFT_TRANSPARENT | BlockMechanicManager.GRAFT_OPAQUE)) : 0;

            BlockMechanicManager.updateClientCache(msg.pos, msg.mask);
            com.abovethememe.client.vfx.NativeBlockDisplay.update(msg.pos,msg.ambience);
            BlockMechanicManager.updateClientGraftCache(msg.pos, msg.graftMask, msg.graftedHardness, msg.graftedLight, msg.cropBlockId, msg.flowLevel);
            if (mc.level != null) {
                int nextFlowMask = msg.graftMask & (BlockMechanicManager.GRAFT_FLOW_WATER | BlockMechanicManager.GRAFT_FLOW_LAVA);
                int nextVisMask = msg.mask & (BlockMechanicManager.BLOCK_OPACITY | BlockMechanicManager.BLOCK_TRANSPARENCY);
                int nextGraftVisMask = msg.graftMask & (BlockMechanicManager.GRAFT_TRANSPARENT | BlockMechanicManager.GRAFT_OPAQUE);
                boolean visChanged = prevFlowMask != nextFlowMask || (nextFlowMask != 0 && prevFlowLvl != msg.flowLevel)
                        || prevVisMask != nextVisMask || prevGraftVisMask != nextGraftVisMask;
                if (visChanged && mc.level.isInWorldBounds(msg.pos) && mc.level.isLoaded(msg.pos)) {
                    var chunk = mc.level.getChunkAt(msg.pos);
                    // Replacement light engines can omit the vanilla sky height map.
                    var sky = chunk.getSkyLightSources();
                    if (sky != null) sky.update(mc.level, msg.pos.getX() & 15, msg.pos.getY(), msg.pos.getZ() & 15);
                }
                mc.level.getChunkSource().getLightEngine().checkBlock(msg.pos);
                if (visChanged || repainted) {
                    mc.levelRenderer.setBlocksDirty(
                            msg.pos.getX() - 1, msg.pos.getY() - 1, msg.pos.getZ() - 1,
                            msg.pos.getX() + 1, msg.pos.getY() + 1, msg.pos.getZ() + 1);
                }
            }
        }
    }
}

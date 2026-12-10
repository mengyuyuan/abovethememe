package com.abovethememe.network;

import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.authorbrush.AuthorFourthWallManager;
import com.abovethememe.core.authorbrush.AuthorRollbackManager;
import com.abovethememe.core.authorbrush.RealityLogRewriter;
import com.abovethememe.core.authorbrush.WorldCodexEngine;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.util.EntityUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.network.NetworkEvent;

import javax.annotation.Nullable;
import java.util.function.Supplier;

public record WorldCodexActionPacket(
        Action action,
        int chapterIdx,
        int targetEntityId,
        String textA,
        String textB
) {
    public static final int MAX_WIRE_BYTES = PacketWireUtil.MAX_C2S_COMPRESSED_BYTES;

    public enum Action {
        APPLY_CHAPTER,
        UNDO_CODEX,
        REFRESH_CODEX,
        REQUEST_INSPECT_AIMED,
        UNDO_TERRAIN,
        CREATE_BOOKMARK,
        RESTORE_BOOKMARK,
        EXPORT_CLIPBOARD,
        IMPORT_CLIPBOARD
    }

    public static byte[] encodeCompressedPair(@Nullable String rawA, @Nullable String rawB) {
        return PacketWireUtil.encodeCompressedPair(rawA, rawB);
    }

    public static String[] decodeCompressedPair(@Nullable byte[] compressed) {
        return PacketWireUtil.decodeCompressedPair(compressed);
    }

    public static void encode(WorldCodexActionPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.action);
        buf.writeInt(msg.chapterIdx);
        buf.writeInt(msg.targetEntityId);
        buf.writeByteArray(PacketWireUtil.encodeCompressedPair(msg.textA, msg.textB));
    }

    public static WorldCodexActionPacket decode(FriendlyByteBuf buf) {
        Action act = buf.readEnum(Action.class);
        int chIdx = buf.readInt();
        int entId = buf.readInt();
        byte[] payload = buf.readByteArray(MAX_WIRE_BYTES);
        String[] pair = PacketWireUtil.decodeCompressedPair(payload);
        return new WorldCodexActionPacket(act, chIdx, entId, pair[0], pair[1]);
    }

    public static void handle(WorldCodexActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp == null || !ServerConfig.AUTHOR_BRUSH_ENABLED.get() || !AuthorBrushItem.hasAuthorBrushInInventory(sp)) {
                return;
            }
            MinecraftServer server = sp.getServer();
            if (server == null || !RealityLogRewriter.hasPermission(server, sp)) {
                return;
            }
            ServerLevel sl = sp.serverLevel();
            LivingEntity inspectedEntity = resolveEntity(sl, sp, msg.targetEntityId);
            BlockPos inspectedBlock = resolveAimedBlock(sp);
            String feedback = "";

            switch (msg.action) {
                case APPLY_CHAPTER -> {
                    try {
                        var res = WorldCodexEngine.applyChapterText(sl, sp, msg.chapterIdx, msg.textA, msg.textB, inspectedEntity);
                        if (res.applied() > 0) {
                            feedback = "✦ 已编译落笔 " + res.applied() + " 项现实改写"
                                    + (res.errors() > 0 ? " (" + res.errors() + " 行跳过)" : "");
                            sp.displayClientMessage(Component.literal(feedback).withStyle(ChatFormatting.GOLD), true);
                        } else if (res.errors() > 0 && !res.messages().isEmpty()) {
                            feedback = "⚠ " + res.messages().get(0);
                        } else {
                            feedback = "未检测到规则变化";
                        }
                    } catch (RuntimeException ex) {
                        com.abovethememe.AboveTheMemeMod.LOGGER.warn("[WorldCodexActionPacket] Failed applying chapter {}", msg.chapterIdx, ex);
                        feedback = "⚠ 法典编译异常：" + (ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName());
                    }
                }
                case UNDO_CODEX -> {
                    boolean ok = WorldCodexEngine.undoLastCodexEdit(server, sp);
                    feedback = ok ? "✦ 已撤回至上一版宇宙法典" : "⚠ 暂无可撤回法典快照";
                }
                case REFRESH_CODEX, REQUEST_INSPECT_AIMED -> feedback = "已刷新最新现实法典";
                case UNDO_TERRAIN -> {
                    var res = AuthorRollbackManager.undoRegion(sl, sp.blockPosition(), 16, 180, sp);
                    feedback = "✦ 撤回地形 " + res.blocksRestored() + " 块 / 复苏 " + res.entitiesRevived() + " 只生物";
                }
                case CREATE_BOOKMARK -> {
                    if (RealityLogRewriter.consumeTension(sp, 14)) {
                        var bm = AuthorRollbackManager.createBookmark(sl, sp.blockPosition(), 8, msg.textA, sp);
                        feedback = "✦ 已保存书签「" + bm.name() + "」(" + bm.blocks().size() + " 块)";
                    }
                }
                case RESTORE_BOOKMARK -> {
                    int cnt = AuthorRollbackManager.restoreBookmark(server, msg.textA, sp);
                    if (cnt >= 0) feedback = "✦ 已按书签复原 " + cnt + " 个方块";
                }
                case EXPORT_CLIPBOARD -> {
                    boolean ok = AuthorFourthWallManager.exportClipboard(server, sp, msg.textA, msg.textB);
                    feedback = ok ? "✦ 已导出手稿至 oob_manuscripts/" : "⚠ 导出失败（检查副手或权限）";
                }
                case IMPORT_CLIPBOARD -> {
                    boolean ok = AuthorFourthWallManager.importClipboard(server, sp, msg.textA);
                    if (ok) AuthorBrushNetworkHelper.broadcastWorldFeatures(server);
                    feedback = ok ? "✦ 已导入手稿：" + msg.textA : "⚠ 导入失败";
                }
            }

            WorldCodexNetworkHelper.sendCodex(sp, msg.chapterIdx, inspectedEntity, inspectedBlock, false, feedback);
        });
        ctx.get().setPacketHandled(true);
    }

    @Nullable
    private static LivingEntity resolveEntity(ServerLevel sl, ServerPlayer sp, int entityId) {
        if (entityId > 0) {
            Entity byId = sl.getEntity(entityId);
            LivingEntity u = EntityUtils.unwrapLiving(byId);
            if (u != null && u != sp && u.isAlive()
                    && !(u instanceof net.minecraft.world.entity.player.Player tp && tp.isSpectator())
                    && u.distanceToSqr(sp) <= 32.0 * 32.0) {
                return u;
            }
        }
        LivingEntity aimed = AuthorBrushItem.findAimedLiving(sl, sp, 24.0);
        return (aimed instanceof net.minecraft.world.entity.player.Player tp && tp.isSpectator()) ? null : aimed;
    }

    @Nullable
    private static BlockPos resolveAimedBlock(ServerPlayer sp) {
        HitResult hit = sp.pick(8.0, 0.0f, false);
        if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
            return bhr.getBlockPos();
        }
        return null;
    }
}

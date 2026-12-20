package com.abovethememe.network;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import com.abovethememe.core.authorbrush.AuthorBlockAnnotationManager;
import com.abovethememe.core.authorbrush.AuthorCausalityEngine;
import com.abovethememe.core.authorbrush.AuthorEconomyManager;
import com.abovethememe.core.authorbrush.AuthorEntityProfileManager;
import com.abovethememe.core.authorbrush.AuthorFourthWallManager;
import com.abovethememe.core.authorbrush.AuthorNbtAndAnomalyManager;
import com.abovethememe.core.authorbrush.AuthorRollbackManager;
import com.abovethememe.core.authorbrush.AuthorInk;
import com.abovethememe.core.authorbrush.RealityLogRewriter;
import com.abovethememe.core.authorbrush.WorldCodexEngine;
import com.abovethememe.core.authorbrush.WorldCodexFileSync;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.util.EntityUtils;
import com.abovethememe.world.AuthorManuscriptWorldData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public record AuthorFeatureActionPacket(
        Action action,
        int intParam,
        String strA,
        String strB,
        String strC,
        String strD,
        String strE
) {
    public enum Action {
        UNDO_REGION,
        CREATE_BOOKMARK,
        RESTORE_BOOKMARK,
        DELETE_BOOKMARK,
        ADD_CAUSALITY,
        TOGGLE_CAUSALITY,
        DELETE_CAUSALITY,
        CAPTURE_ENTITY_PAGE,
        APPLY_ENTITY_PROFILE,
        ANNOTATE_BLOCK,
        REMOVE_BLOCK_ANNOTATION,
        ADD_CUSTOM_RECIPE,
        DELETE_CUSTOM_RECIPE,
        ADD_DROP_OVERRIDE,
        DELETE_DROP_OVERRIDE,
        REWRITE_VILLAGER_TRADE,
        EXPORT_CLIPBOARD,
        IMPORT_CLIPBOARD,
        INSPECT_AIMED_TARGET,
        EDIT_ENTITY_NBT,
        FORGE_CUSTOM_ANOMALY,
        ANNOTATE_OFFHAND_EXTENDED,
        QUICK_UNDO_REGION,
        QUICK_CAPTURE_ENTITY,
        QUICK_INSPECT_TARGET,
        WRITE_SCENE
    }

    public AuthorFeatureActionPacket(Action action, int intParam, String strA, String strB) {
        this(action, intParam, strA, strB, "", "", "");
    }

    public static void encode(AuthorFeatureActionPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.action);
        buf.writeInt(msg.intParam);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.strA, 1024), 1024);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.strB, 1024), 1024);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.strC, 1024), 1024);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.strD, 1024), 1024);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.strE, 1024), 1024);
    }

    public static AuthorFeatureActionPacket decode(FriendlyByteBuf buf) {
        return new AuthorFeatureActionPacket(
                buf.readEnum(Action.class),
                buf.readInt(),
                buf.readUtf(1024),
                buf.readUtf(1024),
                buf.readUtf(1024),
                buf.readUtf(1024),
                buf.readUtf(1024)
        );
    }

    public static void handle(AuthorFeatureActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp != null && msg.action == Action.WRITE_SCENE) {
                com.abovethememe.core.authorbrush.SceneWriting.handle(sp, msg);
                return;
            }
            if (sp == null || !ServerConfig.AUTHOR_BRUSH_ENABLED.get() || !AuthorBrushItem.hasAuthorBrushInInventory(sp)) {
                return;
            }
            MinecraftServer server = sp.getServer();
            if (server == null || !RealityLogRewriter.hasPermission(server, sp)) {
                return;
            }
            ServerLevel sl = sp.serverLevel();
            AuthorManuscriptWorldData data = AuthorManuscriptWorldData.get(server);
            LivingEntity inspectedEntity = null;
            BlockPos inspectedBlock = null;
            int focusTab = -1;

            switch (msg.action) {
                case UNDO_REGION, QUICK_UNDO_REGION -> {
                    int radius = msg.intParam > 0 ? msg.intParam : 12;
                    AuthorRollbackManager.UndoResult res = AuthorRollbackManager.undoRegion(sl, sp.blockPosition(), radius, 180, sp);
                    sp.displayClientMessage(Component.literal("✦ [Shift+Z 撤回底稿] 恢复方块 " + res.blocksRestored()
                                    + " 个，复苏实体 " + res.entitiesRevived() + " 个！")
                            .withStyle(ChatFormatting.GOLD), true);
                }
                case CREATE_BOOKMARK -> {
                    int radius = msg.intParam > 0 ? msg.intParam : 8;
                    if (RealityLogRewriter.consumeTension(sp, 14)) {
                        var bm = AuthorRollbackManager.createBookmark(sl, sp.blockPosition(), radius, msg.strA, sp);
                        sp.displayClientMessage(Component.literal("✦ [章节书签] 已存档「" + bm.name() + "」(" + bm.blocks().size() + " 块)")
                                .withStyle(ChatFormatting.GOLD), true);
                    }
                }
                case RESTORE_BOOKMARK -> {
                    int cnt = AuthorRollbackManager.restoreBookmark(server, msg.strA, sp);
                    if (cnt >= 0) {
                        sp.displayClientMessage(Component.literal("✦ [章节复现] 已按书签恢复 " + cnt + " 个方块！")
                                .withStyle(ChatFormatting.GOLD), true);
                    }
                }
                case DELETE_BOOKMARK -> data.removeBookmark(msg.strA);

                case ADD_CAUSALITY -> {
                    if (RealityLogRewriter.consumeTension(sp, 16)) {
                        AuthorCausalityEngine.addRule(server, msg.strA, msg.strB, msg.strC, msg.strD, msg.strE);
                        WorldCodexFileSync.markDirty();
                        sp.displayClientMessage(Component.literal("✦ [因果律写入] 已新增世界因果铁律：" + msg.strA)
                                .withStyle(ChatFormatting.RED), true);
                    }
                }
                case TOGGLE_CAUSALITY -> {
                    data.toggleCausalityRule(msg.strA);
                    WorldCodexFileSync.markDirty();
                }
                case DELETE_CAUSALITY -> {
                    data.removeCausalityRule(msg.strA);
                    WorldCodexFileSync.markDirty();
                }

                case CAPTURE_ENTITY_PAGE, QUICK_CAPTURE_ENTITY -> {
                    LivingEntity target = findTargetEntity(sl, sp, msg.intParam);
                    if (msg.intParam > 0 && (target == null || target.getId() != msg.intParam)) break;
                    if (target != null) {
                        AuthorEntityProfileManager.captureEntityToPage(sl, target, sp);
                    } else {
                        sp.displayClientMessage(Component.literal("⚠ 准心未对准可收录的生物/Boss（玩家除外）")
                                .withStyle(ChatFormatting.YELLOW), true);
                    }
                }
                case APPLY_ENTITY_PROFILE -> {
                    LivingEntity target = findTargetEntity(sl, sp, msg.intParam);
                    if (msg.intParam > 0 && (target == null || target.getId() != msg.intParam)) break;
                    if (target != null && RealityLogRewriter.consumeTension(sp, 14)) {
                        AuthorEntityProfileManager.applyProfile(target, msg.strA, msg.strB, msg.strC, msg.strD, msg.strE, sp.getUUID());
                        AuthorInk.mark(sp, AuthorInk.Kind.SUBJECT, target.getId(), 1, target.blockPosition());
                        inspectedEntity = target;
                        if (!com.abovethememe.core.authorbrush.BrushTraces.held(sp)) sp.displayClientMessage(Component.literal("✦ [人设篡改] 已改写「" + target.getName().getString() + "」的叙事设定！")
                                .withStyle(ChatFormatting.GOLD), true);
                    }
                }
                case ANNOTATE_BLOCK -> {
                    BlockPos pos = resolveTargetBlock(sp, msg.strC);
                    if (pos != null && RealityLogRewriter.consumeTension(sp, 12)) {
                        var ann = AuthorBlockAnnotationManager.annotateBlock(sl, pos, msg.strA, msg.strB, sp);
                        inspectedBlock = pos;
                        AuthorInk.mark(sp, AuthorInk.Kind.BLOCK, -1, 1, pos);
                        if (!com.abovethememe.core.authorbrush.BrushTraces.held(sp)) sp.displayClientMessage(Component.literal("✦ [方块批注] 已写入「" + ann.mode() + "」@ " + pos.toShortString())
                                .withStyle(ChatFormatting.GOLD), true);
                    }
                }
                case REMOVE_BLOCK_ANNOTATION -> {
                    BlockPos pos = resolveTargetBlock(sp, msg.strA);
                    if (pos != null) {
                        data.removeBlockAnnotation(sl.dimension().location().toString(), pos);
                        AuthorInk.mark(sp, AuthorInk.Kind.ERASE, -1, 1, pos);
                    }
                }
                case ADD_CUSTOM_RECIPE -> {
                    ItemStack result = AuthorEconomyManager.resolveStackFromText(msg.strC);
                    boolean shapeless = !"SHAPED".equalsIgnoreCase(msg.strD);
                    List<String> ings = new ArrayList<>();
                    boolean hasRealIngredient = false;
                    for (String tok : msg.strB.split("[,，;；]+")) {
                        String t = tok.trim();
                        if (WorldCodexEngine.isBlankRecipeSlotToken(t)) {
                            if (!shapeless) {
                                ings.add("");
                            }
                        } else {
                            ings.add(t);
                            hasRealIngredient = true;
                        }
                    }
                    if (!result.isEmpty() && hasRealIngredient && RealityLogRewriter.consumeTension(sp, 14)) {
                        var rec = AuthorEconomyManager.addCustomRecipe(server, msg.strA.isBlank() ? result.getHoverName().getString() : msg.strA, shapeless, ings, result);
                        WorldCodexFileSync.markDirty();
                        AuthorBrushNetworkHelper.broadcastWorldFeatures(server);
                        sp.displayClientMessage(Component.literal("✦ [配方改写] 已注册全服合成配方：「" + rec.name() + "」")
                                .withStyle(ChatFormatting.GOLD), true);
                    }
                }
                case DELETE_CUSTOM_RECIPE -> {
                    data.removeCustomRecipe(msg.strA);
                    WorldCodexFileSync.markDirty();
                    AuthorBrushNetworkHelper.broadcastWorldFeatures(server);
                }
                case ADD_DROP_OVERRIDE -> {
                    ItemStack drop = AuthorEconomyManager.resolveStackFromText(msg.strC);
                    if (!drop.isEmpty() && RealityLogRewriter.consumeTension(sp, 14)) {
                        float chance = 1.0f;
                        try {
                            if (!msg.strD.isBlank()) {
                                float parsed = Float.parseFloat(msg.strD);
                                if (Float.isFinite(parsed)) {
                                    chance = parsed;
                                }
                            }
                        } catch (NumberFormatException ignored) {
                        }
                        boolean replace = Boolean.parseBoolean(msg.strE);
                        AuthorEconomyManager.addDropOverride(server, msg.strA, msg.strB, drop, chance, replace);
                        WorldCodexFileSync.markDirty();
                        sp.displayClientMessage(Component.literal("✦ [掉落改写] 已写入掉落律：" + msg.strB + " -> " + drop.getHoverName().getString())
                                .withStyle(ChatFormatting.GOLD), true);
                    }
                }
                case DELETE_DROP_OVERRIDE -> {
                    data.removeDropOverride(msg.strA);
                    WorldCodexFileSync.markDirty();
                }

                case REWRITE_VILLAGER_TRADE -> {
                    LivingEntity target = findTargetEntity(sl, sp, msg.intParam);
                    if (target instanceof AbstractVillager villager) {
                        ItemStack costA = AuthorEconomyManager.resolveStackFromText(msg.strA);
                        ItemStack costB = AuthorEconomyManager.resolveStackFromText(msg.strB);
                        ItemStack res = AuthorEconomyManager.resolveStackFromText(msg.strC);
                        boolean replace = Boolean.parseBoolean(msg.strD);
                        if (!costA.isEmpty() && !res.isEmpty() && RealityLogRewriter.consumeTension(sp, 12)) {
                            AuthorEconomyManager.rewriteVillagerTrade(sp, villager, costA, costB, res, replace);
                        }
                    } else {
                        sp.displayClientMessage(Component.literal("⚠ 准心未对准村民/流浪商人！")
                                .withStyle(ChatFormatting.YELLOW), true);
                    }
                }
                case EXPORT_CLIPBOARD -> AuthorFourthWallManager.exportClipboard(server, sp, msg.strA, msg.strB);
                case IMPORT_CLIPBOARD -> {
                    AuthorFourthWallManager.importClipboard(server, sp, msg.strA);
                    AuthorBrushNetworkHelper.broadcastWorldFeatures(server);
                }
                case INSPECT_AIMED_TARGET, QUICK_INSPECT_TARGET -> {
                    inspectedEntity = findTargetEntity(sl, sp, msg.intParam);
                    inspectedBlock = resolveTargetBlock(sp, "");
                    if (msg.action == Action.QUICK_INSPECT_TARGET) {
                        WorldCodexNetworkHelper.openCodex(sp, inspectedEntity != null ? 1 : inspectedBlock != null ? 2 : 0, inspectedEntity, inspectedBlock);
                        return;
                    }
                }
                case EDIT_ENTITY_NBT -> {
                    LivingEntity target = findTargetEntity(sl, sp, msg.intParam);
                    if (target != null && AuthorNbtAndAnomalyManager.editEntityNbtField(sl, target, msg.strA, msg.strB, sp)) {
                        inspectedEntity = target;
                        sp.displayClientMessage(Component.literal("✦ [宇宙后台] 已改写字段 " + msg.strA + " = " + msg.strB)
                                .withStyle(ChatFormatting.GOLD), true);
                    }
                }
                case FORGE_CUSTOM_ANOMALY -> {
                    var rec = AuthorNbtAndAnomalyManager.forgeCustomAnomaly(
                            sp, msg.strA, msg.strB, msg.strC, msg.strD, msg.strE, "", "");
                    if (rec != null) {
                        AuthorBrushNetworkHelper.broadcastWorldFeatures(server);
                    }
                }
                case ANNOTATE_OFFHAND_EXTENDED -> {
                    if ((sp.getMainHandItem().getItem() instanceof AuthorBrushItem
                            || sp.getOffhandItem().getItem() instanceof AuthorBrushItem)
                            && RealityLogRewriter.consumeTension(sp, 18)) {
                        InteractionHand noteHand = sp.getMainHandItem().getItem() instanceof AuthorBrushItem
                                ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
                        ItemStack target = sp.getItemInHand(noteHand);
                        if (!target.isEmpty() && !(target.getItem() instanceof AuthorBrushItem)) {
                            int flags = AuthorAnnotationManager.applyExtendedAnnotation(target, msg.strA, msg.strB, sp.getUUID());
                            AuthorInk.mark(sp, AuthorInk.Kind.ITEM, -1, flags, null);
                            List<String> labels = AuthorAnnotationManager.describeFlags(flags);
                            sl.playSound(null, sp.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT,
                                    SoundSource.PLAYERS, 0.9f, 1.15f);
                            String summary = labels.isEmpty() ? "纯叙事批注" : String.join(" / ", labels);
                            if (!com.abovethememe.core.authorbrush.BrushTraces.held(sp)) sp.displayClientMessage(Component.literal("✦ [朱批落印] " + target.getHoverName().getString() + " -> " + summary)
                                    .withStyle(ChatFormatting.RED), true);
                        }
                    }
                }
            }

            if (focusTab >= 0) {
                AuthorBrushNetworkHelper.sendSync(sp, 0, -1);
            }
            AuthorBrushNetworkHelper.sendFeatureSync(sp, focusTab, inspectedEntity, inspectedBlock);
        });
        ctx.get().setPacketHandled(true);
    }

    @javax.annotation.Nullable
    private static LivingEntity findTargetEntity(ServerLevel sl, ServerPlayer sp, int entityId) {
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

    @javax.annotation.Nullable
    private static BlockPos resolveTargetBlock(ServerPlayer sp, String coordStr) {
        ServerLevel sl = sp.serverLevel();
        if (coordStr != null && !coordStr.isBlank()) {
            String[] p = coordStr.trim().split(",");
            if (p.length == 3) {
                try {
                    BlockPos parsed = new BlockPos(
                            Integer.parseInt(p[0].trim()),
                            Integer.parseInt(p[1].trim()),
                            Integer.parseInt(p[2].trim()));
                    if (sl.isInWorldBounds(parsed) && sl.isLoaded(parsed)
                            && parsed.distToCenterSqr(sp.position()) <= 20.0 * 20.0) {
                        return parsed;
                    }
                    return null;
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
        }
        HitResult hit = sp.pick(8.0, 0.0f, false);
        if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
            BlockPos bp = bhr.getBlockPos();
            return sl.isInWorldBounds(bp) && sl.isLoaded(bp) ? bp : null;
        }
        BlockPos below = sp.blockPosition().below();
        return sl.isInWorldBounds(below) && sl.isLoaded(below) ? below : null;
    }
}

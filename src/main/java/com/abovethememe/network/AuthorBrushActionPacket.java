package com.abovethememe.network;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import com.abovethememe.core.authorbrush.AuthorBrushEvents;
import com.abovethememe.core.authorbrush.AuthorCalligraphySpell;
import com.abovethememe.core.authorbrush.ExternalRealityLogWatcher;
import com.abovethememe.core.authorbrush.AuthorInk;
import com.abovethememe.core.authorbrush.RealityLogRewriter;
import com.abovethememe.core.authorbrush.WorldCodexFileSync;
import com.abovethememe.item.AuthorBrushItem;
import com.abovethememe.world.AuthorRealityWorldData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.util.List;
import java.util.function.Supplier;

public record AuthorBrushActionPacket(Action action, int intParam, String strA, String strB) {

    public enum Action {
        OPEN_TERMINAL,
        EDIT_LOG,
        REDACT_LOG,
        EXECUTE_STORY,
        EDIT_WORLD_LAW,
        EDIT_GAME_RULE,
        REMOVE_ZONE,
        ANNOTATE_OFFHAND,
        LEFT_SWEEP,
        REWRITE_DEATH_REVIVE,
        OPEN_CODEX_TERMINAL,
        CYCLE_CALLIGRAPHY_SPELL,
        STORY_PROOF
    }

    public static void encode(AuthorBrushActionPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.action);
        buf.writeInt(msg.intParam);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.strA, 1024), 1024);
        buf.writeUtf(PacketWireUtil.clampUtf(msg.strB, 1024), 1024);
    }

    public static AuthorBrushActionPacket decode(FriendlyByteBuf buf) {
        return new AuthorBrushActionPacket(
                buf.readEnum(Action.class),
                buf.readInt(),
                buf.readUtf(1024),
                buf.readUtf(1024)
        );
    }

    public static void handle(AuthorBrushActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp == null || !ServerConfig.AUTHOR_BRUSH_ENABLED.get()) {
                return;
            }
            MinecraftServer server = sp.getServer();
            if (server == null) {
                return;
            }
            if (msg.action == Action.REWRITE_DEATH_REVIVE) {
                if (RealityLogRewriter.hasPermission(server, sp)) {
                    RealityLogRewriter.tryRewriteOwnDeathAndRevive(sp);
                }
                return;
            }
            if (msg.action == Action.STORY_PROOF || msg.action == Action.EXECUTE_STORY) {
                com.abovethememe.core.authorbrush.StoryProof.handle(sp,
                        msg.action == Action.STORY_PROOF ? msg.intParam : 0, msg.strA, msg.strB);
                return;
            }
            if (!AuthorBrushItem.hasAuthorBrushInInventory(sp) || !RealityLogRewriter.hasPermission(server, sp)) {
                return;
            }
            switch (msg.action) {
                case OPEN_TERMINAL -> AuthorBrushNetworkHelper.sendSync(sp, 1, msg.intParam);
                case LEFT_SWEEP -> {
                    if (sp.getMainHandItem().getItem() instanceof AuthorBrushItem) {
                        AuthorBrushEvents.handleBrushSweep(sp, null);
                    }
                }
                case EDIT_LOG -> {
                    boolean applied = RealityLogRewriter.applyEdit(server, sp, msg.intParam, msg.strA);
                    var record = com.abovethememe.core.authorbrush.RealityLogLedger.findById(msg.intParam);
                    if (record != null && record.dimensionId().equals(sp.serverLevel().dimension().location().toString())) {
                        AuthorInk.mark(sp, applied ? AuthorInk.Kind.EDIT : AuthorInk.Kind.FAILED, -1, msg.intParam, record.originPos());
                    }
                    com.abovethememe.core.authorbrush.BrushTraces.invalidate(sp);
                    AuthorBrushNetworkHelper.sendSync(sp, 0, -1);
                }
                case REDACT_LOG -> {
                    boolean applied = RealityLogRewriter.applyRedact(server, sp, msg.intParam);
                    var record = com.abovethememe.core.authorbrush.RealityLogLedger.findById(msg.intParam);
                    if (record != null && record.dimensionId().equals(sp.serverLevel().dimension().location().toString())) {
                        AuthorInk.mark(sp, applied ? AuthorInk.Kind.REDACT : AuthorInk.Kind.FAILED, -1, msg.intParam, record.originPos());
                    }
                    com.abovethememe.core.authorbrush.BrushTraces.invalidate(sp);
                    AuthorBrushNetworkHelper.sendSync(sp, 0, -1);
                }
                case EDIT_WORLD_LAW -> {
                    RealityLogRewriter.applyWorldLawEdit(server, sp, msg.strA, msg.strB);
                    WorldCodexFileSync.markDirty();
                    AuthorBrushNetworkHelper.sendSync(sp, 0, -1);
                }
                case EDIT_GAME_RULE -> {
                    if (RealityLogRewriter.hasPermission(server, sp) && RealityLogRewriter.consumeTension(sp, 12)) {
                        com.abovethememe.core.authorbrush.AuthoredLaws.apply(server, sp, "gamerule:" + msg.strA, msg.strB);
                        WorldCodexFileSync.markDirty();
                    }
                    AuthorBrushNetworkHelper.sendSync(sp, 0, -1);
                }
                case REMOVE_ZONE -> {
                    if (RealityLogRewriter.hasPermission(server, sp)) {
                        AuthorRealityWorldData.get(server).removeZone(msg.strA);
                        ExternalRealityLogWatcher.markDirty();
                    }
                    AuthorBrushNetworkHelper.sendSync(sp, 0, -1);
                }
                case ANNOTATE_OFFHAND -> {
                    if (sp.getMainHandItem().getItem() instanceof AuthorBrushItem
                            || sp.getOffhandItem().getItem() instanceof AuthorBrushItem) {
                        if (RealityLogRewriter.consumeTension(sp, 18)) {
                            InteractionHand noteHand = sp.getMainHandItem().getItem() instanceof AuthorBrushItem
                                    ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
                            ItemStack target = sp.getItemInHand(noteHand);
                            if (!target.isEmpty() && !(target.getItem() instanceof AuthorBrushItem)) {
                                int flags = AuthorAnnotationManager.applyAnnotation(target, msg.strA);
                                AuthorInk.mark(sp, AuthorInk.Kind.ITEM, -1, flags, null);
                                List<String> labels = AuthorAnnotationManager.describeFlags(flags);
                                sp.serverLevel().playSound(null, sp.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT,
                                        SoundSource.PLAYERS, 0.9f, 1.15f);
                                String summary = labels.isEmpty() ? "纯叙事批注" : String.join(" / ", labels);
                                if (!com.abovethememe.core.authorbrush.BrushTraces.held(sp)) sp.displayClientMessage(Component.literal("✦ [朱批落印] " + target.getHoverName().getString() + " -> " + summary)
                                        .withStyle(ChatFormatting.RED), true);
                            }
                        }
                    }
                    AuthorBrushNetworkHelper.sendSync(sp, 0, -1);
                }
                case OPEN_CODEX_TERMINAL -> {
                    sp.serverLevel().playSound(null, sp.blockPosition(), SoundEvents.BOOK_PAGE_TURN,
                            SoundSource.PLAYERS, 0.85f, 1.1f);
                    var aimed = AuthorBrushItem.findAimedLiving(sp.serverLevel(), sp, 24.0);
                    WorldCodexNetworkHelper.openCodex(sp, 0, aimed, null);
                }
                case CYCLE_CALLIGRAPHY_SPELL -> {
                    ItemStack brush = sp.getMainHandItem().getItem() instanceof AuthorBrushItem
                            ? sp.getMainHandItem()
                            : (sp.getOffhandItem().getItem() instanceof AuthorBrushItem ? sp.getOffhandItem() : ItemStack.EMPTY);
                    if (!brush.isEmpty()) {
                        AuthorCalligraphySpell cur = AuthorCalligraphySpell.getSelected(brush);
                        AuthorCalligraphySpell next = cur.next();
                        AuthorCalligraphySpell.setSelected(brush, next);
                        sp.serverLevel().playSound(null, sp.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP,
                                SoundSource.PLAYERS, 0.65f, 1.35f);
                        sp.displayClientMessage(Component.literal("✦ 凌空字诀切换 ▸ 【" + next.glyph() + "】"
                                + next.title() + " · " + next.shortHint()).withStyle(ChatFormatting.GOLD), true);
                    }
                }
            }
        });
        ctx.get().setPacketHandled(true);
    }
}

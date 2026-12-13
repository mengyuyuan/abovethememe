package com.abovethememe.client.desktop;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ClientConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.Locale;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class DesktopShareClientCommand {

    private DesktopShareClientCommand() {
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("oobdesktop")
                        .then(Commands.literal("share")
                                .then(Commands.literal("session").executes(ctx -> {
                                    ClientSharedDesktopState.enableSessionSharing();
                                    MutableComponent stopBtn = Component.literal(" [■ 立即停止共享]")
                                            .withStyle(style -> style.withColor(ChatFormatting.RED)
                                                    .withBold(true)
                                                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/oobdesktop share off"))
                                                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                                            Component.literal("点击立即停止真实桌面画面传输"))));
                                    sendClientMsg(Component.literal("✓ 已开启【本次访客】真实桌面共享（访客全部离开后自动关闭）。")
                                            .withStyle(ChatFormatting.GREEN)
                                            .append(stopBtn));
                                    return 1;
                                }))
                                .then(Commands.literal("on").executes(ctx -> {
                                    ClientSharedDesktopState.setPersistentSharing(true);
                                    MutableComponent stopBtn = Component.literal(" [关闭]")
                                            .withStyle(style -> style.withColor(ChatFormatting.GRAY)
                                                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/oobdesktop share off")));
                                    sendClientMsg(Component.literal("★ 已永久开启联机裂缝真实桌面共享（已写入客户端配置）。")
                                            .withStyle(ChatFormatting.GOLD)
                                            .append(stopBtn));
                                    return 1;
                                }))
                                .then(Commands.literal("off").executes(ctx -> {
                                    ClientSharedDesktopState.disableAllSharing();
                                    sendClientMsg(Component.literal("■ 已关闭真实桌面画面共享，访客仅可见脱敏窗口布局。")
                                            .withStyle(ChatFormatting.AQUA));
                                    return 1;
                                })))
                        .then(Commands.literal("titles")
                                .then(Commands.literal("on").executes(ctx -> setTitles(true)))
                                .then(Commands.literal("off").executes(ctx -> setTitles(false))))
                        .then(Commands.literal("status").executes(ctx -> {
                            String mode;
                            if (ClientSharedDesktopState.isPersistentSharingEnabled()) {
                                mode = "永久开启 (shareRealDesktopSnapshot=true)";
                            } else if (ClientSharedDesktopState.isSessionSharingEnabled()) {
                                mode = "仅本次访客开启";
                            } else {
                                mode = "关闭（仅发送脱敏窗口布局）";
                            }
                            int visitors = ClientSharedDesktopState.getRemoteVisitorCountOnMyDesktop();
                            String backend = Win32DesktopCapture.getBackendName();
                            int w = ClientSharedDesktopState.getLastCapturedWidth();
                            int h = ClientSharedDesktopState.getLastCapturedHeight();
                            int kb = Math.round(ClientSharedDesktopState.getLastCapturedBytes() / 1024.0f);
                            String frameInfo = (w > 0 && h > 0)
                                    ? String.format(Locale.ROOT, "%dx%d (~%d KB)", w, h, Math.max(1, kb))
                                    : "暂无传帧";
                            sendClientMsg(Component.literal("✦ [OOB 桌面共享状态] ")
                                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
                                    .append(Component.literal("模式: " + mode
                                            + " | 访客数: " + visitors
                                            + " | 截屏后端: " + backend
                                            + " | 最近传输帧: " + frameInfo)
                                            .withStyle(ChatFormatting.WHITE)));
                            return 1;
                        }))
        );
    }

    private static int setTitles(boolean enabled) {
        if (ClientConfig.SPEC.isLoaded()) {
            ClientConfig.SHARE_DESKTOP_WINDOW_TITLES.set(enabled);
            try {
                ClientConfig.SPEC.save();
            } catch (Throwable ignored) {
            }
        }
        sendClientMsg(Component.literal(enabled
                        ? "✦ 已开启联机桌面窗口真实标题同步。"
                        : "■ 已关闭真实窗口标题同步，恢复为通用编号。")
                .withStyle(ChatFormatting.AQUA));
        return 1;
    }

    private static void sendClientMsg(Component msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(msg, false);
        }
    }
}

package com.abovethememe.client.gui;

import com.abovethememe.mixin.client.ChatLinesAccess;
import net.minecraft.client.Minecraft;

/** Reserve the visible (wrapped) lines, accounting for chat scale, line spacing and fade. */
public final class HudSpace {
    private HudSpace() {}

    public static int chatMargin(Minecraft mc) {
        var chat = mc.gui.getChat();
        var access = (ChatLinesAccess) chat;
        int lines = 0;
        int now = mc.gui.getGuiTicks();
        int limit = chat.getLinesPerPage();
        for (var row : access.above$lines()) {
            if (lines >= limit || now - row.addedTime() >= 200 && !chat.isChatFocused()) break;
            ++lines;
        }
        return lines == 0 ? 0 : 44 + (int)Math.ceil(lines * access.above$lineHeight() * chat.getScale());
    }

    public static int surfaceMargin(Minecraft mc) {
        return mc.player != null && mc.player.isCreative() ? 36 : Math.max(54, chatMargin(mc) + 10);
    }
}

package com.abovethememe.client.gui;

import com.abovethememe.client.vfx.ConceptSlashVfxRenderer;
import com.abovethememe.network.AuthorBrushSyncPacket;
import com.abovethememe.network.AuthorFeatureSyncPacket;
import com.abovethememe.network.StorySubtitlePacket;
import com.abovethememe.network.WorldCodexSyncPacket;
import net.minecraft.client.Minecraft;

public final class AuthorBrushClientHooks {

    private AuthorBrushClientHooks() {
    }

    public static void handleSync(AuthorBrushSyncPacket pkt) {
        AuthorBrushClientCache.updateFromPacket(pkt);
        Minecraft mc = Minecraft.getInstance();
        if (pkt.openMode() == 1) {
            if (mc.screen instanceof AuthorManuscriptScreen existing) {
                existing.refreshFromCache(pkt.focusEntryId());
            } else {
                mc.setScreen(new AuthorManuscriptScreen(pkt.focusEntryId()));
            }
        } else if (pkt.openMode() == 2) {
            mc.setScreen(new AuthorItemAnnotationScreen());
        } else if (mc.screen instanceof AuthorManuscriptScreen existing) {
            existing.refreshFromCache(-1);
        }
    }

    public static void handleCodexSync(WorldCodexSyncPacket pkt) {
        AuthorBrushClientCache.updateCodexFromPacket(pkt);
        Minecraft mc = Minecraft.getInstance();
        if (pkt.openScreen()) {
            if (mc.screen instanceof AuthorManuscriptScreen existing) {
                existing.reloadCodexFromCache(pkt.focusChapter());
            } else {
                mc.setScreen(new AuthorManuscriptScreen(pkt.focusChapter(), true));
            }
        } else if (mc.screen instanceof AuthorManuscriptScreen existing) {
            existing.reloadCodexFromCache(pkt.focusChapter());
        }
    }

    public static void handleFeatureSync(AuthorFeatureSyncPacket pkt) {
        AuthorBrushClientCache.updateFeaturesFromPacket(pkt);
        Minecraft mc = Minecraft.getInstance();
        if (pkt.focusTab() >= 0) {
            if (mc.screen instanceof AuthorManuscriptScreen existing) {
                existing.focusTabFromServer(pkt.focusTab());
            } else {
                AuthorManuscriptScreen screen = new AuthorManuscriptScreen(pkt.focusTab(), true);
                mc.setScreen(screen);
            }
        } else if (mc.screen instanceof AuthorManuscriptScreen existing) {
            existing.refreshFeatureFields();
        }
    }

    public static void handleStorySubtitle(StorySubtitlePacket pkt) {
        if (!pkt.subtitle().isBlank()) {
            AuthorBrushClientCache.pushSubtitle(pkt.subtitle(), pkt.durationTicks());
        }
        if (pkt.spawnInkStroke()) {
            ConceptSlashVfxRenderer.spawn(
                    pkt.x(), pkt.y(), pkt.z(),
                    pkt.dirX(), pkt.dirY(), pkt.dirZ(),
                    0.0f, 1.0f, 0.0f,
                    1.55f, 0xFF1C1618
            );
            ConceptSlashVfxRenderer.spawn(
                    pkt.x(), pkt.y() + 0.06, pkt.z(),
                    pkt.dirX(), pkt.dirY(), pkt.dirZ(),
                    0.25f, 0.92f, 0.15f,
                    1.25f, 0xFFC83E37
            );
        }
    }
}

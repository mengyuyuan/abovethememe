package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.AboveTheMemeMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public class BossBarSplitOverlay {
    private record SplitEntry(int entityId, String normalizedName, String clientDisplayNorm, String clientTypeNorm,
                              float cutRatio, float severedHp, float remainingMaxHp, int barColor, long timestampMs) {}

    private static final List<SplitEntry> RECENT_SPLITS = new CopyOnWriteArrayList<>();

    public static void triggerSplit(int entityId, String bossName, float cutRatio, float severedHp,
                                    float remainingMaxHp, int barColor) {
        String norm = normalize(bossName);
        Minecraft mc = Minecraft.getInstance();
        if (!ConceptSight.canSee(mc.player)) return;
        net.minecraft.world.entity.Entity e = mc.level != null ? mc.level.getEntity(entityId) : null;
        String clientDisplayNorm = e != null ? normalize(e.getDisplayName().getString()) : "";
        String clientTypeNorm = e != null ? normalize(e.getType().getDescription().getString()) : "";
        long now = System.currentTimeMillis();
        RECENT_SPLITS.removeIf(entry -> entry.entityId() == entityId || entry.normalizedName().equals(norm) || now - entry.timestampMs() > 2400L);
        RECENT_SPLITS.add(new SplitEntry(
                entityId,
                norm,
                clientDisplayNorm,
                clientTypeNorm,
                Mth.clamp(cutRatio, 0.05f, 1.0f),
                Math.max(1.0f, severedHp),
                Math.max(0.0f, remainingMaxHp),
                barColor & 0xFFFFFF,
                now
        ));
    }

    private static String normalize(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean matchesBarName(String barNorm, String candidate) {
        return !barNorm.isEmpty() && !candidate.isEmpty()
                && (barNorm.equals(candidate) || barNorm.contains(candidate) || candidate.contains(barNorm));
    }

    private static SplitEntry findMatch(Component barName, long now) {
        if (barName == null || RECENT_SPLITS.isEmpty()) {
            return null;
        }
        String barNorm = normalize(barName.getString());
        SplitEntry latestFallback = null;
        Iterator<SplitEntry> it = RECENT_SPLITS.iterator();
        while (it.hasNext()) {
            SplitEntry e = it.next();
            if (now - e.timestampMs() > 2200L) {
                RECENT_SPLITS.remove(e);
                continue;
            }
            if (matchesBarName(barNorm, e.normalizedName())
                    || matchesBarName(barNorm, e.clientDisplayNorm())
                    || matchesBarName(barNorm, e.clientTypeNorm())) {
                return e;
            }
            if (now - e.timestampMs() <= 1200L
                    && (latestFallback == null || e.timestampMs() > latestFallback.timestampMs())) {
                latestFallback = e;
            }
        }
        return latestFallback;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        RECENT_SPLITS.clear();
    }

    @SubscribeEvent
    public static void onBossBarRender(CustomizeGuiOverlayEvent.BossEventProgress event) {
        long now = System.currentTimeMillis();
        if (RECENT_SPLITS.isEmpty() || !ConceptSight.canSee(Minecraft.getInstance().player)) return;
        SplitEntry entry = findMatch(event.getBossEvent().getName(), now);
        if (entry == null) {
            return;
        }
        long elapsed = now - entry.timestampMs();
        if (elapsed > 2200L) {
            return;
        }

        float t = elapsed / 2200.0f;
        GuiGraphics g = event.getGuiGraphics();
        PoseStack pose = g.pose();
        int x = event.getX();
        int y = event.getY();

        float cutRatio = entry.cutRatio();
        int chunkW = Math.max(14, Math.min(182, Math.round(182.0f * cutRatio)));
        int cutX = x + (182 - chunkW);

        // 1. Angled glowing spatial slash across exact cut position
        if (elapsed < 560L) {
            float slashT = elapsed / 560.0f;
            int sa = Math.max(0, Math.round((1.0f - slashT) * 248));
            pose.pushPose();
            pose.translate(cutX, y + 6.0f, 0.0f);
            pose.mulPose(Axis.ZP.rotationDegrees(-34.0f));
            g.fill(-2, -26, 2, 26, (sa << 24) | 0x66EEFF);
            g.fill(-1, -28, 1, 28, (sa << 24) | 0xFFFFFF);
            pose.popPose();
        }

        // 2. Glowing severed edge at remaining BossBar boundary
        int edgeA = Math.max(0, Math.round((1.0f - t) * 235));
        g.fill(cutX - 1, y - 1, cutX + 1, y + 7, (edgeA << 24) | 0xFFFFFF);

        // 3. Rotating gravity-falling severed BossBar chunk matching real cut width & color
        pose.pushPose();
        float ease = t * t;
        float driftX = t * 38.0f;
        float fallY = ease * 102.0f;
        pose.translate(cutX + driftX, y + fallY, 0.0f);
        pose.mulPose(Axis.ZP.rotationDegrees(t * 42.0f));

        int halfA = Math.max(0, Math.round((1.0f - t) * 240));
        int borderCol = (halfA << 24) | 0x1D2234;
        int fillCol = (halfA << 24) | entry.barColor();
        int shineCol = (halfA << 24) | 0xFFFFFF;
        g.fill(0, 0, chunkW, 6, borderCol);
        g.fill(1, 1, Math.max(2, chunkW - 1), 5, fillCol);
        g.fill(0, -1, 2, 7, shineCol);
        pose.popPose();

        // 4. Floating exact severed HP tag
        Minecraft mc = Minecraft.getInstance();
        int textA = Math.max(0, Math.min(255, Math.round((1.0f - Math.max(0.0f, (t - 0.3f) / 0.7f)) * 255)));
        if (textA > 12) {
            int riseY = Math.round(y - 9 - Mth.sqrt(t) * 14);
            String hpStr = String.format(Locale.ROOT, "%.1f", entry.severedHp());
            g.drawCenteredString(mc.font,
                    Component.translatable("hud." + AboveTheMemeMod.MOD_ID + ".bossbar_severed_exact",
                            hpStr, Math.round(cutRatio * 100.0f)),
                    cutX, riseY, (textA << 24) | 0x77EEFF);
        }
    }
}

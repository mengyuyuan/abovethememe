package com.abovethememe.client.egg;

import com.abovethememe.core.egg.EggFrame;
import com.abovethememe.network.EggSignal;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

import java.util.ArrayDeque;

/** A short, local memory of reconstructed mob scenes. Never accepts pixels or scenes from a player link. */
final class EggEcho {
    private static final int LIMIT = 20;
    private final ArrayDeque<EggFrame> history = new ArrayDeque<>(LIMIT);
    private int start = -1, until;
    private EggSignal.Trail trail;

    void remember(EggSignal signal) {
        if (signal.human() || signal.mode() != EggSignal.OPEN || signal.frame() == null) return;
        if (history.size() == LIMIT) history.removeFirst();
        history.addLast(signal.frame());
    }

    void clear() {
        history.clear();
        stop();
    }

    void stop() {
        start = -1;
        trail = null;
    }

    void forgetTrail() { trail = null; }

    void trace(EggSignal.Trail mark, int clock) {
        trail = mark;
        until = clock + 240;
    }

    boolean empty() { return history.isEmpty(); }

    void replay(int clock) { start = history.isEmpty() ? -1 : clock; }

    EggFrame frame(int clock) {
        if (start < 0 || clock < start) return null;
        int index = (clock-start)/4;
        if (index >= history.size()) return null;
        for (var scene : history) if (index-- == 0) return scene;
        return null;
    }

    void drawReplay(GuiGraphics g, int x, int y, int w, int h, int clock) {
        var mc = Minecraft.getInstance();
        int elapsed = clock-start, total = history.size()*4;
        int alpha = (int)(180 * (1 - Math.min(1f, Math.min(elapsed, total-elapsed)/7f)));
        g.fill(x,y,x+w,y+h,(alpha<<24)|0x120F13);
        g.fill(x,y-14,x+47,y-3,0xCE17151B);
        g.drawString(mc.font,"临终余响",x+4,y-12,0xFFE8CFAD);
        g.fill(x,y+h-1,x+w*elapsed/total,y+h,0xFFFFD498);
    }

    String direction(int clock, boolean silent, boolean paper) {
        if (trail == null || clock >= until) return "";
        var mc = Minecraft.getInstance();
        String label = paper && !trail.dimension().equals("abovethememe:photo_studio") ? "相纸" : silent ? "余响" : "回声";
        if (!mc.level.dimension().location().toString().equals(trail.dimension())) {
            String place = switch (trail.dimension()) {
                case "minecraft:overworld" -> "主世界";
                case "minecraft:the_nether" -> "下界";
                case "minecraft:the_end" -> "末地";
                case "abovethememe:photo_studio" -> "相片里";
                default -> trail.dimension();
            };
            return label + "在" + place;
        }
        var d = trail.pos().getCenter().subtract(mc.player.position());
        double angle = Mth.wrapDegrees(Math.toDegrees(Math.atan2(-d.x,d.z)) - mc.player.getYRot());
        String turn = d.horizontalDistanceSqr() < 4 ? "脚边" : Math.abs(angle) < 12 ? "正前方"
                : Math.abs(angle) > 155 ? "身后" : angle < 0 ? "往左" : "往右";
        String height = d.y > 3 ? "偏上" : d.y < -3 ? "偏下" : "";
        return label + " · " + turn + height + "  " + Math.round(d.length()) + " 格";
    }
}

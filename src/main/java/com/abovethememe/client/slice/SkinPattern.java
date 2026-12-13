package com.abovethememe.client.slice;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerModelPart;

/** UV islands on the live player texture. Choose an island per quad, never interpolate across atlas gaps. */
enum SkinPattern {
    FACE(8,8,8,8,40,8,PlayerModelPart.HAT),
    CHEST(20,20,8,12,20,36,PlayerModelPart.JACKET),
    BACK(32,20,8,12,32,36,PlayerModelPart.JACKET),
    RIGHT(44,20,4,12,44,36,PlayerModelPart.RIGHT_SLEEVE),
    LEFT(36,52,4,12,52,52,PlayerModelPart.LEFT_SLEEVE),
    RIGHT_LEG(4,20,4,12,4,36,PlayerModelPart.RIGHT_PANTS_LEG),
    LEFT_LEG(20,52,4,12,4,52,PlayerModelPart.LEFT_PANTS_LEG);

    final int x,y,w,h,outerX,outerY;
    final PlayerModelPart toggle;

    SkinPattern(int x, int y, int w, int h, int outerX, int outerY, PlayerModelPart toggle) {
        this.x=x; this.y=y; this.w=w; this.h=h; this.outerX=outerX; this.outerY=outerY; this.toggle=toggle;
    }

    static SkinPattern cloth(float x, float y) {
        if (Math.abs(x) > Math.abs(y)) return x > 0 ? LEFT : RIGHT;
        return y > 0 ? CHEST : BACK;
    }

    boolean visible(AbstractClientPlayer player, boolean outer) {
        return !outer || player.isModelPartShown(toggle);
    }

    float u(boolean outer, boolean slim, float across) {
        int width = slim && (this==RIGHT || this==LEFT) ? 3 : w;
        return ((outer ? outerX : x) + Mth.clamp(across * width,.03f,width-.03f)) / 64f;
    }

    float v(boolean outer, float down) {
        return ((outer ? outerY : y) + Mth.clamp(down * h,.03f,h-.03f)) / 64f;
    }

    float wrap(float x, float y) {
        float across = switch (this) {
            case CHEST -> x;
            case BACK -> -x;
            case LEFT -> -y;
            case RIGHT -> y;
            default -> x;
        };
        return .5f + .5f*across / Math.max(.001f,Math.max(Math.abs(x),Math.abs(y)));
    }
}

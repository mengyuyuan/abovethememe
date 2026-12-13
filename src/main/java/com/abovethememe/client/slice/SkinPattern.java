package com.abovethememe.client.slice;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerModelPart;

import static net.minecraft.world.entity.player.PlayerModelPart.*;

/** Front, back, side and cap islands of the live 64-unit skin UV layout. */
enum SkinPattern {
    FACE(8,8,8,8,40,8,HAT),
    NAPE(24,8,8,8,56,8,HAT),
    CROWN(8,0,8,8,40,0,HAT),
    RIGHT_EAR(0,8,8,8,32,8,HAT),
    LEFT_EAR(16,8,8,8,48,8,HAT),

    CHEST(20,20,8,12,20,36,JACKET),
    BACK(32,20,8,12,32,36,JACKET),
    RIGHT(44,20,4,12,44,36,RIGHT_SLEEVE),
    LEFT(36,52,4,12,52,52,LEFT_SLEEVE),
    RIGHT_BACK(52,20,4,12,52,36,RIGHT_SLEEVE),
    LEFT_BACK(44,52,4,12,60,52,LEFT_SLEEVE),
    RIGHT_SIDE(40,20,4,12,40,36,RIGHT_SLEEVE),
    LEFT_SIDE(40,52,4,12,56,52,LEFT_SLEEVE),

    RIGHT_LEG(4,20,4,12,4,36,RIGHT_PANTS_LEG),
    LEFT_LEG(20,52,4,12,4,52,LEFT_PANTS_LEG),
    RIGHT_CALF(12,20,4,12,12,36,RIGHT_PANTS_LEG),
    LEFT_CALF(28,52,4,12,12,52,LEFT_PANTS_LEG),
    RIGHT_SEAM(0,20,4,12,0,36,RIGHT_PANTS_LEG),
    LEFT_SEAM(24,52,4,12,8,52,LEFT_PANTS_LEG),
    RIGHT_SOLE(8,16,4,4,8,32,RIGHT_PANTS_LEG),
    LEFT_SOLE(24,48,4,4,8,48,LEFT_PANTS_LEG);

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
        int width=w, start=outer ? outerX : x;
        if (slim) {
            switch (this) {
                case LEFT, RIGHT -> width=3;
                case LEFT_BACK, RIGHT_BACK -> { width=3; start--; }
                case LEFT_SIDE -> start--;
            }
        }
        return (start+Mth.clamp(across*width,.03f,width-.03f))/64f;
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

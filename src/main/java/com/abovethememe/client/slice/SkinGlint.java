package com.abovethememe.client.slice;

import net.minecraft.util.Mth;

/** Movement is confined to the skin material. Nothing translates the outside edges of a block. */
enum SkinGlint {
    NETHER(255,220,255,193,.075f),
    END(225,249,255,198,.030f),
    WATER(166,225,255,188,.102f),
    LAVA(255,199,155,194,.052f);

    final int red,green,blue,alpha;
    final float speed;

    SkinGlint(int red,int green,int blue,int alpha,float speed) {
        this.red=red;
        this.green=green;
        this.blue=blue;
        this.alpha=alpha;
        this.speed=speed;
    }

    float wave(float time, float v) {
        return .65f*Mth.sin(13*v-speed*time) + .35f*Mth.sin(25*v+speed*time*.61f);
    }

    int channel(int value, int dye, int shift) {
        return dye<0 ? value : (value*2+((dye>>shift)&255)*3)/5;
    }
}

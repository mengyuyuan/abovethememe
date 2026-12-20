package com.abovethememe.client.longji;

/** Each long has its own build, profile, crest and articulation, in addition to the scale palette. */
public enum DragonKind {
    DELTOID(  0xb52a35, 0x68132c, 0xef4d3b, 0xa61930, 0x552f28, 0xffba49), // 西斯
    PECTORAL( 0xe44721, 0x8b2022, 0xff942c, 0xe02e13, 0xffc14d, 0xfff87e), // 氧雄
    BICEPS(   0x515979, 0x292d4a, 0xb8b7ca, 0xefe6df, 0x393748, 0xffb249), // 康力
    OBLIQUES( 0x207d87, 0x134256, 0x6ed6cf, 0xf7eee3, 0x167379, 0xffb340), // 曲托
    QUADS(    0x40884a, 0x164235, 0xb3dc4a, 0x80bd38, 0xcc8646, 0xffdf58), // 康复
    TRICEPS(  0xb7bbd8, 0x747d9d, 0xeeeefe, 0xf7f4ff, 0x80ceff, 0x94e6ff), // 美替诺
    TRAPS(    0x843caa, 0x431959, 0xd27be8, 0xa459ca, 0x4e323a, 0xffb034), // 斯滕伯
    KING(     0x373449, 0x1b1928, 0xffbb41, 0x282437, 0xffc859, 0xffc036), // 群勃
    FOREARMS( 0x36354a, 0x1d2029, 0xd1e324, 0x92a716, 0xefa931, 0xd8ff2c); // 醋酸群勃

    final int scale, shadow, trim, mane, horn, fire;

    /** Follow the order used by the carriage, where the black dragon appears last. */
    public static int trimAt(int index) { return Procession.kind(index).trim; }

    DragonKind(int scale, int shadow, int trim, int mane, int horn, int fire) {
        this.scale = scale;
        this.shadow = shadow;
        this.trim = trim;
        this.mane = mane;
        this.horn = horn;
        this.fire = fire;
    }
}

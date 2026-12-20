package com.abovethememe.yulong;

/** This is a field journal, not an unlock tree. Every assignment is optional. */
public enum Briefing {
    SHIFT("交班以后", "D-017", "madubiao"),
    ECHO("矿底回声", "K-02", "concept_knife"),
    PHOTO("带回一刻", "P-01", "memory_camera"),
    BOX("封存见证", "B-03", "containment_box");

    public static final int OPEN=0, GUIDE=1, HIDE=2, TRANSIT=3, SELECT=10;
    public final String title, code, archive;

    Briefing(String title, String code, String archive) {
        this.title=title; this.code=code; this.archive=archive;
    }

    public static Briefing of(int id) { return id>=0 && id<values().length ? values()[id] : SHIFT; }

    public String next(int step) {
        return switch (this) {
            case ECHO -> "找到概念刀，拿在手里";
            case PHOTO -> "将一张有记录的活动相片拿在手里";
            case BOX -> "将封有异常的收容盒拿在手里";
            case SHIFT -> switch(step) {
                case 0 -> "穿过蓝色薄膜，在中庭接入小时";
                case 1 -> "沿中庭两侧向前，到留观室左侧读卡";
                case 2 -> "右键观察窗前的青色同化扫描仪";
                case 3 -> "前往留观室的白十字复原台";
                default -> "交班已完成，可以翻阅回执";
            };
        };
    }

    public String note(int step) {
        return switch (this) {
            case ECHO -> "地下传来第二次敲击。反复敲打那层挖不动的黑石头，留意回应。已持有概念刀也能直接核对。";
            case PHOTO -> "留影馆挂着一张没人来领的合影。你也可以带来自己的相片。小时只核对相片编号，不读取画面。";
            case BOX -> "空盒能带走一件异常。选择自己的收容对象，查阅它的档案。核验时不必打开盒子。";
            case SHIFT -> switch (step) {
                case 0 -> "玉龙基地的交班单多了一栏空白。铜章已归还，D-017 为什么还没离站？";
                case 1 -> "值班员说，今晚只收回了一件东西。读卡器还记得它的名字。";
                case 2 -> "回执只证明铜章已经归还。隔着观察窗扫描 D-017，看看他身上还剩下什么。";
                case 3 -> "铜章已经取下，马化却留了下来。可以用复原台，也可以自己想办法帮他，再回来复查。";
                default -> "交还和康复是两份记录。再去听听他今天想吃什么。";
            };
        };
    }
}

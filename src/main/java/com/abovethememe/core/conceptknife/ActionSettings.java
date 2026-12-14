package com.abovethememe.core.conceptknife;

/** Small, portable settings. None of these bits contains a holder, a resource or an address. */
public record ActionSettings(int bits) {
    public static final String EDIT="wiring:";
    public static final int RELEASE=0, INHERIT=1, ONCE=2;
    public static final int AUTO=0, RISE=1, FALL=2, STEP=3;
    public static final int MEAL=0, WALL=1, LIVING=2, REVERSE=3;
    public static final int RESTORE=256;
    public static final String[] MEALS={"释放并继承","只继承","一次性"};
    public static final String[] WALLS={"随载体","通电","断电","踩上"};
    public static final String[] LIVES={"按键 / 下蛋","落地"};
    public static final String[] DIRECTIONS={"原方向","反转"};

    public int meal() { return bits&3; }
    public int wall() { return bits>>2&3; }
    public boolean landing() { return (bits&16)!=0; }
    public boolean reverse() { return (bits&32)!=0; }
    public boolean valid(boolean directional) {
        return (bits&~63)==0 && meal()<MEALS.length && (directional || !reverse());
    }
    public int selected(int row) {
        return switch (row) {
            case MEAL -> meal(); case WALL -> wall(); case LIVING -> landing()?1:0;
            default -> reverse()?1:0;
        };
    }
    public ActionSettings with(int row,int choice) {
        return new ActionSettings(switch (row) {
            case MEAL -> (bits&~3)|choice;
            case WALL -> (bits&~12)|(choice<<2);
            case LIVING -> (bits&~16)|(choice<<4);
            default -> (bits&~32)|(choice<<5);
        });
    }
    public String summary() {
        return "进食 · "+MEALS[meal()]+"\n方块 · "+WALLS[wall()]+"  生物 · "+LIVES[selected(LIVING)]
                +(reverse() ? "\n方向已反转" : "");
    }
}

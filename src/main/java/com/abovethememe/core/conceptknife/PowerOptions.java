package com.abovethememe.core.conceptknife;

import net.minecraft.core.Direction;

/** One optional fee per accepted action. The input face may differ from the output face. */
public record PowerOptions(int bits) {
    static final int DEFAULT=2;
    private static final int[] RATES={1,5,20,100};
    private static final Direction[] INPUTS={null,Direction.DOWN,Direction.UP,Direction.NORTH,
            Direction.SOUTH,Direction.WEST,Direction.EAST};
    public static final String[] LABELS={"每次电量","收支方向","充电面"};
    public static final String[][] CHOICES={{"1 FE","5 FE","20 FE","100 FE"},{"供电","反向充电"},
            {"原面","下","上","北","南","西","东"}};
    public boolean valid() { return bits>=0 && bits<(INPUTS.length<<3); }
    public int amount() { return RATES[bits&3]; }
    public boolean reverse() { return (bits&4)!=0; }
    public int choice(int row) {
        return switch(row) { case 0 -> bits&3; case 1 -> (bits>>2)&1; default -> bits>>3; };
    }
    public int edit(int row,int option) {
        return switch(row) {
            case 0 -> (bits&~3)|option;
            case 1 -> (bits&~4)|(option<<2);
            default -> (bits&7)|(option<<3);
        };
    }
    Direction face(Direction output) {
        return reverse() && choice(2)!=0 ? INPUTS[choice(2)] : output;
    }
    String summary() { return (reverse() ? "充入 " : "消耗 ")+amount()+" FE"; }
}

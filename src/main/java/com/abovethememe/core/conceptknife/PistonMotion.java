package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;

import java.util.Map;
import java.util.WeakHashMap;

/** A vanilla block event is sent only to nearby watchers. All marks below
 * belong to client block entity instances, never to reusable coordinates. */
public final class PistonMotion {
    private static final int LID_EVENT=177, LID_HEAD=78;
    private static final Map<BlockEntity,Long> frames=new WeakHashMap<>();

    private PistonMotion() {}

    public static void open(Level level,BlockPos pos,Block block) {
        level.blockEvent(pos,block,LID_EVENT,LID_HEAD);
    }

    public static boolean event(ChestBlockEntity chest,int id,int arg) {
        if (id!=LID_EVENT || arg!=LID_HEAD) return false;
        var level=chest.getLevel();
        if (level!=null && level.isClientSide) frames.put(chest,level.getGameTime());
        return true;
    }

    public static void stroke(Level level,BlockPos base,Direction facing,int action,int data) {
        if (!level.isClientSide || (data&PistonParts.CHANGE_HEAD)==0) return;
        var pos=action==PistonBaseBlock.TRIGGER_EXTEND ? base.relative(facing) : base;
        if (level.getBlockEntity(pos) instanceof PistonMovingBlockEntity piston && piston.isSourcePiston())
            frames.put(piston,level.getGameTime());
    }

    public static boolean instant(PistonMovingBlockEntity piston) {
        return frames.containsKey(piston);
    }

    public static float travel(BlockEntity chest,float partial) {
        Long start=frames.get(chest);
        if (start==null || chest.getLevel()==null) return 0;
        return distance(chest.getLevel().getGameTime()-start+partial);
    }

    static float distance(float age) {
        if (age<=0 || age>=10) return 0;
        float t=Math.min(1,Math.min(age,10-age)/4);
        return t*t*(3-2*t);
    }
}

package com.abovethememe.core.authorbrush;

import com.abovethememe.core.conceptknife.BlockInstrumentPower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static com.abovethememe.core.authorbrush.InkSentence.*;

public final class InkBells {
    private InkBells() {}
    private static final String TARGET="abovethememe:ink_bell";
    public static String format(BlockPos p) { return p.getX()+" "+p.getY()+" "+p.getZ(); }
    public static BlockPos parse(String text) {
        var a=coords(text);
        return new BlockPos(integer(a[0],-30000000,30000000),integer(a[1],-30000000,30000000),integer(a[2],-30000000,30000000));
    }
    static List<BlockPos> nearby(ServerPlayer author) {
        var level=author.serverLevel();
        var center=author.blockPosition();
        var result=new ArrayList<BlockPos>();
        for (int x=(center.getX()-32)>>4;x<=(center.getX()+32)>>4;x++) {
            for (int z=(center.getZ()-32)>>4;z<=(center.getZ()+32)>>4;z++) {
                var chunk=level.getChunkSource().getChunkNow(x,z);
                if (chunk==null) continue;
                for (var be:chunk.getBlockEntities().values()) {
                    if (be instanceof BellBlockEntity && !be.isRemoved() && center.distSqr(be.getBlockPos())<=32*32
                            && valid(level,be.getBlockPos()))
                        result.add(be.getBlockPos());
                }
            }
        }
        result.sort(Comparator.comparingDouble((BlockPos p)->center.distSqr(p)).thenComparingLong(BlockPos::asLong));
        return result;
    }
    static BlockPos target(ServerPlayer author,String text) {
        BlockPos p;
        if (text.isBlank() || text.equals("钟") || text.equals("最近的钟")) {
            var bells=nearby(author);
            if (bells.isEmpty()) throw error("周围没有钟，把笔尖引到一口钟上");
            p=bells.get(0);
        } else p=parse(text);
        var sl=author.serverLevel();
        if (author.blockPosition().distSqr(p)>32*32 || !valid(sl,p)) throw error("那口钟已经移走或失去了声音");
        return p;
    }
    static boolean valid(ServerLevel level,BlockPos p) {
        return SceneWriting.editable(level,p) && level.getBlockState(p).is(Blocks.BELL)
                && level.getBlockEntity(p) instanceof BellBlockEntity && !BlockInstrumentPower.severedInstrument(level,p);
    }
    static boolean ring(Entity actor,ServerLevel level,BlockPos p) {
        if (!valid(level,p)) return false;
        Direction d=level.getBlockState(p).getValue(BellBlock.FACING);
        return ((BellBlock)Blocks.BELL).attemptToRing(actor,level,p,d);
    }
    static void aim(Projectile shot,BlockPos p) { shot.getPersistentData().putLong(TARGET,p.asLong()); }
    static void cancel(Projectile shot) { shot.getPersistentData().remove(TARGET); }
    /** Called only from a real collision with a bell. Other normal collisions are untouched. */
    public static boolean strike(Projectile shot,BlockPos p) {
        if (!(shot.level() instanceof ServerLevel sl) || !shot.getPersistentData().contains(TARGET)
                || shot.getPersistentData().getLong(TARGET)!=p.asLong()) return false;
        cancel(shot);
        boolean rang=ring(shot.getOwner(),sl,p);
        if (rang) shot.getPersistentData().putLong("abovethememe:ink_strike",sl.getGameTime());
        return rang;
    }
    public static Vec3 aimPoint(BlockPos p) { return Vec3.atCenterOf(p).add(0,-.09,0); }
}

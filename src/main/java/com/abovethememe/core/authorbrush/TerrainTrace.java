package com.abovethememe.core.authorbrush;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.List;

import static com.abovethememe.core.authorbrush.InkSentence.error;

/** A run of related edits shares a sentence and the rollback system's original snapshots. */
public final class TerrainTrace {
    private TerrainTrace() {}

    public static void capture(ServerPlayer player,BlockState affected,AuthorRollbackManager.BlockChangeRecord old) {
        if (affected.isAir()) return;
        String material=BuiltInRegistries.BLOCK.getKey(affected.getBlock()).toString();
        RealityLogEntry group=RealityLogLedger.recentTerrain(old,player.getUUID(),material);
        var cell=new CompoundTag();
        cell.putInt("x",old.pos().getX());
        cell.putInt("y",old.pos().getY());
        cell.putInt("z",old.pos().getZ());
        cell.put("state",old.oldStateTag());
        if (old.oldBeTag()!=null) cell.put("be",old.oldBeTag());
        if (group==null) {
            var meta=new CompoundTag();
            var cells=new ListTag();
            cells.add(cell);
            meta.put("terrain",cells);
            meta.putLong("lastTick",old.gameTime());
            meta.putString("inkSubject",BrushTraces.name(player));
            meta.putString("inkObject",material);
            meta.putString("inkDetail",old.cause());
            RealityLogLedger.appendEntry(RealityLogEntry.Category.TERRAIN,sentence(player,old.cause(),material,1),false,
                    old.dimId(),old.pos(),List.of(player.getUUID()),meta);
        } else {
            var cells=group.meta().getList("terrain",Tag.TAG_COMPOUND);
            for (int i=0;i<cells.size();i++) if (at(cells.getCompound(i)).equals(old.pos())) return;
            cells.add(cell);
            group.meta().putLong("lastTick",old.gameTime());
            group.setText(sentence(player,old.cause(),material,cells.size()));
            group.setTimestamp(RealityLogLedger.nowTimestamp());
            ExternalRealityLogWatcher.markDirty();
        }
    }
    private static String sentence(ServerPlayer player,String action,String material,int amount) {
        return player.getName().getString()+("break".equals(action)?" 挖走了 ":" 放下了 ")+material+" ×"+amount;
    }
    private static BlockPos at(CompoundTag cell) {
        return new BlockPos(cell.getInt("x"),cell.getInt("y"),cell.getInt("z"));
    }
    static boolean apply(ServerLevel level,ServerPlayer writer,RealityLogEntry e,String line) {
        if (!RealityLogRewriter.canSpendTension(writer) || !level.dimension().location().toString().equals(e.dimensionId())) return false;
        boolean restore=line.equals("复原") || line.equals("恢复") || line.equals("原样");
        var cells=e.meta().getList("terrain",Tag.TAG_COMPOUND);
        if (cells.isEmpty()) return false;
        BlockState replacement=null;
        if (!restore) {
            var fields=InkSentence.read(line,"方块");
            if (fields.containsKey("填成")) fields.put("方块",fields.remove("填成"));
            String type=fields.remove("方块");
            if (type==null) throw error("在这次施工的位置写「方块=玻璃」或「复原」");
            replacement=SceneMatter.state(SceneMatter.block(type).defaultBlockState(),fields);
        }
        var states=new LinkedHashMap<BlockPos,BlockState>();
        var contents=new LinkedHashMap<BlockPos,CompoundTag>();
        var blocks=level.holderLookup(Registries.BLOCK);
        for (int i=0;i<cells.size();i++) {
            var cell=cells.getCompound(i);
            BlockPos p=at(cell);
            if (!SceneWriting.editable(level,p)) throw error("这段地形还没加载，请先走近它");
            var now=level.getBlockState(p);
            if ("break".equals(e.meta().getString("inkDetail"))) {
                if (!now.isAir() && !now.canBeReplaced()) throw error("挖走的位置后来又有了建筑，可以直接对准新方块落笔");
            } else if (!BuiltInRegistries.BLOCK.getKey(now.getBlock()).toString().equals(e.meta().getString("inkObject"))) {
                throw error("这里的材质后来又变了，请选择较新的经过");
            }
            BlockState next=restore?NbtUtils.readBlockState(blocks,cell.getCompound("state")):replacement;
            if (now.equals(next)) continue;
            states.put(p,next);
            if (restore && cell.contains("be",Tag.TAG_COMPOUND)) contents.put(p,cell.getCompound("be"));
        }
        if (states.isEmpty()) return false;
        SceneMatter.replace(restore?null:writer,level,e.originPos(),states);
        contents.forEach((p,tag)->QuillPort.restoreContents(level,p,states.get(p),tag));
        if (restore) e.setRedacted(true);
        else {
            String id=BuiltInRegistries.BLOCK.getKey(replacement.getBlock()).toString();
            e.meta().putString("inkObject",id);
            e.meta().putString("inkDetail","rewrite");
            e.setText("留下了 "+id+" ×"+cells.size());
        }
        return RealityLogRewriter.consumeTension(writer,12);
    }
}

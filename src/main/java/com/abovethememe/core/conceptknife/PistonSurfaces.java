package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.BlockMechanicManager.BlockSeverSavedData;
import com.abovethememe.core.conceptknife.PistonParts.Part;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Remember the last signal per face binding. A queued edge belongs only to
 * that installation, including when a sheet is taken out and immediately returned. */
public final class PistonSurfaces {
    private static final class Connection {
        final Direction face;
        boolean powered;
        Connection(Direction face,boolean powered) {
            this.face=face;
            this.powered=powered;
        }
    }
    private record Edge(BlockPos pos,Part part,Connection origin) {}
    private final Map<Long,EnumMap<Part,Connection>> mounted=new HashMap<>();
    private final List<Edge> pending=new ArrayList<>();

    boolean empty() { return mounted.isEmpty(); }
    boolean bound(BlockPos pos) { return mounted.containsKey(pos.asLong()); }

    String describe(BlockPos pos,Part part) {
        var links=mounted.get(pos.asLong());
        if (links==null || !links.containsKey(part)) return null;
        var name=switch (links.get(part).face) {
            case NORTH -> "北"; case SOUTH -> "南"; case EAST -> "东"; case WEST -> "西";
            case UP -> "上"; case DOWN -> "下";
        };
        return name+"面 · "+(part==Part.PUSH ? "通电把第一格向外推一格" : "断电把第二格拉到空着的第一格");
    }

    boolean toggle(Focus focus,Part part,boolean install) {
        long key=focus.pos().asLong();
        var links=mounted.get(key);
        if ((links!=null && links.containsKey(part))==install) return false;
        if (install) {
            var face=focus.face()!=null ? focus.face() : focus.actor().getDirection().getOpposite();
            mounted.computeIfAbsent(key,k->new EnumMap<>(Part.class))
                    .put(part,new Connection(face,focus.level().hasNeighborSignal(focus.pos())));
        } else {
            links.remove(part);
            if (links.isEmpty()) mounted.remove(key);
        }
        BlockSeverSavedData.get(focus.level()).setDirty();
        return true;
    }

    public static void changed(ServerLevel level,BlockPos pos) {
        if (!level.getServer().isSameThread()) return;
        ActionSites.power(level,pos);
        var data=BlockSeverSavedData.get(level);
        var surfaces=data.pistons.surfaces;
        var links=surfaces.mounted.get(pos.asLong());
        if (links==null) return;
        boolean high=level.hasNeighborSignal(pos);
        links.forEach((part,c)->{
            if (c.powered==high) return;
            c.powered=high;
            data.setDirty();
            if (high==(part==Part.PUSH)) surfaces.pending.add(new Edge(pos.immutable(),part,c));
        });
    }

    static void flush(ServerLevel level) {
        var surfaces=PistonDrive.surfaces(level);
        var pending=surfaces.pending;
        if (pending.isEmpty()) return;
        // Neighbor callbacks caused by this stroke can only run on the next tick.
        var work=List.copyOf(pending);
        pending.clear();
        for (var edge:work) {
            var links=surfaces.mounted.get(edge.pos.asLong());
            if (links==null || links.get(edge.part)!=edge.origin || !level.isLoaded(edge.pos)) continue;
            var face=edge.origin.face;
            boolean push=edge.part==Part.PUSH;
            PistonDrive.move(level,edge.pos.relative(face,push ? 1 : 2),push ? face : face.getOpposite(),null,!push);
        }
    }

    void removed(ServerLevel level,BlockPos pos) {
        var links=mounted.remove(pos.asLong());
        if (links==null) return;
        BlockSeverSavedData.get(level).setDirty();
        for (var part:links.keySet()) Block.popResource(level,pos,part.sheet());
    }

    void save(CompoundTag tag) {
        var list=new ListTag();
        mounted.forEach((pos,links)->links.forEach((part,link)->{
            var row=new CompoundTag();
            row.putLong("at",pos);
            row.putString("part",part.key);
            row.putString("face",link.face.getName());
            row.putBoolean("high",link.powered);
            list.add(row);
        }));
        if (!list.isEmpty()) tag.put("pistonSurfaces",list);
    }

    void load(CompoundTag tag) {
        var rows=tag.getList("pistonSurfaces",Tag.TAG_COMPOUND);
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            var part=Part.find(row.getString("part"));
            var face=Direction.byName(row.getString("face"));
            if (part==null || !part.portable() || face==null || !row.contains("at",Tag.TAG_LONG)) continue;
            mounted.computeIfAbsent(row.getLong("at"),k->new EnumMap<>(Part.class))
                    .put(part,new Connection(face,row.getBoolean("high")));
        }
    }
}

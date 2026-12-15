package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedStoneWireBlock;

import java.util.ArrayDeque;

import static com.abovethememe.core.conceptknife.CircuitParts.*;

/** One directional output. Signals are sampled at the input edge, NOT read
 * from the current input when a delayed edge finally reaches the output. */
final class CircuitPort {
    private record Edge(long due,int value) {}
    final Direction face;
    final Sheet sheet;
    private final ArrayDeque<Edge> queue=new ArrayDeque<>();
    private int input=-1;
    int output;
    boolean retired,projected;

    CircuitPort(Direction face,Sheet sheet) { this.face=face; this.sheet=sheet; }
    boolean pending() { return !queue.isEmpty(); }
    private void edge(long time,int value) {
        var last=queue.peekLast();
        if (value==(last==null ? output : last.value)) return;
        queue.addLast(new Edge(last==null ? time : Math.max(time,last.due+1),value));
    }
    private void pulse(long time) {
        if (pending() || output!=0) return;
        edge(time,15);
        edge(time+2,0);
    }
    boolean observes(Direction side) {
        return !retired && sheet.part()==Part.EYE && side==face.getOpposite();
    }
    void fire(long now) {
        retired=true;
        pulse(now+sheet.ticks());
    }
    void observe(long now) { pulse(now+2); }
    void opened(long now) {
        if (!retired && sheet.part()==Part.PULSE) pulse(now);
    }
    private static int strength(ServerLevel level,BlockPos pos,Direction side) {
        var source=pos.relative(side);
        var state=level.getBlockState(source);
        int signal=level.getSignal(source,side);
        return state.is(Blocks.REDSTONE_WIRE) ? Math.max(signal,state.getValue(RedStoneWireBlock.POWER)) : signal;
    }
    private int side(ServerLevel level,BlockPos pos,boolean lock) {
        var a=face.getAxis().isHorizontal() ? face.getClockWise() : Direction.EAST;
        var b=a.getOpposite();
        return Math.max(level.getControlInputSignal(pos.relative(a),a,lock),
                level.getControlInputSignal(pos.relative(b),b,lock));
    }
    boolean ready(ServerLevel level,BlockPos pos) {
        if (!level.hasChunkAt(pos.relative(face.getOpposite()))) return false;
        if (sheet.part()!=Part.COMPARE && sheet.part()!=Part.SUBTRACT && sheet.part()!=Part.LOCK) return true;
        var a=face.getAxis().isHorizontal() ? face.getClockWise() : Direction.EAST;
        return level.hasChunkAt(pos.relative(a)) && level.hasChunkAt(pos.relative(a.getOpposite()));
    }
    void sample(ServerLevel level,BlockPos pos,long now) {
        if (retired || sheet.part()==Part.EYE) return;
        int main=strength(level,pos,face.getOpposite());
        switch (sheet.part()) {
            case DELAY -> {
                if (input>=0 && input!=main) edge(now+sheet.ticks(),main);
            }
            case LOCK -> {
                if (side(level,pos,true)==0) edge(now,main);
            }
            case COMPARE,SUBTRACT -> edge(now,WirePath.compare(main,side(level,pos,false),sheet.part()==Part.SUBTRACT));
            case INVERT -> edge(now+2,main==0 ? 15 : 0);
            case PULSE -> {
                if (input==0 && main>0) pulse(now);
            }
            case EYE -> {}
        }
        input=main;
    }
    /** The departed sheet owns no edges. Finish only the already sampled
     * train here, returning a final high line to zero so no source is stranded. */
    boolean retire() {
        if (sheet.part()!=Part.DELAY || queue.isEmpty()) return false;
        retired=true;
        edge(queue.getLast().due+2,0);
        return true;
    }
    boolean advance(long now) {
        if (!pending() || queue.getFirst().due>now) return false;
        var first=queue.removeFirst();
        output=first.value;
        // The triggering update may arrive after the level's end-tick callback.
        // Measure the two powered ticks from the actual rising edge.
        if (first.due<now && output!=0 && (sheet.part()==Part.PULSE || sheet.part()==Part.EYE)) {
            queue.clear();
            edge(now+2,0);
        }
        return true;
    }
    CompoundTag save() {
        var row=new CompoundTag();
        row.putString("face",face.getName());
        row.putString("sheet",sheet.key());
        row.putInt("input",input);
        row.putInt("output",output);
        row.putBoolean("retired",retired);
        var out=new ListTag();
        for (var edge:queue) {
            var data=new CompoundTag();
            data.putLong("due",edge.due);
            data.putInt("value",edge.value);
            out.add(data);
        }
        row.put("pending",out);
        return row;
    }
    static CircuitPort read(CompoundTag row) {
        var face=Direction.byName(row.getString("face"));
        var sheet=Sheet.read(row.getString("sheet"));
        if (face==null || sheet==null) return null;
        var port=new CircuitPort(face,sheet);
        port.input=row.getInt("input");
        port.output=row.getInt("output");
        port.retired=row.getBoolean("retired");
        var pending=row.getList("pending",Tag.TAG_COMPOUND);
        for (int i=0;i<pending.size();i++) {
            var entry=pending.getCompound(i);
            port.edge(entry.getLong("due"),entry.getInt("value"));
        }
        return port;
    }
}

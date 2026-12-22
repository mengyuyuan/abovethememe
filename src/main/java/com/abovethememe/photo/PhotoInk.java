package com.abovethememe.photo;

import com.abovethememe.core.authorbrush.AuthorCalligraphySpell;
import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.network.AuthorCalligraphyVfxPacket;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import static com.abovethememe.network.AuthorCalligraphyVfxPacket.*;

/** A brush stroke travels as scalar film data. It is never decoded as a live spell packet. */
public final class PhotoInk {
    static final String INK="Ink";
    static final int LIMIT=200;
    private static FrameHistory history(ServerLevel sl) {
        var m=Photos.current;
        return m!=null && sl.dimension()!=Photos.STUDIO && m.server==sl.getServer() && m.server.isSameThread()?m.history(sl):null;
    }
    static String clean(String text) {
        if (text==null) return "";
        var s=new StringBuilder();
        text.codePoints().filter(c->!Character.isISOControl(c) && c!='§' &&
                Character.getType(c)!=Character.FORMAT).limit(36).forEach(s::appendCodePoint);
        return s.toString().strip();
    }
    private static String name(String wire) {
        if (wire==null || wire.isBlank()) return "寿尽";
        if (wire.startsWith("@raw:")) return clean(wire.substring(5));
        if (wire.startsWith("@entity:")) return clean(wire.substring(8))+" 寿尽";
        if (wire.startsWith("@block:") && wire.indexOf('|')>=0) return clean(wire.substring(wire.indexOf('|')+1))+" 寿尽";
        return "寿尽";
    }
    private static CompoundTag event(String phase,Vec3 at,UUID author,UUID actor,long cast,long seed,int span) {
        var r=PhotoCues.at(INK,at);
        r.putString("Phase",phase);
        r.putLong("Cast",cast);
        if (author!=null) r.putUUID("Author",author);
        if (actor!=null) r.putUUID("Actor",actor);
        r.putLong("Pattern",seed);
        r.putInt("Span",Mth.clamp(span,1,LIMIT));
        return r;
    }
    static CompoundTag box(VoidPrisonManager.PrisonRecord rec,boolean active) {
        var r=event(active?"Prison":"Free",new Vec3(rec.cx(),rec.cy(),rec.cz()),rec.casterUuid(),
                rec.prisonerUuid(),rec.seed(),rec.seed(),1);
        r.putFloat("A",(float)rec.radius());
        r.putFloat("B",(float)rec.height());
        return r;
    }
    public static void prison(ServerLevel sl,VoidPrisonManager.PrisonRecord rec,boolean active) {
        var h=history(sl);
        if (h!=null) h.cue(sl.getGameTime(),box(rec,active));
    }

    public static void observe(ServerLevel sl,long cast,AuthorCalligraphyVfxPacket msg) {
        var h=history(sl);
        if (h==null) return;
        String phase=switch (msg.phase()) {
            case PHASE_WRITING,PHASE_OFFHAND_WRITING -> "Write";
            case PHASE_LIGHTNING_DRAGON -> "Dragon";
            case PHASE_LIGHTNING_SNAKES -> "Ground";
            case PHASE_IMPRISON_IMPACT -> "Ripple";
            case PHASE_DEATH_ENTITY_ASH -> "Ash";
            case PHASE_DEATH_BLOCK_ASH -> "BlockAsh";
            case PHASE_DEATH_SKY_WITHER -> "SkyAsh";
            case PHASE_LIFE_RECONSTRUCT -> msg.targetEntityId()>=0?"Rise":"Bloom";
            default -> "";
        };
        if (phase.isEmpty()) return;
        int spell=msg.spellOrdinal();
        String rune=spell==AuthorCalligraphySpell.DEATH.ordinal()?"死":spell==AuthorCalligraphySpell.LIFE.ordinal()?"生":
                spell==AuthorCalligraphySpell.IMPRISON.ordinal()?"囚":spell==AuthorCalligraphySpell.LIGHTNING.ordinal()?"电":"";
        if (rune.isEmpty()) return;
        var target=msg.targetEntityId()<0?null:sl.getEntity(msg.targetEntityId());
        UUID actor=target==null?null:target.getUUID();
        var at=new Vec3(msg.x(),msg.y(),msg.z());
        if (phase.equals("Ripple")) {
            // The collision may lie across a chunk seam. File it with the barrier, not the wall hit.
            var cage=VoidPrisonManager.getPrison(actor);
            if (cage==null || cage.seed()!=msg.seed()) return;
            at=new Vec3(cage.cx(),cage.cy(),cage.cz());
        }
        int span=msg.durationTicks();
        if (msg.isWriting()) span+="死".equals(rune)?26:17;
        var row=event(phase,at,msg.casterUuid(),actor,cast,msg.seed(),span);
        row.putString("Rune",rune);
        if (msg.isWriting()) {
            row.putInt("Strokes",msg.durationTicks());
            if (msg.phase()==PHASE_OFFHAND_WRITING) row.putBoolean("Left",true);
        }
        if ("死".equals(rune) && (msg.isWriting() || phase.equals("Ash") || phase.equals("SkyAsh"))) {
            String label=name(msg.customText());
            row.putString("Label",phase.equals("SkyAsh")?"天穹 寿尽":label);
        }
        row.putFloat("A",msg.lookX()); row.putFloat("B",msg.lookY()); row.putFloat("C",msg.lookZ());
        if (phase.equals("Ripple")) {
            row.putFloat("HX",(float)(msg.x()-at.x)); row.putFloat("HY",(float)(msg.y()-at.y));
            row.putFloat("HZ",(float)(msg.z()-at.z));
        }
        if (phase.equals("Ash") || phase.equals("BlockAsh") || phase.equals("SkyAsh")) {
            var author=msg.casterUuid()==null?null:sl.getEntity(msg.casterUuid());
            if (author!=null) {
                var tip=author.getEyePosition().add(author.getLookAngle().scale(.7)).add(0,-.33,0).subtract(at);
                row.putFloat("HX",(float)tip.x); row.putFloat("HY",(float)tip.y); row.putFloat("HZ",(float)tip.z);
            }
        }
        h.cue(sl.getGameTime(),row);
    }

    static boolean is(CompoundTag row) { return INK.equals(row.getString("Cue")); }
    static boolean barrier(CompoundTag r) {
        return "Prison".equals(r.getString("Phase")) || "Free".equals(r.getString("Phase"));
    }
    static long age(CompoundTag row,long elapsed) { return (long)row.getInt("Age")+elapsed; }
    static int span(CompoundTag row) { return Mth.clamp(row.getInt("Span"),1,LIMIT); }
    static CompoundTag carry(CompoundTag row,long elapsed) {
        if (elapsed==0) return row;
        long age=age(row,elapsed);
        boolean held="Prison".equals(row.getString("Phase"));
        if (age<0 || !held && age>=span(row)) return null;
        var copy=row.copy();
        copy.putInt("Age",(int)Math.min(age,1_000_000_000L));
        return copy;
    }

    // Keep only actual changes. A cage left standing for hours has one open record.
    static final class Memory {
        private final Map<Long,List<FrameHistory.Record>> columns=new HashMap<>();
        private boolean ready;
        void remember(FrameHistory.Record r) {
            columns.computeIfAbsent(r.chunk(),k->new ArrayList<>()).add(r);
        }
        void start(ServerLevel sl,long now,List<FrameHistory.Record> pending) {
            if (ready) return;
            ready=true;
            if (!VoidPrisonManager.hasActivePrisons()) return;
            for (var rec:VoidPrisonManager.photoSnapshot()) {
                if (!rec.dimension().equals(sl.dimension().location())) continue;
                long key=ChunkPos.asLong(BlockPos.containing(rec.cx(),rec.cy(),rec.cz()));
                if (present(columns.getOrDefault(key,List.of()),rec) || present(pending,rec)) continue;
                var row=box(rec,true);
                row.putInt("Age",10);
                pending.add(new FrameHistory.Record(now,key,false,row));
            }
        }
        private boolean present(List<FrameHistory.Record> list,VoidPrisonManager.PrisonRecord rec) {
            for (int i=list.size()-1;i>=0;i--) {
                var r=list.get(i).body();
                if (barrier(r) && r.hasUUID("Actor") && r.getUUID("Actor").equals(rec.prisonerUuid()))
                    return "Prison".equals(r.getString("Phase")) && r.getLong("Pattern")==rec.seed();
            }
            return false;
        }
        void prune(long cutoff) {
            columns.values().removeIf(list->{
                var open=new HashMap<UUID,FrameHistory.Record>();
                for (var r:list) {
                    if (r.tick()>=cutoff) break;
                    if (barrier(r.body()) && r.body().hasUUID("Actor")) open.put(r.body().getUUID("Actor"),r);
                }
                list.removeIf(r->r.tick()<cutoff && (barrier(r.body())?
                        !"Prison".equals(r.body().getString("Phase")) || !r.body().hasUUID("Actor")
                                || open.get(r.body().getUUID("Actor"))!=r:
                        age(r.body(),cutoff-r.tick())>=span(r.body())));
                return list.isEmpty();
            });
        }
        void copy(PhotoTake take,long key,long zero,int end) {
            copy(take,key,zero,end,key);
        }
        void copy(PhotoTake take,long key,long zero,int end,long dest) {
            var list=columns.get(key);
            if (list==null) return;
            var earlier=new LinkedHashMap<UUID,FrameHistory.Record>();
            for (var r:list) {
                if (r.tick()>=zero-take.before) break;
                if (barrier(r.body()) && r.body().hasUUID("Actor")) earlier.put(r.body().getUUID("Actor"),r);
                else add(take,PhotoAtlas.project(r,dest),zero);
            }
            for (var r:earlier.values()) if ("Prison".equals(r.body().getString("Phase"))) add(take,PhotoAtlas.project(r,dest),zero);
            for (var r:list) if (r.tick()>=zero-take.before && r.tick()<=zero+end) take.record(PhotoAtlas.project(r,dest),(int)(r.tick()-zero));
        }
        private void add(PhotoTake take,FrameHistory.Record r,long zero) {
            var row=carry(r.body(),zero-take.before-r.tick());
            if (row!=null) take.record(new FrameHistory.Record(r.tick(),r.chunk(),false,row),-take.before);
        }
        void save(CompoundTag root) {
            if (columns.isEmpty()) return;
            var rows=new ListTag();
            for (var list:columns.values()) for (var r:list) {
                var data=new CompoundTag();
                data.putLong("Time",r.tick());
                data.putLong("Column",r.chunk());
                data.put("Stroke",r.body());
                rows.add(data);
            }
            root.put("InkMemory",rows);
        }
        void load(CompoundTag root,long now,int window) {
            for (var raw:root.getList("InkMemory",10)) {
                var e=(CompoundTag)raw;
                long t=e.getLong("Time");
                var row=e.getCompound("Stroke");
                if (t<=now && is(row)) remember(new FrameHistory.Record(t,e.getLong("Column"),false,row));
            }
            prune(now-window);
        }
    }

    private record Lock(int take,UUID id) {}
    private final Map<Lock,NavigableMap<Integer,CompoundTag>> locks=new HashMap<>();
    private final NavigableMap<Integer,List<CompoundTag>> brief=new TreeMap<>();

    void index(Photo f,int tick,CompoundTag r) {
        if (barrier(r)) {
            if (!r.hasUUID("Actor")) return;
            var key=new Lock(r.getInt("Take"),r.getUUID("Actor"));
            locks.computeIfAbsent(key,k->new TreeMap<>()).put(tick,r);
        } else brief.computeIfAbsent(tick,k->new ArrayList<>()).add(r);
        if (r.getInt("Age")!=0) return;
        String mark=title(r);
        if (!mark.isEmpty()) f.markers.put(tick,mark);
    }
    static String title(CompoundTag r) {
        String mark=switch (r.getString("Phase")) {
            case "Write" -> "落笔 · "+r.getString("Rune");
            case "Prison" -> "囚禁";
            case "Free" -> "解囚";
            case "Ripple" -> "屏障波纹";
            case "Dragon" -> "雷龙俯冲";
            case "Ground" -> "雷龙落地";
            case "Ash","SkyAsh" -> "寿尽";
            case "BlockAsh" -> r.getLong("Cast")==r.getLong("Pattern")?"方块寿尽":"";
            case "Bloom" -> r.getLong("Cast")==r.getLong("Pattern")?"生机绽放":"";
            case "Rise" -> "生灵重构";
            default -> "";
        };
        return mark.length()<20?mark:"";
    }
    private static void piece(Photo from,Photo to,CompoundTag row,int start) {
        int t=row.getInt("T");
        if (t<start && !PhotoReel.intact(from.data,t,start)) return;
        var part=carry(row,Math.max(0L,(long)start-t));
        if (part!=null) PhotoCues.append(to,Math.max(0,t-start),part,row.getInt("Take"));
    }
    void cut(Photo from,Photo to,int start,int end) {
        for (var list:brief.subMap(start-LIMIT,true,end,true).values()) for (var row:list) piece(from,to,row,start);
        for (var map:locks.values()) {
            var active=map.lowerEntry(start);
            if (active!=null && "Prison".equals(active.getValue().getString("Phase"))) piece(from,to,active.getValue(),start);
            for (var row:map.subMap(start,true,end,true).values()) piece(from,to,row,start);
        }
    }
    void window(Photo f,Vec3 eye,CompoundTag packet) {
        if (brief.isEmpty() && locks.isEmpty() || PhotoReel.gap(f,f.time)) return;
        int left=Math.max(-f.before(),f.time-8),right=Math.min(f.end,f.time+8);
        var output=new ListTag();
        for (var list:brief.subMap(left-LIMIT,true,right,true).values()) for (var row:list)
            send(f,row,eye,left,Integer.MAX_VALUE,output);
        for (var map:locks.values()) {
            var at=map.floorKey(left);
            for (var r:map.subMap(at==null?left:at,true,right,true).values()) {
                if (!"Prison".equals(r.getString("Phase"))) continue;
                var stop=map.higherKey(r.getInt("T"));
                send(f,r,eye,left,stop==null?Integer.MAX_VALUE:stop,output);
            }
        }
        if (!output.isEmpty()) packet.put(INK,output);
    }
    private static void send(Photo f,CompoundTag r,Vec3 eye,int left,int stop,ListTag out) {
        int t=r.getInt("T");
        String phase=r.getString("Phase");
        boolean open="Prison".equals(phase);
        if (stop<=left || r.getInt("Age")<0 || !open && age(r,(long)left-t)>=span(r)
                || !PhotoReel.intact(f.data,Math.min(t,f.time),Math.max(t,f.time))) return;
        double x=r.getDouble("X")+f.dx,y=r.getDouble("Y"),z=r.getDouble("Z")+f.dz;
        if (!(eye.distanceToSqr(x,y,z)<=128*128) || phase.length()>12) return;
        // Portable files contribute a closed set of display fields. No commands, inventory or raw entity data.
        var wire=PhotoCues.at(phase,new Vec3(x,y,z));
        wire.putInt("T",t);
        if (open) wire.putInt("Stop",stop);
        wire.putInt("Span",span(r));
        wire.putInt("Age",Math.min(1_000_000_000,r.getInt("Age")));
        wire.putInt("Take",r.getInt("Take"));
        wire.putLong("Cast",r.getLong("Cast"));
        wire.putLong("Pattern",r.getLong("Pattern"));
        for (String k:List.of("Author","Actor")) if (r.hasUUID(k)) wire.putUUID(k,r.getUUID(k));
        for (String k:List.of("A","B","C","HX","HY","HZ")) if (r.contains(k)) {
            float v=r.getFloat(k);
            if (!Float.isFinite(v)) return;
            wire.putFloat(k,Mth.clamp(v,-128,128));
        }
        if (phase.equals("Write")) {
            wire.putInt("Strokes",Mth.clamp(r.getInt("Strokes"),1,LIMIT));
            wire.putBoolean("Left",r.getBoolean("Left"));
            String rune=r.getString("Rune");
            if (!Set.of("囚","死","生","电").contains(rune)) return;
            wire.putString("Rune",rune);
        }
        if (r.contains("Label")) wire.putString("Label",clean(r.getString("Label")));
        out.add(wire);
    }
}

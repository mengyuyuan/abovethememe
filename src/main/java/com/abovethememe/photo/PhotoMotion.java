package com.abovethememe.photo;

import com.abovethememe.AboveTheMemeMod;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.StringReader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Server-side bridge. Compile only the currently selected local source model. The game clock,
 * action start and blend state are part of each normal history row, even across a cold seek. */
public final class PhotoMotion {
    private record Cue(String name,long tick) {}
    private static final class State {
        String id="",texture="",motion="",prev="";
        AvatarData.Source source;
        long checked=-100,start,prior,last=-100,gesture=-100;
        double x,y,z;
        Job job;
        Cue cue;
    }
    private final Map<UUID,State> players=new HashMap<>();
    private record Selection(String id,String texture) {}
    private record Waiting(Photo film,CompoundTag row) {}
    private final class Job {
        final String token="loading-"+UUID.randomUUID();
        final List<Waiting> waiting=new ArrayList<>();
        final CompletableFuture<AvatarData.Source> future;
        Job(Selection selection,long tick) {
            future=CompletableFuture.supplyAsync(()->catalog.load(selection.id,selection.texture,tick),loader);
        }
    }
    private final boolean enabled;
    private final AvatarCatalog catalog;
    private final Map<Selection,Job> pending=new HashMap<>();
    private final Map<String,Job> loading=new HashMap<>();
    private final Map<Selection,Long> refresh=new LinkedHashMap<>(16,.75f,true);
    private final Map<Selection,AvatarData.Source> current=new HashMap<>();
    private final Map<String,AvatarData.Source> known=new LinkedHashMap<>(16,.75f,true);
    private CompoundTag restored=new CompoundTag();

    void restore(CompoundTag root) {
        AvatarData.clean(root);
        restored=root.getCompound(AvatarData.KEY);
    }
    void save(CompoundTag root,Collection<FrameHistory> histories) {
        int used=0;
        for (var history:histories) for (var entry:history.history) {
            var row=entry.body();
            if (entry.actor() && row.contains(AvatarData.RIG)) used=attach(root,used,row,null);
        }
    }
    private final ExecutorService loader=Executors.newSingleThreadExecutor(r->{
        var t=new Thread(r,"Photo model compiler");
        t.setDaemon(true);
        return t;
    });

    PhotoMotion(Path root) {
        enabled=PhotoPort.ysm();
        catalog=new AvatarCatalog(root);
        try { Files.createDirectories(root.resolve("models")); }
        catch (Exception error) { AboveTheMemeMod.LOGGER.warn("Cannot create photo model directory",error); }
    }
    void close() {
        loader.shutdownNow();players.clear();pending.clear();loading.clear();known.clear();current.clear();refresh.clear();
    }
    void disconnect(UUID id) { players.remove(id); }

    // Resolve the handful of frames exposed during a cold compile on the server thread.
    // Even a shutter on the very first tick can subsequently be viewed and exported.
    void tick(long tick) {
        var jobs=pending.entrySet().iterator();
        while (jobs.hasNext()) {
            var item=jobs.next();
            var job=item.getValue();
            if (!job.future.isDone()) continue;
            var source=job.future.isCompletedExceptionally()?null:job.future.getNow(null);
            if (source!=null) {
                known.put(source.id(),source);
                current.put(item.getKey(),source);
                if (known.size()>48) known.remove(known.keySet().iterator().next());
            } else current.remove(item.getKey());
            refresh.put(item.getKey(),tick+200);
            if (refresh.size()>64) {
                var first=refresh.keySet().iterator().next();
                refresh.remove(first);current.remove(first);
            }
            for (var at:job.waiting) {
                var row=at.row;
                if (!job.token.equals(row.getString(AvatarData.RIG))) continue;
                if (source==null) {
                    for (String k:List.of(AvatarData.RIG,"Move","StepAge","FromMove","FromAge","ArmAction","ArmAge",
                            AvatarData.ACTION,AvatarData.AGE)) row.remove(k);
                } else {
                    resolve(row,source);
                    if (at.film!=null) attach(at.film,row,null);
                }
                if (at.film!=null) {
                    at.film.gait.changed(row.getInt("T"));
                    at.film.dirty=true;
                }
            }
            loading.remove(job.token);
            jobs.remove();
        }
    }
    private static void resolve(CompoundTag row,AvatarData.Source source) {
        row.putString(AvatarData.RIG,source.id());
        var clips=source.clips();
        String move=row.getString("Move");
        if (!clips.containsKey(move)) {
            String fallback=switch(move) {
                case "run","sneaking" -> "walk";
                case "ride_pig","boat" -> "ride";
                case "ladder_up","ladder_down" -> "climbing";
                case "ladder_stillness" -> "climb";
                case "swim_stand" -> "swim";
                case "fall" -> "jump";
                default -> "idle";
            };
            row.putString("Move",clips.containsKey(fallback)?fallback:"idle");
        }
        if (row.contains("ArmAction") && !clips.containsKey(row.getString("ArmAction"))) {
            row.putString("ArmAction",row.getBoolean("Swing")?"swing_hand":"use_mainhand");
        }
        if (row.contains(AvatarData.ACTION) &&
                row.getInt(AvatarData.AGE)>=source.duration().getOrDefault(row.getString(AvatarData.ACTION),0)) {
            row.remove(AvatarData.ACTION);row.remove(AvatarData.AGE);
        }
    }
    private void select(State s,String id,String texture,long tick) {
        if (!s.id.equals(id) || !s.texture.equals(texture)) {
            s.id=id;s.texture=texture;s.source=null;s.motion="";s.prev="";s.cue=null;s.job=null;
        }
        if (id.isBlank() || id.length()>512 || texture.length()>512 || id.endsWith(".ysm")) return;
        var selection=new Selection(id,texture);
        if (tick>=refresh.getOrDefault(selection,Long.MIN_VALUE) && pending.size()<24 && !pending.containsKey(selection)) {
            var job=new Job(selection,tick);
            pending.put(selection,job);
            loading.put(job.token,job);
        }
        s.job=pending.get(selection);
        s.source=current.get(selection);
    }
    private void identify(ServerPlayer p,State s,long now) {
        if (now-s.checked>=10 || now<s.checked) {
            s.checked=now;
            CompoundTag info;
            try { info=PhotoPort.avatar(p); }
            catch (RuntimeException | LinkageError unavailable) {
                select(s,"","",now);
                AboveTheMemeMod.LOGGER.debug("Could not resolve photo appearance",unavailable);
                return;
            }
            select(s,info.getBoolean("disabled")?"":info.getString("model_id"),info.getString("select_texture"),now);
        } else if (s.job!=null || s.source==null && !s.id.isEmpty()) select(s,s.id,s.texture,now);
    }

    void emote(ServerPlayer p,int slot,long tick) {
        if (!enabled || slot<0 || slot>=8 || p.level().dimension()==Photos.STUDIO) return;
        var state=players.computeIfAbsent(p.getUUID(),id->new State());
        if (state.gesture==tick) return;
        state.gesture=tick;
        identify(p,state,tick);
        String name="+extra"+slot;
        // The sender can only annotate their own appearance with an animation from their selected rig.
        if (state.source!=null && state.source.clips().containsKey(name) || state.source==null && state.job!=null)
            state.cue=new Cue(name,tick);
    }
    /** For model integrations that expose animation start/stop as an event. No commands are replayed. */
    public static void action(ServerPlayer player,String name) {
        var m=Photos.current;
        if (m==null || !m.server.isSameThread() || !AvatarData.name(name) || !m.motion.enabled) return;
        var state=m.motion.players.computeIfAbsent(player.getUUID(),id->new State());
        m.motion.identify(player,state,m.now());
        state.cue=name.equals("stop")?null:new Cue("+"+name,m.now());
    }
    static void command(ParseResults<CommandSourceStack> parse) {
        var m=Photos.current;
        if (m==null || !m.motion.enabled || parse.getReader().canRead() || parse.getContext().getCommand()==null) return;
        var nodes=parse.getContext().getNodes();
        if (nodes.size()<4 || !nodes.get(0).getNode().getName().equals("ysm")) return;
        var src=parse.getContext().getSource();
        String input=parse.getReader().getString();
        if (!src.getServer().isSameThread() || !src.hasPermission(2)) return;
        boolean play=nodes.get(1).getNode().getName().equals("play");
        boolean model=nodes.get(1).getNode().getName().equals("model");
        if (!play && !model) return;
        try {
            var targets=EntityArgument.players().parse(new StringReader(nodes.get(play?2:3).getRange().get(input))).findPlayers(src);
            for (var p:targets) {
                if (play) {
                    String actionName=nodes.get(3).getRange().get(input);
                    if (!actionName.isEmpty() && StringReader.isQuotedStringStart(actionName.charAt(0)))
                        actionName=new StringReader(actionName).readQuotedString();
                    action(p,actionName);
                }
                else {
                    State s=m.motion.players.get(p.getUUID());
                    if (s!=null) s.checked=-100;
                }
            }
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException ignored) {}
    }
    // Reconstruct locomotion from authoritative game state even if the photographer never saw this player.
    void record(ServerPlayer player,long now,CompoundTag row) {
        if (!enabled || row.getBoolean("Absent") || row.contains("FluidView") || row.contains("GateView") ||
                row.contains("Mob") || row.contains("MissingSkin") || row.contains(PhotoFold.KEY) || !row.hasUUID("Skin")
                || !player.getUUID().equals(row.getUUID("Skin"))) return;
        var s=players.computeIfAbsent(player.getUUID(),id->new State());
        identify(player,s,now);
        if (s.source==null && s.job==null) return;
        boolean continuous=now>=s.last && now-s.last<=4;
        double travel=continuous?Math.hypot(player.getX()-s.x,player.getZ()-s.z):0;
        boolean walking=(travel>.015 && travel<3) || row.getFloat("Pace")>.08;
        String move;
        if (row.getInt("Death")>0 || player.isDeadOrDying()) move="death";
        else if (player.isSleeping()) move="sleep";
        else if (player.isAutoSpinAttack()) move="riptide";
        else if (row.getBoolean("Riding")) {
            var vehicle=player.getVehicle();
            String type=vehicle==null?"":net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(vehicle.getType()).getPath();
            move=type.contains("boat") || type.contains("raft")?"boat":type.equals("pig")?"ride_pig":"ride";
        } else if (row.getBoolean("Flying")) move="elytra_fly";
        else if (player.getAbilities().flying) move="fly";
        else if (row.getBoolean("Swim")) move="swim";
        else if (player.isInWater() && !row.getBoolean("Ground")) move="swim_stand";
        else if (player.onClimbable()) {
            double dy=continuous?player.getY()-s.y:0;
            move=dy>.01?"ladder_up":dy<-.01?"ladder_down":"ladder_stillness";
        } else if (row.getBoolean("Crouch")) move=walking?"sneaking":"sneak";
        else if (!row.getBoolean("Ground")) move=continuous && player.getY()<s.y-.01?"fall":"jump";
        else move=walking?(row.getBoolean("Sprint") || travel>.52?"run":"walk"):"idle";
        if (!move.equals(s.motion) || !continuous) {
            s.prev=continuous?s.motion:""; s.prior=s.start; s.start=now; s.motion=move;
        }
        s.x=player.getX();s.y=player.getY();s.z=player.getZ();s.last=now;
        row.putString("Move",s.motion);
        if (player.hurtTime>0 && s.source!=null && s.source.clips().containsKey("attacked")) {
            row.putString("ArmAction","attacked");
            row.putInt("ArmAge",Math.max(0,player.hurtDuration-player.hurtTime));
        } else if (row.getBoolean("Swing")) row.putString("ArmAction",row.getBoolean("OffSwing")?"swing_offhand":"swing_hand");
        else if (row.getBoolean("Using")) {
            row.putString("ArmAction",row.getBoolean("OffUse")?"use_offhand":"use_mainhand");
            row.putInt("ArmAge",player.getTicksUsingItem());
        }
        row.putInt("StepAge",(int)(now-s.start));
        if (now-s.start<4 && !s.prev.isEmpty()) {
            row.putString("FromMove",s.prev);
            row.putInt("FromAge",(int)(now-s.prior));
        }
        if (s.cue!=null) {
            long age=now-s.cue.tick;
            if (age>=0 && (s.source==null || age<s.source.duration().getOrDefault(s.cue.name,0))) {
                row.putString(AvatarData.ACTION,s.cue.name);
                row.putInt(AvatarData.AGE,(int)age);
            } else s.cue=null;
        }
        if (s.source!=null) resolve(row,s.source);
        else {
            row.putString(AvatarData.RIG,s.job.token);
            s.job.waiting.add(new Waiting(null,row));
        }
    }
    // Copy only assets referenced by this particular frame. Clipping a reel never ships unused emotes.
    static void attach(Photo film,CompoundTag row,CompoundTag original) {
        if (original==null && Photos.current!=null) {
            var job=Photos.current.motion.loading.get(row.getString(AvatarData.RIG));
            if (job!=null) { job.waiting.add(new Waiting(film,row)); return; }
        }
        film.avatarBytes=attach(film.data,film.avatarBytes,row,original);
    }
    private static int attach(CompoundTag data,int used,CompoundTag row,CompoundTag original) {
        String id=row.getString(AvatarData.RIG);
        if (id.isEmpty()) return used;
        var motion=Photos.current==null?null:Photos.current.motion;
        AvatarData.Source source=null;
        if (original==null && motion!=null) {
            source=motion.known.get(id);
            // A busy server can evict a still-equipped model from the history cache.
            if (source==null && row.hasUUID("Skin")) {
                var player=motion.players.get(row.getUUID("Skin"));
                if (player!=null && player.source!=null && id.equals(player.source.id())) source=player.source;
            }
            if (source==null) original=motion.restored;
        }
        var library=data.getCompound(AvatarData.KEY);
        var group=library.getCompound(id);
        if (group.isEmpty()) {
            byte[] mesh=original!=null?original.getCompound(id).getByteArray("Mesh"):source==null?null:source.rig();
            if (mesh==null || mesh.length==0 || used+mesh.length>AvatarData.TOTAL || library.size()>=24) return used;
            used+=mesh.length;
            group.putByteArray("Mesh",mesh);
            group.put("Clips",new CompoundTag());
            library.put(id,group);
            data.put(AvatarData.KEY,library);
        }
        var clips=group.getCompound("Clips");
        for (String key:List.of("Move","FromMove",AvatarData.ACTION,"ArmAction")) {
            String action=row.getString(key);
            if (action.isEmpty() || clips.contains(action) || clips.size()>=128) continue;
            byte[] bytes=original!=null?original.getCompound(id).getCompound("Clips").getByteArray(action):
                    source==null?null:source.clips().get(action);
            if (bytes!=null && bytes.length>0 && used+bytes.length<=AvatarData.TOTAL) {
                clips.putByteArray(action,bytes);
                used+=bytes.length;
            }
        }
        return used;
    }

    // Server players can have a nonzero but frozen walk counter. Integrate ground travel
    // once in film order so a seek, a pause and two viewers all get the same leg phase.
    // The original rows are shared with the album writer and must stay immutable.
    static final class Gait {
        private final Map<UUID,CompoundTag> last=new HashMap<>();
        private final Map<CompoundTag,Double> phase=new IdentityHashMap<>();
        private int through=Integer.MIN_VALUE;

        void changed(int tick) {
            if (tick>through) return;
            through=Integer.MIN_VALUE;
            last.clear();
            phase.clear();
        }
        private static boolean walking(CompoundTag row) {
            return row.getBoolean("Ground") && !row.getBoolean("Riding") && !row.getBoolean("Swim") &&
                    !row.getBoolean("Flying") && !row.getBoolean("Absent") && !row.contains("GateView") &&
                    !row.contains("FluidView") && !row.getBoolean("FilmTrack") && !row.contains(AvatarData.RIG);
        }
        void project(Photo f,CompoundTag source,CompoundTag out) {
            if (source.getBoolean("PastAnimal") || !walking(source)) return;
            int tick=source.getInt("T");
            if (tick>through) {
                for (var rows:f.frames.subMap(through,false,tick,true).values()) for (var row:rows) {
                    var prev=last.put(row.getUUID("Key"),row);
                    if (prev==null || !walking(row) || !walking(prev) || !connects(f,prev,row)) continue;
                    int dt=row.getInt("T")-prev.getInt("T");
                    double travel=Math.hypot(row.getDouble("X")-prev.getDouble("X"),row.getDouble("Z")-prev.getDouble("Z"));
                    double expected=Math.min(dt,4*travel);
                    double advance=row.getFloat("Stride")-prev.getFloat("Stride");
                    // Prefer the recorded cycle unless the feet stalled or jumped while moving.
                    if (expected>0 && (advance<expected*.5 || advance>expected*1.5)) advance=expected;
                    else if (expected==0) advance=Math.max(0,Math.min(advance,dt));
                    phase.put(row,phase.getOrDefault(prev,(double)prev.getFloat("Stride"))+advance);
                }
                through=tick;
            }
            out.putFloat("Stride",phase.getOrDefault(source,(double)source.getFloat("Stride")).floatValue());
            out.putBoolean("GroundGait",true);
        }
    }

    // Send a single previous pose for timing jitter and the next few poses for sub-tick drawing.
    // The same path serves vanilla players, old negatives, shapeshifts and foreign meshes.
    private static final List<String> CHANNELS=List.of("T","Y","Yaw","Body","Pitch","Stride","Pace","SwingProgress","OffSwing",
            "StepAge","Move","FromMove","FromAge",AvatarData.ACTION,AvatarData.AGE,"ArmAction","ArmAge",
            "ViewTick","GateYaw","Tilt","Locked","Progress","Death","UseLeft","Eye",PhotoFold.KEY,
            PhotoGesture.MOUTH,PhotoGesture.HAND,PhotoAlchemy.AURA);
    static CompoundTag step(Photo f,CompoundTag row) {
        var out=new CompoundTag();
        for (String key:CHANNELS) if (row.contains(key)) out.put(key,row.get(key).copy());
        if (row.getBoolean("PastAnimal")) out.putByte("Fur",(byte)animalState(row));
        f.gait.project(f,row,out);
        out.putDouble("X",row.getDouble("X")+f.dx);
        out.putDouble("Z",row.getDouble("Z")+f.dz);
        return out;
    }
    static int animalState(CompoundTag row) {
        return (row.getInt("Color")&15) | (row.getBoolean("Sheared")?16:0) | (row.getBoolean("Baby")?32:0);
    }
    static boolean connects(Photo f,CompoundTag a,CompoundTag b) {
        int dt=b.getInt("T")-a.getInt("T");
        if (dt<=0 || dt>(a.getBoolean("FilmTrack") || a.getBoolean("PastAnimal")?4:3) || a.getBoolean("Absent") || b.getBoolean("Absent")
                || b.getBoolean("CutHere") || a.getBoolean("Riding")!=b.getBoolean("Riding")
                || a.getInt("Take")!=b.getInt("Take") || a.getInt("GateView")!=b.getInt("GateView")
                || a.getInt("FluidView")!=b.getInt("FluidView") || !a.getString("Mob").equals(b.getString("Mob"))
                || a.getBoolean("MissingSkin")!=b.getBoolean("MissingSkin")
                || !a.getString(AvatarData.RIG).equals(b.getString(AvatarData.RIG))
                || !Objects.equals(a.get("Skin"),b.get("Skin")) || !a.getString("Shape").equals(b.getString("Shape"))
                || !PhotoReel.intact(f.data,a.getInt("T"),b.getInt("T"))) return false;
        double max=a.getBoolean("FilmTrack")?4:a.getBoolean("Ground") && b.getBoolean("Ground")?dt:3;
        return dist(a,b)<=max*max;
    }
    private static CompoundTag actor(List<CompoundTag> rows,UUID key) {
        for (int i=rows.size()-1;i>=0;i--) if (key.equals(rows.get(i).getUUID("Key"))) return rows.get(i);
        return null;
    }
    static void window(Photo f,CompoundTag source,CompoundTag pose) {
        f.gait.project(f,source,pose);
        window(f,pose,f.time);
    }
    private static void window(Photo f,CompoundTag pose,int moment) {
        int t=pose.getInt("T");
        var key=pose.getUUID("Key");
        pose.remove("Behind");
        var reverse=new ListTag();
        var last=pose;
        for (var rows:f.frames.subMap(t-(f.speed<0?10:4),true,t,false).descendingMap().values()) {
            var earlier=actor(rows,key);
            if (earlier==null) continue;
            if (!connects(f,earlier,last)) break;
            if (last==pose) pose.put("Behind",step(f,earlier));
            else reverse.add(step(f,earlier));
            if (f.speed>=0) break;
            last=earlier;
        }
        if (!reverse.isEmpty()) pose.put("Reverse",reverse);
        var next=new ListTag();
        int end=Math.min(f.end,moment+8);
        var previous=pose;
        for (var rows:f.frames.subMap(t,false,Math.max(t,end),true).values()) {
            var r=actor(rows,key);
            if (r==null) continue;
            if (!connects(f,previous,r)) break;
            next.add(step(f,r));
            previous=r;
        }
        pose.put("Ahead",next);
        pose.putInt("Moment",moment);
        pose.putBoolean("Moving",f.playing);
    }
    // A cut can land between the two-tick samples. Bake both edges without moving the source playhead.
    static void edge(Photo f,int t,Photo dest,int at,CompoundTag library) {
        int first=PhotoReel.contiguousFrom(f,t);
        if (first>=t) return;
        var seen=new HashSet<UUID>();
        for (var rows:f.frames.subMap(first,true,t,true).descendingMap().values()) {
            for (int i=rows.size()-1;i>=0;i--) {
                var row=rows.get(i);
                if (!seen.add(row.getUUID("Key")) || row.getInt("T")==t || row.getBoolean("Absent")) continue;
                var pose=row.copy();
                f.gait.project(f,row,pose);
                window(f,pose,t);
                var ahead=pose.getList("Ahead",10);
                if (ahead.isEmpty()) continue;
                var next=ahead.getCompound(0);
                int delta=t-row.getInt("T");
                float alpha=(float)delta/(next.getInt("T")-row.getInt("T"));
                for (String k:List.of("X","Y","Z")) {
                    int offset=k.equals("X")?f.dx:k.equals("Z")?f.dz:0;
                    pose.putDouble(k,net.minecraft.util.Mth.lerp((double)alpha,row.getDouble(k),next.getDouble(k)-offset));
                }
                for (String k:List.of("Yaw","Body","Pitch","GateYaw","Tilt","Locked"))
                    if (row.contains(k)) pose.putFloat(k,net.minecraft.util.Mth.rotLerp(alpha,row.getFloat(k),next.getFloat(k)));
                for (String k:List.of("Pace","Stride","Progress","Eye"))
                    if (row.contains(k) && next.contains(k)) pose.putFloat(k,net.minecraft.util.Mth.lerp(alpha,row.getFloat(k),next.getFloat(k)));
                for (String k:List.of("ViewTick","Death","UseLeft"))
                    if (row.contains(k) && next.contains(k))
                        pose.putInt(k,Math.round(net.minecraft.util.Mth.lerp(alpha,row.getFloat(k),next.getFloat(k))));
                if (pose.contains("Reach")) pose.putInt("Reach",row.getInt("Reach")+delta);
                PhotoGesture.edge(pose,delta);
                PhotoAlchemy.put(pose,PhotoAlchemy.advance(row.getLong(PhotoAlchemy.AURA),delta));
                pose.putFloat("SwingProgress",PhotoPlayhead.swing(row.getFloat("SwingProgress"),next.getFloat("SwingProgress"),alpha));
                for (String k:List.of("StepAge","FromAge","ArmAge",AvatarData.AGE)) if (row.contains(k)) pose.putInt(k,row.getInt(k)+delta);
                pose.remove("GroundGait");
                pose.remove("Ahead");pose.remove("Behind");pose.remove("Reverse");pose.remove("Moving");pose.remove("Moment");
                dest.append(true,at,pose,0,library);
            }
        }
    }
    private static double dist(CompoundTag a,CompoundTag b) {
        double x=a.getDouble("X")-b.getDouble("X"),y=a.getDouble("Y")-b.getDouble("Y"),z=a.getDouble("Z")-b.getDouble("Z");
        return x*x+y*y+z*z;
    }
}

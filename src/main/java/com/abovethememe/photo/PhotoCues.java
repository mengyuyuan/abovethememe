package com.abovethememe.photo;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;

/** Short lived, visual-only events on the same clock as the pose and block tracks. */
public final class PhotoCues {
    static final String KEY="Cues";
    static final int AFTERGLOW=60;
    private static final int LOOKBACK=40;
    private static boolean simple(ParticleType<?> type) {
        return type instanceof SimpleParticleType || type==ParticleTypes.DUST || type==ParticleTypes.DUST_COLOR_TRANSITION;
    }
    static boolean known(String type) {
        if (type.equals("entity_effect")) return true;
        if (type.length()>128) return false;
        var id=ResourceLocation.tryParse(type.indexOf(':')<0?"minecraft:"+type:type);
        return id!=null && BuiltInRegistries.PARTICLE_TYPE.containsKey(id)
                && (FilmObjects.foreign(id) || simple(BuiltInRegistries.PARTICLE_TYPE.get(id)));
    }
    private static int rgb(org.joml.Vector3f color) {
        return 0xff000000 | channel(color.x)<<16 | channel(color.y)<<8 | channel(color.z);
    }
    private static int channel(float value) {
        return Math.round(net.minecraft.util.Mth.clamp(value,0,1)*255);
    }
    static int duration(String kind) {
        return switch (kind) {
            case "Graze" -> 40;
            case "Extend","Retract" -> PhotoPistons.SPAN;
            case "Birth","Shear","Dye","Fleece","Strike","Respawn","Dimension","Descend" -> 1;
            case "Bite","Spit","Join","Unjoin","Touch","Recoil","RestoreFace" -> 1;
            case "Lift","Graft","Arc" -> PhotoBlade.SPAN;
            case "Swing" -> 6;
            case "Hurt" -> 10;
            case "Death","Love","Dust","Splash","Lingering" -> 20;
            case "Burst" -> AFTERGLOW;
            case "Fall","Settle","Prime" -> 1;
            case "Impact" -> 8;
            case "DayunCrash","DayunBump","DayunSlam" -> 12;
            case "DayunApproach","DayunWarning","DayunCharge","DayunTransform","DayunChase",
                 "DayunLift","DayunFold","DayunCoast" -> 1;
            case "Bolt" -> 3;
            case "MountBoat","LeaveBoat","MountCart","LeaveCart","MountHorse","LeaveHorse" -> 1;
            case "Work","Draw","Sound","Launch","Drop","Experience","Land","Merge","Pickup","Open","Take","Store" -> 1;
            default -> 0;
        };
    }
    static FrameHistory recording(Level level) {
        Photos m=Photos.current;
        return m!=null && level instanceof ServerLevel sl && m.server==sl.getServer() &&
                sl.getServer().isSameThread() && sl.dimension()!=Photos.STUDIO?m.history(sl):null;
    }
    static CompoundTag at(String kind,Vec3 pos) {
        var row=new CompoundTag();
        row.putString("Cue",kind);
        row.putDouble("X",pos.x); row.putDouble("Y",pos.y); row.putDouble("Z",pos.z);
        return row;
    }
    public static boolean watching(Entity actor) {
        return recording(actor.level())!=null && actor.level().getEntity(actor.getId())==actor;
    }
    public static void signal(Entity entity,byte signal) {
        if (!(entity instanceof Mob)) return;
        if (signal==10 && entity instanceof Sheep) action(entity,"Graze");
        else if (signal==18 && entity instanceof Animal) action(entity,"Love");
        else if (signal==3) action(entity,"Death");
    }
    public static void damage(Entity victim,net.minecraft.world.damagesource.DamageSource damage) {
        if (victim.isInvisible() || recording(victim.level())==null) return;
        action(victim,"Hurt");
        // A projectile impact must not place its distant owner on the scene.
        if (damage.getDirectEntity() instanceof Mob source && source!=victim && source.level()==victim.level())
            action(source,"Strike");
    }
    public static void action(Entity entity,String kind) {
        if (!(entity instanceof Mob) && !(entity instanceof net.minecraft.server.level.ServerPlayer && "Hurt".equals(kind))
                || entity.isInvisible()) return;
        var history=recording(entity.level());
        if (history==null) return;
        var row=at(kind,entity.position().add(0,entity.getBbHeight()*.8,0));
        row.putUUID("Actor",entity.getUUID());
        if ("Hurt".equals(kind) || "Death".equals(kind) || "Strike".equals(kind) || "Swing".equals(kind)) {
            history.changedLooks.add(entity.getUUID());
            if (entity instanceof Mob mob && !"Swing".equals(kind) &&
                    BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getNamespace().equals("minecraft"))
                row.put("Combatant",AnimalHistory.description(mob));
        }
        history.cue(entity.level().getGameTime(),row);
    }
    static void ride(Entity actor,java.util.UUID vehicle,String kind) {
        var history=recording(actor.level());
        if (history==null) return;
        var row=at(kind,actor.position());
        row.putUUID("Actor",actor.getUUID());
        row.putUUID("Object",vehicle);
        history.cue(actor.level().getGameTime(),row);
    }
    static void burst(Level level,Explosion event,Vec3 pos,float radius) {
        var history=recording(level);
        if (history==null) return;
        var row=at("Burst",pos);
        row.putFloat("Radius",extent(radius));
        if (event.getDirectSourceEntity() instanceof net.minecraft.world.entity.item.PrimedTnt source)
            row.putUUID("Object",source.getUUID());
        history.cue(level.getGameTime(),row);
    }
    private static float extent(float radius) {
        return Float.isFinite(radius) && radius>0?Math.min(radius,64):4;
    }
    public static void landed(net.minecraft.world.entity.item.FallingBlockEntity entity,BlockPos pos) {
        var history=recording(entity.level());
        if (history==null || !PropHistory.movingBlock(entity) || entity.isInvisible()) return;
        var at=Vec3.atBottomCenterOf(pos);
        history.props.settle(entity,at);
        object(entity,"Settle",at);
    }
    static void lightning(LightningBolt bolt) {
        var history=recording(bolt.level());
        if (history==null || bolt.isInvisible()) return;
        var row=at("Bolt",bolt.position());
        row.putLong("Fork",bolt.seed);
        history.cue(bolt.level().getGameTime(),row);
    }
    public static void splash(net.minecraft.world.entity.projectile.ThrownPotion potion,Vec3 hit) {
        if (potion.level().isClientSide) return;
        object(potion,potion.getItem().is(net.minecraft.world.item.Items.LINGERING_POTION)?"Lingering":"Splash",hit);
    }
    static boolean splash(String kind) {
        return "Splash".equals(kind) || "Lingering".equals(kind);
    }
    static void object(Entity e,String kind,Vec3 pos) {
        if (e.getType()==EntityType.POTION && "Impact".equals(kind)) return;
        var history=recording(e.level());
        if (history==null || e.isInvisible()) return;
        var row=at(kind,pos);
        row.putUUID("Object",e.getUUID());
        if (e instanceof net.minecraft.world.entity.projectile.Projectile projectile) {
            if (splash(kind)) row.putInt("Tint",PhotoAlchemy.color(e));
            if ("Impact".equals(kind) || splash(kind)) history.props.impact(projectile,pos);
            if (projectile.getOwner()!=null) row.putUUID("Source",projectile.getOwner().getUUID());
        }
        history.cue(e.level().getGameTime(),row);
    }
    public static void pickup(LivingEntity actor,Entity e,int count) {
        if (count<=0 || !PropHistory.eligible(e)) return;
        var history=recording(e.level());
        if (history==null || e.isInvisible()) return;
        var row=at("Pickup",e.position());
        row.putUUID("Object",e.getUUID());
        row.putUUID("Collector",actor.getUUID());
        row.putInt("N",count);
        history.cue(e.level().getGameTime(),row);
    }
    public static void merge(Entity dest,Entity source) {
        var history=recording(dest.level());
        if (history==null || dest.isInvisible() || source.isInvisible()) return;
        var row=at("Merge",dest.position());
        row.putUUID("Object",source.getUUID());
        row.putUUID("Into",dest.getUUID());
        history.cue(dest.level().getGameTime(),row);
    }
    public static void dust(ServerLevel level,net.minecraft.core.particles.ParticleOptions options,
                            double x,double y,double z,int count,double dx,double dy,double dz,double speed) {
        dust(level,options,x,y,z,count,dx,dy,dz,speed,speed,speed);
    }
    public static void dust(ServerLevel level,net.minecraft.core.particles.ParticleOptions options,
                            double x,double y,double z,int count,double dx,double dy,double dz,
                            double speed,double speedY,double speedZ) {
        var history=recording(level);
        if (history==null || count<0 || options==null) return;
        var key=BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType());
        if (key==null || key.toString().length()>128 || !FilmObjects.foreign(key) &&
                (!key.getNamespace().equals("minecraft") || !simple(options.getType()))) return;
        var row=at("Dust",new Vec3(x,y,z));
        if (options instanceof DustParticleOptions dust) {
            row.putInt("Tint",rgb(dust.getColor()));
            row.putFloat("Size",dust.getScale());
        } else if (options instanceof DustColorTransitionOptions fade) {
            row.putInt("Tint",rgb(fade.getFromColor()));
            row.putInt("Until",rgb(fade.getToColor()));
            row.putFloat("Size",fade.getScale());
        }
        row.putString("Type",FilmObjects.foreign(key)?key.toString():key.getPath());
        row.putInt("Count",count);
        row.putFloat("DX",(float)dx); row.putFloat("DY",(float)dy); row.putFloat("DZ",(float)dz);
        row.putFloat("Speed",(float)speed);
        if (speed!=speedY) row.putFloat("SpeedY",(float)speedY);
        if (speed!=speedZ) row.putFloat("SpeedZ",(float)speedZ);
        history.cue(level.getGameTime(),row);
    }

    // Only short world effects. Private streams and music channels are never sampled.
    static boolean soundAllowed(ResourceLocation id,SoundSource source) {
        if (source==SoundSource.HOSTILE && id!=null && "abovethememe".equals(id.getNamespace())
                && "dayun_tires".equals(id.getPath())) return true;
        if (source==null || id==null || id.toString().length()>160) return false;
        var path=id.getPath();
        if (path.equals("block.chest.open") || path.equals("block.chest.close")) return false;
        if (path.contains("music") || path.contains("note_block") || path.contains("jukebox")
                || path.contains("goat_horn") || path.contains("instrument")) return false;
        if (FilmObjects.foreign(id)) {
            if (path.contains("voice") || path.contains("stream") || path.contains("record") ||
                    path.contains("radio") || path.contains("ambient") || path.contains("loop")) return false;
            return switch (source) {
                case BLOCKS,HOSTILE,NEUTRAL,PLAYERS,WEATHER -> true;
                default -> false;
            };
        }
        if (!id.getNamespace().equals("minecraft")) return false;
        return switch (source) {
            case BLOCKS,HOSTILE,NEUTRAL,PLAYERS,WEATHER -> path.startsWith("entity.")
                    || path.startsWith("block.") || path.startsWith("item.") || path.startsWith("weather.");
            default -> false;
        };
    }
    static void sound(Level level,Vec3 pos,SoundEvent event,SoundSource source,float volume,float pitch) {
        var history=recording(level);
        if (history==null || !Float.isFinite(volume) || volume<=0 || !Float.isFinite(pitch) || pitch<=0) return;
        var id=BuiltInRegistries.SOUND_EVENT.getKey(event);
        if (!soundAllowed(id,source)) return;
        var row=at("Sound",pos);
        row.putString("Sound",id.toString()); row.putString("Bus",source.name());
        row.putFloat("Volume",volume); row.putFloat("Pitch",pitch);
        history.cue(level.getGameTime(),row);
    }

    static void append(Photo f,int time,CompoundTag source,int take) {
        var row=source.copy();
        row.remove("Combatant"); // Only needed to recover an actor from the rolling history.
        row.putInt("T",time);
        row.putInt("Take",take);
        f.list(KEY).add(row);
        f.cues.computeIfAbsent(time,t->new ArrayList<>()).add(row);
        mark(f,time,row);
        f.dirty=true;
    }
    static void mark(Photo f,int time,CompoundTag row) {
        if ("Burst".equals(row.getString("Cue")))
            f.bursts.computeIfAbsent(time,t->new ArrayList<>()).add(row);
        if (PhotoInk.is(row)) { f.ink.index(f,time,row); return; }
        if (PhotoBlade.mark(f,time,row)) return;
        if (row.getInt("Age")!=0) return;
        String label=title(row);
        if (row.getString("Cue").startsWith("Dayun") && !label.isEmpty()) {
            f.markers.merge(time,label,(first,action)->first.equals("大运撞击") || first.equals("滑行碰撞")
                    || first.equals("重拳落地")?first:action);
            return;
        }
        if (splash(row.getString("Cue"))) {
            f.markers.merge(time,label,(first,action)->first.equals("死亡") || first.equals("爆炸")?first:action);
            return;
        }
        if ("Death".equals(row.getString("Cue")) || "Burst".equals(row.getString("Cue"))) {
            f.markers.put(time,label);
            return;
        }
        if (!label.isEmpty()) f.markers.merge(time,label,(first,action)->switch (first) {
            case "挥动","受伤" -> "Strike".equals(row.getString("Cue"))?action:first;
            case "开始降水","放晴","雷暴","雷暴消退","天色变化" -> action;
            case "求偶","经验球","掉落","吃草" -> switch (row.getString("Cue")) {
                case "Birth","Shear","Dye","Fleece" -> action;
                default -> first;
            };
            default -> first;
        });
    }
    static String title(CompoundTag row) {
        return switch (row.getString("Cue")) {
            case "Open" -> "开箱";
            case "Take" -> "从箱中取出";
            case "Store" -> "放入箱中";
            case "Graze" -> "吃草";
            case "Extend" -> "活塞推出";
            case "Retract" -> "活塞收回";
            case "Work" -> "村民工作";
            case "Draw" -> "开始蓄力";
            case "Bite" -> "含住鸡蛋";
            case "Spit" -> "取出鸡蛋";
            case "Join" -> "接指";
            case "Unjoin" -> "取下手指";
            case "Touch" -> "触碰";
            case "Recoil" -> "指尖弹回";
            case "RestoreFace" -> "外形恢复";
            case "Hurt" -> "受伤";
            case "Strike" -> "击中";
            case "Death" -> "死亡";
            case "Respawn" -> "重生";
            case "Dimension" -> "进入"+PhotoAtlas.label(row.getString("World"));
            case "Descend" -> "深入地下 · Y "+(int)Math.floor(row.getDouble("Y"));
            case "Love" -> "求偶";
            case "Birth" -> "幼崽出生";
            case "Shear" -> "剪毛";
            case "Dye" -> "羊毛染色";
            case "Fleece" -> "羊毛长回";
            case "Burst" -> "爆炸";
            case "Prime" -> "TNT 点燃";
            case "Fall" -> "方块坠落";
            case "Settle" -> "方块落定";
            case "Bolt" -> "闪电";
            case "Impact" -> "命中";
            case "Splash" -> "喷溅药水破碎";
            case "Lingering" -> "滞留药水破碎";
            case "Launch" -> "发射";
            case "Drop" -> "掉落";
            case "Experience" -> "经验球";
            case "Land" -> "落地";
            case "MountBoat" -> "上船";
            case "LeaveBoat" -> "下船";
            case "MountCart" -> "坐上矿车";
            case "LeaveCart" -> "离开矿车";
            case "MountHorse" -> "上马";
            case "LeaveHorse" -> "下马";
            case "Merge" -> "合并";
            case "Pickup" -> "拾取";
            case "Swing" -> "挥动";
            case "DayunApproach" -> "大运贴面接近";
            case "DayunWarning" -> "大运现身";
            case "DayunCharge" -> "大运冲刺";
            case "DayunCrash" -> "大运撞击";
            case "DayunTransform" -> "急刹变形";
            case "DayunChase" -> "汽车人追逐";
            case "DayunLift" -> "举拳";
            case "DayunSlam" -> "重拳落地";
            case "DayunFold" -> "折回二维";
            case "DayunCoast" -> "惯性滑行";
            case "DayunBump" -> "滑行碰撞";
            default -> "";
        };
    }
    static Integer nearby(Photo f,boolean next) {
        return nearby(f,next,false);
    }
    private static Integer adjacent(Photo f,int from,boolean next,boolean blade) {
        Integer at=next?f.markers.higherKey(from):f.markers.lowerKey(from);
        if (!blade) return at;
        Integer other=next?f.bladeMarks.higherKey(from):f.bladeMarks.lowerKey(from);
        if (at==null) return other;
        if (other==null) return at;
        return next?Math.min(at,other):Math.max(at,other);
    }
    static Integer nearby(Photo f,boolean next,boolean blade) {
        Integer at=adjacent(f,f.time,next,blade);
        while (at!=null) {
            Integer previous=at;
            for (var raw:f.data.getList("Cuts",10)) {
                var gap=(CompoundTag)raw;
                if (at>=gap.getInt("In") && at<=gap.getInt("Out")) {
                    at=adjacent(f,gap.getInt(next?"Out":"In"),next,blade);
                    break;
                }
            }
            if (Objects.equals(previous,at)) break;
        }
        return at!=null && at>=-f.before() && at<=f.end?at:null;
    }
    static void marker(Photo f,CompoundTag tag) {
        marker(f,tag,false);
    }
    private static String label(Photo f,int time,boolean blade) {
        return blade?f.bladeMarks.getOrDefault(time,f.markers.get(time)):f.markers.get(time);
    }
    static void marker(Photo f,CompoundTag tag,boolean blade) {
        if (f.markers.isEmpty() && (!blade || f.bladeMarks.isEmpty())) return;
        for (boolean next:new boolean[]{false,true}) {
            Integer t=nearby(f,next,blade);
            if (t==null) continue;
            String key=next?"NextCue":"PrevCue";
            tag.putInt(key,t);
            tag.putString(key+"Name",label(f,t,blade));
        }
        var name=label(f,f.time,blade);
        if (name!=null && !PhotoReel.gap(f,f.time)) tag.putString("AtCue",name);
    }
    static void cut(Photo from,Photo to,int start,int end) {
        from.ink.cut(from,to,start,end);
        for (var rows:from.cues.subMap(start-AFTERGLOW,true,end,true).values()) for (var row:rows) {
            if (PhotoInk.is(row)) continue;
            int tick=row.getInt("T");
            if (tick<start && !PhotoReel.intact(from.data,tick,start)) continue;
            int age=row.getInt("Age")+Math.max(0,start-tick);
            if (age<0 || age>=duration(row.getString("Cue"))) continue;
            if (PhotoPistons.stroke(row.getString("Cue")) && PhotoPistons.stop(from,row)<=start) continue;
            var copy=row.copy();
            if (age!=0) copy.putInt("Age",age);
            append(to,Math.max(0,tick-start),copy,row.getInt("Take"));
        }
    }

    // One scan of a short interval, independent of the length of the recording.
    static void animate(Photo f,ListTag poses) {
        if (f.cues.isEmpty() || poses.isEmpty()) return;
        var actors=new HashMap<UUID,CompoundTag>();
        for (var raw:poses) {
            var p=(CompoundTag)raw;
            actors.put(p.getUUID(p.hasUUID("CueActor")?"CueActor":"Key"),p);
        }
        if (actors.isEmpty()) return;
        for (var rows:f.cues.subMap(f.time-LOOKBACK,true,f.time,true).values()) for (var row:rows) {
            if (!row.hasUUID("Actor")) continue;
            var p=actors.get(row.getUUID("Actor"));
            if (p==null || p.getInt(p.contains("CueTake")?"CueTake":"Take")!=row.getInt("Take")) continue;
            int tick=row.getInt("T"),age=row.getInt("Age");
            String kind=row.getString("Cue");
            if (age<0 || age>=duration(kind) || f.time-tick>=duration(kind)-age ||
                    !PhotoReel.intact(f.data,tick,f.time)) continue;
            if ("Hurt".equals(kind) || p.getBoolean("PastAnimal") &&
                    ("Graze".equals(kind) || "Death".equals(kind) || "Swing".equals(kind)))
                p.putInt(kind+"At",tick-age);
        }
    }

    static boolean crossed(CompoundTag last,CompoundTag next,int at) {
        if (!last.hasUUID("Id") || !next.hasUUID("Id") || !last.getUUID("Id").equals(next.getUUID("Id"))
                || !last.getBoolean("Playing") || last.getBoolean("Inside")!=next.getBoolean("Inside")
                || last.getBoolean("Lost") || next.getBoolean("Lost") || last.getBoolean("Gap") || next.getBoolean("Gap")
                || next.getInt("Speed")<0 || next.getInt("Seek")!=last.getInt("Seek")) return false;
        int before=last.getInt("Time"),after=next.getInt("Time");
        return at>before && at<=after && after-before<=8;
    }
    // A deliberate stop on the trigger itself may audition that one event. Never replay the skipped interval.
    static boolean audible(CompoundTag last,CompoundTag next,int at,boolean accent) {
        if (crossed(last,next,at)) return true;
        return accent && !next.getBoolean("Playing") && at==next.getInt("Time") && at!=last.getInt("Time")
                && next.getInt("Seek")!=last.getInt("Seek") && last.hasUUID("Id") && next.hasUUID("Id")
                && last.getUUID("Id").equals(next.getUUID("Id")) && last.getBoolean("Inside")==next.getBoolean("Inside")
                && !last.getBoolean("Lost") && !next.getBoolean("Lost") && !next.getBoolean("Gap");
    }
    static ListTag window(Photo f,Vec3 eye) {
        return window(f,eye,true);
    }
    static ListTag window(Photo f,Vec3 eye,boolean audio) {
        var list=new ListTag();
        if (f.cues.isEmpty() || PhotoReel.gap(f,f.time)) return list;
        int end=f.time+(f.playing && f.speed>0?8:0);
        // Only explosions have a long tail. Keep the regular event scan short even in a noisy crowd.
        if (!f.bursts.isEmpty())
            collect(f,eye,list,f.bursts.subMap(f.time-AFTERGLOW-8,true,end,true),true,audio);
        int behind=f.playing && f.speed<0?8:0;
        collect(f,eye,list,f.cues.subMap(f.time-20-behind,true,end,true),false,audio);
        return list;
    }
    private static void collect(Photo f,Vec3 eye,ListTag list,NavigableMap<Integer,List<CompoundTag>> events,
                                boolean bursts,boolean audio) {
        for (var rows:events.descendingMap().values()) for (var r:rows) {
            String kind=r.getString("Cue");
            if (bursts!=kind.equals("Burst")) continue;
            if (!kind.equals("DayunSlam") && !kind.equals("DayunCrash") && !kind.equals("DayunBump") &&
                    !kind.equals("Dust") && !kind.equals("Burst") && !kind.equals("Impact") &&
                    !kind.equals("Love") && !kind.equals("Bolt") && !kind.equals("Sound") && !splash(kind)) continue;
            int t=r.getInt("T"),age=r.getInt("Age");
            if (kind.equals("Sound") && (!audio || t>f.time)) continue;
            int lifetime=kind.equals("Sound") || kind.equals("Bolt")?8:duration(kind);
            if (age<0 || age>=lifetime || f.time-t>=lifetime-age+(f.playing && f.speed<0?8:0) ||
                    !PhotoReel.intact(f.data,Math.min(t,f.time),Math.max(t,f.time))) continue;
            double x=r.getDouble("X")+f.dx,y=r.getDouble("Y"),z=r.getDouble("Z")+f.dz;
            if (!(eye.distanceToSqr(x,y,z)<=96*96)) continue;
            // A packet carries scalar rendering parameters only, never arbitrary imported NBT.
            var row=new CompoundTag();
            row.putString("Cue",kind);
            row.putInt("T",t);
            if (age!=0) row.putInt("Age",age);
            row.putDouble("X",x); row.putDouble("Y",y); row.putDouble("Z",z);
            if (kind.equals("Sound")) {
                if ((f.playing && f.speed<0) || r.getString("Sound").length()>160 || r.getString("Bus").length()>16) continue;
                row.putString("Sound",r.getString("Sound"));
                row.putString("Bus",r.getString("Bus"));
                row.putFloat("Volume",r.getFloat("Volume")); row.putFloat("Pitch",r.getFloat("Pitch"));
            } else {
                row.putInt("Seed",r.getInt("Seed"));
                if (bursts) row.putFloat("Radius",extent(r.getFloat("Radius")));
                if (splash(kind)) row.putInt("Tint",r.getInt("Tint")&PhotoAlchemy.RGB);
                if (kind.equals("Bolt")) row.putLong("Fork",r.getLong("Fork"));
                if (kind.equals("Dust")) {
                    String type=r.getString("Type");
                    if (!known(type) || type.indexOf(':')>=0 && f.dust.near(t,r.getInt("Take"),r)) continue;
                    if (r.contains("Tint",3)) {
                        row.putInt("Tint",r.getInt("Tint")|0xff000000);
                        if (r.contains("Until",3)) row.putInt("Until",r.getInt("Until")|0xff000000);
                        float size=r.getFloat("Size");
                        row.putFloat("Size",Float.isFinite(size)?net.minecraft.util.Mth.clamp(size,.01f,4):1);
                    }
                    row.putString("Type",r.getString("Type"));
                    row.putInt("Count",r.getInt("Count"));
                    for (String k:List.of("DX","DY","DZ","Speed","SpeedY","SpeedZ"))
                        if (r.contains(k) && Float.isFinite(r.getFloat(k))) row.putFloat(k,r.getFloat(k));
                }
            }
            list.add(row);
        }
    }
}

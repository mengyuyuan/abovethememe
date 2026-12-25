package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Mob;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/** Optional animation libraries are discovered on registered mob types. The paper identifies
 * one actual clip, never a method, an arbitrary class, attack data or a saved boss instance. */
public final class MotionClips {
    private MotionClips() {}
    static final String PREFIX = NativeGoalInheritance.KIND + "|";
    private static final String CUT = "active_skill:" + PREFIX;
    private static final Clips NONE = new Clips(null, null, null, null, null, List.of());

    record Sound(int tick, SoundEvent event) {}
    record Particle(int tick, net.minecraft.core.particles.SimpleParticleType type, boolean terrain) {}
    public record Clip(String name, String label, int length, Object animation, String task,
                       List<StrikeFrames.Hit> hits, List<Sound> sounds, List<Particle> particles) {
        public int first() { return hits.get(0).tick(); }
        public int last() { return hits.get(hits.size()-1).tick(); }
        public boolean thrust() { return name.contains("ROCKET") || name.contains("DASH") || name.contains("LUNGE"); }
        public boolean lift() { return name.contains("UPPERCUT") || name.contains("FLING") || name.contains("LAUNCH"); }
        String spec(Mob mob) {
            return PREFIX + BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()) + ";@" + name + "|" + label;
        }
    }

    private record Clips(Method current, Method set, Method time, java.lang.reflect.Field elapsed,
                         Object idle, List<Clip> attacks) {
        void frame(Mob mob, int tick) throws ReflectiveOperationException {
            if (elapsed == null) time.invoke(mob,tick);
            else elapsed.setInt(mob,tick);
        }
    }

    // Entity-data driven animations use an integer state and elapsed ticks instead of a
    // library animation object. Keep only phases with both a model animation and hit cues.
    private static Clips numeric(Class<?> type) throws ReflectiveOperationException {
        Method current = type.getMethod("getAttackState");
        Method set = type.getMethod("setAttackState", int.class);
        var time = type.getField("attackTicks");
        if (current.getReturnType() != int.class || time.getType() != int.class
                || Modifier.isStatic(time.getModifiers()) || Modifier.isFinal(time.getModifiers())) return NONE;
        var clips = new ArrayList<Clip>();
        for (var entry : new java.util.TreeMap<>(StrikeFrames.states(type)).entrySet()) {
            String field = entry.getKey();
            if (!field.startsWith("#") || !field.contains("_") || field.length() > 90) continue;
            int split = field.indexOf('_');
            int phase = Integer.parseInt(field.substring(1,split));
            String name = "STATE_" + field.substring(1);
            String base = label(field.substring(split + 1));
            var hits = entry.getValue().hits().stream()
                    .sorted(java.util.Comparator.comparingInt(StrikeFrames.Hit::tick)).toList();
            if (hits.isEmpty()) continue;
            var sounds = sounds(type, entry.getValue(), 240);
            int end = Math.min(240,hits.get(hits.size()-1).tick()+12);
            String display = clips.stream().anyMatch(c -> c.label.equals(base)) ? base + " · " + phase : base;
            clips.add(new Clip(name,display,end,phase,"",hits,sounds,particles(type,entry.getValue(),end)));
        }
        return clips.isEmpty() ? NONE : new Clips(current,set,null,time,0,List.copyOf(clips));
    }

    private static final ClassValue<Clips> LIBRARY = new ClassValue<>() {
        @Override protected Clips computeValue(Class<?> type) {
            try {
                Method current;
                try { current = type.getMethod("getAnimation"); }
                catch (NoSuchMethodException noAnimationObject) { return numeric(type); }
                Class<?> animation = current.getReturnType();
                boolean record = animation.getSimpleName().equals("EntityAnimation");
                if (!record && !animation.getSimpleName().equals("Animation")) return numeric(type);
                Method set = type.getMethod("setAnimation", animation);
                Method time = type.getMethod("setAnimationTick", int.class);
                Method duration = animation.getMethod(record ? "duration" : "getDuration");
                Object idle = record ? animation.getField("NONE").get(null) : type.getField("NO_ANIMATION").get(null);
                Class<?>[] goals;
                try {
                    goals = java.util.Arrays.stream(type.getDeclaredClasses())
                            .filter(net.minecraft.world.entity.ai.goal.Goal.class::isAssignableFrom)
                            .filter(NativeGoalInheritance::direct)
                            .sorted(java.util.Comparator.comparing(Class::getName)).toArray(Class<?>[]::new);
                } catch (LinkageError missingOptionalType) {
                    goals = new Class<?>[0];
                }
                if (idle == null) return NONE;
                var clips = new ArrayList<Clip>();
                var fields = type.getFields();
                java.util.Arrays.sort(fields, java.util.Comparator.comparing(java.lang.reflect.Field::getName));
                for (var field : fields) {
                    if (!Modifier.isStatic(field.getModifiers()) || field.getType() != animation
                            || field.getName().length() > 96) continue;
                    StrikeFrames.Track script = StrikeFrames.read(type, field.getName());
                    String task = "";
                    if (script == null) {
                        for (Class<?> goal : goals) {
                            script = StrikeFrames.read(goal,field.getName());
                            if (script != null) {
                                task = goal.getName();
                                break;
                            }
                        }
                    }
                    if (script == null) continue;
                    Object action = field.get(null);
                    if (action == null || action == idle || clips.stream().anyMatch(c -> c.animation == action)) continue;
                    int ticks = ((Number)duration.invoke(action)).intValue();
                    if (ticks < 1 || ticks > 240) continue;
                    var hits = script.hits().stream().filter(hit -> hit.tick() <= ticks)
                            .sorted(java.util.Comparator.comparingInt(StrikeFrames.Hit::tick)).toList();
                    if (hits.isEmpty()) continue;
                    var sounds = sounds(type,script,ticks);
                    String name = field.getName();
                    String base = label(name);
                    String label = base;
                    if (clips.stream().anyMatch(c -> c.label.equals(base))) label = label + " · " + (clips.size()+1);
                    clips.add(new Clip(name,label,ticks,action,task,hits,sounds,particles(type,script,ticks)));
                }
                return clips.isEmpty() ? NONE : new Clips(current,set,time,null,idle,List.copyOf(clips));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                return NONE;
            }
        }
    };

    private static List<Sound> sounds(Class<?> type, StrikeFrames.Track script, int ticks) {
        var sounds = new ArrayList<Sound>();
        for (var cue : script.sounds()) {
            if (cue.tick() <= ticks && resolve(type,cue.owner(),cue.name()) instanceof SoundEvent event) {
                var sound = new Sound(cue.tick(),event);
                if (!sounds.contains(sound)) sounds.add(sound);
            }
        }
        return List.copyOf(sounds);
    }

    private static List<Particle> particles(Class<?> source, StrikeFrames.Track script, int ticks) {
        var result = new ArrayList<Particle>();
        for (var cue : script.particles()) {
            if (cue.tick() > ticks) continue;
            if (cue.owner().isEmpty()) result.add(new Particle(cue.tick(),null,true));
            else if (resolve(source,cue.owner(),cue.name()) instanceof net.minecraft.core.particles.SimpleParticleType type
                    && BuiltInRegistries.PARTICLE_TYPE.getKey(type) != null)
                result.add(new Particle(cue.tick(),type,false));
        }
        return List.copyOf(result);
    }

    private static Object resolve(Class<?> source, String holder, String key) {
        try {
            // Only symbolic references read from the installed entity's class file.
            var owner = Class.forName(holder.replace('/','.'),false,source.getClassLoader());
            var field = owner.getField(key);
            if (!Modifier.isStatic(field.getModifiers())) return null;
            Object value = field.get(null);
            if (value instanceof Supplier<?> supplier) value = supplier.get();
            return value;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    private static String label(String name) {
        String s = name.toLowerCase(Locale.ROOT);
        String side = s.contains("left") || s.endsWith("_l") ? "左" : s.contains("right") || s.endsWith("_r") ? "右" : "";
        String prefix = s.contains("rage") ? "愤怒" : s.contains("soul") ? "灵魂" : s.contains("strong")
                || s.contains("reinforced") ? "重" : s.contains("spin") ? "旋身" : s.contains("jump") ? "跃起"
                : s.contains("double") ? "双重" : s.contains("cross") ? "交叉" : "";
        if (s.contains("rocketpunch")) return "火箭拳";
        if (s.contains("hug_me")) return "合臂重击";
        if (s.contains("constrict")) return "绞缠夹击";
        if (s.contains("groundtail")) return "尾锤撼地";
        if (s.contains("anchor")) return "锚击";
        if (s.contains("guardcounter")) return "防御反击";
        if (s.contains("shield_break")) return "破盾斩";
        if (s.contains("headbutt")) return "头槌";
        if (s.contains("wingblast")) return "振翼冲击";
        if (s.contains("sworddance")) return side + "剑舞";
        if (s.contains("burst")) return "爆发冲击";
        if (s.contains("horizontal")) return "横击";
        if (s.contains("tongue") || s.contains("toungue")) return "舌击";
        if (s.contains("postrun")) return "冲刺收招";
        if (s.contains("icespike")) return "冰刺突击";
        if (s.contains("pull")) return "牵引打击";
        if (s.contains("landagain")) return "二次落地";
        if (s.contains("land")) return "落地重击";
        if (s.contains("parry")) return "招架反击";
        if (s.contains("attackarms")) return "双臂重击";
        if (s.contains("attackarm")) return "挥臂打击";
        if (s.contains("flip")) return "翻身击";
        if (s.contains("ultimate")) return "终结打击";
        if (s.contains("teleport")) return "闪现打击";
        if (s.contains("melee")) return "近身打击";
        return side + prefix + action(s);
    }

    private static String action(String s) {
        if (s.contains("tail")) return "甩尾";
        if (s.contains("uppercut")) return "上勾拳";
        if (s.contains("punch")) return "拳击";
        if (s.contains("kick")) return "踢击";
        if (s.contains("combo")) return "连击";
        if (s.contains("whip")) return "鞭击";
        if (s.contains("bite") || s.contains("jaw")) return "撕咬";
        if (s.contains("claw") || s.contains("paw") || s.contains("scratch")) return "爪击";
        if (s.contains("stomp")) return "践踏";
        if (s.contains("smash") || s.contains("slam") || s.contains("shudder")) return "砸地";
        if (s.contains("vertical")) return "纵劈";
        if (s.contains("swi") || s.contains("sweep")) return "横扫";
        if (s.contains("gore") || s.contains("fling")) return "挑飞";
        if (s.contains("pierce") || s.contains("stab") || s.contains("sting")) return "刺击";
        if (s.contains("slash") || s.contains("sword")) return "斩击";
        if (s.contains("wave")) return "冲击波";
        if (s.contains("charge") || s.contains("dash")) return "冲撞";
        if (s.contains("grab")) return "擒击";
        if (s.contains("peck")) return "啄击";
        if (s.contains("slap")) return "掌击";
        return "打击";
    }

    public static Clip find(Mob mob, String field) {
        for (var clip : LIBRARY.get(mob.getClass()).attacks) if (clip.name.equals(field)) return clip;
        return null;
    }

    public static boolean pose(Mob mob, Clip clip, int tick) {
        Clips set = LIBRARY.get(mob.getClass());
        try {
            if (set == NONE || !set.attacks.contains(clip)) return false;
            if (!clip.animation.equals(set.current.invoke(mob))) set.set.invoke(mob,clip.animation);
            set.frame(mob,Math.min(clip.length,Math.max(0,tick)));
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError incompatible) {
            return false;
        }
    }

    static void list(Mob mob, ISeveredCapability cap, List<OpenTraitSeverScreenPacket.TraitEntry> out) {
        for (var clip : LIBRARY.get(mob.getClass()).attacks) {
            String spec = clip.spec(mob);
            if (spec.length() > 240 || !available(mob,clip)) continue;
            String beats = String.join("、",clip.hits.stream().map(h -> String.valueOf(h.tick())).toList());
            out.add(new OpenTraitSeverScreenPacket.TraitEntry(OpenTraitSeverScreenPacket.KIND_NATIVE_ACTIVE_SKILL,
                    0, spec, "[主动绝技·按G] " + clip.label,
                    "沿用原生动作，第" + beats + "刻出招。朝准星方向施放。", cap != null && cap.hasSeveredKey("active_skill:" + spec)));
        }
    }

    static Clip dedicated(Mob mob, String task) {
        var set = LIBRARY.get(mob.getClass());
        if (set == NONE) return null;
        for (var clip : set.attacks) if (task.equals(clip.task)) return clip;
        String token = task.substring(Math.max(task.lastIndexOf('.'),task.lastIndexOf('$')) + 1)
                .replaceFirst("Goal$", "").replace("_","").toUpperCase(Locale.ROOT);
        if (token.length() < 5 || token.equals("ATTACK") || token.equals("ANIMATION")) return null;
        Clip selected = null;
        for (var clip : set.attacks) if (clip.name.replace("_","").toUpperCase(Locale.ROOT).endsWith(token)) {
            if (selected != null) return null;
            selected = clip;
        }
        return selected;
    }

    private static boolean available(Mob mob, Clip clip) {
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        return NativeGoalInheritance.eligible(id) && id.toString().length() <= 192
                && id.toString().length() + 2 + clip.name.length() <= NativeGoalInheritance.MAX_PARAM
                && (clip.task.isEmpty() || NativeGoalInheritance.locate(mob,clip.task) != null);
    }

    static boolean matches(Mob mob, String spec) {
        for (var clip : LIBRARY.get(mob.getClass()).attacks)
            if (clip.spec(mob).equals(spec) && available(mob,clip)) return true;
        return false;
    }

    static void suppress(Mob mob, ISeveredCapability cap) {
        if (cap.getSeveredKeys().isEmpty()) return;
        for (String key : cap.getSeveredKeys()) {
            if (!key.startsWith(CUT) || !key.contains(";@")) continue;
            var clips = LIBRARY.get(mob.getClass());
            if (clips == NONE) return;
            try {
                Object current = clips.current.invoke(mob);
                if (current == null || current.equals(clips.idle)) return;
                for (var clip : clips.attacks) if (clip.animation.equals(current) && cap.hasSeveredKey("active_skill:" + clip.spec(mob))) {
                    clips.set.invoke(mob,clips.idle);
                    clips.frame(mob,0);
                    return;
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
            return;
        }
    }
}

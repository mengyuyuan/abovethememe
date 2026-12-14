package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.function.Supplier;

/** Capture only the use or release callback itself. Each phase has its own
 * samples and cuts, even if both phases emit the same resource. */
public final class UseEmissions {
    private static final ThreadLocal<UseEmissions> ACTIVE=new ThreadLocal<>();
    private final HitMedia media;
    private final HitSpawns spawns;
    private final HitMotion motion;
    private final String key,hold,motionKey;
    private final CompoundTag moves;

    private UseEmissions(ItemStack stack,LivingEntity user,boolean release,boolean learn,boolean client) {
        var part=release ? Part.RELEASE_MOTION : Part.USE_MOTION;
        String base=key(stack,release);
        key=learn ? base : null;
        hold=release ? ReleaseSamples.hold(stack,user,base) : "";
        motionKey=learn || part.missing(stack) ? motionKey(stack,base) : null;
        moves=learn ? new CompoundTag() : null;
        motion=motionKey==null ? null : new HitMotion(user,user,stack,moves,part,
                hold.isEmpty() ? "" : ReleaseSamples.time(hold)+ReleaseSamples.mode(motionKey));
        if (client) {
            media=null;
            spawns=null;
            return;
        }
        media=new HitMedia(user,user,stack,learn,release ? Part.RELEASE_SOUND : Part.USE_SOUND,
                release ? Part.RELEASE_PARTICLE : Part.USE_PARTICLE,hold);
        spawns=new HitSpawns(user,user,stack,learn,release ? Part.RELEASE_SHOT : Part.USE_SHOT,hold);
    }

    static UseEmissions suspend() {
        var active=ACTIVE.get();
        if (active!=null) ACTIVE.remove();
        return active;
    }

    static void resume(UseEmissions previous) {
        if (previous!=null) ACTIVE.set(previous);
    }

    static HitMotion motion() {
        var active=ACTIVE.get();
        return active==null ? null : active.motion;
    }

    static HitSpawns spawns() {
        var active=ACTIVE.get();
        return active==null ? null : active.spawns;
    }

    static HitMedia media() {
        var active=ACTIVE.get();
        return active==null ? null : active.media;
    }

    static String key(ItemStack stack,boolean release) {
        return ObservedItemUse.hitKey(stack)+(release ? "/release" : "/use");
    }

    // Keep the established projectile and sound keys. A momentum sample
    // belongs to the exact enchantments that produced it (e.g. Riptide III).
    private static String motionKey(ItemStack stack,String base) {
        var levels=new java.util.TreeMap<String,Integer>();
        for (var value:ItemEnchantments.rows(stack)) {
            var row=(CompoundTag)value;
            levels.put(row.getString("id"),row.getInt("lvl"));
        }
        if (levels.isEmpty()) return base+"/motion";
        int version=base.indexOf('@');
        var identity=base.substring(0,version);
        var digest=java.util.UUID.nameUUIDFromBytes((identity+levels).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return ShotSignature.base(identity)+"#"+digest+base.substring(version)+"/motion";
    }

    static String key(ItemStack stack,Part part) {
        String base=key(stack,part.release());
        return part.channel()==Part.MOTION ? motionKey(stack,base) : base;
    }

    private static boolean cut(ItemStack stack,boolean release) {
        return release ? Part.RELEASE_MOTION.missing(stack) || Part.RELEASE_SHOT.missing(stack) || Part.RELEASE_SOUND.missing(stack)
                || Part.RELEASE_PARTICLE.missing(stack) : Part.USE_MOTION.missing(stack) || Part.USE_SHOT.missing(stack)
                || Part.USE_SOUND.missing(stack) || Part.USE_PARTICLE.missing(stack);
    }

    // Some items push the local player on both logical sides. Mirror only
    // the cut, never learn or fire a graft from client prediction.
    public static <T> T predict(ItemStack stack,LivingEntity user,int remaining,Supplier<T> original) {
        boolean release=remaining>=0;
        var part=release ? Part.RELEASE_MOTION : Part.USE_MOTION;
        var parent=suspend();
        try {
            if (!part.missing(stack)) return original.get();
            try (var context=AbilitySource.enter(user,stack,remaining)) {
                ACTIVE.set(new UseEmissions(stack,user,release,false,true));
                return original.get();
            }
        } finally {
            ACTIVE.remove();
            resume(parent);
        }
    }

    public static <T> T invoke(ItemStack stack,LivingEntity user,boolean release,boolean observed,Supplier<T> nativeUse) {
        if (!(user.level() instanceof ServerLevel level) || !level.getServer().isSameThread()) return nativeUse.get();
        var parent=ACTIVE.get();
        boolean learn=observed && parent==null && !ItemPowerActivation.inCallback()
                && !ConceptItemGrafting.isInItemPowerProxy() && !DynamicModBehaviorSniffer.isConceptKnifeCastInProgress();
        var scope=learn || cut(stack,release) ? new UseEmissions(stack,user,release,learn,false) : null;
        if (scope==null && parent==null) return nativeUse.get();
        if (scope==null) ACTIVE.remove();
        else ACTIVE.set(scope);
        try {
            T result=nativeUse.get();
            if (scope!=null && scope.key!=null) {
                if (!scope.moves.isEmpty()) {
                    var history=ObservedItemUse.get(level).hits;
                    if (!scope.hold.isEmpty())
                        history.remember(scope.motionKey+ReleaseSamples.time(scope.hold),scope.moves,null);
                    history.remember(scope.motionKey,scope.moves,null);
                }
                var note=new CompoundTag();
                scope.media.finish(note);
                var shots=scope.spawns.finishCast();
                if (shots!=null || !note.isEmpty()) {
                    var history=ObservedItemUse.get(level).hits;
                    if (!scope.hold.isEmpty()) history.remember(scope.key+ReleaseSamples.time(scope.hold),note,shots);
                    history.remember(scope.key,note,shots);
                }
            }
            return result;
        } finally {
            if (parent==null) ACTIVE.remove();
            else ACTIVE.set(parent);
        }
    }

    static String describe(Part part,ListTag rows) {
        if (part.channel()==Part.MOTION) return HitMotion.describe(rows);
        if (part.channel()==Part.SPAWN) {
            var first=rows.getCompound(0);
            int count=first.contains("key") ? first.getInt("count") : rows.size();
            double speed=HitSpawns.launchSpeed(first);
            return "按新朝向发射 "+count+" 个 "+HitSpawns.slot(rows)+"。"
                    +(speed>0 ? (count>1 ? "首发" : "")+"初速约 "+Math.round(speed*100)/100.0+" 格/刻。" : "");
        }
        return HitMedia.describe(part,rows);
    }
}

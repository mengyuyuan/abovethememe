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
    private final String key,hold;

    private UseEmissions(ItemStack stack,LivingEntity user,boolean release,boolean learn) {
        key=learn ? key(stack,release) : null;
        hold=release ? ReleaseSamples.hold(stack,user,learn ? key : key(stack,true)) : "";
        media=new HitMedia(user,user,stack,learn,release ? Part.RELEASE_SOUND : Part.USE_SOUND,
                release ? Part.RELEASE_PARTICLE : Part.USE_PARTICLE,hold);
        spawns=new HitSpawns(user,user,stack,learn,release ? Part.RELEASE_SHOT : Part.USE_SHOT,hold);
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

    private static boolean cut(ItemStack stack,boolean release) {
        return release ? Part.RELEASE_SHOT.missing(stack) || Part.RELEASE_SOUND.missing(stack)
                || Part.RELEASE_PARTICLE.missing(stack) : Part.USE_SHOT.missing(stack)
                || Part.USE_SOUND.missing(stack) || Part.USE_PARTICLE.missing(stack);
    }

    public static <T> T invoke(ItemStack stack,LivingEntity user,boolean release,boolean observed,Supplier<T> nativeUse) {
        if (!(user.level() instanceof ServerLevel level) || !level.getServer().isSameThread()) return nativeUse.get();
        var parent=ACTIVE.get();
        boolean learn=observed && parent==null && !ItemPowerActivation.inCallback()
                && !ConceptItemGrafting.isInItemPowerProxy() && !DynamicModBehaviorSniffer.isConceptKnifeCastInProgress();
        var scope=learn || cut(stack,release) ? new UseEmissions(stack,user,release,learn) : null;
        if (scope==null && parent==null) return nativeUse.get();
        if (scope==null) ACTIVE.remove();
        else ACTIVE.set(scope);
        try {
            T result=nativeUse.get();
            if (scope!=null && scope.key!=null) {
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

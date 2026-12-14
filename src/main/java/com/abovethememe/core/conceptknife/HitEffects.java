package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.function.BooleanSupplier;

/** Narrow observation and suppression to the donor's own callback and its exact
 * victim. Ordinary attack knockback and enchantments run outside this scope. */
public final class HitEffects {
    private static final ThreadLocal<HitEffects> ACTIVE=new ThreadLocal<>();
    private static final String SAMPLE="above$hitSample";
    private final LivingEntity victim;
    private final boolean noFire,noPush;
    private final double direction;
    private final String key;
    private final CompoundTag observed=new CompoundTag();

    private HitEffects(ItemStack stack,LivingEntity user,LivingEntity victim,boolean nativeCall) {
        this.victim=victim;
        noFire=Part.IGNITE.missing(stack);
        noPush=Part.KNOCKBACK.missing(stack);
        direction=bearing(user,victim);
        key=nativeCall && user instanceof ServerPlayer p && p.getMainHandItem()==stack
                && !ItemPowerActivation.inCallback() && !ConceptItemGrafting.isInItemPowerProxy()
                && !DynamicModBehaviorSniffer.isConceptKnifeCastInProgress()
                ? ObservedItemUse.hitKey(stack) : null;
    }

    private static double bearing(LivingEntity user,LivingEntity target) {
        double x=user.getX()-target.getX(),z=user.getZ()-target.getZ();
        // For a self-applied meal, push forward along the eater's facing.
        return x*x+z*z>1e-12 ? Math.atan2(z,x) : Math.toRadians(user.getYRot()-90);
    }

    public static boolean call(ItemStack stack,LivingEntity user,LivingEntity victim,
                               boolean nativeCall,BooleanSupplier original) {
        if (!(user.level() instanceof ServerLevel level) || !level.getServer().isSameThread())
            return original.getAsBoolean();
        var previous=ACTIVE.get();
        boolean track=NativeHit.supports(stack.getItem());
        if (!track && previous==null) return original.getAsBoolean();
        var scope=track ? new HitEffects(stack,user,victim,nativeCall && previous==null) : null;
        if (scope==null) ACTIVE.remove();
        else ACTIVE.set(scope);
        try {
            boolean result=original.getAsBoolean();
            if (scope!=null && scope.key!=null && !scope.observed.isEmpty())
                ObservedItemUse.get(level).hits.remember(scope.key,scope.observed);
            return result;
        } finally {
            if (previous==null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
    }

    public static boolean fire(Entity victim,float seconds) {
        var scope=ACTIVE.get();
        if (scope==null || scope.victim!=victim || !Float.isFinite(seconds) || seconds<=0) return false;
        if (scope.noFire) return true;
        if (scope.key!=null) scope.note(Part.IGNITE,seconds,0);
        return false;
    }

    public static boolean knockback(LivingEntity victim,double strength,double x,double z) {
        var scope=ACTIVE.get();
        if (scope==null || scope.victim!=victim || !Double.isFinite(strength) || strength<=0
                || !Double.isFinite(x) || !Double.isFinite(z)) return false;
        if (scope.noPush) return true;
        if (scope.key!=null) {
            double turn=(x==0 && z==0) ? 0 : Math.atan2(z,x)-scope.direction;
            scope.note(Part.KNOCKBACK,strength,turn);
        }
        return false;
    }

    private void note(Part part,double value,double turn) {
        var actions=observed.getList(part.name,Tag.TAG_COMPOUND);
        var row=new CompoundTag();
        row.putDouble("value",value);
        if (turn!=0) row.putDouble("turn",turn);
        actions.add(row);
        observed.put(part.name,actions);
    }

    static final class History {
        private final ObservedItemUse owner;
        private final LinkedHashMap<String,CompoundTag> values=new LinkedHashMap<>();
        History(ObservedItemUse owner) { this.owner=owner; }

        void remember(String key,CompoundTag sample) {
            var last=values.get(key);
            var next=last==null ? new CompoundTag() : last.copy();
            next.merge(sample);
            if (next.equals(last) || next.sizeInBytes()>UseHistory.MAX_BYTES) return;
            values.remove(key);
            values.put(key,next);
            if (values.size()>512) values.remove(values.keySet().iterator().next());
            owner.setDirty();
        }

        void save(CompoundTag tag) {
            var data=new CompoundTag();
            values.forEach((k,v)->data.put(k,v.copy()));
            if (!data.isEmpty()) tag.put("HitSamples",data);
        }

        void load(CompoundTag tag) {
            var data=tag.getCompound("HitSamples");
            for (var key:data.getAllKeys()) {
                var row=data.getCompound(key);
                if (!row.isEmpty() && row.sizeInBytes()<=UseHistory.MAX_BYTES) values.put(key,row.copy());
                if (values.size()>=512) break;
            }
        }
    }

    static ListTag observed(ServerLevel level,ItemStack stack,Part part) {
        if (!NativeHit.supports(stack.getItem()) || Part.HIT.missing(stack)) return null;
        var last=ObservedItemUse.get(level).hits.values.get(ObservedItemUse.hitKey(stack));
        if (last==null) return null;
        var rows=last.getList(part.name,Tag.TAG_COMPOUND);
        return valid(part,rows) ? rows : null;
    }

    static String describe(Part part,ListTag rows) {
        if (rows==null || rows.isEmpty()) return part.description;
        var value=rows.getCompound(0).getDouble("value");
        String text=part==Part.IGNITE ? "点燃 "+value+" 秒" : "击退力度 "+value;
        return text+(rows.size()>1 ? "，共 "+rows.size()+" 次" : "")+"。"+part.description;
    }

    private static boolean valid(Part part,ListTag rows) {
        if (rows.isEmpty() || rows.sizeInBytes()>UseHistory.MAX_BYTES) return false;
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            double value=row.getDouble("value");
            if (value<=0 || !Double.isFinite(value) || !Double.isFinite(row.getDouble("turn"))) return false;
            if (part==Part.IGNITE && !Float.isFinite((float)value)) return false;
        }
        return true;
    }

    static void write(CompoundTag source,ListTag rows) { source.put(SAMPLE,rows.copy()); }
    static ListTag read(CompoundTag source) { return source.getList(SAMPLE,Tag.TAG_COMPOUND); }

    static boolean copy(Part part,CompoundTag from,CompoundTag to) {
        var rows=read(from);
        if (!valid(part,rows)) return false;
        write(to,rows);
        return true;
    }

    // The child carries only the observed operation. Calling the entire donor
    // again here would also spend its durability and repeat unrelated effects.
    static boolean apply(Part part,LivingEntity user,LivingEntity target,CompoundTag grant) {
        var rows=read(grant);
        if (!valid(part,rows) || !(user.level() instanceof ServerLevel) || target.level()!=user.level()
                || !ItemPowerActivation.enterCallback(grant)) return false;
        try {
            double angle=bearing(user,target);
            for (int i=0;i<rows.size();i++) {
                var row=rows.getCompound(i);
                double value=row.getDouble("value");
                if (part==Part.IGNITE) ToolWorkHooks.ignite(target,(float)value);
                else {
                    double theta=angle+row.getDouble("turn");
                    target.knockback(value,Math.cos(theta),Math.sin(theta));
                }
            }
            return true;
        } finally {
            ItemPowerActivation.leaveCallback();
        }
    }
}

package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/** Observe only velocity writes made during an actual item hit. A horizontal
 * motion is stored in the wielder's local coordinates, never as world axes. */
public final class HitMotion {
    private final LivingEntity user,target;
    private final CompoundTag holes,sample;
    private int adding,ignored;

    HitMotion(LivingEntity user,LivingEntity target,ItemStack item,CompoundTag sample) {
        this.user=user;
        this.target=target;
        this.sample=sample;
        holes=Part.MOTION.missing(item) ? ConceptRules.data(item).getCompound(Part.MOTION.field) : null;
    }

    boolean participant(Entity entity) {
        return ignored==0 && (entity==target || entity==user);
    }

    // push and addDeltaMovement both call setDeltaMovement. Record the
    // increment once. Vanilla knockback already has its own detachable part.
    public void addition(Runnable original) {
        adding++;
        try { original.run(); }
        finally { adding--; }
    }

    public void knockback(Runnable original) {
        ignored++;
        try { original.run(); }
        finally { ignored--; }
    }

    private static float yaw(LivingEntity actor) {
        return (float)Math.toRadians(actor.getYRot());
    }

    public Vec3 write(Entity entity,Vec3 next) {
        Vec3 old=entity.getDeltaMovement();
        if (!Double.isFinite(next.lengthSqr()) || !Double.isFinite(old.lengthSqr())) return next;
        boolean self=entity!=target;
        String vertical=self ? "user/y" : "target/y";
        String horizontal=self ? "user/xz" : "target/xz";
        boolean cutY=holes!=null && holes.hasUUID(vertical);
        boolean cutXZ=holes!=null && holes.hasUUID(horizontal);
        if (sample!=null) {
            var value=adding>0 ? next.subtract(old) : next;
            if (!cutY && next.y!=old.y) record(vertical,value);
            if (!cutXZ && (next.x!=old.x || next.z!=old.z))
                record(horizontal,value.yRot(yaw(user)));
        }
        if (!cutY && !cutXZ) return next;
        return new Vec3(cutXZ ? old.x : next.x,cutY ? old.y : next.y,cutXZ ? old.z : next.z);
    }

    private void record(String slot,Vec3 value) {
        var group=sample.getCompound(Part.MOTION.name);
        var rows=group.getList(slot,Tag.TAG_COMPOUND);
        var row=new CompoundTag();
        row.putString("slot",slot);
        if (adding>0) row.putBoolean("add",true);
        if (slot.endsWith("/y")) row.putDouble("y",value.y);
        else {
            row.putDouble("x",value.x);
            row.putDouble("z",value.z);
        }
        rows.add(row);
        group.put(slot,rows);
        sample.put(Part.MOTION.name,group);
    }

    static String slot(ListTag rows) { return rows.isEmpty() ? "" : rows.getCompound(0).getString("slot"); }

    static String title(String slot) {
        return switch(slot) {
            case "target/y" -> "目标 · 竖直位移";
            case "target/xz" -> "目标 · 水平推进";
            case "user/y" -> "自身 · 竖直位移";
            case "user/xz" -> "自身 · 水平冲刺";
            default -> "命中位移";
        };
    }

    static String describe(ListTag rows) {
        var first=rows.getCompound(0);
        boolean y=slot(rows).endsWith("/y");
        double strength=y ? first.getDouble("y") : Math.hypot(first.getDouble("x"),first.getDouble("z"));
        String action=y ? strength>0 ? "向上挑飞" : strength<0 ? "向下压落" : "止住升降" :
                strength==0 ? "止住水平移动" : "随使用者朝向转动";
        return action+"。"+(first.getBoolean("add") ? "叠加速度 " : "设置速度 ")+
                String.format(Locale.ROOT,"%.2f",Math.abs(strength))+" 格/刻"+
                (rows.size()>1 ? "，共 "+rows.size()+" 次" : "")+"。保留另一方向的运动。";
    }

    static boolean valid(ListTag rows) {
        String slot=slot(rows);
        if (!"target/y".equals(slot) && !"target/xz".equals(slot) && !"user/y".equals(slot)
                && !"user/xz".equals(slot)) return false;
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            if (!slot.equals(row.getString("slot"))) return false;
            if (slot.endsWith("/y")) {
                if (!number(row,"y")) return false;
            } else if (!number(row,"x") || !number(row,"z")) return false;
        }
        return true;
    }

    private static boolean number(CompoundTag row,String key) {
        return row.contains(key,Tag.TAG_ANY_NUMERIC) && Double.isFinite(row.getDouble(key));
    }

    // Forge damage events run before ordinary hurt knockback. Finish detached
    // motion when this same damage call succeeds, never on an unrelated tick.
    private static final ThreadLocal<Pending> DAMAGE=new ThreadLocal<>();
    private record Pending(LivingEntity attacker,LivingEntity target,ArrayList<ListTag> moves) {}

    public static boolean damage(LivingEntity target,DamageSource source,BooleanSupplier original) {
        if (!(target.level() instanceof ServerLevel) || !(source.getDirectEntity() instanceof LivingEntity attacker)
                || source.getEntity()!=attacker) return original.getAsBoolean();
        var previous=DAMAGE.get();
        var call=new Pending(attacker,target,new ArrayList<>());
        DAMAGE.set(call);
        boolean hit;
        try { hit=original.getAsBoolean(); }
        finally {
            if (previous==null) DAMAGE.remove();
            else DAMAGE.set(previous);
        }
        if (hit) for (var rows:call.moves) move(rows,attacker,target);
        return hit;
    }

    static boolean apply(ListTag rows,LivingEntity user,LivingEntity target) {
        var call=DAMAGE.get();
        if (call!=null && call.attacker==user && call.target==target && user!=target) call.moves.add(rows);
        else move(rows,user,target);
        return true;
    }

    private static void move(ListTag rows,LivingEntity user,LivingEntity target) {
        String slot=slot(rows);
        var entity=slot.startsWith("user/") ? user : target;
        var current=entity.getDeltaMovement();
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            boolean add=row.getBoolean("add");
            if (slot.endsWith("/y")) {
                current=new Vec3(current.x,row.getDouble("y")+(add ? current.y : 0),current.z);
            } else {
                var local=new Vec3(row.getDouble("x"),0,row.getDouble("z")).yRot(-yaw(user));
                current=new Vec3(local.x+(add ? current.x : 0),current.y,local.z+(add ? current.z : 0));
            }
        }
        entity.setDeltaMovement(current);
        entity.hasImpulse=true;
        if (entity instanceof ServerPlayer) entity.hurtMarked=true;
    }
}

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
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/** Observe velocity writes during one hit or item use. Horizontal movement
 * stays relative to the wielder. Direct travel is distinct from momentum. */
public final class HitMotion {
    private final LivingEntity user,target;
    private final CompoundTag holes,sample,flips;
    private final boolean cast;
    private final String hold;
    private int adding,ignored;

    HitMotion(LivingEntity user,LivingEntity target,ItemStack item,CompoundTag sample) {
        this(user,target,item,sample,Part.MOTION,"");
    }

    HitMotion(LivingEntity user,LivingEntity target,ItemStack item,CompoundTag sample,Part part,String hold) {
        this.user=user;
        this.target=target;
        this.sample=sample;
        this.cast=part.activeUse();
        this.hold=hold;
        flips=ImpactFlip.flags(ConceptRules.data(item),part);
        holes=part.missing(item) ? ConceptRules.data(item).getCompound(part.field) : null;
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

    private int direction(String slot) {
        if (ReleaseSamples.removed(holes,slot,hold)) return 0;
        return ImpactFlip.reversed(flips,slot,hold) ? -1 : 1;
    }

    // A push changes the current velocity by an increment, whereas a direct
    // write assigns the new value. Never reverse an unrelated axis carried
    // through by the caller, or negate a pre-existing impulse.
    private double component(double old,double next,int sign) {
        if (sign==0 || old==next) return old;
        if (sign>0) return next;
        return adding>0 ? old-(next-old) : -next;
    }

    public Vec3 write(Entity entity,Vec3 next) {
        Vec3 old=entity.getDeltaMovement();
        if (!Double.isFinite(next.lengthSqr()) || !Double.isFinite(old.lengthSqr())) return next;
        // Air use has user == target. An entity interaction may move either
        // participant, whereas a melee hit keeps its original victim mapping.
        boolean self=cast ? entity==user : entity!=target;
        String vertical=self ? "user/y" : "target/y";
        String horizontal=self ? "user/xz" : "target/xz";
        int y=direction(vertical),xz=direction(horizontal);
        if (sample!=null) {
            var value=adding>0 ? next.subtract(old) : next;
            if (y!=0 && next.y!=old.y) record(vertical,value);
            if (xz!=0 && (next.x!=old.x || next.z!=old.z))
                record(horizontal,value.yRot(yaw(user)));
        }
        if (y==1 && xz==1) return next;
        return new Vec3(component(old.x,next.x,xz),component(old.y,next.y,y),component(old.z,next.z,xz));
    }

    // Riptide, for example, includes a separate upward step on solid ground.
    // Capture the requested offset, not a teleport or the old world's position.
    // Collision resolution and step-on triggers run normally on the recipient.
    public void travel(Entity entity,Vec3 delta,java.util.function.Consumer<Vec3> original) {
        if (!cast || !Double.isFinite(delta.lengthSqr()) || delta.lengthSqr()==0) {
            original.accept(delta);
            return;
        }
        String vertical=entity==user ? "step/y" : "target_step/y";
        String horizontal=entity==user ? "step/xz" : "target_step/xz";
        int y=direction(vertical),xz=direction(horizontal);
        if (sample!=null) {
            if (y!=0 && delta.y!=0) record(vertical,delta);
            if (xz!=0 && (delta.x!=0 || delta.z!=0)) record(horizontal,delta.yRot(yaw(user)));
        }
        var rest=y==1 && xz==1 ? delta : delta.multiply(xz,y,xz);
        if (rest.lengthSqr()==0) return;
        ignored++;
        try { original.accept(rest); }
        finally { ignored--; }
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

    static boolean targets(ListTag rows) {
        String slot=slot(rows);
        return slot.startsWith("target/") || slot.startsWith("target_step/");
    }

    private static boolean step(String slot) {
        return slot.startsWith("step/") || slot.startsWith("target_step/");
    }

    static String title(String slot) {
        return switch(slot) {
            case "target/y" -> "目标 · 竖直位移";
            case "target/xz" -> "目标 · 水平推进";
            case "user/y" -> "自身 · 竖直位移";
            case "user/xz" -> "自身 · 水平冲刺";
            default -> "命中位移";
        };
    }

    static String actionTitle(String slot) {
        return switch (slot) {
            case "user/y" -> "竖直推力";
            case "user/xz" -> "水平冲刺";
            case "step/y" -> "起步升降";
            case "step/xz" -> "起步平移";
            case "target/y" -> "目标 · 竖直推力";
            case "target/xz" -> "目标 · 水平推力";
            case "target_step/y" -> "目标 · 直接升降";
            case "target_step/xz" -> "目标 · 直接平移";
            default -> "自身位移";
        };
    }

    static String describe(ListTag rows) {
        var first=rows.getCompound(0);
        String slot=slot(rows);
        boolean y=slot.endsWith("/y");
        double strength=y ? first.getDouble("y") : Math.hypot(first.getDouble("x"),first.getDouble("z"));
        if (y && ImpactFlip.reversed(rows)) strength=-strength;
        if (step(slot))
            return (targets(rows) ? "目标" : "")+(y ? strength>0 ? "向上" : "向下" : "随使用者朝向水平")
                    +String.format(Locale.ROOT,"移动 %.2f 格",Math.abs(strength))
                    +(rows.size()>1 ? "，共 "+rows.size()+" 次" : "")+"。会被障碍挡住，保留原有速度。"+ImpactFlip.summary(rows);
        String action=y ? strength>0 ? "向上挑飞" : strength<0 ? "向下压落" : "止住升降" :
                strength==0 ? "止住水平移动" : "随使用者朝向转动";
        return action+"。"+(first.getBoolean("add") ? "叠加" : "设置")+(targets(rows) ? "目标速度 " : "速度 ")+
                String.format(Locale.ROOT,"%.2f",Math.abs(strength))+" 格/刻"+
                (rows.size()>1 ? "，共 "+rows.size()+" 次" : "")+"。保留另一方向的运动。"+ImpactFlip.summary(rows);
    }

    static boolean valid(ListTag rows) {
        String slot=slot(rows);
        if (!"target/y".equals(slot) && !"target/xz".equals(slot) && !"user/y".equals(slot)
                && !"user/xz".equals(slot) && !"step/y".equals(slot) && !"step/xz".equals(slot)
                && !"target_step/y".equals(slot) && !"target_step/xz".equals(slot)) return false;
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
    private record Pending(LivingEntity attacker,LivingEntity target,ArrayList<Runnable> moves) {}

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
        if (hit) for (var action:call.moves) action.run();
        return hit;
    }

    static boolean apply(ListTag rows,LivingEntity user,LivingEntity target,boolean directed) {
        var call=DAMAGE.get();
        if (call!=null && call.attacker==user && call.target==target && user!=target)
            call.moves.add(()->move(rows,user,target,directed));
        else move(rows,user,target,directed);
        return true;
    }

    private static void move(ListTag rows,LivingEntity user,LivingEntity target,boolean directed) {
        String slot=slot(rows);
        var entity=directed || targets(rows) ? target : user;
        int sign=ImpactFlip.reversed(rows) ? -1 : 1;
        if (step(slot)) {
            var before=entity.position();
            for (int i=0;i<rows.size();i++) {
                var row=rows.getCompound(i);
                var offset=slot.endsWith("/y") ? new Vec3(0,row.getDouble("y"),0)
                        : new Vec3(row.getDouble("x"),0,row.getDouble("z"));
                entity.move(MoverType.SELF,offset.scale(sign).yRot(-yaw(user)));
            }
            if (!before.equals(entity.position()) && entity instanceof ServerPlayer p && p.connection!=null) {
                p.connection.teleport(p.getX(),p.getY(),p.getZ(),p.getYRot(),p.getXRot());
                p.hurtMarked=true;
            }
            return;
        }
        var current=entity.getDeltaMovement();
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            boolean add=row.getBoolean("add");
            if (slot.endsWith("/y")) {
                current=new Vec3(current.x,sign*row.getDouble("y")+(add ? current.y : 0),current.z);
            } else {
                var local=new Vec3(row.getDouble("x"),0,row.getDouble("z")).scale(sign).yRot(-yaw(user));
                current=new Vec3(local.x+(add ? current.x : 0),current.y,local.z+(add ? current.z : 0));
            }
        }
        entity.setDeltaMovement(current);
        entity.hasImpulse=true;
        if (entity instanceof ServerPlayer) entity.hurtMarked=true;
    }
}

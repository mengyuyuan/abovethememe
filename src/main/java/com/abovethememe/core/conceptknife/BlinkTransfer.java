package com.abovethememe.core.conceptknife;

import com.abovethememe.core.authorbrush.VoidPrisonManager;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A blink changes position without moving along the intervening path.
 * Store the destination rule or a displacement, never a world coordinate. */
public final class BlinkTransfer {
    private BlinkTransfer() {}

    // randomTeleport may probe a spot, call teleportTo, then move back on
    // failure. Only the outer accepted operation can supply a sample.
    private static final ThreadLocal<LivingEntity> MOVING=new ThreadLocal<>();

    record Scope(LivingEntity user,LivingEntity target,CompoundTag holes,String phase,
                 CompoundTag sample,Entity shot,boolean chorus) {
        private void record(String id,Vec3 offset,boolean particles) {
            var group=sample.getCompound(Part.USE_BLINK.name);
            var rows=group.getList(id,Tag.TAG_COMPOUND);
            var row=new CompoundTag();
            row.putString("slot",id);
            row.putBoolean("self",id.startsWith("user/"));
            if (id.endsWith("/random")) {
                row.putBoolean("particles",particles);
                if (chorus) row.putBoolean("chorus",true);
            }
            if (id.endsWith("/step") || id.endsWith("/random") && !chorus) {
                row.putDouble("x",offset.x);
                row.putDouble("y",offset.y);
                row.putDouble("z",offset.z);
            }
            // A pearl can submit the landing twice, including once before
            // the platform's adjusted destination. Give it one arrival.
            if (id.endsWith("/impact") && !rows.isEmpty()) return;
            rows.add(row);
            group.put(id,rows);
            sample.put(Part.USE_BLINK.name,group);
        }
    }

    static Scope scope(ItemStack stack,LivingEntity user,LivingEntity target,Part part,String phase,CompoundTag sample) {
        var holes=part.missing(stack) ? ConceptRules.data(stack).getCompound(part.field) : null;
        if (sample==null && holes==null) return null;
        return new Scope(user,target,holes,phase,sample,null,stack.is(Items.CHORUS_FRUIT));
    }

    public static boolean direct(Entity entity,double x,double y,double z,BooleanSupplier original) {
        return observe(entity,new Vec3(x,y,z),false,false,original);
    }

    public static boolean random(LivingEntity entity,double x,double y,double z,boolean particles,BooleanSupplier original) {
        return observe(entity,new Vec3(x,y,z),true,particles,original);
    }

    private static boolean observe(Entity entity,Vec3 requested,boolean random,boolean particles,BooleanSupplier original) {
        if (!(entity instanceof LivingEntity who) || !(who.level() instanceof ServerLevel level)
                || !level.getServer().isSameThread() || MOVING.get()==who || VoidPrisonManager.isInternalClamp())
            return original.getAsBoolean();
        var scope=HitEffects.blink(who);
        if (scope==null || who!=scope.user && who!=scope.target) return original.getAsBoolean();
        boolean impact=scope.shot!=null && (scope.shot instanceof net.minecraft.world.entity.projectile.ThrownEnderpearl
                || scope.shot.position().distanceToSqr(requested)<1.0E-6);
        String id=(who==scope.user ? "user/" : "target/")+(random ? "random" : impact ? "impact" : "step");
        // A removed landing counts as handled, so callers do not retry the
        // jump or skip independent cooldowns, sound, food or fall damage.
        if (ReleaseSamples.removed(scope.holes,id,scope.phase)) {
            if (impact && who==scope.user) FlightImpact.arrival(scope.shot,who);
            return true;
        }
        var previous=MOVING.get();
        var before=who.position();
        float yaw=scope.user.getYRot()*Mth.DEG_TO_RAD;
        MOVING.set(who);
        try {
            boolean result=original.getAsBoolean();
            if (result && impact && who==scope.user && who.level()==level && !who.position().equals(before))
                FlightImpact.arrival(scope.shot,who);
            if (result && scope.sample!=null && who.level()==level && !who.isRemoved()) {
                var delta=who.position().subtract(before);
                if (delta.lengthSqr()>1.0E-10 && Double.isFinite(delta.lengthSqr()))
                    scope.record(id,delta.yRot(yaw),particles);
            }
            return result;
        } finally {
            if (previous==null) MOVING.remove();
            else MOVING.set(previous);
        }
    }

    static String slot(ListTag rows) { return rows.isEmpty() ? "" : rows.getCompound(0).getString("slot"); }
    static boolean targets(ListTag rows) { return slot(rows).startsWith("target/"); }

    static boolean validSlot(String id) {
        return switch (id) {
            case "user/impact","target/impact","user/random","target/random","user/step","target/step" -> true;
            default -> false;
        };
    }

    private static Vec3 offset(CompoundTag row) {
        return new Vec3(row.getDouble("x"),row.getDouble("y"),row.getDouble("z"));
    }

    static boolean valid(ListTag rows) {
        String id=slot(rows);
        if (!validSlot(id) || id.endsWith("/impact") && rows.size()!=1) return false;
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            if (!id.equals(row.getString("slot")) || row.getBoolean("self")!=id.startsWith("user/")) return false;
            if (id.endsWith("/impact") || id.endsWith("/random") && row.getBoolean("chorus")) continue;
            if (!row.contains("x",Tag.TAG_DOUBLE) || !row.contains("y",Tag.TAG_DOUBLE) || !row.contains("z",Tag.TAG_DOUBLE)
                    || !Double.isFinite(offset(row).lengthSqr()) || offset(row).lengthSqr()==0) return false;
        }
        return true;
    }

    static String title(String id) {
        return (id.startsWith("target/") ? "目标" : "自身")+
                (id.endsWith("/random") ? "择地" : id.endsWith("/impact") ? "到落点" : "定向");
    }

    static String describe(ListTag rows) {
        String id=slot(rows);
        if (id.endsWith("/impact")) return "取走落地传送。新载体按触发者视线寻找 32 格内的落点，不附带原弹体的伤害。";
        if (id.endsWith("/random") && rows.getCompound(0).getBoolean("chorus"))
            return "像紫颂果一样在新位置周围随机寻找落脚点，最多尝试 16 次。";
        return (targets(rows) ? "目标" : "触发者")+"按使用者当前朝向传送，首段约 "
                +String.format(java.util.Locale.ROOT,"%.2f",offset(rows.getCompound(0)).length())+" 格。"
                +(id.endsWith("/random") ? "在终点向下寻找落脚点。" : "");
    }

    static boolean apply(LivingEntity user,LivingEntity target,ListTag rows,HitResult contact,boolean directed) {
        var who=directed || targets(rows) ? target : user;
        if (!who.isAlive() || who.isRemoved()) return false;
        String id=slot(rows);
        boolean moved=false;
        for (int i=0;i<rows.size();i++) {
            var row=rows.getCompound(i);
            if (id.endsWith("/impact")) {
                if (contact instanceof net.minecraft.world.phys.EntityHitResult) return land(who,contact.getLocation(),true);
                var result=contact!=null ? contact : user.pick(32,1,false);
                if (!(result instanceof BlockHitResult hit) || hit.getType()!=HitResult.Type.BLOCK) return false;
                var face=hit.getDirection();
                double gap=face==Direction.UP ? 0 : face==Direction.DOWN ? who.getBbHeight() : who.getBbWidth()/2;
                var dest=hit.getLocation().add(Vec3.atLowerCornerOf(face.getNormal()).scale(gap+1.0E-4));
                return land(who,dest,true);
            }
            if (id.endsWith("/random") && row.getBoolean("chorus")) {
                moved|=chorus(who,row.getBoolean("particles"));
                continue;
            }
            var dest=who.position().add(offset(row).yRot(-user.getYRot()*Mth.DEG_TO_RAD));
            moved|=id.endsWith("/random") ? who.randomTeleport(dest.x,dest.y,dest.z,row.getBoolean("particles"))
                    : land(who,dest,false);
        }
        return moved;
    }

    private static boolean land(LivingEntity who,Vec3 dest,boolean resetFall) {
        var level=who.level();
        var pos=BlockPos.containing(dest);
        if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || !level.noCollision(who,who.getBoundingBox().move(dest.subtract(who.position())))) return false;
        var before=who.position();
        who.teleportTo(dest.x,dest.y,dest.z);
        if (who.position().equals(before)) return false;
        if (resetFall) who.resetFallDistance();
        return true;
    }

    private static boolean chorus(LivingEntity who,boolean particles) {
        var random=who.getRandom();
        var level=who.level();
        for (int i=0;i<16;i++) {
            double x=who.getX()+(random.nextDouble()-.5)*16;
            double y=Mth.clamp(who.getY()+random.nextInt(16)-8,level.getMinBuildHeight(),level.getMaxBuildHeight()-1);
            double z=who.getZ()+(random.nextDouble()-.5)*16;
            if (who.randomTeleport(x,y,z,particles)) return true;
        }
        return false;
    }
}

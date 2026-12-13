package com.abovethememe.core.madubiao;

import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.anomaly.AnomalyRules;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector3f;

import javax.annotation.Nullable;

/** The last second is a commitment. A broken link never silently degrades into a proximity roll. */
public final class BadgeTransfer {
    private BadgeTransfer() {}
    static final int TICKS=80;
    private static final String ROUTE="abovethememe:madubiao_route";
    private static final DustParticleOptions COPPER = new DustParticleOptions(new Vector3f(.86f,.43f,.17f),.85f);

    public enum Bond { RIDE, LEAD, CONTACT, NEARBY_MOB, NEARBY_PLAYER }

    public static Bond bond(LivingEntity host,LivingEntity target) {
        if (host.getVehicle()==target || target.getVehicle()==host) return Bond.RIDE;
        if (host instanceof Mob a && a.getLeashHolder()==target
                || target instanceof Mob b && b.getLeashHolder()==host) return Bond.LEAD;
        if (host.getBoundingBox().inflate(.23).intersects(target.getBoundingBox())
                && host.hasLineOfSight(target)) return Bond.CONTACT;
        return target instanceof Player ? Bond.NEARBY_PLAYER : Bond.NEARBY_MOB;
    }

    private static boolean allowed(ServerLevel level,LivingEntity host,LivingEntity next) {
        return next!=host && next.level()==level && MadubiaoManager.isEligibleTarget(next)
                && host.distanceToSqr(next)<=Math.pow(ServerConfig.MADUBIAO_MIGRATION_RADIUS.get(),2)
                && AnomalyRules.beforeHorseTransfer(level,host,next);
    }

    public static void clear(LivingEntity host) {
        host.getPersistentData().remove(ROUTE);
    }

    @Nullable
    private static LivingEntity locked(ServerLevel level,LivingEntity host,CompoundTag plan) {
        if (!plan.hasUUID("target") || !(level.getEntity(plan.getUUID("target")) instanceof LivingEntity next)
                || !allowed(level,host,next)) return null;
        Bond now=bond(host,next);
        if (plan.getInt("bond")<Bond.NEARBY_MOB.ordinal() && plan.getInt("bond")!=now.ordinal()) return null;
        return next;
    }

    /** Reservoir sample within the strongest relationship. The route and commitment survive chunk reloads. */
    @Nullable
    private static LivingEntity choose(ServerLevel level,LivingEntity host,CompoundTag plan,int priority) {
        double radius=priority<=Bond.NEARBY_MOB.ordinal()?Math.min(ServerConfig.MADUBIAO_MIGRATION_RADIUS.get(),12.0)
                :ServerConfig.MADUBIAO_MIGRATION_RADIUS.get();
        LivingEntity chosen=null;
        int count=0;
        for (var next:level.getEntitiesOfClass(LivingEntity.class,host.getBoundingBox().inflate(radius))) {
            if (!allowed(level,host,next) || plan.contains(next.getStringUUID())) continue;
            int rank=bond(host,next).ordinal();
            if (rank>=priority) continue;
            if (chosen==null || rank<bond(host,chosen).ordinal()) {
                chosen=next;
                count=1;
            } else if (rank==bond(host,chosen).ordinal() && level.random.nextInt(++count)==0) {
                chosen=next;
            }
        }
        return chosen;
    }

    public static void preview(ServerLevel level,LivingEntity host,int remaining) {
        var data=host.getPersistentData();
        var plan=data.getCompound(ROUTE);
        LivingEntity next=locked(level,host,plan);
        if (next==null && plan.hasUUID("target")) {
            plan.putBoolean(plan.getUUID("target").toString(),true);
            plan.remove("target");
        }
        if (remaining>20) {
            int rank=next==null?Integer.MAX_VALUE:bond(host,next).ordinal();
            var preferred=rank==0?null:choose(level,host,plan,rank);
            if (preferred!=null) {
                next=preferred;
                plan.putUUID("target",next.getUUID());
                if (next instanceof ServerPlayer player) {
                    player.displayClientMessage(Component.literal("铜纹正在爬向你。下马、松绳，或拉开距离。")
                            .withStyle(ChatFormatting.GOLD),true);
                }
                level.playSound(null,host.blockPosition(),SoundEvents.CHAIN_HIT,SoundSource.NEUTRAL,.6f,.67f);
            }
            if (next!=null) plan.putInt("bond",bond(host,next).ordinal());
        }
        data.put(ROUTE,plan);
        if (next==null) return;
        var start=host.getBoundingBox().getCenter();
        var end=next.getBoundingBox().getCenter();
        double t=1.0-Math.min(TICKS,remaining)/(double)TICKS;
        double sag=bond(host,next)==Bond.LEAD?Math.min(.65,start.distanceTo(end)*.12):.08;
        for (int i=0;i<4;i++) {
            double q=Math.max(0,t-i*.035);
            var p=start.lerp(end,q).add(0,-4*q*(1-q)*sag,0);
            level.sendParticles(COPPER,p.x,p.y,p.z,2,.017,.017,.017,0);
        }
        if (remaining==20) level.playSound(null,next.blockPosition(),SoundEvents.CHAIN_HIT,SoundSource.NEUTRAL,.8f,1.38f);
    }

    @Nullable
    static LivingEntity commit(ServerLevel level,LivingEntity host) {
        var data=host.getPersistentData();
        LivingEntity next=data.contains(ROUTE)?locked(level,host,data.getCompound(ROUTE)):
                choose(level,host,new CompoundTag(),Integer.MAX_VALUE);
        clear(host);
        return next;
    }
}

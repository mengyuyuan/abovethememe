package com.abovethememe.core.longji;

import com.abovethememe.entity.SpineProjection;
import com.abovethememe.network.ModNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/** The two ends of a single punch through the struck hitbox. Only the server decides
 * whether damage landed, whether vanilla called crit and whether the target survived. */
public record InchStrike(int bearer,int victim,Vec3 entry,Vec3 travel,int flags) {
    public static final int WINDOW=32;
    private static final int CRITICAL=16, KILL=32, SILENT=64;
    private record Run(long time,int count) {}
    // One value per active fighter on the server thread, never persisted or sent on a miss.
    private static final Map<ServerPlayer,Run> RUNS=new WeakHashMap<>();

    public int rank() { return flags&15; }
    public boolean critical() { return (flags&CRITICAL)!=0; }
    public boolean lethal() { return (flags&KILL)!=0; }
    public boolean silent() { return (flags&SILENT)!=0; }

    public static void encode(InchStrike hit,FriendlyByteBuf buf) {
        buf.writeVarInt(hit.bearer);
        buf.writeVarInt(hit.victim);
        buf.writeDouble(hit.entry.x).writeDouble(hit.entry.y).writeDouble(hit.entry.z);
        buf.writeFloat((float)hit.travel.x).writeFloat((float)hit.travel.y).writeFloat((float)hit.travel.z);
        buf.writeByte(hit.flags);
    }

    public static InchStrike decode(FriendlyByteBuf buf) {
        return new InchStrike(buf.readVarInt(),buf.readVarInt(),
                new Vec3(buf.readDouble(),buf.readDouble(),buf.readDouble()),
                new Vec3(buf.readFloat(),buf.readFloat(),buf.readFloat()),buf.readUnsignedByte());
    }

    static void reset(Player p) {
        if(p instanceof ServerPlayer sp) RUNS.remove(sp);
    }

    static int rank(ServerPlayer p) {
        Run last=RUNS.get(p);
        long now=p.level().getGameTime();
        return last!=null && last.time<=now && now-last.time<=WINDOW ? last.count : 0;
    }

    public static Pending begin(Player actor,Entity part,LivingEntity victim,DamageSource source) {
        if(!(actor instanceof ServerPlayer p) || victim==null || !victim.isAlive() || victim==actor
                || source.getDirectEntity()!=p || !p.getMainHandItem().isEmpty()
                || !SpineBody.visible(p) || SpineBody.giant(p) || p.getVehicle() instanceof SpineProjection
                || !SpineBody.active(p)) return null;
        // Multipart bosses use the part actually struck. A turn during the attack packet
        // can move the crosshair off a valid target, in which case aim through its center.
        var box=part.getBoundingBox();
        var eye=p.getEyePosition();
        double reach=eye.distanceTo(box.getCenter())+box.getSize()*3+1;
        Vec3 end=eye.add(p.getLookAngle().scale(reach));
        if(box.clip(eye,end).isEmpty())
            end=eye.add(box.getCenter().subtract(eye).normalize().scale(reach));
        Vec3 entry=box.clip(eye,end).orElse(box.getCenter());
        Vec3 exit=box.clip(end,eye).orElse(box.getCenter());
        Vec3 delta=exit.subtract(entry);
        if(delta.lengthSqr()<.0025) delta=p.getLookAngle().scale(.08);
        return new Pending(p,victim,entry,delta,victim.getHealth(),victim.getAbsorptionAmount());
    }

    public record Pending(ServerPlayer player,LivingEntity target,Vec3 entry,Vec3 travel,
                          float health,float absorption) {
        /** Called only on a successful Entity.hurt, after totems, death vetoes and criticals. */
        public void confirm(boolean critical) {
            boolean killed=target.isDeadOrDying() || target.getRemovalReason()==Entity.RemovalReason.KILLED;
            if(!killed && target.getHealth()>=health && target.getAbsorptionAmount()>=absorption) return;
            int rank=Math.min(SpineForm.COUNT,rank(player)+1);
            RUNS.put(player,new Run(player.level().getGameTime(),rank));
            int flags=rank | (critical?CRITICAL:0) | (killed?KILL:0) | (player.isSilent()?SILENT:0);
            ModNetwork.sendToTracking(player,new InchStrike(player.getId(),target.getId(),entry,travel,flags));
        }
    }
}

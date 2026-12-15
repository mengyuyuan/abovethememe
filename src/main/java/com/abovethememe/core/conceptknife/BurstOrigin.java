package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Facts about the event that started a running burst. Never put these on
 * a paper. A new handoff starts a new event, retaining just the chosen role. */
record BurstOrigin(UUID partner, String dimension, BlockPos pos, Direction face, Vec3 impact, boolean meal) {
    static BurstOrigin event(LivingEntity actor,LivingEntity other) {
        return new BurstOrigin(other==null ? null : other.getUUID(),dimension(actor),null,null,null,false);
    }
    static BurstOrigin meal(LivingEntity eater,LivingEntity feeder) {
        return new BurstOrigin(feeder==eater || feeder==null ? null : feeder.getUUID(),dimension(eater),null,null,null,true);
    }
    static BurstOrigin step(LivingEntity visitor,BlockPos pos,Direction face) {
        return new BurstOrigin(null,dimension(visitor),pos.immutable(),face,null,false);
    }
    static BurstOrigin landing(LivingEntity actor,LivingEntity other,HitResult hit) {
        var block=hit instanceof BlockHitResult b ? b : null;
        return new BurstOrigin(other==null ? null : other.getUUID(),dimension(actor),
                block==null ? null : block.getBlockPos().immutable(),block==null ? null : block.getDirection(),
                hit.getLocation(),false);
    }

    private static String dimension(LivingEntity e) { return e.level().dimension().location().toString(); }

    boolean play(Part part,LivingEntity user,CompoundTag sample,ListTag rows,Item host,LivingEntity initial,int protection) {
        var level=(ServerLevel)user.level();
        boolean same=dimension.equals(dimension(user));
        int role=RecipientRoutes.mode(sample);
        LivingEntity other=initial!=null && initial.isAlive() && initial.level()==level ? initial : null;
        if (other==null && partner!=null && level.getEntity(partner) instanceof LivingEntity e && e.isAlive() && !e.isSpectator())
            other=e;
        if (impact==null && pos!=null && role==RecipientRoutes.OTHER && same && level.isLoaded(pos)) {
            var normal=Vec3.atLowerCornerOf(face.getNormal());
            other=UseGrants.first(level,user,Vec3.atCenterOf(pos).add(normal.scale(.501)),normal);
        }
        var kind=part.channel();
        HitResult contact=null;
        if (impact!=null && same) {
            if (face!=null) contact=new BlockHitResult(impact,face,pos,false);
            else if (other!=null) contact=new EntityHitResult(other,impact);
        }
        if (role==RecipientRoutes.ORIGINAL) {
            if (impact!=null) {
                if (!same || other==null && LandingGrants.needsTarget(kind,rows)) return true;
                if (kind.media()) for (int i=0;i<rows.size();i++) rows.getCompound(i).remove("self");
            } else if (other==null && partner!=null && !meal && LandingGrants.needsTarget(kind,rows)) return true;
            if (meal || other==null) other=user;
        }
        return HitEffects.pulse(kind,user,other,sample,rows,same ? impact : null,host,contact,protection);
    }

    void save(CompoundTag row) {
        var tag=new CompoundTag();
        if (partner!=null) tag.putUUID("partner",partner);
        tag.putString("dimension",dimension);
        if (meal) tag.putBoolean("meal",true);
        if (pos!=null) {
            tag.putLong("pos",pos.asLong());
            tag.putString("face",face.getName());
        }
        if (impact!=null) {
            tag.putDouble("x",impact.x);
            tag.putDouble("y",impact.y);
            tag.putDouble("z",impact.z);
        }
        row.put("event",tag);
    }
    static BurstOrigin load(CompoundTag row) {
        if (!row.contains("event")) return null;
        var tag=row.getCompound("event");
        var face=Direction.byName(tag.getString("face"));
        return new BurstOrigin(tag.hasUUID("partner") ? tag.getUUID("partner") : null,tag.getString("dimension"),
                face==null ? null : BlockPos.of(tag.getLong("pos")),face,
                tag.contains("x") ? new Vec3(tag.getDouble("x"),tag.getDouble("y"),tag.getDouble("z")) : null,
                tag.getBoolean("meal"));
    }
}

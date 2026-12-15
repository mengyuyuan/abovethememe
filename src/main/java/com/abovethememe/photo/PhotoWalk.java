package com.abovethememe.photo;

import com.abovethememe.capability.flat2d.*;
import com.abovethememe.core.dayun.Flat2dPhysicsHandler;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.phys.*;

import static com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.*;

/** Only crossing onto the face enters a print. Resting on it, including on return, is inert. */
public final class PhotoWalk {
    private PhotoWalk() {}

    public static void step(ServerPlayer p,IFlat2dCapability cap,BlockPos from,Direction side) {
        var m=Photos.current;
        if (m==null || p.level()==m.studio() || !p.isAlive() || p.isPassenger() || p.isSpectator()
                || !cap.is2d() || cap.getSurfaceMode()!=SURFACE_CLING) return;
        var support=cap.getAttachedBlockPos();
        var face=cap.getAttachedFace();
        if (support==null || face==null || (support.equals(from) && face==side)) return;
        var pos=support.relative(face);
        if (pos.distToCenterSqr(p.position())>4 || !p.level().hasChunkAt(pos)) return;
        for (var frame:p.serverLevel().getEntitiesOfClass(ItemFrame.class,new AABB(pos))) {
            if (frame.getDirection()==face && pos.equals(frame.blockPosition()) && enter(m,p,cap,frame)) return;
        }
    }

    static boolean enter(Photos m,ServerPlayer p,IFlat2dCapability cap,ItemFrame frame) {
        var f=m.album.get(PhotoCatalog.id(frame.getItem()));
        if (f==null || f.flat() || f.suppressed>m.now()) return false;
        var face=frame.getDirection();
        var support=frame.blockPosition().relative(face.getOpposite());
        boolean riding=cap.getSurfaceMode()==SURFACE_CLING && face==cap.getAttachedFace()
                && support.equals(cap.getAttachedBlockPos());
        m.enter(p,f,null,false);
        if (m.inside(p)!=f) return false;
        if (riding) {
            var ticket=p.getPersistentData().getCompound(Photos.RETURN);
            ticket.putUUID("Frame",frame.getUUID());
            ticket.putLong("Support",support.asLong());
            ticket.putString("Face",face.getName());
        }
        frame.level().playSound(null,frame.blockPosition(),SoundEvents.BOOK_PAGE_TURN,SoundSource.PLAYERS,.46f,.95f);
        return true;
    }

    record Perch(PhotoExits.Point at,BlockPos support,Direction face) {
        void restore(ServerPlayer p) {
            if (p.level()!=at.level() || p.position().distanceToSqr(at.pos())>1) return;
            var cap=Flat2dCapabilityProvider.get(p).orElse(null);
            if (cap==null || !cap.is2d() || cap.getSurfaceMode()!=STANDING_PAPER) return;
            cap.setSurfaceMode(SURFACE_CLING);
            if (!Flat2dPhysicsHandler.landOnFace(p,cap,support,face)) cap.setSurfaceMode(STANDING_PAPER);
        }
    }

    // A high frame may have no walkable floor. Keep its wall anchor separate from the physical paper's exit.
    static Perch home(ServerPlayer p,Photo f,CompoundTag ticket) {
        if (f==null || !ticket.hasUUID("Frame")) return null;
        var cap=Flat2dCapabilityProvider.get(p).orElse(null);
        if (cap==null || !cap.is2d()) return null;
        var dim=ResourceLocation.tryParse(ticket.getString("Dim"));
        var face=Direction.byName(ticket.getString("Face"));
        var support=BlockPos.of(ticket.getLong("Support"));
        if (dim==null || face==null) return null;
        var level=p.getServer().getLevel(ResourceKey.create(Registries.DIMENSION,dim));
        if (level==null || level.dimension()==Photos.STUDIO || !level.getWorldBorder().isWithinBounds(support)
                || !(level.getEntity(ticket.getUUID("Frame")) instanceof ItemFrame frame) || !frame.isAlive()
                || frame.getDirection()!=face || !frame.blockPosition().equals(support.relative(face))
                || !f.id.equals(PhotoCatalog.id(frame.getItem()))) return null;
        var at=Flat2dPhysicsHandler.clingLanding(p,cap,level,support,face);
        return at==null?null:new Perch(new PhotoExits.Point(level,at),support,face);
    }
}

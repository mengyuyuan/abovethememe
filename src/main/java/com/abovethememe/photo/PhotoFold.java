package com.abovethememe.photo;

import com.abovethememe.capability.flat2d.*;
import com.abovethememe.core.dayun.Flat2dPhysicsHandler;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import static com.abovethememe.capability.flat2d.IFlat2dCapability.SurfaceMode.*;

/** Visual state only. No movement, ownership, real attachment or surface coordinates on playback. */
public final class PhotoFold {
    static final String KEY="PaperPose";
    public static void changed(LivingEntity e) {
        var history=PhotoCues.recording(e.level());
        if (history!=null) history.changedLooks.add(e.getUUID());
    }
    static int capture(LivingEntity actor) {
        var cap=Flat2dCapabilityProvider.existing(actor);
        if (cap==null || !cap.is2d()) return 0;
        var face=cap.getAttachedFace();
        int bits=1+cap.getSurfaceMode().ordinal() | (face==null?Direction.UP:face).get3DDataValue()<<3;
        if (cap.getSurfaceMode()==WALL_SPLAT) bits|=Mth.clamp(cap.getSplatTicks(),0,63)<<6;
        if (actor instanceof ServerPlayer player && !actor.isPassenger() && cap.getSurfaceMode()==STANDING_PAPER) {
            if (Flat2dPhysicsHandler.onPaperWater(player)) bits|=1<<12;
            else if (!player.onGround() && !player.getAbilities().flying) {
                var tag=player.getPersistentData();
                long glide=tag.getLong("abovethememe:f2d_last_glide_tick");
                if (tag.getBoolean("abovethememe:flat2d_paper_dive") ||
                        glide>0 && player.level().getGameTime()-glide<=2) bits|=2<<12;
            }
        }
        return bits;
    }
    static void write(CompoundTag row,int bits) {
        if (bits!=0) row.putInt(KEY,bits);
    }
    static int read(CompoundTag row) {
        int bits=row.getInt(KEY);
        int mode=bits&7;
        if (mode==0 || mode>4 || (bits>>3&7)>5 || bits>>>12>2 || mode!=1 && bits>>>12!=0) return 0;
        return bits;
    }
    static IFlat2dCapability display(int bits) {
        if (bits==0) return null;
        var view=new Flat2dCapabilityImpl();
        view.set2d(true);
        view.setSurfaceMode(IFlat2dCapability.SurfaceMode.fromOrdinal((bits&7)-1));
        view.setAttachedFace(Direction.from3DDataValue(bits>>3&7));
        view.setSplatTicks(bits>>6&63);
        return view;
    }
}

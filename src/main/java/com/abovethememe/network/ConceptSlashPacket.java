package com.abovethememe.network;

import com.abovethememe.client.ClientHooks;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class ConceptSlashPacket {
    public static final int STYLE_SPATIAL_CLEAVE = 0;
    public static final int STYLE_BISECT_EXECUTION = 1;
    public static final int STYLE_RULE_SEVER = 2;
    public static final int STYLE_TIME_FREEZE = 3;
    public static final int STYLE_SPACE_FOLD = 4;
    public static final int STYLE_WORLD_LAW_CUT = 5;
    public static final int STYLE_DRAGON_LIGHTNING_BEAM = 6;
    public static final int STYLE_WITHER_TRACTOR_BEAM = 7;
    public static final int STYLE_DRAGON_FIRE_BREATH = 8;
    public static final int STYLE_DRAGON_ICE_BREATH = 9;
    public static final int STYLE_IAF_HYDRA_BREATH = 10;
    public static final int STYLE_IAF_SERPENT_BUBBLE = 11;
    public static final int STYLE_GUARDIAN_LASER = 12;

    private final double x, y, z;
    private final float dirX, dirY, dirZ;
    private final float nx, ny, nz;
    private final float radius;
    private final int colorArgb;
    private final int style;

    public ConceptSlashPacket(double x, double y, double z,
                              float dirX, float dirY, float dirZ,
                              float nx, float ny, float nz,
                              float radius, int colorArgb) {
        this(x, y, z, dirX, dirY, dirZ, nx, ny, nz, radius, colorArgb, STYLE_SPATIAL_CLEAVE);
    }

    public ConceptSlashPacket(double x, double y, double z,
                              float dirX, float dirY, float dirZ,
                              float nx, float ny, float nz,
                              float radius, int colorArgb, int style) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.dirX = dirX;
        this.dirY = dirY;
        this.dirZ = dirZ;
        this.nx = nx;
        this.ny = ny;
        this.nz = nz;
        this.radius = radius;
        this.colorArgb = colorArgb;
        this.style = style;
    }

    public int style() {
        return style;
    }

    void recordOnFilm(net.minecraft.world.entity.Entity anchor) {
        com.abovethememe.photo.PhotoBlade.arc(anchor,new net.minecraft.world.phys.Vec3(x,y,z),
                new net.minecraft.world.phys.Vec3(dirX,dirY,dirZ),new net.minecraft.world.phys.Vec3(nx,ny,nz),radius,colorArgb,style);
    }

    public static void encode(ConceptSlashPacket msg, FriendlyByteBuf buf) {
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeFloat(msg.dirX);
        buf.writeFloat(msg.dirY);
        buf.writeFloat(msg.dirZ);
        buf.writeFloat(msg.nx);
        buf.writeFloat(msg.ny);
        buf.writeFloat(msg.nz);
        buf.writeFloat(msg.radius);
        buf.writeInt(msg.colorArgb);
        buf.writeVarInt(msg.style);
    }

    public static ConceptSlashPacket decode(FriendlyByteBuf buf) {
        return new ConceptSlashPacket(
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readFloat(), buf.readInt(),
                buf.readVarInt()
        );
    }

    public static void handle(ConceptSlashPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                ClientHooks.spawnConceptSlash(msg.x, msg.y, msg.z, msg.dirX, msg.dirY, msg.dirZ,
                        msg.nx, msg.ny, msg.nz, msg.radius, msg.colorArgb, msg.style)
        ));
        ctx.get().setPacketHandled(true);
    }
}

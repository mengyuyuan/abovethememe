package com.abovethememe.network;

import com.abovethememe.client.vfx.RuleEchoRenderer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Cosmetic, server to nearby clients only. Never transfer effect payloads, NBT or player text. */
public record RuleEchoPacket(int mode, ResourceLocation source, Vec3 center, Vec3 direction, float radius, int rgb) {
    public static final int EXTRACT = 0, GRAFT = 1, CAST = 2, BRUSH = 3;
    public static final int MAX_ID = 160;
    private static final ResourceLocation FALLBACK = ResourceLocation.fromNamespaceAndPath("abovethememe", "rule");

    public RuleEchoPacket {
        if (mode < EXTRACT || mode > BRUSH) mode = EXTRACT;
        if (source == null || source.toString().length() > MAX_ID) source = FALLBACK;
        if (!valid(center)) center = Vec3.ZERO;
        if (!valid(direction) || direction.lengthSqr() < 1.0e-6) direction = new Vec3(0, 0, 1);
        else direction = direction.normalize();
        radius = Float.isFinite(radius) ? Math.max(0.35f, Math.min(radius, 3.5f)) : 1f;
        rgb &= 0xFFFFFF;
    }

    private static boolean valid(Vec3 v) {
        return v != null && Math.abs(v.x) <= 3.1e7 && Math.abs(v.y) <= 3.1e7 && Math.abs(v.z) <= 3.1e7;
    }

    public static void encode(RuleEchoPacket p, FriendlyByteBuf out) {
        out.writeByte(p.mode);
        out.writeUtf(p.source.toString(), MAX_ID);
        out.writeDouble(p.center.x).writeDouble(p.center.y).writeDouble(p.center.z);
        out.writeFloat((float)p.direction.x).writeFloat((float)p.direction.y).writeFloat((float)p.direction.z);
        out.writeFloat(p.radius).writeInt(p.rgb);
    }

    public static RuleEchoPacket decode(FriendlyByteBuf in) {
        return new RuleEchoPacket(in.readUnsignedByte(), ResourceLocation.tryParse(in.readUtf(MAX_ID)),
                new Vec3(in.readDouble(), in.readDouble(), in.readDouble()),
                new Vec3(in.readFloat(), in.readFloat(), in.readFloat()), in.readFloat(), in.readInt());
    }

    public static void handle(RuleEchoPacket p, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> RuleEchoRenderer.accept(p)));
        ctx.get().setPacketHandled(true);
    }
}

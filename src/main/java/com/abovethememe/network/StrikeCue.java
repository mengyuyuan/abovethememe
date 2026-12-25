package com.abovethememe.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** The server sends two small cues. All intermediate poses come from the installed renderer. */
public record StrikeCue(int actor, ResourceLocation source, String name, Vec3 origin, float yaw, long start, boolean cancel) {
    public StrikeCue stop() { return new StrikeCue(actor,source,name,origin,yaw,start,true); }
    public static void encode(StrikeCue event, FriendlyByteBuf out) {
        out.writeVarInt(event.actor);
        out.writeUtf(event.source.toString(), 192);
        out.writeUtf(event.name, 96);
        out.writeDouble(event.origin.x).writeDouble(event.origin.y).writeDouble(event.origin.z);
        out.writeFloat(event.yaw).writeLong(event.start).writeBoolean(event.cancel);
    }
    public static StrikeCue decode(FriendlyByteBuf in) {
        return new StrikeCue(in.readVarInt(),ResourceLocation.tryParse(in.readUtf(192)),in.readUtf(96),
                new Vec3(in.readDouble(),in.readDouble(),in.readDouble()),in.readFloat(),in.readLong(),in.readBoolean());
    }
}

package com.abovethememe.network;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class CastStolenSkillPacket {
    private final boolean cycleOnly;

    public CastStolenSkillPacket(boolean cycleOnly) {
        this.cycleOnly = cycleOnly;
    }

    public static void encode(CastStolenSkillPacket msg, FriendlyByteBuf buf) {
        buf.writeBoolean(msg.cycleOnly);
    }

    public static CastStolenSkillPacket decode(FriendlyByteBuf buf) {
        return new CastStolenSkillPacket(buf.readBoolean());
    }

    public static void handle(CastStolenSkillPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer sp = ctx.get().getSender();
            if (sp != null && sp.isAlive() && !sp.isSpectator()) {
                if (msg.cycleOnly) {
                    long now = sp.serverLevel().getGameTime();
                    if (now < sp.getPersistentData().getLong("abovethememe:cycle_skill_cd")) {
                        return;
                    }
                    sp.getPersistentData().putLong("abovethememe:cycle_skill_cd", now + 3L);
                } else if (WorldConceptHandler.isInsideActiveTimeStop(sp.serverLevel(), sp)
                        || SeveredCapabilityProvider.get(sp).map(c -> c.getTimeFreezeTicks() > 0).orElse(false)) {
                    return;
                }
                NativeMobMechanicEngine.castActiveSkill(sp, msg.cycleOnly);
            }
        });
        ctx.get().setPacketHandled(true);
    }
}

package com.abovethememe.client;

import com.abovethememe.core.conceptknife.ContactBehavior;
import com.abovethememe.network.ContactMotionPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Block;

/** Called on the rendering thread only, after the packet's client distribution guard. */
public final class ClientContactMotion {
    private ClientContactMotion() {}

    public static void receive(ContactMotionPacket msg) {
        var mc = Minecraft.getInstance();
        if (!msg.matches(mc.player) || mc.player.level()!=mc.level) return;
        ContactBehavior.clientMotion(mc.player,msg.pos(),Block.stateById(msg.stateId()),msg.stuck());
    }
}

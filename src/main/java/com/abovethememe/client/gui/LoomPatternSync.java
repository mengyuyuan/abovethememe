package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.LoomSession;
import com.abovethememe.network.LoomPatternsPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.LoomMenu;

public final class LoomPatternSync {
    private LoomPatternSync() {}

    public static void receive(LoomPatternsPacket msg) {
        var player=Minecraft.getInstance().player;
        if (player!=null && player.containerMenu instanceof LoomMenu loom && loom.containerId==msg.menu())
            LoomSession.of(loom).receive(msg.ids());
    }
}

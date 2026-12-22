package com.abovethememe.client;

import com.abovethememe.client.slice.PaperPlayer;
import com.abovethememe.entity.InkFigure;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import java.util.*;

/** Capture only the already loaded skin handle. By the time a figure is drawn the
 * server may already have removed that person from the tab list. */
public final class InkPortrait {
    private InkPortrait() {}
    private static final ResourceLocation MARBLE=ResourceLocation.fromNamespaceAndPath("abovethememe","textures/entity/ink_statue.png");
    private static final Map<ClientLevel,Map<UUID,ResourceLocation>> faces=new WeakHashMap<>();
    private static int sampled;
    public static void remember(Minecraft mc) {
        if (mc.level==null || mc.player==null || sampled==mc.player.tickCount || mc.player.tickCount%10!=0) return;
        sampled=mc.player.tickCount;
        var here=faces.computeIfAbsent(mc.level,level->new HashMap<>());
        for (var player:mc.level.players()) here.put(player.getUUID(),PaperPlayer.surface(player));
    }
    static ResourceLocation texture(InkFigure entity) {
        if (entity.stone()) return MARBLE;
        var here=faces.get(Minecraft.getInstance().level);
        return here==null?null:here.get(entity.portrait());
    }
}

package com.abovethememe.photo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.List;

/** A local view into cards already supplied by this world. Never opens an album file or sends a cover. */
public final class ArchivePrints {
    private ArchivePrints() {}

    public static List<CompoundTag> mine() {
        var player=Minecraft.getInstance().player;
        if(player==null) return List.of();
        var out=new ArrayList<CompoundTag>();
        for(var held:player.getHandSlots()) {
            var id=PhotoCatalog.id(held);
            if(id==null) continue;
            var card=PhotoCatalog.cards.get(id);
            if(card!=null && card.getByteArray("Cover").length==PhotoCatalog.BYTES && !out.contains(card))
                out.add(card);
        }
        String name=player.getGameProfile().getName();
        for(var card:PhotoCatalog.cards.values()) {
            if(card.getBoolean("Recycled") || !name.equals(card.getString("Author")) || card.getByteArray("Cover").length!=PhotoCatalog.BYTES) continue;
            if((out.isEmpty() || out.get(0)!=card) && (out.size()<2 || out.get(1)!=card)) out.add(card);
        }
        return List.copyOf(out);
    }

    public static void show(GuiGraphics g,CompoundTag card,int x,int y,int w,int h) {
        Viewer.cover(g,card,x,y,w,h);
    }
}

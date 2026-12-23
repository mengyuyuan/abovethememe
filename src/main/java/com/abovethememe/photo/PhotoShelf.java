package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** Client-only view over the current server's index. Never loads a photo world to build the grid. */
public interface PhotoShelf {
    boolean above$albumOpen();
    void above$refreshPhotos();

    static void folder() { Viewer.folder(); }
    static void album() {
        var mc=Minecraft.getInstance();
        mc.setScreen(new PhotoAlbumScreen(mc.screen));
        Viewer.send("scan",new CompoundTag());
    }
    static boolean hasCaption(ItemStack stack) {
        return stack.getItem() instanceof PhotoPaper && PhotoCatalog.cards.containsKey(PhotoCatalog.id(stack));
    }
    static void populate(CreativeModeInventoryScreen screen,String input) {
        var menu=screen.getMenu();
        menu.items.clear();
        String term=input.strip().toLowerCase(Locale.ROOT);
        PhotoCatalog.cards.values().stream()
                .filter(c->!c.getBoolean("Recycled"))
                .filter(c->c.getString("Title").toLowerCase(Locale.ROOT).contains(term)
                        || c.getString("Author").toLowerCase(Locale.ROOT).contains(term))
                .sorted(Comparator.comparing((CompoundTag c)->c.getString("Date"))
                        .thenComparingLong(c->c.getLong("Taken")).reversed().thenComparing(c->c.getUUID("Id")))
                .forEach(c->menu.items.add(PhotoCatalog.paper(c)));
        if (menu.items.isEmpty() && term.isEmpty()) menu.items.add(new ItemStack(ModItems.MEMORY_CAMERA.get()));
        menu.scrollTo(0);
    }
    static int tint(CompoundTag c) {
        return c.contains("Waiting")?0xffb0563d:c.getBoolean("Imprint")?0xffc89139:
                c.getBoolean("Ordinary")?0xff795d49:0xff669893;
    }
    static void caption(GuiGraphics g,CreativeModeInventoryScreen screen,CompoundTag c,int slotX) {
        var font=Minecraft.getInstance().font;
        int left=screen.getGuiLeft(),right=left+screen.getXSize();
        int w=Math.min(158,g.guiWidth()/2-12);
        int x=left>=w+8?left-w-6:right+w+8<=g.guiWidth()?right+6:
                slotX<g.guiWidth()/2?g.guiWidth()-w-4:4;
        int y=Math.max(3,Math.min(g.guiHeight()-149,screen.getGuiTop()));
        int ink=0xff392d24,muted=0xff655747;
        String title=c.getString("Title"),author=c.getString("Author");
        int tick=(c.getInt("DayTime")+6000)%24000;
        String moment=c.contains("DayTime")?String.format(Locale.ROOT,"  %02d:%02d",tick/1000,tick%1000*60/1000):"";
        String date=c.getString("Date")+moment;
        String kind=PhotoCatalog.kind(c);
        String time=c.getBoolean("Ordinary")?kind:PhotoScreen.stamp(-c.getInt("Before"))+" / "+PhotoScreen.stamp(c.getInt("End"));
        g.pose().pushPose();
        try {
            g.pose().translate(0,0,600);
            g.fill(x+2,y+3,x+w+2,y+147,0x660b0e10);
            g.fill(x,y,x+w,y+144,0xfff4ecda);
            g.fill(x,y,x+w,y+2,tint(c));
            g.fill(x+5,y+6,x+w-5,y+78,0xff292725);
            Viewer.cover(g,c,x+(w-128)/2,y+6,128,72);
            if (font.width(title)>w-12) {
                int suffix=title.lastIndexOf("  #");
                String tail=suffix>0 && font.width(title.substring(suffix))<w/2?title.substring(suffix):"";
                title=font.plainSubstrByWidth(title,w-12-font.width("…"+tail))+"…"+tail;
            }
            g.drawString(font,title,x+6,y+83,ink,false);
            g.drawString(font,font.plainSubstrByWidth(author,w-16-font.width(kind)),x+6,y+96,muted,false);
            g.drawString(font,kind,x+w-6-font.width(kind),y+96,ink,false);
            g.fill(x+6,y+108,x+w-6,y+109,0xffcabda6);
            if (c.contains("Waiting")) {
                g.drawString(font,font.plainSubstrByWidth(c.getString("Waiting"),w-12),x+6,y+114,0xff994127,false);
                g.drawString(font,"右键查看缺少的内容",x+6,y+128,muted,false);
            } else {
                g.drawString(font,font.plainSubstrByWidth(date,w-12),x+6,y+114,muted,false);
                g.drawString(font,time,x+6,y+128,ink,false);
                String mark=c.getInt("TakeCount")>1?c.getInt("TakeCount")+" 次曝光":
                        c.getInt("After")>c.getInt("End")?"显影中":"";
                if (!mark.isEmpty() && font.width(mark)+font.width(time)<w-14)
                    g.drawString(font,mark,x+w-6-font.width(mark),y+128,muted,false);
            }
        } finally { g.pose().popPose(); }
    }
}

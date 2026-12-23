package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;

public final class PhotoCatalog {
    static final int WIDTH=128, HEIGHT=72, BYTES=WIDTH*HEIGHT*2;
    static final Map<UUID,CompoundTag> cards=new LinkedHashMap<>();
    public static UUID id(ItemStack stack) {
        if (stack==null || stack.isEmpty()) return null;
        var t=PhotoPort.tag(stack);
        if (t.hasUUID(PhotoMounts.WINDOW)) return t.getUUID(PhotoMounts.WINDOW);
        if (!(stack.getItem() instanceof PhotoPaper) || t.getBoolean(PhotoMounts.REMOVED)) return null;
        return t.hasUUID("Photo")?t.getUUID("Photo"):null;
    }
    static String kind(CompoundTag card) {
        if (card.contains("Waiting")) return "待补齐";
        if (card.getBoolean("Ordinary")) return "普通底片";
        return switch (card.getString("Mode")) {
            case "record" -> "记录";
            case "seal" -> "封印";
            case "mixed" -> "混合曝光";
            default -> card.getBoolean("Imprint")?"定格合影":"活动相片";
        };
    }
    static ItemStack paper(CompoundTag t) {
        ItemStack stack=new ItemStack(ModItems.LIVING_PHOTO.get());
        PhotoPort.edit(stack).putUUID("Photo",t.getUUID("Id"));
        PhotoPort.name(stack,Component.literal(t.getString("Title")));
        return stack;
    }
    public static void fill(CreativeModeTab.Output out) {
        boolean empty=true;
        for (var t:cards.values()) if (!t.getBoolean("Recycled")) {
            out.accept(paper(t));
            empty=false;
        }
        if (empty) out.accept(ModItems.MEMORY_CAMERA.get(),CreativeModeTab.TabVisibility.PARENT_TAB_ONLY);
    }
}

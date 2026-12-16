package com.abovethememe.photo;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/** Infer a visible hand movement only when both sides of an open chest agree.
 * Counts stay in memory just for this menu. No slot data or item tags go to film. */
final class PhotoHands {
    private record Counts(Map<Item,Integer> box,Map<Item,Integer> player) {}
    private record Motion(BlockPos chest,Item item,boolean taking,long tick) {}
    private int menuId=-1;
    private Counts previous;
    private Motion motion;

    private static void count(Map<Item,Integer> totals,ItemStack stack) {
        if (!stack.isEmpty()) totals.merge(stack.getItem(),stack.getCount(),Integer::sum);
    }

    private static Counts counts(ServerPlayer player,ChestMenu menu) {
        var box=new LinkedHashMap<Item,Integer>();
        Container c=menu.getContainer();
        for (int i=0;i<c.getContainerSize();i++) count(box,c.getItem(i));
        var bag=new LinkedHashMap<Item,Integer>();
        for (var stack:player.getInventory().items) count(bag,stack);
        count(bag,player.getOffhandItem());
        count(bag,menu.getCarried());
        return new Counts(box,bag);
    }

    static BlockPos position(ServerPlayer p,ChestMenu menu,BlockPos clicked) {
        if (p.level().dimension()!=Level.OVERWORLD) return null;
        var inventory=menu.getContainer();
        if (inventory instanceof ChestBlockEntity chest && chest.getLevel()==p.level()) return chest.getBlockPos();
        if (clicked!=null && inventory instanceof net.minecraft.world.CompoundContainer both &&
                p.level().hasChunkAt(clicked) && p.level().getBlockEntity(clicked) instanceof ChestBlockEntity half &&
                both.contains(half)) return clicked;
        return null;
    }

    void observe(ServerPlayer p,ChestMenu menu,BlockPos pos,long now) {
        var next=counts(p,menu);
        if (previous==null || menuId!=menu.containerId) record(p,pos,now,"Open",0);
        if (previous!=null && menuId==menu.containerId) {
            var items=new LinkedHashSet<>(previous.box.keySet());
            items.addAll(next.box.keySet());
            for (var item:items) {
                int taken=previous.box.getOrDefault(item,0)-next.box.getOrDefault(item,0);
                if (taken==0) continue;
                int received=next.player.getOrDefault(item,0)-previous.player.getOrDefault(item,0);
                if (Integer.signum(taken)==Integer.signum(received)) {
                    motion=new Motion(pos.immutable(),item,taken>0,now);
                    record(p,pos,now,taken>0?"Take":"Store",Math.min(Math.abs(taken),Math.abs(received)));
                    break;
                }
            }
        }
        previous=next;
        menuId=menu.containerId;
    }

    private static void record(ServerPlayer player,BlockPos pos,long tick,String kind,int quantity) {
        var history=PhotoCues.recording(player.level());
        if (history==null || player.isInvisible() || player.isSpectator()) return;
        var event=PhotoCues.at(kind,net.minecraft.world.phys.Vec3.atCenterOf(pos));
        event.putUUID("Actor",player.getUUID());
        if (quantity>0) event.putInt("N",quantity);
        history.cue(tick,event);
    }
    void close() { previous=null; menuId=-1; }
    boolean write(CompoundTag frame,long tick) {
        if (motion!=null) {
            long age=tick-motion.tick;
            if (age<0 || age>12) motion=null;
            else {
                frame.putString("Exchange",BuiltInRegistries.ITEM.getKey(motion.item).toString());
                frame.putLong("ExchangeAt",motion.chest.asLong());
                frame.putBoolean("Taking",motion.taking);
                frame.putInt("Reach",(int)age);
            }
        }
        return previous!=null || motion!=null;
    }
}

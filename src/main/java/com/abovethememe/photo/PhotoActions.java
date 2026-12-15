package com.abovethememe.photo;

import com.abovethememe.config.ServerConfig;
import com.abovethememe.network.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import java.io.IOException;
import java.util.*;

public final class PhotoActions {
    private static final Map<ServerPlayer,Long> delayed=new WeakHashMap<>();
    private record Exposure(ItemStack camera,boolean timed,Photo append,long expiry,byte[] pixels) {}
    private static final Map<ServerPlayer,Exposure> pending=new WeakHashMap<>();
    static void begin(ServerPlayer p,ItemStack camera,boolean timed,Photo append) {
        pending.put(p,new Exposure(camera,timed,append,Photos.current.now()+16,new byte[4*PhotoCatalog.BYTES]));
        send(p,"expose",new CompoundTag());
    }
    private static void expose(ServerPlayer p,CompoundTag n) {
        Exposure request=pending.get(p);
        if (request==null) return;
        int part=n.getInt("Part");
        byte[] stripe=n.getByteArray("Pixels");
        if (part<0 || part>3 || stripe.length!=PhotoCatalog.BYTES) return;
        System.arraycopy(stripe,0,request.pixels,part*stripe.length,stripe.length);
        if (part==3) finish(p,request,true);
    }
    private static void finish(ServerPlayer p,Exposure r,boolean ready) {
        pending.remove(p);
        if ((p.getMainHandItem()==r.camera || p.getOffhandItem()==r.camera) && PhotoCuts.camera(r.camera))
            Photos.current.shoot(p,r.camera,r.timed,r.append,ready?r.pixels:null);
    }
    static void tick(ServerPlayer p) {
        var exposure=pending.get(p);
        if (exposure!=null && exposure.expiry<=Photos.current.now()) finish(p,exposure,false);
        Long t=delayed.get(p);
        if (t!=null && Photos.current.now()>=t) {
            delayed.remove(p);
            if (PhotoCuts.camera(p.getMainHandItem()))
                begin(p,p.getMainHandItem(),true,null);
        }
    }
    static void send(ServerPlayer p,String op,CompoundTag n) {
        ModNetwork.sendToPlayer(p,new PhotoPacket(op,n));
    }
    static void card(ServerPlayer p,Photo f) {
        send(p,"card",f.card());
        send(p,"refresh",new CompoundTag());
    }
    static void open(ServerPlayer p,ItemStack paper) {
        if (Photos.current==null) return;
        Photo f=Photos.current.inside(p);
        if (f==null) f=Photos.current.album.get(PhotoCatalog.id(paper));
        if (f==null) { Photos.message(p,"未找到这张底片"); return; }
        Photos.current.watch(p,f);
        CompoundTag n=f.card();
        if (f.data.getByteArray("Print").length==4*PhotoCatalog.BYTES) n.put("Print",f.data.get("Print"));
        n.putBoolean("Inside",Photos.current.inside(p)==f);
        send(p,"show",n);
    }
    static void settings(ServerPlayer p) {
        var n=new CompoundTag();
        n.putInt("Before",Photos.minutes(p,true));
        n.putInt("After",Photos.minutes(p,false));
        n.putInt("Available",Photos.current.history.age);
        n.putInt("MaxB",ServerConfig.PHOTO_MAX_BEFORE.get());
        n.putInt("MaxA",ServerConfig.PHOTO_MAX_AFTER.get());
        n.putBoolean("CanSet",ServerConfig.PHOTO_SELECT.get());
        n.putBoolean("Append",PhotoCatalog.id(p.getOffhandItem())!=null);
        send(p,"settings",n);
    }
    static int command(ServerPlayer player,String operation) {
        Photos manager=Photos.current;
        if (manager==null) return 0;
        Photo f=manager.inside(player);
        if (f==null) { Photos.message(player,"请先进入要操作的照片"); return 0; }
        switch (operation) {
            case "reset" -> manager.reset(f);
            case "exit" -> manager.leave(player,f);
            case "time" -> open(player,ItemStack.EMPTY);
            default -> { return 0; }
        }
        return 1;
    }
    public static void request(ServerPlayer p,String op,CompoundTag n) {
        Photos m=Photos.current;
        if (m==null || m.server!=p.getServer() || !p.isAlive()) return;
        if (op.equals("cover")) { expose(p,n); return; }
        if (op.equals("touch")) { Finger.touch(p,n.getInt("Target")); return; }
        if (op.equals("scan")) {
            if (!m.server.isDedicatedServer() && m.album.scan()) m.album.sync(p);
            return;
        }
        var hand=p.getMainHandItem();
        if (PhotoCuts.camera(hand)) {
            switch (op) {
                case "settings" -> { settings(p); return; }
                case "set" -> {
                    if (ServerConfig.PHOTO_SELECT.get()) {
                        p.getPersistentData().putInt("OobBefore",Math.max(0,Math.min(n.getInt("Before"),ServerConfig.PHOTO_MAX_BEFORE.get())));
                        p.getPersistentData().putInt("OobAfter",Math.max(0,Math.min(n.getInt("After"),ServerConfig.PHOTO_MAX_AFTER.get())));
                    }
                    return;
                }
                case "timer" -> { delayed.put(p,m.now()+60); Photos.message(p,"三秒后合影"); return; }
                case "append" -> {
                    var old=m.album.get(PhotoCatalog.id(p.getOffhandItem()));
                    if (old!=null && !old.flat() && old.suppressed<=m.now()) begin(p,hand,false,old);
                    return;
                }
            }
        }
        Photo inside=m.inside(p);
        if (op.equals("inside")) { if (inside!=null) open(p,hand); return; }
        if (!n.hasUUID("Id")) return;
        UUID id=n.getUUID("Id");
        if (inside==null && !id.equals(PhotoCatalog.id(hand)) && !id.equals(PhotoCatalog.id(p.getOffhandItem()))) return;
        Photo f=inside!=null?inside:m.album.get(id);
        if (f==null || !id.equals(f.id)) return;
        if (op.equals("enter") || op.equals("seek") || op.equals("play") || op.equals("view")) m.watch(p,f);
        if (op.equals("export")) {
            try {
                Scene.store(f,m.studio());
                var file=m.album.export(f);
                p.sendSystemMessage(net.minecraft.network.chat.Component.literal("已导出到 config/abovethememe/photos/exported/"+file.getFileName()));
            } catch (IOException e) {
                com.abovethememe.AboveTheMemeMod.LOGGER.warn("Unable to export photo {}",f.id,e);
                Photos.message(p,"照片包写入失败，请查看日志");
            }
            return;
        }
        if (f.flat() || f.suppressed>m.now()) return;
        switch (op) {
            case "enter" -> { if (inside==null) m.enter(p,f,null,false); }
            case "leave" -> { if (inside==f) m.leave(p,f); }
            case "seek" -> { f.playing=false; m.seek(f,n.getInt("Time")); }
            case "play" -> {
                if (!f.playing && f.time==f.end && f.before()>0) m.seek(f,-f.before());
                f.playing=!f.playing;
            }
            case "suppress" -> Finger.freeze(p,f);
        }
    }
}

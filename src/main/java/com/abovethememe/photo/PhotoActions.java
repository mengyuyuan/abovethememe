package com.abovethememe.photo;

import com.abovethememe.config.ServerConfig;
import com.abovethememe.network.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import java.util.*;

public final class PhotoActions {
    private static final net.minecraft.server.level.TicketType<UUID> APPROACH=
            net.minecraft.server.level.TicketType.create("abovethememe:photo_approach",java.util.Comparator.<UUID>naturalOrder(),30);
    private record Timer(long due,PhotoLens lens,net.minecraft.world.entity.item.ItemEntity stand,byte[] pixels) {}
    private static final Map<ServerPlayer,Map<UUID,Integer>> panes=new WeakHashMap<>();
    private static ServerPlayer holder(ServerPlayer viewer,CompoundTag request,UUID id) {
        if (!(viewer.level().getEntity(request.getInt("Holder")) instanceof ServerPlayer player)
                || !player.isAlive() || !id.equals(PhotoCatalog.id(player.getMainHandItem()))
                || player!=viewer && (player.isSpectator() || player.isInvisibleTo(viewer)
                || player.distanceToSqr(viewer)>196 || !viewer.hasLineOfSight(player))) return null;
        var seen=panes.computeIfAbsent(viewer,k->new HashMap<>());
        seen.values().removeIf(t->viewer.tickCount-t>=2);
        if (seen.size()>=8 || seen.putIfAbsent(id,viewer.tickCount)!=null) return null;
        return player;
    }
    private static final Map<ServerPlayer,Timer> delayed=new WeakHashMap<>();
    private record Exposure(net.minecraft.server.level.ServerLevel world,ItemStack camera,boolean timed,UUID append,long expiry,byte[] pixels,PhotoLens lens,UUID request,BitSet parts) {}
    private static final Map<ServerPlayer,Exposure> pending=new WeakHashMap<>();
    // A sleeping print can leave the active album between shutter and the last image packet.
    static Photo appendTarget(Album album,UUID id,ItemStack offhand,long now) {
        if (id==null || !id.equals(PhotoCatalog.id(offhand))) return null;
        var live=album.get(id);
        return live==null || live.flat() || live.suppressed>now?null:live;
    }
    static void begin(ServerPlayer p,ItemStack camera,boolean timed,UUID append) {
        if (p.level().dimension()==Photos.STUDIO) { Photos.message(p,"请在相片外取景"); return; }
        var request=UUID.randomUUID();
        pending.put(p,new Exposure(p.serverLevel(),camera,timed,append,Photos.current.now()+30,new byte[4*PhotoCatalog.BYTES],
                PhotoLens.of(p),request,new BitSet(4)));
        var tag=new CompoundTag();
        tag.putUUID("Request",request);
        tag.putBoolean("Clean",PhotoPort.tag(camera).getLong("QuietUntil")<=Photos.current.now());
        send(p,"expose",tag);
    }
    private static void expose(ServerPlayer p,CompoundTag n) {
        Exposure request=pending.get(p);
        if (request==null || !n.hasUUID("Request") || !n.getUUID("Request").equals(request.request)) return;
        int part=n.getInt("Part");
        byte[] stripe=n.getByteArray("Pixels");
        if (part<0 || part>3 || stripe.length!=PhotoCatalog.BYTES) return;
        System.arraycopy(stripe,0,request.pixels,part*stripe.length,stripe.length);
        request.parts.set(part);
        if (request.parts.cardinality()==4) finish(p,request,n);
    }
    private static void finish(ServerPlayer p,Exposure r,CompoundTag optics) {
        pending.remove(p);
        if ((p.getMainHandItem()!=r.camera && p.getOffhandItem()!=r.camera) || !PhotoCuts.camera(r.camera) ||
                p.level()!=r.world) return;
        var append=appendTarget(Photos.current.album,r.append,p.getOffhandItem(),Photos.current.now());
        if (r.append!=null && append==null) return;
        var lens=optics==null?r.lens:r.lens.optics(optics);
        var pixels=optics==null?null:r.pixels;
        if (!r.timed) {
            Photos.current.shoot(p,r.camera,false,append,pixels,lens);
            return;
        }
        var stand=PhotoLens.setDown(p.serverLevel(),lens.eye().add(0,-p.getEyeHeight(),0),r.camera.copy(),70);
        if (stand==null) return;
        stand.getPersistentData().putBoolean("OobShutterStand",true);
        r.camera.setCount(0);
        delayed.put(p,new Timer(Photos.current.now()+60,lens,stand,pixels));
        Photos.message(p,"3  ·  跑进镜头");
    }
    static void tick(ServerPlayer p) {
        FilmLink.tick(p);
        AvatarLink.tick(p);
        var exposure=pending.get(p);
        if (exposure!=null && exposure.expiry<=Photos.current.now()) finish(p,exposure,null);
        var t=delayed.get(p);
        if (t==null) return;
        long remaining=t.due-Photos.current.now();
        if (p.level()!=t.stand.level() || t.stand.isRemoved()) {
            t.stand.getPersistentData().remove("OobShutterStand");
            delayed.remove(p);
            return;
        }
        if (remaining==40 || remaining==20) {
            Photos.message(p,Long.toString(remaining/20));
            p.level().playSound(null,t.stand.blockPosition(),net.minecraft.sounds.SoundEvents.TRIPWIRE_CLICK_OFF,
                    net.minecraft.sounds.SoundSource.PLAYERS,.6f,1.4f);
        }
        if (remaining<=0) {
            delayed.remove(p);
            try {
                if (PhotoCuts.camera(t.stand.getItem()))
                    Photos.current.shoot(p,t.stand.getItem(),true,null,t.pixels,t.lens);
            } finally { t.stand.getPersistentData().remove("OobShutterStand"); }
        }
    }
    private record Walk(UUID photo,long start) {}
    private static final Map<ServerPlayer,Walk> crossing=new WeakHashMap<>();
    private static void announce(ServerPlayer p,Photo f,Boolean done) {
        var n=new CompoundTag();
        n.putUUID("Id",f.id);
        n.putUUID("Visitor",p.getUUID());
        if (done==null) {
            var last=crossing.get(p);
            if (last!=null && Photos.current.now()-last.start<20) return;
            crossing.put(p,new Walk(f.id,Photos.current.now()));
            n.putByteArray("Cover",f.data.getByteArray("Cover"));
        } else {
            var walk=crossing.get(p);
            if (walk==null || !walk.photo.equals(f.id)) return;
            crossing.remove(p);
            n.putBoolean("Finish",done);
        }
        ModNetwork.sendToTracking(p,new PhotoPacket("crossing",n));
    }
    static void disconnect(ServerPlayer p) {
        crossing.remove(p);
        panes.remove(p);
        FilmLink.forget(p);
        AvatarLink.forget(p);
        if (Photos.current!=null) Photos.current.motion.disconnect(p.getUUID());
        var timer=delayed.remove(p);
        if (timer!=null) timer.stand.getPersistentData().remove("OobShutterStand");
        pending.remove(p);
    }
    static void clear() {
        panes.clear();
        for (var timer:delayed.values()) timer.stand.getPersistentData().remove("OobShutterStand");
        crossing.clear();
        delayed.clear();
        pending.clear();
        FilmLink.clear();
        AvatarLink.clear();
    }
    static void send(ServerPlayer p,String op,CompoundTag n) {
        ModNetwork.sendToPlayer(p,new PhotoPacket(op,n));
    }
    static void card(ServerPlayer p,Photo f) {
        Photos.current.album.sendCard(p,f.card());
        send(p,"refresh",new CompoundTag());
    }
    // Updating the album caption never resends a cover, wakes a room or clears a search in progress.
    static void summary(Photo f,ServerPlayer p) {
        var n=new CompoundTag();
        n.putUUID("Id",f.id);
        n.putBoolean("Imprint",f.data.contains("Portrait"));
        n.putInt("End",f.end);
        send(p,"summary",n);
    }
    static void show(ServerPlayer p,CompoundTag card) {
        card.putBoolean("Knife",PhotoCuts.armed(p));
        card.putBoolean("Brush",p.isHolding(com.abovethememe.registry.ModItems.AUTHOR_BRUSH.get()));
        send(p,"show",card);
    }
    static void open(ServerPlayer p,ItemStack paper) {
        if (Photos.current==null) return;
        Photo f=Photos.current.inside(p);
        if (f==null) f=Photos.current.album.get(PhotoCatalog.id(paper));
        if (f==null) {
            var pending=Photos.current.album.pending(PhotoCatalog.id(paper));
            if (pending!=null) show(p,pending.copy());
            else Photos.message(p,"未找到这张底片");
            return;
        }
        Photos.current.exits.mark(f.id,p.serverLevel(),p.position());
        Photos.current.watch(p,f);
        PhotoSites.firstView(p,f);
        if (p.level()!=Photos.current.studio()) f.edge.raise(p,true,Photos.current.now());
        CompoundTag n=f.card();
        boolean inside=Photos.current.inside(p)==f;
        if (inside) {
            n.remove("Cover");
            if (!p.getPersistentData().getBoolean(Photos.LOST)) f.focus.markFirst(f,p,n);
        } else if (f.data.getByteArray("Print").length==4*PhotoCatalog.BYTES) n.put("Print",f.data.get("Print"));
        n.putBoolean("Inside",inside);
        show(p,n);
    }
    private static net.minecraft.world.entity.decoration.ItemFrame frame(ServerPlayer p,CompoundTag tag,UUID id) {
        if (!tag.contains("Frame") || !(p.level().getEntity(tag.getInt("Frame")) instanceof net.minecraft.world.entity.decoration.ItemFrame frame)
                || frame.distanceToSqr(p)>64 || !id.equals(PhotoCatalog.id(frame.getItem())) || !p.hasLineOfSight(frame)) return null;
        return frame;
    }
    static boolean sealing(ItemStack camera) {
        return PhotoPort.tag(camera).getBoolean("OobPhotoSeal");
    }
    static void settings(ServerPlayer p) {
        var n=new CompoundTag();
        n.putBoolean("Seal",sealing(p.getMainHandItem()));
        n.putInt("Before",Photos.minutes(p,true));
        n.putInt("After",Photos.minutes(p,false));
        n.putInt("Available",Photos.current.history.age);
        n.putLong("OpenedAt",Photos.current.now());
        n.putInt("MaxB",ServerConfig.PHOTO_MAX_BEFORE.get());
        n.putInt("MaxA",ServerConfig.PHOTO_MAX_AFTER.get());
        n.putBoolean("CanSet",ServerConfig.PHOTO_SELECT.get());
        var old=Photos.current.album.get(PhotoCatalog.id(p.getOffhandItem()));
        if (old!=null && !old.flat()) {
            n.putBoolean("Append",true);
            n.put("Target",old.card());
        }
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
        if (op.equals("filmReply")) { FilmLink.reply(p,n); return; }
        if (op.equals("filmPose")) { FilmStream.reply(p,n); return; }
        if (op.equals("filmSkin")) { FilmStream.skin(p,n); return; }
        if (op.equals("filmEmote")) {
            if (n.contains("Slot",3)) m.motion.emote(p,n.getInt("Slot"),m.now());
            return;
        }
        if (op.equals("filmForm")) { FilmStream.form(p,n); return; }
        if (op.equals("filmDust")) { FilmStream.dust(p,n); return; }
        if (op.equals("cover")) { expose(p,n); return; }
        if (op.equals("touch")) { Finger.touch(p,n.getInt("Target")); return; }
        if (op.equals("scan")) {
            m.album.discover(m.server);
            return;
        }
        if (op.equals("reprint") || op.equals("recycle") || op.equals("restorePrint")) {
            if (n.hasUUID("Id")) m.album.manage(p,n.getUUID("Id"),op);
            return;
        }
        if (op.equals("summary") && n.hasUUID("Id")) {
            var live=m.album.active.get(n.getUUID("Id"));
            if (live!=null) summary(live,p);
            return;
        }
        var hand=p.getMainHandItem();
        if (PhotoCuts.camera(hand)) {
            switch (op) {
                case "settings" -> { settings(p); return; }
                case "mode" -> {
                    if (n.contains("Seal")) PhotoPort.edit(hand).putBoolean("OobPhotoSeal",n.getBoolean("Seal"));
                    return;
                }
                case "set" -> {
                    if (ServerConfig.PHOTO_SELECT.get()) {
                        p.getPersistentData().putInt("OobBefore",Math.max(0,Math.min(n.getInt("Before"),ServerConfig.PHOTO_MAX_BEFORE.get())));
                        p.getPersistentData().putInt("OobAfter",Math.max(0,Math.min(n.getInt("After"),ServerConfig.PHOTO_MAX_AFTER.get())));
                    }
                    return;
                }
                case "cancel" -> {
                    if (p.isUsingItem() && p.getUseItem()==hand) {
                        p.stopUsingItem();
                        p.getCooldowns().addCooldown(hand.getItem(),4);
                    }
                    return;
                }
                case "timer" -> { begin(p,hand,true,null); return; }
                case "append" -> {
                    var id=PhotoCatalog.id(p.getOffhandItem());
                    if (appendTarget(m.album,id,p.getOffhandItem(),m.now())!=null) begin(p,hand,false,id);
                    return;
                }
            }
        }
        Photo inside=m.inside(p);
        if (op.equals("push") || op.equals("knock")) {
            if (inside!=null) inside.edge.action(m,inside,p,op.equals("knock"));
            return;
        }
        if (op.equals("mount") && inside==null && (PhotoCuts.armed(p) ||
                p.isHolding(com.abovethememe.registry.ModItems.AUTHOR_BRUSH.get()))) {
            var hit=p.pick(8,1,false);
            if (hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK &&
                    hit instanceof net.minecraft.world.phys.BlockHitResult block) PhotoMounts.open(p,block.getBlockPos());
            return;
        }
        if (op.equals("held")) {
            var paper=PhotoCatalog.id(hand)!=null?hand:p.getOffhandItem();
            if (inside==null && PhotoCatalog.id(paper)!=null) open(p,paper);
            return;
        }
        if (op.equals("inside")) { if (inside!=null) open(p,hand); return; }
        if (!n.hasUUID("Id")) return;
        UUID id=n.getUUID("Id");
        var frame=inside==null?frame(p,n,id):null;
        var holder=inside==null && op.equals("pane")?holder(p,n,id):null;
        if (op.equals("pane") && holder==null) return;
        if (holder!=null || frame!=null && (op.equals("wall") || op.equals("inspect"))) {
            Photo hanging=m.album.get(id);
            if (hanging==null || m.studio()==null) return;
            hanging.lastUse=m.now();
            if (holder==null) m.exits.mark(hanging.id,p.serverLevel(),frame.position());
            if (holder!=null || op.equals("wall")) {
                var packet=new CompoundTag();
                packet.putUUID("Id",id);
                packet.putInt("Time",hanging.time);
                packet.putInt("End",hanging.end);
                packet.putBoolean("Playing",hanging.playing);
                PhotoPlayhead.write(hanging,packet);
                var lens=PhotoLens.from(hanging);
                lens.save(packet);
                if (holder!=null) {
                    if (holder==p) {
                        boolean raised=n.getBoolean("Raised");
                        hanging.edge.raise(p,raised,m.now());
                        hanging.surface.held(p,raised,m.now());
                    }
                    packet.putBoolean("Hand",true);
                    PhotoDepth.send(m,hanging,p,n,packet);
                }
                hanging.edge.imprint(m,hanging,packet);
                if (PhotoReel.gap(hanging,hanging.time)) packet.putBoolean("Gap",true);
                else if (hanging.data.getBoolean("FirstVisit")) {
                    int glass=!hanging.data.getBoolean("Wiped")?-1:hanging.wipeAt<0?42:(int)Math.min(42,m.now()-hanging.wipeAt);
                    packet.putInt("Glass",glass);
                    if (glass>=0) packet.put("Poses",PhotoPortrait.display(hanging,m.studio()));
                } else if (!hanging.flat()) packet.put("Poses",PhotoPortrait.display(hanging,m.studio()));
                boolean active=packet.contains("Poses") && hanging.suppressed<=m.now();
                if (active) Photos.visuals(hanging,lens.eye(),packet,PhotoBlade.visible(hanging,p),
                        holder!=p || !n.getBoolean("Raised"));
                FilmLink.show(p,hanging,packet,active?lens.eye():null);
                send(p,"wall",packet);
            } else {
                m.watch(p,hanging);
                var card=hanging.card();
                card.putInt("Frame",frame.getId());
                if (hanging.data.contains("Print")) card.put("Print",hanging.data.get("Print"));
                show(p,card);
            }
            return;
        }
        boolean mounted=inside==null && PhotoMounts.authorized(p,n,id);
        if (!mounted && inside==null && frame==null && !id.equals(PhotoCatalog.id(hand)) && !id.equals(PhotoCatalog.id(p.getOffhandItem()))) return;
        Photo f=inside!=null?inside:m.album.get(id);
        if (f==null || !id.equals(f.id)) return;
        if (!mounted && inside==null && frame==null && (op.equals("view") || op.equals("lower"))) {
            f.edge.raise(p,op.equals("view"),m.now());
            f.surface.held(p,op.equals("view"),m.now());
        }
        if (switch(op) {
            case "enter","seek","play","back","forward","view","speed","prevCue","nextCue","prevTick","nextTick","loop","unloop","journal" -> true;
            default -> false;
        }) m.watch(p,f);
        if (op.equals("roster") || op.equals("returnGuest") || op.equals("keepGuest") ||
                op.equals("bladeRoster") || op.equals("cutGuest")) {
            if (inside==null && ((n.contains("Mount") && !mounted) || (n.contains("Frame") && frame==null))) return;
            var pos=frame!=null?frame.position().add(net.minecraft.world.phys.Vec3.atLowerCornerOf(frame.getDirection().getNormal())):
                    mounted?net.minecraft.world.phys.Vec3.atBottomCenterOf(net.minecraft.core.BlockPos.of(n.getLong("Mount")).above()):p.position();
            PhotoManuscript.use(m,p,f,op,n,inside==null?new PhotoExits.Point(p.serverLevel(),pos):null);
            return;
        }
        if (op.equals("rename")) {
            var title=n.getString("Title").strip();
            if (title.isEmpty() || title.length()>256 || title.codePoints().anyMatch(c->Character.isISOControl(c) || c=='§') ||
                    title.equals(f.data.getString("Title"))) return;
            f.data.putString("Title",title);
            f.data.putBoolean("Renamed",true);
            f.dirty=true;
            m.album.save(f);
            if (frame!=null && frame.getItem().getItem() instanceof PhotoPaper) {
                var paper=frame.getItem().copy();
                PhotoPort.name(paper,net.minecraft.network.chat.Component.literal(title));
                frame.setItem(paper,false);
            }
            for (var viewer:m.server.getPlayerList().getPlayers()) card(viewer,f);
            return;
        }
        if (op.equals("export")) {
            FilmLink.ask(p,f,true);
            return;
        }
        if (op.equals("fold") || op.equals("lower")) announce(p,f,false);
        if (f.flat() || f.suppressed>m.now()) return;
        switch (op) {
            case "paper" -> {
                if (inside==null && !PhotoReel.gap(f,f.time)) f.surface.action(m,f,p,n,frame==null && !mounted);
            }
            case "dial" -> {
                int delta=Math.max(-1200,Math.min(1200,n.getInt("Delta")));
                if (delta==0 || inside!=null) return;
                f.lastUse=m.now();
                f.playing=false;
                f.seekSerial++;
                m.seek(f,f.time+delta);
            }
            case "approach" -> {
                if (inside==null && m.studio()!=null) {
                    announce(p,f,null);
                    m.studio().getChunkSource().addRegionTicket(APPROACH,new net.minecraft.world.level.ChunkPos(f.toWorld(f.center)),2,f.id);
                }
            }
            case "journal" -> send(p,"journal",PhotoJournal.page(f,n,PhotoBlade.visible(f,p)));
            case "unloop" -> { f.stopLoop(); f.seekSerial++; }
            case "loop" -> {
                int a=n.getInt("LoopA"),b=n.getInt("LoopB");
                if (a>=b || a < -f.before() || b>f.end) return;
                f.loopA=a; f.loopB=b;
                f.seekSerial++;
                m.seek(f,f.speed<0?b:a);
                f.playing=true;
            }
            case "cast","focus","unfocus" -> {
                if (inside==f) f.focus.request(m,f,p,op,n);
            }
            case "enterFocus" -> {
                if (inside==null && n.hasUUID("Subject") && f.focus.cast(f).byId.containsKey(n.getUUID("Subject"))) {
                    announce(p,f,true);
                    m.enter(p,f,null,false);
                    if (m.inside(p)==f) f.focus.request(m,f,p,"focus",n);
                }
            }
            case "enter" -> { if (inside==null) { announce(p,f,true); m.enter(p,f,null,false); } }
            case "leave" -> { if (inside==f) m.leave(p,f); }
            case "seek" -> { f.playing=false; f.seekSerial++; m.seek(f,n.getInt("Time")); }
            case "prevCue","nextCue" -> {
                Integer t=PhotoCues.nearby(f,op.equals("nextCue"),PhotoBlade.visible(f,p));
                if (t!=null) {
                    f.playing=false;
                    f.seekSerial++;
                    m.seek(f,t);
                }
            }
            case "back", "forward", "prevTick", "nextTick" -> {
                // Relative to the server clock so quick taps survive a round trip.
                f.playing=false;
                f.seekSerial++;
                m.seek(f,f.time+switch(op) {
                    case "forward" -> 2;
                    case "back" -> -2;
                    case "nextTick" -> 1;
                    default -> -1;
                });
            }
            case "speed","play" -> {
                // Two people pressing Pause must not accidentally restart the film.
                boolean speed=op.equals("speed");
                boolean play=speed || (n.contains("Playing")?n.getBoolean("Playing"):!f.playing);
                if (speed) {
                    int value=n.getInt("Speed");
                    if (!PhotoPlayhead.allowed(value)) return;
                    if (value!=f.speed) { f.seekSerial++; f.fraction=0; f.speed=value; }
                }
                if (play && !f.looping() && (!f.playing || speed)) {
                    if (f.speed>0 && f.time==f.end) m.seek(f,-f.before());
                    else if (f.speed<0 && f.time<=-f.before()) m.seek(f,f.end);
                }
                if (!play) f.fraction=0;
                f.playing=play;
            }
            case "splice" -> {
                if (!PhotoCuts.armed(p)) return;
                // Another viewer can move the playhead while the request is in flight.
                if (!n.contains("Start")) return;
                var strip=PhotoReel.cut(f,n.getInt("Start"),n.contains("Time")?n.getInt("Time"):f.time);
                if (strip.isEmpty()) { Photos.message(p,"请选一段完整、没有剪过的经历"); return; }
                if (!p.getInventory().add(strip)) p.drop(strip,false);
            }
            case "suppress" -> Finger.freeze(p,f,frame!=null?frame.position():
                    mounted?net.minecraft.world.phys.Vec3.atBottomCenterOf(net.minecraft.core.BlockPos.of(n.getLong("Mount")).above()):p.position());
        }
    }
}

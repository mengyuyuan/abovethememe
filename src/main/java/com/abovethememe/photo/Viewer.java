package com.abovethememe.photo;

import com.abovethememe.client.slice.PhotoDouble;
import com.abovethememe.network.*;
import com.abovethememe.registry.ModCreativeTabs;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.*;
import com.abovethememe.client.ClientSetup;

public final class Viewer {
    private static final Minecraft mc=Minecraft.getInstance();
    private static final Map<UUID,PhotoDouble> ghosts=new HashMap<>();
    private static final Map<UUID,LivingEntity> animals=new HashMap<>();
    private static final Set<EntityType<?>> unavailableActors=new HashSet<>();
    private record Transfer(ItemStack item,PhotoDouble actor,Vec3 box,int start,boolean taking) {
        Prop at(double frame) {
            double age=Math.max(0,Math.min(1,(frame-start)/12.0));
            double u=taking?age:1-age;
            Vec3 hand=actor.position().add(0,actor.getBbHeight()*.62,0)
                    .add(Vec3.directionFromRotation(0,actor.yBodyRot+90).scale(.32))
                    .add(Vec3.directionFromRotation(0,actor.yHeadRot).scale(.41));
            var point=box.lerp(hand,u*u*(3-2*u)).add(0,Math.sin(u*Math.PI)*.21,0);
            return new Prop(item,point,(float)(.24+.11*Math.sin(Math.PI*age)));
        }
    }
    private record Prop(ItemStack item,Vec3 point,float size) {
        // GUI actors have no world depth buffer. Do not pin an item to the
        // witness's back when the hand is on the far side of their body.
        boolean hidden(Vec3 eye,List<LivingEntity> figures) {
            for (var actor:figures) {
                var hit=actor.getBoundingBox().deflate(.04).clip(eye,point);
                if (hit.isPresent() && hit.get().distanceToSqr(point)>.09) return true;
            }
            return false;
        }
    }
    private static List<Transfer> transfers=List.of();
    private static PhotoPlayhead timeline=new PhotoPlayhead();
    private record Wall(CompoundTag optics,List<LivingEntity> actors,List<Transfer> transfers,int tick,
                        Map<UUID,PhotoDouble> players,Map<UUID,LivingEntity> creatures,PhotoPlayhead timeline) {}
    private static void sync(PhotoPlayhead playhead,CompoundTag packet) {
        playhead.accept(packet,System.nanoTime());
    }
    // Live paper effects continue when the recording itself is stopped.
    private static long lastClock;
    static float sinceClock() {
        if (mc.isPaused() || lastClock==0) return 0;
        return Math.min(clock.getBoolean("Inside") || clock.getBoolean("Playing")?2:4,(System.nanoTime()-lastClock)*2e-8f);
    }
    static double currentTime(UUID id,int fallback) {
        return clock.hasUUID("Id") && id.equals(clock.getUUID("Id")) && clock.getBoolean("Playing")
                ?timeline.sample(System.nanoTime(),mc.isPaused()):fallback;
    }
    private static final Map<UUID,Wall> walls=new HashMap<>();
    private static final Map<UUID,Integer> looked=new HashMap<>();
    static int wallFigures() { return walls.values().stream().mapToInt(w->w.actors.size()).sum(); }
    private static final Map<String,ResourceLocation> images=new HashMap<>();
    private static int flash;
    private static boolean creative,expose;
    private static UUID caption;
    private static final Set<BlockPos> lids=new HashSet<>();
    private static final Map<BlockPos,Integer> lidTracks=new HashMap<>();
    public static float lidHeight(ChestBlockEntity chest,float live) {
        if (lidTracks.isEmpty() || mc.level==null || chest.getLevel()!=mc.level || mc.level.dimension()!=Photos.STUDIO) return live;
        var bits=lidTracks.get(chest.getBlockPos());
        if (bits==null) return live;
        return Math.max(live,PhotoPlayhead.openness(bits,timeline.sample(System.nanoTime(),mc.isPaused())-clock.getInt("Time")));
    }
    private static void replayLids(CompoundTag at) {
        // Client-only animation: no menu, inventory, comparator, server event or item transfer.
        lidTracks.clear();
        if (mc.level==null || mc.level.dimension()!=Photos.STUDIO || !at.getBoolean("Inside") || at.getBoolean("Lost")) {
            if (mc.level!=null && mc.level.dimension()==Photos.STUDIO) for (var pos:lids) lid(pos,false,false);
            lids.clear();
            return;
        }
        for (var raw:at.getList("Lids",10)) {
            var row=(CompoundTag)raw;
            lidTracks.put(BlockPos.of(row.getLong("Pos")),row.getInt("Open"));
        }
        Set<BlockPos> opened=new HashSet<>();
        for (Tag data:at.getList("Poses",10)) {
            var row=(CompoundTag)data;
            if (row.contains("Lid")) opened.add(BlockPos.of(row.getLong("Lid")));
        }
        boolean sound=PhotoCues.crossed(clock,at,at.getInt("Time"));
        for (var pos:lids) if (!opened.contains(pos)) lid(pos,false,sound);
        for (var pos:opened) lid(pos,true,sound && !lids.contains(pos));
        lids.clear();
        lids.addAll(opened);
    }
    private static void lid(BlockPos pos,boolean open,boolean sound) {
        if (!mc.level.hasChunkAt(pos) || !(mc.level.getBlockEntity(pos) instanceof ChestBlockEntity chest)) return;
        if (!open && mc.player!=null && mc.player.containerMenu instanceof net.minecraft.world.inventory.ChestMenu) return;
        if (!lidTracks.containsKey(pos)) chest.triggerEvent(1,open?1:0);
        if (sound) mc.level.playLocalSound(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,
                open?SoundEvents.CHEST_OPEN:SoundEvents.CHEST_CLOSE,SoundSource.BLOCKS,.5f,.96f,false);
    }
    private static UUID request;
    private static boolean clean;
    static boolean joined;
    public static boolean viewingPrint(net.minecraft.client.gui.screens.Screen screen) {
        return screen instanceof PhotoJournalScreen || screen instanceof PhotoScreen print && print.viewingPrint();
    }
    public static boolean backdrop() { return expose && clean && mc.screen==null; }
    public static boolean movingSubject(Entity entity) {
        return PropHistory.eligible(entity) || PropHistory.movingBlock(entity) ||
                entity instanceof com.abovethememe.entity.DayunTruckEntity ||
                entity instanceof com.abovethememe.entity.DayunFlatEntity;
    }
    static final Map<UUID,Long> joins=new HashMap<>();
    static final Set<UUID> fingers=new HashSet<>();
    private static CompoundTag clock=new CompoundTag();
    static CompoundTag clock() { return clock; }
    public record Mesh(boolean rising,long seed,long duration,float progress,float seconds) {}
    public static Mesh dissolve(LivingEntity actor) { return AvatarPlayer.dissolve(actor); }
    public static boolean missingSkin(LivingEntity actor) { return AvatarPlayer.missing(actor); }
    public static com.abovethememe.capability.flat2d.IFlat2dCapability paperPose(LivingEntity actor) {
        return AvatarPlayer.paper(actor);
    }
    public static int origami(LivingEntity actor) { return AvatarPlayer.origami(actor); }
    public static PhotoGesture.Pose gesture(net.minecraft.world.entity.Entity actor) { return AvatarPlayer.gesture(actor); }
    static void brush(PoseStack pose,Vec3 eye,boolean sky) {
        if (mc.level==null || mc.level.dimension()!=Photos.STUDIO || !clock.getBoolean("Inside")
                || !clock.contains(PhotoInk.INK) && (sky || !clock.contains(PhotoBlade.KEY)) || lost()) return;
        if (sky && !PhotoView.active()) timeline.sample(System.nanoTime(),mc.isPaused());
        InkDisplay.world(clock,timeline.frame,eye,pose,sky);
    }
    static LivingEntity figure(UUID id) { return ghosts.containsKey(id)?ghosts.get(id):animals.get(id); }
    static double cameraTime() { return timeline.sample(System.nanoTime(),mc.isPaused()); }
    static void send(String op,CompoundTag data) {
        if (op.equals("export") || op.equals("cover")) FilmCapture.authorize(op.equals("cover"));
        ModNetwork.sendToServer(new PhotoPacket(op,data));
    }
    static void folder() {
        var path=PhotoPort.folder();
        try { java.nio.file.Files.createDirectories(path); net.minecraft.Util.getPlatform().openFile(path.toFile()); }
        catch (java.io.IOException e) { com.abovethememe.AboveTheMemeMod.LOGGER.warn("Photo folder",e); }
    }
    static void clear() {
        PhotoCrossing.clear();
        PhotoPass.clear();
        clearPass();
        PhotoView.clear();
        Shutter.clear();
        FilmDisplay.clear();
        PropDisplay.clear();
        PistonDisplay.clear();
        com.abovethememe.client.vfx.PhotoBrushVfx.clear();
        PhotoSky.clear();
        lidTracks.clear();
        timeline=new PhotoPlayhead();
        GrayRoad.clear();
        GrayHorizon.clear();
        ghosts.clear();
        animals.clear(); unavailableActors.clear();
        walls.clear();
        PhotoPane.clear();
        pendingPressure.clear();
        joins.clear();
        fingers.clear();
        lids.clear();
        FingerGesture.clear();
        looked.clear();
        transfers=List.of();
        clock=new CompoundTag();
        for (var loc:images.values()) mc.getTextureManager().release(loc);
        images.clear();
        PhotoCatalog.cards.clear();
        joined=false;
        expose=false;
        flash=0;
        creative=false;
        caption=null;
    }
    private static void refresh() {
        if (mc.level==null || mc.player==null) return;
        ModCreativeTabs.PHOTOS.get().buildContents(new CreativeModeTab.ItemDisplayParameters(
                mc.level.enabledFeatures(),mc.player.canUseGameMasterBlocks(),mc.level.registryAccess()));
        if (mc.screen instanceof PhotoShelf shelf) shelf.above$refreshPhotos();
        if (mc.screen instanceof PhotoAlbumScreen album) album.refresh();
    }
    public static void receive(String op,CompoundTag n) {
        switch (op) {
            case "clear" -> { boolean wasJoined=joined; clear(); joined=wasJoined; }
            case "card" -> {
                if (!n.hasUUID("Id")) return;
                UUID id=n.getUUID("Id");
                PhotoCatalog.cards.put(id,n);
                walls.remove(id);
                if (mc.screen instanceof PhotoScreen screen) screen.edition(n);
                if (mc.screen instanceof PhotoJournalScreen screen) screen.edition(n);
                for (String size:new String[]{"Cover","Print"}) {
                    var old=images.remove(id+size);
                    if (old!=null) mc.getTextureManager().release(old);
                }
            }
            case "crossing" -> PhotoCrossing.receive(n);
            case "refresh" -> refresh();
            case "albumResult" -> {
                if (!n.hasUUID("Id")) return;
                var card=PhotoCatalog.cards.get(n.getUUID("Id"));
                if (card!=null && card.getBoolean("Recycled")!=n.getBoolean("Recycled")) {
                    card.putBoolean("Recycled",n.getBoolean("Recycled"));
                    refresh();
                }
                if (mc.screen instanceof PhotoAlbumScreen album) album.result(n);
            }
            case "avatarPart","avatarDrop" -> AvatarPlayer.packet(op,n);
            case "filmAsk" -> FilmCapture.answer(n);
            case "filmSlots","filmPart","filmPose","filmDust" -> FilmDisplay.receive(op,n);
            case "filmCells" -> SparkRecorder.extend(n);
            case "summary" -> {
                var card=PhotoCatalog.cards.get(n.getUUID("Id"));
                if (card!=null) {
                    card.putBoolean("Imprint",n.getBoolean("Imprint"));
                    card.putInt("End",n.getInt("End"));
                }
            }
            case "expose" -> { if (mc.screen==null && mc.player!=null && mc.player.isHolding(PhotoCuts::camera) && n.hasUUID("Request")) {
                expose=true;
                clean=n.getBoolean("Clean");
                request=n.getUUID("Request");
            } }
            case "shutter" -> {
                if (Shutter.take(n)) flash=5;
            }
            case "finger" -> {
                UUID who=n.getUUID("Player");
                if (n.getBoolean("Joined")) {
                    fingers.add(who);
                    if (n.contains("Start")) joins.put(who,n.getLong("Start"));
                }
                else fingers.remove(who);
                if (mc.player!=null && mc.player.getUUID().equals(who)) joined=fingers.contains(who);
            }
            case "contact" -> FingerGesture.release(n);
            case "pressure" -> {
                if (mc.level==null) return;
                pendingPressure.remove(n.getUUID("Key"));
                if (!applyPressure(n)) pendingPressure.put(n.getUUID("Key"),new Pressure(n,mc.level.getGameTime()+60));
            }
            case "cast" -> {
                if (mc.screen instanceof PhotoFinder screen) screen.receive(n);
            }
            case "journal" -> {
                if (mc.screen instanceof PhotoJournalScreen screen) screen.receive(n);
            }
            case "focus" -> PhotoView.begin(n);
            case "focusArea" -> PhotoWindow.update(n);
            case "roster" -> mc.setScreen(new PhotoRosterScreen(n));
            case "settings","show" -> {
                boolean walk=op.equals("show") && PhotoPane.requested(n);
                var screen=new PhotoScreen(n,op.equals("settings"));
                mc.setScreen(screen);
                if (walk && mc.screen==screen) PhotoPass.enter(n,screen.target());
            }
            case "outside" -> {
                PhotoPass.depart();
                clearPass();
                PhotoView.clear();
                if (clock.getBoolean("Inside")) com.abovethememe.client.egg.EggHud.changeRoom();
                GrayHorizon.clear(); lids.clear(); lidTracks.clear(); animals.clear(); unavailableActors.clear(); ghosts.clear(); transfers=List.of(); clock=new CompoundTag();
            }
            case "wall" -> {
                if (mc.player==null) return;
                var prior=walls.get(n.getUUID("Id"));
                PhotoPane.inherit(n,prior==null?null:prior.optics);
                if (prior!=null && PhotoPane.listening(n)) PhotoPlayback.sound(prior.optics,n);
                var players=prior==null?new HashMap<UUID,PhotoDouble>():prior.players;
                var creatures=prior==null?new HashMap<UUID,LivingEntity>():prior.creatures;
                var playhead=prior==null?new PhotoPlayhead():prior.timeline;
                sync(playhead,n);
                pose(n,players,creatures);
                var figures=new ArrayList<LivingEntity>(players.values());
                figures.addAll(creatures.values());
                walls.put(n.getUUID("Id"),new Wall(n,figures,transfers(n,players),mc.player.tickCount,players,creatures,playhead));
            }
            case "clock" -> {
                PhotoRipple.hear(n,clock);
                PhotoView.clock(n);
                if (!n.contains("Rim") && clock.contains("Rim") && clock.hasUUID("Id") && clock.getUUID("Id").equals(n.getUUID("Id")))
                    n.put("Rim",clock.get("Rim"));
                if (clock.getBoolean("Inside")!=n.getBoolean("Inside") || !clock.hasUUID("Id") ||
                        !clock.getUUID("Id").equals(n.getUUID("Id"))) {
                    if (clock.getBoolean("Inside") || n.getBoolean("Inside"))
                        com.abovethememe.client.egg.EggHud.changeRoom();
                    ghosts.clear();
                    animals.clear(); unavailableActors.clear();
                }
                PhotoMargin.update(n);
                if (n.getBoolean("Lost")!=clock.getBoolean("Lost")) {
                    if (n.getBoolean("Lost")) GrayRoad.start(n.getDouble("DriftX"),n.getDouble("DriftZ"));
                    else GrayRoad.clear();
                }
                replayLids(n);
                PhotoPlayback.sound(clock,n);
                sync(timeline,n);
                lastClock=System.nanoTime();
                clock=n;
                PhotoSky.update(clock,timeline.frame,true);
                if (mc.screen instanceof PhotoScreen s) s.update(n);
                if (mc.screen instanceof PhotoJournalScreen s) s.back.update(n);
                pose(n,ghosts,animals);
                transfers=transfers(n,ghosts);
            }
        }
    }

    public static boolean hideCarriage(Entity e) {
        if (!(e instanceof net.minecraft.world.entity.vehicle.Boat || e instanceof net.minecraft.world.entity.vehicle.Minecart)) return false;
        return PhotoRide.kind(e)!=0 && (backdrop() || !e.isVehicle() && replaced(e));
    }
    static boolean replaced(Entity mob) {
        if (!clock.contains("Replaced") || mob.level().dimension()!=Photos.STUDIO) return false;
        for (int id:clock.getIntArray("Replaced")) if (id==mob.getId()) return true;
        return false;
    }
    private static boolean knocking;
    private static boolean facingEdge() {
        if (PhotoView.active()) return false;
        if (!clock.getBoolean("Near") || !clock.getBoolean("Inside") || mc.screen!=null || mc.player==null) return false;
        Vec3 out=Vec3.directionFromRotation(0,clock.getFloat("EdgeYaw")+180);
        return mc.player.getLookAngle().dot(out)>.77;
    }
    public static boolean lost() {
        return mc.level!=null && mc.level.dimension()==Photos.STUDIO && clock.getBoolean("Inside") && clock.getBoolean("Lost");
    }
    static void move(net.minecraft.client.player.Input input) {
        if (PhotoView.active()) { PhotoView.freeze(input); return; }
        if (lost()) { GrayRoad.move(input); return; }
        if (!facingEdge() || !input.up || clock.getBoolean("Open")) return;
        input.forwardImpulse=0;
    }
    // Tracking may start just before the corresponding entity is added on the client.
    private record Pressure(CompoundTag data,long until) {}
    private static final Map<UUID,Pressure> pendingPressure=new HashMap<>();
    private static boolean applyPressure(CompoundTag n) {
        var entity=mc.level.getEntity(n.getInt("Actor"));
        if (entity==null || !entity.getUUID().equals(n.getUUID("Key"))) return false;
        for (int d=3;d<=5;d++) entity.getPersistentData().putLong("Nietzsche"+d,n.getLong("Until"+d));
        return true;
    }
    private static void clearPass() {
        PhotoMargin.update(null);
        PhotoFade.clear();
        GrayRoad.clear();
    }
    static void tick() {
        PhotoCrossing.tick();
        PhotoPass.tick();
        PhotoFade.audio();
        PhotoWindow.flush();
        PhotoPane.tick();
        if (PhotoView.subject!=null && !PhotoView.active()) PhotoView.clear();
        PropDisplay.releaseOldLevel();
        PhotoSky.update(clock,timeline.frame,true);
        if (mc.player==null || mc.level==null) return;
        FilmCapture.aim();
        if (!pendingPressure.isEmpty())
            pendingPressure.values().removeIf(p->p.until<mc.level.getGameTime() || applyPressure(p.data));
        boolean knock=facingEdge() && mc.options.keyAttack.isDown();
        if (knock && !knocking) send("knock",new CompoundTag());
        knocking=knock;
        if (facingEdge() && mc.options.keyUp.isDown() && mc.player.tickCount%3==0) send("push",new CompoundTag());
        boolean open=mc.screen instanceof PhotoShelf shelf && shelf.above$albumOpen();
        if (open && !creative) send("scan",new CompoundTag());
        creative=open;
        var slot=open && mc.screen instanceof CreativeModeInventoryScreen screen?screen.getSlotUnderMouse():null;
        UUID next=slot==null?null:PhotoCatalog.id(slot.getItem());
        var index=PhotoCatalog.cards.get(next);
        if (index!=null && index.getInt("End")<index.getInt("After") &&
                (!next.equals(caption) || mc.player.tickCount%20==0)) {
            var info=new CompoundTag();
            info.putUUID("Id",next);
            send("summary",info);
        }
        caption=next;
        if (flash>0) flash--;
        Shutter.tick();
        CompoundTag wall=null;
        if (mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof net.minecraft.world.entity.decoration.ItemFrame frame &&
                mc.level.dimension()!=Photos.STUDIO && PhotoCatalog.id(frame.getItem())!=null) {
            wall=new CompoundTag();
            wall.putUUID("Id",PhotoCatalog.id(frame.getItem()));
            wall.putInt("Frame",frame.getId());

        }
        if (mc.player.tickCount%20==0) {
            walls.values().removeIf(w -> mc.player.tickCount-w.tick>40);
            looked.values().removeIf(tick->mc.player.tickCount-tick>40);
        }
        while (ClientSetup.PHOTO_VIEW.consumeClick()) {
            if (mc.screen!=null) break;
            if (mc.level.dimension()==Photos.STUDIO) send("inside",new CompoundTag());
            else if (PhotoPane.walkIn()) break;
            else if (wall!=null) send("inspect",wall);
            else if (PhotoCuts.camera(mc.player.getMainHandItem())) send("settings",new CompoundTag());
            else if (mc.player.isHolding(stack->PhotoCatalog.id(stack)!=null)) send("held",new CompoundTag());
            else if (mc.hitResult instanceof BlockHitResult && (mc.player.isHolding(com.abovethememe.registry.ModItems.AUTHOR_BRUSH.get())
                    || mc.player.isHolding(com.abovethememe.core.conceptknife.BladeRules::canCutOutward)))
                send("mount",new CompoundTag());
        }
        if (mc.screen==null && mc.player.getUseItem().getItem() instanceof CameraItem && mc.options.keyAttack.isDown()) {
            send("cancel",new CompoundTag());
            mc.player.stopUsingItem();
        }
        FingerGesture.tick();
    }

    // Only the in-world render pass, before chat, menus or other GUI overlays.
    static void shutter() {
        if (!expose) return;
        expose=false;
        if (mc.screen!=null || mc.player==null || mc.level==null) return;
        try (NativeImage src=Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            byte[] pixels=exposure(src);
            for (int part=0;part<4;part++) {
                CompoundTag n=new CompoundTag();
                n.putUUID("Request",request);
                n.putDouble("Fov",mc.options.fov().get());
                n.putDouble("Aspect",src.getWidth()/(double)src.getHeight());
                n.putInt("Part",part);
                n.putByteArray("Pixels",Arrays.copyOfRange(pixels,part*PhotoCatalog.BYTES,(part+1)*PhotoCatalog.BYTES));
                send("cover",n);
            }
        }
    }

    static byte[] exposure(NativeImage src) {
        byte[] pixels=new byte[4*PhotoCatalog.BYTES];
        for (int i=0;i<pixels.length/2;i++) {
            int c=src.getPixelRGBA((i%256)*src.getWidth()/256,(i/256)*src.getHeight()/144);
            int packed=((c&248)<<8)|((c>>5)&2016)|((c>>19)&31);
            pixels[2*i]=(byte)(packed>>8);
            pixels[2*i+1]=(byte)packed;
        }
        return pixels;
    }

    static void releasePreview(UUID id) {
        var texture=images.remove(id+"Cover");
        if (texture!=null) mc.getTextureManager().release(texture);
    }

    static void cover(GuiGraphics g,CompoundTag card,int x,int y,int width,int height) {
        if (!card.hasUUID("Id") || card.getByteArray("Cover").length!=PhotoCatalog.BYTES) return;
        boolean full=card.getByteArray("Print").length==4*PhotoCatalog.BYTES;
        int w=full?256:128,h=full?144:72;
        String key=full?"Print":"Cover";
        g.blit(texture(card,key,w,h),x,y,width,height,0,0,w,h,w,h);
    }

    static ResourceLocation texture(CompoundTag card,String key,int w,int h) {
        return images.computeIfAbsent(card.getUUID("Id")+key,id -> {
            byte[] data=card.getByteArray(key);
            NativeImage image=new NativeImage(w,h,false);
            for (int i=0;i<data.length/2;i++) {
                int v=((data[2*i]&255)<<8)|(data[i*2+1]&255);
                image.setPixelRGBA(i%w,i/w,0xff000000|((v&31)<<19)|((v&2016)<<5)|((v>>8)&248));
            }
            return mc.getTextureManager().register("oob_photo",new DynamicTexture(image));
        });
    }

    private static ResourceLocation blankPrint() {
        return images.computeIfAbsent("empty-print",key->{
            var image=new NativeImage(128,72,false);
            for (int y=0;y<72;y++) for (int x=0;x<128;x++) {
                int grain=((x*137+y*197+x*y*1777)&7)*0x010101;
                image.setPixelRGBA(x,y,0xffd1dce1+grain);
            }
            return mc.getTextureManager().register("oob_blank",new DynamicTexture(image));
        });
    }

    // Frost on the abandoned print. Both the moving hand and the dry streak follow the same curved path.
    private static ResourceLocation frost(int step) {
        return images.computeIfAbsent("frost/"+step,key->{
            var image=new NativeImage(128,72,false);
            double progress=Math.min(1,step/20.0);
            double end=34+51*progress*progress*(3-2*progress);
            for (int y=0;y<72;y++) for (int x=0;x<128;x++) {
                double grain=((x*137+y*197+x*y*1777)&63)/63.;
                double line=38+Math.pow((x-64)/10.,2);
                double path=Math.abs(y-line+grain*1.8);
                double damp=Math.min(1,Math.min(x-4,Math.min(123-x,Math.min(y-4,60-y)))/6.);
                if (damp<=0) { image.setPixelRGBA(x,y,0); continue; }
                double alpha=(112+grain*36+18*Math.sin(x*.09+y*.24))*damp;
                int rgb=0xe3ddca;
                if (step>=0) {
                    if (x>28 && x<end && path<13) alpha*=.12+.16*Math.sin(y*4+line)*Math.sin(y*4+line);
                    if (x>31 && x<end && path>=13 && path<14.8) alpha=Math.min(231,alpha+70);
                    double u=x-end, v=y-(38+Math.pow((end-64)/10.,2));
                    double d=Math.hypot(u,v*.84)-6.1;
                    for (int i=0;i<4;i++) {
                        double finger=u+5.6-i*3.4+v*(.07*i-.07);
                        double tip=v+13+(i==1?3:i==2?2:0);
                        d=Math.min(d,Math.hypot(finger,Math.min(0,tip)+Math.max(0,v+4))-1.27);
                    }
                    d=Math.min(d,Math.hypot(u-7.5+.45*v,Math.min(0,v+5)+Math.max(0,v-2))-1.8);
                    if (d<.7) {
                        if (step<21) { rgb=0x392a20; alpha=193-grain*37; }
                        else if (d>-.7) alpha=202;
                        else { rgb=0x483d34; alpha=61+grain*52; }
                    }
                }
                image.setPixelRGBA(x,y,((int)alpha<<24)|rgb);
            }
            return mc.getTextureManager().register("oob_glass",new DynamicTexture(image));
        });
    }
    private static void glass(Wall wall,PoseStack pose,net.minecraft.client.renderer.MultiBufferSource out,int light) {
        int phase=wall.optics.getInt("Glass");
        int step=phase<0?-1:Math.min(21,(phase+Math.max(0,mc.player.tickCount-wall.tick))/2);
        var fog=out.getBuffer(net.minecraft.client.renderer.RenderType.entityTranslucent(frost(step)));
        pose.pushPose();
        pose.translate(0,0,-.058);
        PhotoClient.corner(fog,pose,-.45f,-.253125f,0,1,light);
        PhotoClient.corner(fog,pose,.45f,-.253125f,1,1,light);
        PhotoClient.corner(fog,pose,.45f,.253125f,1,0,light);
        PhotoClient.corner(fog,pose,-.45f,.253125f,0,0,light);
        pose.popPose();
    }

    static boolean frame(net.minecraft.world.entity.decoration.ItemFrame frame,ItemStack stack,PoseStack pose,net.minecraft.client.renderer.MultiBufferSource out,int light) {
        var id=PhotoCatalog.id(stack);
        var card=PhotoCatalog.cards.get(id);
        if (card==null || card.getByteArray("Cover").length!=PhotoCatalog.BYTES) return false;
        var wall=walls.get(id);
        int interval=6;
        if (wall!=null && wall.timeline.playing())
            interval=Math.min(interval,32/Math.max(1,Math.abs(wall.optics.getInt("Speed"))));
        if (mc.player!=null && mc.screen==null && frame.distanceToSqr(mc.player)<=64 && mc.level.dimension()!=Photos.STUDIO &&
                mc.player.tickCount-looked.getOrDefault(id,-10)>=interval) {
            looked.put(id,mc.player.tickCount);
            var tag=new CompoundTag();
            tag.putUUID("Id",id);
            tag.putInt("Frame",frame.getId());
            send("wall",tag);
        }
        return print(id,card,pose,out,light,null);
    }

    static void forgetWalls() { walls.clear(); looked.clear(); }

    static CompoundTag optics(UUID id) {
        var wall=walls.get(id);
        return wall==null?null:wall.optics;
    }
    static double wallTime(UUID id) {
        var wall=walls.get(id);
        return wall==null?0:wall.timeline.sample(System.nanoTime(),mc.isPaused());
    }
    static void echoes(UUID id,Vec3 eye,PoseStack stack,net.minecraft.client.renderer.MultiBufferSource out) {
        var wall=walls.get(id);
        if (wall==null) return;
        double time=wallTime(id);
        for (var actor:wall.actors) {
            var point=AvatarPlayer.position(actor,time,false).subtract(eye);
            if (point.lengthSqr()>96*96 || actor.getBoundingBox().inflate(.15).contains(eye)) continue;
            stack.pushPose();
            try {
                stack.translate(point.x,point.y,point.z);
                if (!FilmDisplay.actor(actor,stack,out,0xf000f0))
                    mc.getEntityRenderDispatcher().getRenderer(actor).render(actor,actor.getYRot(),AvatarPlayer.partial(actor),stack,out,0xf000f0);
            } finally { stack.popPose(); }
        }
    }

    static boolean print(UUID id,CompoundTag card,PoseStack pose,net.minecraft.client.renderer.MultiBufferSource out,
                         int light,PhotoPane.View view) {
        var wall=walls.get(id);
        pose.pushPose();
        try {
            boolean gap=wall!=null && wall.optics.getBoolean("Gap");
            var full=view!=null && wall!=null && wall.optics.contains("Print");
            var image=gap?blankPrint():full?texture(wall.optics,"Print",256,144):texture(card,"Cover",128,72);
            double time=wall==null?0:wall.timeline.sample(System.nanoTime(),mc.isPaused());
            int color=wall==null || gap?0xffffffff:PhotoSky.tint(wall.optics,time);
            PhotoPane.background(wall==null || gap?null:wall.optics,image,color,light,view,pose,out);
            if (wall==null || gap) return true;
            var n=wall.optics;
            Vec3 eye=new Vec3(n.getDouble("EyeX"),n.getDouble("EyeY"),n.getDouble("EyeZ"));
            float yaw=n.getFloat("Yaw");
            Vec3 aim=Vec3.directionFromRotation(n.getFloat("Pitch"),yaw),right=Vec3.directionFromRotation(0,yaw+90);
            if (view!=null) eye=view.shift(eye,aim,right);
            var motes=PhotoPlayback.wall(n,aim,right,pose,out);
            for (var e:wall.actors) {
                Vec3 delta=AvatarPlayer.position(e,time,false).subtract(eye);
                double distance=delta.dot(aim);
                if (distance<.5) continue;
                float scale=(float)(.253125/(Math.max(.1,n.getDouble("Tangent"))*distance));
                double x=delta.dot(right)*.45/(distance*n.getDouble("Tangent")*n.getDouble("Aspect"));
                double y=delta.dot(right.cross(aim))*scale;
                float width=e instanceof PhotoDouble past?past.pictureWidth():e.getBbWidth();
                float height=e instanceof PhotoDouble past?past.pictureHeight():e.getBbHeight();
                if (Math.abs(x)+scale*width*.5>.45 || y<-.258 || y+scale*height>.26) continue;
                pose.pushPose();
                pose.translate(-x,y,-.035);
                pose.scale(scale,scale,.01f);
                if (AvatarPlayer.ready(e))
                    pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-n.getFloat("Pitch")));
                else if (e instanceof PhotoDouble past && past.shaped())
                    pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(n.getFloat("Pitch")));
                pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(yaw));
                if (!FilmDisplay.actor(e,pose,out,light))
                    mc.getEntityRenderDispatcher().getRenderer(e).render(e,e.getYRot(),AvatarPlayer.partial(e),pose,out,light);
                pose.popPose();
                AvatarPlayer.aura(e,delta,motes);
            }
            for (var transfer:wall.transfers) {
                var prop=transfer.at(time);
                var d=prop.point.subtract(eye);
                double depth=d.dot(aim);
                if (depth<.5 || depth>96 || prop.hidden(eye,wall.actors)) continue;
                double scale=.253125/(Math.max(.1,n.getDouble("Tangent"))*depth);
                double x=d.dot(right)*.45/(depth*n.getDouble("Tangent")*n.getDouble("Aspect"));
                double y=d.dot(right.cross(aim))*scale;
                float size=(float)(prop.size*scale);
                if (Math.abs(x)+size*.5>.45 || Math.abs(y)+size*.5>.253125) continue;
                pose.pushPose();
                try {
                    pose.translate(-x,y,-.05);
                    pose.scale(size,size,.005f);
                    mc.getItemRenderer().renderStatic(prop.item,ItemDisplayContext.FIXED,light,
                            net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,pose,out,mc.level,0);
                } finally { pose.popPose(); }
            }
            PistonDisplay.project(n,time,eye,aim,right,pose,out,light,true,0,0);
            PropDisplay.project(n,time,eye,aim,right,pose,out,light,null,0,0);
            PhotoPlayback.sample(n,time,eye,motes);
            SparkDisplay.draw(n,time,eye,pose,out,aim,right,null,0,0);
            InkDisplay.project(n,time,eye,aim,right,pose,out,null,0,0);
            PhotoSky.wall(n,time,pose,out,light);
            if (n.contains("Glass") && mc.player!=null) glass(wall,pose,out,light);
            return true;
        } finally { pose.popPose(); }
    }

    static boolean flashing() { return flash>0; }
    static void hud(GuiGraphics g) {
        if (mc.player==null || mc.level==null || mc.options.hideGui || mc.screen!=null) return;
        int w=g.guiWidth(),h=g.guiHeight();
        String key=ClientSetup.PHOTO_VIEW.getTranslatedKeyMessage().getString();
        if (!lost() && mc.level.dimension()==Photos.STUDIO)
            com.abovethememe.client.gui.AnomalyHud.film(g);
        if (PhotoView.active()) { PhotoView.hud(g,w,h,key,timeline.frame); return; }
        Shutter.paper(g,w,h);
        PhotoPane.hud(g,w,h);
        if (flashing()) g.fill(0,0,w,h,(flash*38<<24)|0xffffff);
        if (!lost() && mc.level.dimension()==Photos.STUDIO) {
            if (facingEdge()) {
                String forward=mc.options.keyUp.getTranslatedKeyMessage().getString();
                g.drawCenteredString(mc.font,(clock.getBoolean("Open")?forward+"  跨出白边":"持续 "+forward+"  挤开纸角")+
                        "     左键  敲纸",w/2,h-62,0xfff1ecdc);
            }
        }
        if (PhotoCuts.camera(mc.player.getMainHandItem())) {
            String mode=PhotoActions.sealing(mc.player.getMainHandItem())?"封印":"记录";
            if (mc.player.getUseItem().getItem() instanceof CameraItem) {
                boolean quiet=PhotoPort.tag(mc.player.getMainHandItem()).getLong("QuietUntil")>mc.level.getGameTime();
                int ink=quiet?0xffe2b278:0xfff5efe1;
                if (quiet) {
                    for (int sx:new int[]{1,-1}) {
                        int x=sx<0?12:w-12;
                        for (int y=23;y<h-22;y+=12) g.fill(x-2,y,x+2,y+6,0xc8e2b278);
                    }
                }
                for (int sx:new int[]{1,-1}) for (int sy:new int[]{1,-1}) {
                    int x=sx<0?18:w-18,y=sy<0?16:h-16;
                    g.fill(x,y,x-18*sx,y-sy,ink);
                    g.fill(x,y,x-sx,y-18*sy,ink);
                }
                g.drawCenteredString(mc.font,(quiet?"普通底片":mode)+"    松开快门    左键取消",w/2,h-63,0xfff3e8cb);
            } else if (com.abovethememe.client.gui.AnomalyHud.Hint.CAMERA.show(mode.hashCode())) g.drawCenteredString(mc.font,mode+"    按住右键取景     "+key+"  机背",w/2,h-63,0xffe9ddc3);
        }
        int holding=FingerGesture.progress();
        if (holding>0 && holding<=10) g.fill(w/2-10,h/2+10,w/2-10+holding*2,h/2+11,0xffe5d5c1);
    }

    private static void pose(CompoundTag packet,Map<UUID,PhotoDouble> ghosts,Map<UUID,LivingEntity> animals) {
        if (mc.level==null) return;
        UUID photo=packet.getUUID("Id");
        var frames=packet.getList("Poses",10);
        var rides=new RideDisplay(packet,frames);
        var ink=packet.contains(PhotoInk.INK)?packet.getList(PhotoInk.INK,10):null;
        Set<UUID> present=new HashSet<>(),mobs=new HashSet<>();
        for (Tag raw:frames) {
            CompoundTag row=(CompoundTag)raw;
            if (!row.hasUUID("Key")) continue;
            UUID id=row.getUUID("Key");
            LivingEntity actor;
            if (row.contains("Mob")) {
                var type=ResourceLocation.tryParse(row.getString("Mob"));
                if (type==null) continue;
                actor=animals.get(id);
                var kind=BuiltInRegistries.ENTITY_TYPE.containsKey(type)?BuiltInRegistries.ENTITY_TYPE.get(type):null;
                if (row.getBoolean("RecordedModel") || row.getBoolean("FilmObject") || kind==null || unavailableActors.contains(kind)) {
                    actor=FilmDisplay.stand(photo,row,actor);
                } else if (actor==null || actor.getType()!=kind) {
                    var created=kind==EntityType.HORSE?new RideDisplay.FilmHorse():com.abovethememe.util.EntityFactory.create(kind,mc.level);
                    if (created instanceof LivingEntity mob) actor=mob;
                    else {
                        unavailableActors.add(kind);
                        actor=FilmDisplay.stand(photo,row,actor);
                    }
                }
                animals.put(id,actor);
                mobs.add(id);
                if (!row.getBoolean("PastAnimal") && actor instanceof Mob mob)
                    AvatarPlayer.appearance(mob,PhotoMotion.animalState(row));
            } else {
                if (!row.hasUUID("Skin")) continue;
                present.add(id);
                var profile=new GameProfile(row.getUUID("Skin"),row.getString("Name"));
                var prior=ghosts.get(id);
                if (prior==null || !profile.equals(prior.getGameProfile())) {
                    prior=new PhotoDouble(mc.level,profile);
                    ghosts.put(id,prior);
                }
                prior.show(row);
                FilmDisplay.dress(photo,row,prior);
                actor=prior;
            }
            if (actor instanceof RideDisplay.FilmHorse horse) horse.coat=row.getInt("Coat");
            AvatarPlayer.bind(photo,actor,row,rides.link(row),ink);
            Vec3 at=new Vec3(row.getDouble("X"),row.getDouble("Y"),row.getDouble("Z"));
            float pace=(float)Math.min(1,actor.position().distanceTo(at)*2);
            actor.moveTo(at.x,at.y,at.z,row.getFloat("Yaw"),row.getFloat("Pitch"));
            actor.yHeadRotO=actor.yHeadRot=row.getFloat("Yaw");
            actor.yBodyRotO=actor.yBodyRot=row.getFloat("Body");
            actor.setOnGround(row.getBoolean("Ground"));
            actor.setShiftKeyDown(row.getBoolean("Crouch"));
            actor.setSprinting(row.getBoolean("Sprint"));
            actor.setSwimming(row.getBoolean("Swim"));
            actor.deathTime=Math.max(0,Math.min(20,row.getInt("Death")));
            actor.setPose(row.getBoolean("Swim")?Pose.SWIMMING:row.getBoolean("Flying")?Pose.FALL_FLYING:
                    row.getBoolean("Crouch")?Pose.CROUCHING:Pose.STANDING);
            if (row.contains("Stride")) {
                actor.walkAnimation.update(row.getFloat("Stride")-actor.walkAnimation.position(),1);
                actor.walkAnimation.setSpeed(row.getBoolean("Riding")?0:row.getFloat("Pace"));
            } else actor.walkAnimation.update(pace,.75f);
            if (actor instanceof RemotePlayer || actor instanceof com.abovethememe.entity.ImpostorEntity) {
                for (var slot:EquipmentSlot.values()) {
                    if (slot==EquipmentSlot.MAINHAND) continue;
                    var item=FilmDisplay.worn(photo,row,slot);
                    if (!ItemStack.matches(actor.getItemBySlot(slot),item)) actor.setItemSlot(slot,item);
                }
            }
            actor.attackAnim=actor.oAttackAnim=row.getFloat("SwingProgress");
            if (row.getBoolean("PastAnimal") && actor instanceof Mob) continue;
            var held=FilmDisplay.worn(photo,row,EquipmentSlot.MAINHAND);
            if (!ItemStack.matches(actor.getMainHandItem(),held)) actor.setItemInHand(InteractionHand.MAIN_HAND,held);
            if (actor instanceof com.abovethememe.entity.ImpostorEntity imp) imp.showPhotoPose(row);
            actor.swingingArm=row.getBoolean("OffSwing")?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;
            var hand=row.getBoolean("OffUse")?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;
            if (actor.isUsingItem() && (!row.getBoolean("Using") || actor.getUsedItemHand()!=hand)) actor.stopUsingItem();
            if (row.getBoolean("Using") && !actor.isUsingItem()) actor.startUsingItem(hand);
        }
        ghosts.keySet().retainAll(present);
        animals.keySet().retainAll(mobs);
    }
    private record PortraitHit(UUID id,int x,int y,int half,int height) {}
    private static final List<PortraitHit> portraits=new ArrayList<>();
    static UUID portrait(double x,double y) {
        for (int i=portraits.size()-1;i>=0;i--) {
            var hit=portraits.get(i);
            if (Math.abs(x-hit.x)<=hit.half && y>=hit.y-hit.height && y<=hit.y) return hit.id;
        }
        return null;
    }
    static UUID pointed() {
        if (mc.level==null || !clock.getBoolean("Inside")) return null;
        var camera=mc.gameRenderer.getMainCamera();
        Vec3 from=camera.getPosition();
        Vec3 to=from.add(Vec3.directionFromRotation(camera.getXRot(),camera.getYRot()).scale(96));
        UUID best=null;
        double d=mc.level.clip(new net.minecraft.world.level.ClipContext(from,to,
                net.minecraft.world.level.ClipContext.Block.VISUAL,
                net.minecraft.world.level.ClipContext.Fluid.NONE,mc.player)).getLocation().distanceToSqr(from);
        for (var raw:clock.getList("Poses",10)) {
            var row=(CompoundTag)raw;
            if (!row.hasUUID("Key")) continue;
            var actor=figure(row.getUUID("Key"));
            if (actor==null) continue;
            var hit=actor.getBoundingBox().inflate(.12).clip(from,to);
            if (hit.isPresent() && hit.get().distanceToSqr(from)<d) {
                d=hit.get().distanceToSqr(from);
                best=row.getUUID("Key");
            }
        }
        return best;
    }
    static void preview(GuiGraphics g,CompoundTag card,int x,int y) {
        portraits.clear();
        if (mc.level==null || clock.getBoolean("Inside") || !clock.hasUUID("Id") ||
                !card.getUUID("Id").equals(clock.getUUID("Id")) || card.getBoolean("Ordinary")) return;
        Vec3 camera=new Vec3(clock.getDouble("EyeX"),clock.getDouble("EyeY"),clock.getDouble("EyeZ"));
        float yaw=clock.getFloat("Yaw");
        Vec3 ahead=Vec3.directionFromRotation(clock.getFloat("Pitch"),yaw);
        Vec3 right=Vec3.directionFromRotation(0,yaw+90);
        Vec3 up=right.cross(ahead);
        // Scissors must stay axis-aligned even while the emulsion turns. A rotated
        // rectangle gives the 26.3 picture-in-picture renderer an empty clip.
        g.enableScissor(x-117,y-66,x+117,y+66);
        g.pose().pushPose();
        try {
            if (mc.screen instanceof PhotoScreen sheet) sheet.lift(g,x,y);
            var ids=new IdentityHashMap<LivingEntity,UUID>();
            ghosts.forEach((id,e)->ids.put(e,id));
            animals.forEach((id,e)->ids.put(e,id));
            var figures=new ArrayList<LivingEntity>(ids.keySet());
            figures.sort(Comparator.comparingDouble((LivingEntity e)->e.distanceToSqr(camera)).reversed());
            double sy=66/Math.max(.1,clock.getDouble("Tangent"));
            double sx=117/Math.max(.1,clock.getDouble("Tangent")*clock.getDouble("Aspect"));
            double time=timeline.sample(System.nanoTime(),mc.isPaused());
            var motes=PhotoPlayback.preview(clock,time,g,x,y,camera,ahead,right,up,sx,sy);
            for (var actor:figures) {
                Vec3 delta=AvatarPlayer.position(actor,time,true).subtract(camera);
                double distance=delta.dot(ahead);
                if (distance<.5 || distance>96) continue;
                double exactScale=Math.max(1,Math.min(256,sy/distance));
                double horizontal=delta.dot(right)*sx/distance,vertical=delta.dot(up)*sy/distance;
                if (clock.contains("Footstep") && actor instanceof net.minecraft.world.entity.npc.Villager) {
                    double t=Math.min(1,Math.max(0,(clock.getInt("Footstep")+sinceClock())/52.));
                    double walk=t*t*(3-2*t);
                    vertical-=walk*44+Math.max(0,t-.8)*600-Math.abs(Math.sin(t*17))*3;
                    horizontal+=Math.sin(t*17)*2;
                    exactScale*=1+walk*.93;
                }
                int px=x+(int)Math.round(horizontal),py=y-(int)Math.round(vertical);
                int scale=(int)Math.round(exactScale);
                float height=actor instanceof PhotoDouble past?past.pictureHeight():actor.getBbHeight();
                if (Math.abs(px-x)<=117+scale && py>=y-66 && py<y+66+height*scale) {
                    portraits.add(new PortraitHit(ids.get(actor),px,py,Math.max(3,Math.round(scale*actor.getBbWidth()*.6f)),
                            Math.max(4,Math.round(height*scale))));
                    if (actor.onGround()) {
                        int r=Math.max(1,Math.min(94,Math.round(actor.getBbWidth()*scale*.53f)));
                        int h=Math.max(1,r/4);
                        for (int line=-h;line<=h;line++) {
                            int span=(int)Math.round(r*Math.sqrt(1-(double)(line*line)/((h+.5)*(h+.5))));
                            g.fill(px-span,py+line,px+span,py+line+1,0x44131112);
                        }
                    }
                    g.pose().pushPose();
                    try {
                        g.pose().translate(px+horizontal-Math.round(horizontal),py-vertical+Math.round(vertical),0);
                        float fine=(float)(exactScale/scale);
                        g.pose().scale(fine,fine,1);
                        g.pose().translate(-px,-py,0);
                        if (!FilmDisplay.portrait(g,actor,px,py,scale,yaw,clock.getFloat("Pitch")))
                            PhotoClient.drawPlayer(g,actor,px,py,scale,yaw,clock.getFloat("Pitch"));
                    } finally { g.pose().popPose(); }
                    AvatarPlayer.aura(actor,delta,motes);
                }
            }
            for (var transfer:transfers) {
                var prop=transfer.at(time);
                var d=prop.point.subtract(camera);
                double depth=d.dot(ahead);
                if (depth<.5 || depth>96 || prop.hidden(camera,figures)) continue;
                double u=d.dot(right)*sx/depth,v=d.dot(up)*sy/depth;
                float size=(float)Math.max(1,prop.size*sy/depth);
                if (Math.abs(u)>117+size/2 || Math.abs(v)>66+size/2) continue;
                g.pose().pushPose();
                try {
                    g.pose().translate(x+u,y-v,200);
                    g.pose().scale(size/16,size/16,1);
                    g.renderItem(prop.item,-8,-8);
                } finally { g.pose().popPose(); }
            }
            PistonDisplay.project(clock,time,camera,ahead,right,g.pose(),g.bufferSource(),
                    net.minecraft.client.renderer.LightTexture.FULL_BRIGHT,false,x,y);
            if (clock.contains(PhotoPistons.KEY)) g.flush();
            PropDisplay.project(clock,time,camera,ahead,right,g.pose(),g.bufferSource(),
                    net.minecraft.client.renderer.LightTexture.FULL_BRIGHT,g,x,y);
            PhotoPlayback.sample(clock,time,camera,motes);
            g.flush();
            SparkDisplay.draw(clock,time,camera,g.pose(),g.bufferSource(),ahead,right,g,x,y);
            InkDisplay.project(clock,time,camera,ahead,right,g.pose(),g.bufferSource(),g,x,y);
            PhotoSky.preview(clock,time,g,x,y);
        } finally {
            g.pose().popPose();
            g.disableScissor();
        }
    }
    static void inventory(GuiGraphics g,CreativeModeInventoryScreen screen) {
        for (var slot:screen.getMenu().slots) {
            if (!slot.isActive() || !(slot.getItem().getItem() instanceof PhotoPaper)) continue;
            var card=PhotoCatalog.cards.get(PhotoCatalog.id(slot.getItem()));
            if (card==null || !card.contains("Cover")) continue;
            int x=slot.x+screen.getGuiLeft(),y=slot.y+screen.getGuiTop();
            g.pose().pushPose();
            g.pose().translate(0,0,340);
            g.fill(x,y+1,x+16,y+15,0xfff2e6c9);
            cover(g,card,x+1,y+2,14,9);
            g.fill(x+1,y+12,x+15,y+14,PhotoShelf.tint(card));
            g.pose().popPose();
        }
        var hover=screen.getSlotUnderMouse();
        if (hover==null) return;
        var card=PhotoCatalog.cards.get(PhotoCatalog.id(hover.getItem()));
        if (card==null) return;
        if (screen instanceof PhotoShelf shelf && shelf.above$albumOpen() && PhotoShelf.hasCaption(hover.getItem())) {
            PhotoShelf.caption(g,screen,card,hover.x+screen.getGuiLeft()+8);
            return;
        }
        if (!card.contains("Cover")) return;
        int x=screen.getGuiLeft()>=142?screen.getGuiLeft()-140:screen.getGuiLeft()+screen.getXSize()+8;
        if (x+132>g.guiWidth()) return;
        int y=screen.getGuiTop()+12;
        g.fill(x,y,x+132,y+90,0xfff2e6c9);
        cover(g,card,x+2,y+2,128,72);
        g.drawString(mc.font,PhotoScreen.stamp(-card.getInt("Before"))+"   /   "+PhotoScreen.stamp(card.getInt("End")),x+12,y+77,0xff443b30,false);
    }
    private static void edge(PoseStack pose,Vec3 eye) {
        boolean window=PhotoPass.window(pose,eye);
        PhotoRipple.peek(clock,pose,eye);
        if (window && clock.getInt("Dent")==0 && clock.getInt("Push")==0) return;
        if (!clock.contains("EdgeX") || clock.getBoolean("Lost")) return;
        var at=new Vec3(clock.getDouble("EdgeX"),clock.getDouble("EdgeY"),clock.getDouble("EdgeZ")).subtract(eye);
        if (at.lengthSqr()>1600) return;
        var buffer=mc.renderBuffers().bufferSource();
        var layer=net.minecraft.client.renderer.RenderType.debugQuads();
        var v=buffer.getBuffer(layer);
        pose.pushPose();
        pose.translate(at.x,at.y+.035,at.z);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-clock.getFloat("EdgeYaw")));
        float elapsed=sinceClock();
        int push=clock.getInt("Push");
        float gap=clock.getBoolean("Open")?1:push==0?0:Math.min(1,(push+elapsed)/120f);
        float curl=Math.max(0,clock.getInt("Dent")-elapsed)*.007f;
        // Fine corner marks and a glowing paper seam that opens from the middle.
        for (int side:new int[]{-1,1}) {
            float x=.94f*side;
            PhotoClient.strip(v,pose,x-.012f,0,x+.012f,.48f+1.73f*gap,228,208);
            PhotoClient.strip(v,pose,x-.012f,1.89f,x+.012f,2.21f,226,212);
            PhotoClient.strip(v,pose,x,2.21f,x-side*(.24f+.7f*gap),2.23f,246,224);
            PhotoClient.strip(v,pose,0,0,x,.035f,246,215);
            if (gap>0) PhotoClient.strip(v,pose,0,.035f,x*gap,.12f+curl,255,248);
        }
        pose.popPose();
        buffer.endBatch(layer);
    }
    // The prop is drawn from the sampled gesture. It has no world entity,
    // collision, inventory, timer or dependency on a chest still being here.
    // Anchor once per update, then follow the hand in every rendered frame.
    private static List<Transfer> transfers(CompoundTag at,Map<UUID,PhotoDouble> actors) {
        var result=new ArrayList<Transfer>();
        for (var t:at.getList("Poses",10)) {
            var row=(CompoundTag)t;
            if (!row.contains("ExchangeAt") || !row.hasUUID("Key")) continue;
            var actor=actors.get(row.getUUID("Key"));
            if (actor==null) continue;
            var item=FilmDisplay.item(at.getUUID("Id"),row.getString("Exchange"));
            if (item.isEmpty()) continue;
            var box=Vec3.atCenterOf(BlockPos.of(row.getLong("ExchangeAt"))).add(0,.43,0);
            if (actor.position().distanceToSqr(box)>121) continue;
            result.add(new Transfer(item,actor,box,row.getInt("T")-row.getInt("Reach"),row.getBoolean("Taking")));
        }
        return result;
    }
    private static void exchanges(PoseStack stack,Vec3 eye,net.minecraft.client.renderer.MultiBufferSource out) {
        for (var transfer:transfers) {
            var prop=transfer.at(timeline.frame);
            if (prop.point.distanceToSqr(eye)>4096) continue;
            var d=prop.point.subtract(eye);
            stack.pushPose();
            try {
                stack.translate(d.x,d.y,d.z);
                stack.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
                stack.scale(prop.size,prop.size,prop.size);
                mc.getItemRenderer().renderStatic(prop.item,ItemDisplayContext.FIXED,
                        net.minecraft.client.renderer.LevelRenderer.getLightColor(mc.level,BlockPos.containing(prop.point)),
                        net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,stack,out,mc.level,0);
            } finally { stack.popPose(); }
        }
    }

    static void render(PoseStack stack,Vec3 eye,float partial) {
        PhotoCrossing.render(stack,eye);
        PhotoPane.render(stack,eye,partial);
        if (mc.level==null || mc.level.dimension()!=Photos.STUDIO || lost()) return;
        var buffer=mc.renderBuffers().bufferSource();
        if (!PhotoView.active()) timeline.sample(System.nanoTime(),mc.isPaused());
        PhotoSky.update(clock,timeline.frame,false);
        GrayHorizon.render(stack,eye,clock);
        if (clock.getBoolean("Inside")) FilmDisplay.blocks(stack,eye,buffer,clock);
        var motes=clock.getBoolean("Inside")?PhotoPlayback.world(clock,timeline.frame,eye,stack,buffer):null;
        if (motes!=null) for (var actor:animals.values()) renderFigure(stack,eye,buffer,actor,motes);
        for (var actor:ghosts.values()) renderFigure(stack,eye,buffer,actor,motes);
        if (clock.getBoolean("Inside") || !ghosts.isEmpty() || !animals.isEmpty()) {
            exchanges(stack,eye,buffer);
            if (clock.getBoolean("Inside")) {
                PistonDisplay.world(clock,timeline.frame,eye,stack,buffer);
                PropDisplay.world(clock,timeline.frame,eye,stack,buffer);
                PhotoPlayback.sample(clock,timeline.frame,eye,motes);
                SparkDisplay.draw(clock,timeline.frame,eye,stack,buffer,null,null,null,0,0);
                PhotoSky.world(stack,eye,buffer);
            }
            buffer.endBatch();
        }
        PhotoRipple.studio(clock,stack,eye,buffer,partial);
        edge(stack,eye);
    }

    private static void renderFigure(PoseStack stack,Vec3 eye,net.minecraft.client.renderer.MultiBufferSource buffer,
                                     LivingEntity actor,PhotoPlayback.Sprite motes) {
        if (!PhotoView.show(actor)) return;
        Vec3 p=AvatarPlayer.position(actor,timeline.frame,false).subtract(eye);
        // The photographer can stand inside their recorded self. Cull only the intersecting body.
        if (p.lengthSqr()>16384 || actor.getBoundingBox().inflate(.18).contains(eye)
                || actor.getEyePosition().distanceToSqr(eye)<.36) return;
        stack.pushPose();
        stack.translate(p.x,p.y,p.z);
        boolean drawn=FilmDisplay.actor(actor,stack,buffer,net.minecraft.client.renderer.LevelRenderer.getLightColor(mc.level,actor.blockPosition()));
        stack.popPose();
        if (motes!=null) AvatarPlayer.aura(actor,p,motes);
        if (drawn) return;
        mc.getEntityRenderDispatcher().render(actor,p.x,p.y,p.z,actor.getYRot(),AvatarPlayer.partial(actor),stack,buffer,
                mc.getEntityRenderDispatcher().getPackedLightCoords(actor,AvatarPlayer.partial(actor)));
    }
}

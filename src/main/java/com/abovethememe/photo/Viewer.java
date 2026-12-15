package com.abovethememe.photo;

import com.abovethememe.network.*;
import com.abovethememe.registry.ModCreativeTabs;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.*;
import net.minecraft.client.*;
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
    private static final Map<UUID,RemotePlayer> ghosts=new HashMap<>();
    private static final Map<String,ResourceLocation> images=new HashMap<>();
    private static int holding,flash;
    private static boolean creative,expose;
    static boolean joined;
    static final Set<UUID> fingers=new HashSet<>();
    private static CompoundTag clock=new CompoundTag();
    static void send(String op,CompoundTag data) { ModNetwork.sendToServer(new PhotoPacket(op,data)); }
    static void folder() {
        var path=PhotoPort.folder();
        try { java.nio.file.Files.createDirectories(path); net.minecraft.Util.getPlatform().openFile(path.toFile()); }
        catch (java.io.IOException e) { com.abovethememe.AboveTheMemeMod.LOGGER.warn("Photo folder",e); }
    }
    static void clear() {
        ghosts.clear();
        clock=new CompoundTag();
        for (var loc:images.values()) mc.getTextureManager().release(loc);
        images.clear();
        PhotoCatalog.cards.clear();
        joined=false;
        expose=false;
        flash=0;
        holding=0;
        creative=false;
    }
    private static void refresh() {
        if (mc.level==null || mc.player==null) return;
        ModCreativeTabs.PHOTOS.get().buildContents(new CreativeModeTab.ItemDisplayParameters(
                mc.level.enabledFeatures(),mc.player.canUseGameMasterBlocks(),mc.level.registryAccess()));
    }
    public static void receive(String op,CompoundTag n) {
        switch (op) {
            case "clear" -> { boolean wasJoined=joined; clear(); joined=wasJoined; }
            case "card" -> {
                if (!n.hasUUID("Id")) return;
                UUID id=n.getUUID("Id");
                PhotoCatalog.cards.put(id,n);
                for (String size:new String[]{"Cover","Print"}) {
                    var old=images.remove(id+size);
                    if (old!=null) mc.getTextureManager().release(old);
                }
            }
            case "refresh" -> refresh();
            case "expose" -> { if (mc.screen==null && mc.player!=null && mc.player.isHolding(PhotoCuts::camera)) expose=true; }
            case "finger" -> {
                UUID who=n.getUUID("Player");
                if (n.getBoolean("Joined")) fingers.add(who);
                else fingers.remove(who);
                if (mc.player!=null && mc.player.getUUID().equals(who)) joined=fingers.contains(who);
            }
            case "settings","show" -> mc.setScreen(new PhotoScreen(n,op.equals("settings")));
            case "outside" -> { ghosts.clear(); clock=new CompoundTag(); }
            case "clock" -> {
                if (!n.contains("Rim") && clock.contains("Rim") && clock.hasUUID("Id") && clock.getUUID("Id").equals(n.getUUID("Id")))
                    n.put("Rim",clock.get("Rim"));
                clock=n;
                if (mc.screen instanceof PhotoScreen s) s.update(n);
                pose(n.getList("Poses",10));
            }
        }
    }

    static void tick() {
        if (mc.player==null || mc.level==null) return;
        boolean open=mc.screen instanceof CreativeModeInventoryScreen;
        if (open && !creative) send("scan",new CompoundTag());
        creative=open;
        if (flash>0) flash--;
        while (ClientSetup.PHOTO_VIEW.consumeClick()) {
            if (mc.screen!=null) break;
            if (mc.level.dimension()==Photos.STUDIO) send("inside",new CompoundTag());
            else if (PhotoCuts.camera(mc.player.getMainHandItem())) send("settings",new CompoundTag());
        }
        if (mc.screen==null && joined && mc.player.getMainHandItem().isEmpty() && mc.options.keyUse.isDown()) {
            if (++holding==10) {
                CompoundTag tag=new CompoundTag();
                tag.putInt("Target",mc.hitResult instanceof EntityHitResult hit?hit.getEntity().getId():-1);
                send("touch",tag);
            }
        } else holding=0;
    }

    // Only the in-world render pass, before chat, menus or other GUI overlays.
    static void shutter() {
        if (!expose) return;
        expose=false;
        if (mc.screen!=null || mc.player==null || mc.level==null) return;
        try (NativeImage src=Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            byte[] pixels=new byte[4*PhotoCatalog.BYTES];
            for (int i=0;i<pixels.length/2;i++) {
                int c=src.getPixelRGBA((i%256)*src.getWidth()/256,(i/256)*src.getHeight()/144);
                int packed=((c&248)<<8)|((c>>5)&2016)|((c>>19)&31);
                pixels[2*i]=(byte)(packed>>8);
                pixels[2*i+1]=(byte)packed;
            }
            for (int part=0;part<4;part++) {
                CompoundTag n=new CompoundTag();
                n.putInt("Part",part);
                n.putByteArray("Pixels",Arrays.copyOfRange(pixels,part*PhotoCatalog.BYTES,(part+1)*PhotoCatalog.BYTES));
                send("cover",n);
            }
            flash=5;
        }
    }

    static void cover(GuiGraphics g,CompoundTag card,int x,int y,int width,int height) {
        if (!card.hasUUID("Id") || card.getByteArray("Cover").length!=PhotoCatalog.BYTES) return;
        boolean full=card.getByteArray("Print").length==4*PhotoCatalog.BYTES;
        int w=full?256:128,h=full?144:72;
        String key=full?"Print":"Cover";
        var loc=images.computeIfAbsent(card.getUUID("Id")+key,id -> {
            byte[] data=card.getByteArray(key);
            NativeImage image=new NativeImage(w,h,false);
            for (int i=0;i<data.length/2;i++) {
                int v=((data[2*i]&255)<<8)|(data[i*2+1]&255);
                image.setPixelRGBA(i%w,i/w,0xff000000|((v&31)<<19)|((v&2016)<<5)|((v>>8)&248));
            }
            return mc.getTextureManager().register("oob_photo",new DynamicTexture(image));
        });
        g.blit(loc,x,y,width,height,0,0,w,h,w,h);
    }

    static void hud(GuiGraphics g) {
        if (mc.player==null || mc.level==null || mc.options.hideGui || mc.screen!=null) return;
        int w=g.guiWidth(),h=g.guiHeight();
        String key=ClientSetup.PHOTO_VIEW.getTranslatedKeyMessage().getString();
        if (flash>0) g.fill(0,0,w,h,(flash*38<<24)|0xffffff);
        if (clock.getBoolean("Lost") && mc.level.dimension()==Photos.STUDIO) {
            g.fill(0,0,w,h,0xdd858783);
            g.drawCenteredString(mc.font,"迷 失    /    "+key+"  拨回快门",w/2,h/2+21,0xfff5f1ea);
        } else if (mc.level.dimension()==Photos.STUDIO) {
            g.drawCenteredString(mc.font,key+"   "+PhotoScreen.stamp(clock.getInt("Time")),w/2,11,0xffeae6d9);
        }
        if (PhotoCuts.camera(mc.player.getMainHandItem()))
            g.drawCenteredString(mc.font,"右键  拍摄     "+key+"  机背",w/2,h-63,0xffe9ddc3);
        if (holding>0 && holding<=10) g.fill(w/2-10,h/2+10,w/2-10+holding*2,h/2+11,0xffe5d5c1);
    }

    private static void pose(ListTag frames) {
        if (mc.level==null) return;
        Set<UUID> present=new HashSet<>();
        for (Tag raw:frames) {
            CompoundTag row=(CompoundTag)raw;
            UUID id=row.getUUID("Key");
            present.add(id);
            var actor=ghosts.computeIfAbsent(id,key->new RemotePlayer(mc.level,new GameProfile(row.getUUID("Skin"),row.getString("Name"))));
            Vec3 at=new Vec3(row.getDouble("X"),row.getDouble("Y"),row.getDouble("Z"));
            float pace=(float)Math.min(1,actor.position().distanceTo(at)*2);
            actor.moveTo(at.x,at.y,at.z,row.getFloat("Yaw"),row.getFloat("Pitch"));
            actor.yHeadRotO=actor.yHeadRot=row.getFloat("Yaw");
            actor.yBodyRotO=actor.yBodyRot=row.getFloat("Body");
            actor.setShiftKeyDown(row.getBoolean("Crouch"));
            actor.setPose(row.getBoolean("Crouch")?Pose.CROUCHING:Pose.STANDING);
            actor.walkAnimation.update(pace,.75f);
            actor.attackAnim=actor.oAttackAnim=row.getFloat("SwingProgress");
            var name=ResourceLocation.tryParse(row.getString("Hand"));
            if (name!=null) actor.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(BuiltInRegistries.ITEM.get(name)));
        }
        ghosts.keySet().retainAll(present);
    }
    static void preview(GuiGraphics g,CompoundTag card,int x,int y) {
        if (mc.level==null || clock.getBoolean("Inside") || !clock.hasUUID("Id") ||
                !card.getUUID("Id").equals(clock.getUUID("Id")) || card.getBoolean("Ordinary")) return;
        Vec3 camera=new Vec3(clock.getDouble("EyeX"),clock.getDouble("EyeY"),clock.getDouble("EyeZ"));
        float yaw=clock.getFloat("Yaw");
        Vec3 ahead=Vec3.directionFromRotation(clock.getFloat("Pitch"),yaw);
        Vec3 right=Vec3.directionFromRotation(0,yaw+90);
        Vec3 up=right.cross(ahead);
        g.enableScissor(x-117,y-66,x+117,y+66);
        try {
            for (var actor:ghosts.values()) {
                Vec3 delta=actor.position().subtract(camera);
                double distance=delta.dot(ahead);
                if (distance<.5 || distance>96) continue;
                int scale=(int)Math.max(1,94/distance);
                int px=x+(int)(delta.dot(right)*94/distance),py=y-(int)(delta.dot(up)*94/distance);
                if (Math.abs(px-x)<=117+scale && py>=y-66 && py<y+66+2*scale)
                    PhotoClient.drawPlayer(g,actor,px,py,scale,yaw);
            }
        } finally { g.disableScissor(); }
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
            g.pose().popPose();
        }
        var hover=screen.getSlotUnderMouse();
        if (hover==null) return;
        var card=PhotoCatalog.cards.get(PhotoCatalog.id(hover.getItem()));
        if (card==null || !card.contains("Cover")) return;
        int x=screen.getGuiLeft()>=142?screen.getGuiLeft()-140:screen.getGuiLeft()+screen.getXSize()+8;
        if (x+132>g.guiWidth()) return;
        int y=screen.getGuiTop()+12;
        g.fill(x,y,x+132,y+90,0xfff2e6c9);
        cover(g,card,x+2,y+2,128,72);
        g.drawString(mc.font,PhotoScreen.stamp(-card.getInt("Before"))+"   /   "+PhotoScreen.stamp(card.getInt("End")),x+12,y+77,0xff443b30,false);
    }
    static void render(PoseStack stack,Vec3 eye) {
        if (mc.level==null || mc.level.dimension()!=Photos.STUDIO) return;
        var buffer=mc.renderBuffers().bufferSource();
        for (RemotePlayer actor:ghosts.values()) {
            Vec3 p=actor.position().subtract(eye);
            // The photographer can stand inside their recorded self. Cull only the intersecting body.
            if (p.lengthSqr()>16384 || actor.getBoundingBox().inflate(.18).contains(eye)
                    || actor.getEyePosition().distanceToSqr(eye)<.36) continue;
            mc.getEntityRenderDispatcher().render(actor,p.x,p.y,p.z,actor.getYRot(),1,stack,buffer,
                    mc.getEntityRenderDispatcher().getPackedLightCoords(actor,1));
        }
        if (!ghosts.isEmpty()) buffer.endBatch();
        PhotoClient.horizon(stack,eye,clock);
    }
}

package com.abovethememe.photo;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import java.util.*;

/** Render only local, validated quads. A substitute actor exists solely on the viewer's client. */
final class FilmDisplay {
    private static final Minecraft mc=Minecraft.getInstance();
    private static final Map<UUID,Sheet> sheets=new LinkedHashMap<>(8,.75f,true);
    private static final Map<LivingEntity,Actor> actors=new WeakHashMap<>();
    private record Actor(UUID photo,FilmMotion.Ref ref,String role,int time,float width,float height,
                         int offset,int low,int high) {}
    private record Paint(Mesh mesh,byte[] pixels) {}
    private record Skin(ResourceLocation id,int flags) {}
    private static final class Sheet {
        final FilmLink.Parts parts=new FilmLink.Parts();
        final FilmWindow poses=new FilmWindow();
        final SparkDisplay dust=new SparkDisplay();
        final Map<String,Mesh> meshes=new HashMap<>();
        final Map<String,Skin> skins=new HashMap<>();
        final Map<String,ItemStack> items=new HashMap<>();
        final List<String> slots=new ArrayList<>();
        int bytes;
        private final Map<Paint,ResourceLocation[]> changed=new LinkedHashMap<>(32,.75f,true);
        private record Sprite(ResourceLocation id,int bytes) {}
        // The receiver interns the bytes for each advertised sprite. Mesh variants can share it.
        private final Map<byte[],Sprite> sprites=new LinkedHashMap<>(FilmWindow.COUNT,.75f,true);
        private final ResourceLocation[] bindings=new ResourceLocation[FilmPixels.LAYERS];
        private int spriteBytes;
        ResourceLocation[] bind(Mesh mesh,FilmWindow.Blend motion) {
            var base=motion.pixels().length==0?null:paint(mesh,motion.pixels());
            var tiles=motion.tiles();
            if (tiles.mask==0) return base;
            Arrays.fill(bindings,null);
            if (base!=null) System.arraycopy(base,0,bindings,0,Math.min(base.length,bindings.length));
            for (int i=0;i<tiles.slots.length;i++) {
                var tile=tiles.slots[i];
                if (tile==null) continue;
                var sprite=sprites.get(tile);
                if (sprite==null) {
                    var ink=FilmTiles.image(tile);
                    if (ink==null) continue;
                    sprite=new Sprite(Mesh.upload(ink),ink.rgba().length*4);
                    sprites.put(tile,sprite);
                    spriteBytes+=sprite.bytes;
                    while (spriteBytes>(4<<20) || sprites.size()>FilmWindow.COUNT) {
                        var oldest=sprites.values().iterator();
                        var expired=oldest.next();
                        oldest.remove();
                        spriteBytes-=expired.bytes;
                        mc.getTextureManager().release(expired.id);
                    }
                }
                bindings[i]=sprite.id;
            }
            return bindings;
        }
        ResourceLocation[] paint(Mesh mesh,byte[] bytes) {
            // A shared mesh can appear at different moments in two takes. Never mutate its base texture.
            var key=new Paint(mesh,bytes);
            var hit=changed.get(key);
            if (hit!=null) return hit;
            var base=mesh.art.ink();
            var layers=FilmPixels.decode(base,bytes);
            var result=new ResourceLocation[base.size()];
            if (layers!=null) for (int i=0;i<base.size();i++)
                if (layers.get(i)!=base.get(i)) result[i]=Mesh.upload(layers.get(i));
            changed.put(key,result);
            if (changed.size()>32) release(changed.remove(changed.keySet().iterator().next()));
            return result;
        }
        private static void release(ResourceLocation[] textures) {
            for (var id:textures) if (id!=null) mc.getTextureManager().release(id);
        }
        void close() {
            sprites.values().forEach(sprite->mc.getTextureManager().release(sprite.id));
            sprites.clear();
            changed.values().forEach(Sheet::release);
            changed.clear();
            meshes.values().forEach(Mesh::close);
            skins.values().forEach(s->mc.getTextureManager().release(s.id));
            skins.clear();
            dust.close();
        }
    }
    static SparkDisplay sparks(CompoundTag clock) {
        if (!clock.contains("SparkFrom") || !clock.hasUUID("Id")) return null;
        var sheet=sheets.get(clock.getUUID("Id"));
        return sheet==null?null:sheet.dust;
    }

    static void receive(String op,CompoundTag packet) {
        if (!packet.hasUUID("Id")) return;
        UUID id=packet.getUUID("Id");
        Sheet sheet=sheets.get(id);
        if (op.equals("filmSlots")) {
            if (sheet==null) {
                if (sheets.size()>=4) sheets.remove(sheets.keySet().iterator().next()).close();
                sheet=new Sheet();
                sheets.put(id,sheet);
            }
            sheet.slots.clear();
            sheet.slots.add("");
            for (Tag key:packet.getList("Slots",8)) if (sheet.slots.size()<128) sheet.slots.add(key.getAsString());
            return;
        }
        if (op.equals("filmDust")) {
            if (sheet!=null) sheet.dust.receive(packet);
            return;
        }
        String key=packet.getString("Key");
        if (op.equals("filmPose")) {
            var form=packet.getString("Form");
            var mesh=sheet==null?null:sheet.meshes.get(form.isEmpty()?key:form);
            if (mesh!=null && !form.equals(mesh.form)) return;
            if (mesh!=null) sheet.poses.accept(packet,mesh.base());
            return;
        }
        if (sheet==null || key.length()>320 || sheet.meshes.containsKey(key) || sheet.skins.containsKey(key) ||
                sheet.meshes.size()+sheet.skins.size()>=FilmArt.COUNT) return;
        var bytes=sheet.parts.add(key,packet);
        boolean variant=key.startsWith("v/");
        if (variant && bytes!=null) bytes=FilmForm.unpack(bytes,FilmArt.TOTAL-sheet.bytes);
        if (bytes==null || sheet.bytes+bytes.length>FilmArt.TOTAL) return;
        if (key.startsWith("s/") || key.startsWith("c/")) {
            int side=key.startsWith("s/")?FilmArt.skinSide(bytes):FilmArt.layerWidth(bytes);
            if (side==0) return;
            int[] pixels=new int[(bytes.length-1)/4];
            java.nio.ByteBuffer.wrap(bytes,1,bytes.length-1).asIntBuffer().get(pixels);
            var texture=Mesh.upload(new FilmArt.Ink(side,pixels.length/side,pixels));
            sheet.skins.put(key,new Skin(texture,bytes[0]&255));
            sheet.bytes+=bytes.length;
            return;
        }
        var art=variant?FilmForm.read(key,bytes):FilmArt.read(bytes);
        if (art==null) return;
        sheet.bytes+=bytes.length;
        sheet.meshes.put(key,new Mesh(art,variant?key:""));
        if (key.startsWith("i/")) sheet.items.put(key.substring(2),FilmObjects.imprint(key.substring(2),bytes));
    }
    static void clear() {
        sheets.values().forEach(Sheet::close);
        sheets.clear();
        actors.clear();
        sections.clear();
        FilmItemRenderer.clear();
        FilmCapture.clear();
        AvatarPlayer.clear();
        if (gray!=null) { gray.close(); gray=null; }
    }
    static int itemVersion(UUID photo) {
        var sheet=sheets.get(photo);
        return sheet==null?0:sheet.items.size();
    }
    static ItemStack worn(UUID photo,CompoundTag row,net.minecraft.world.entity.EquipmentSlot slot) {
        String name=row.getString(PhotoMob.slot(slot));
        var item=item(photo,name);
        if (!item.isEmpty() && !FilmObjects.absent(name,BuiltInRegistries.ITEM)) PhotoWardrobe.dress(row,slot,item);
        return item;
    }
    static ItemStack item(UUID photo,String name) {
        if (name.isEmpty()) return ItemStack.EMPTY;
        var key=ResourceLocation.tryParse(name);
        if (key==null) return ItemStack.EMPTY;
        if (BuiltInRegistries.ITEM.containsKey(key)) {
            var item=BuiltInRegistries.ITEM.get(key);
            return item==Items.AIR?ItemStack.EMPTY:new ItemStack(item);
        }
        var s=sheets.get(photo);
        if (s!=null && s.items.containsKey(name)) return s.items.get(name).copy();
        return FilmObjects.imprint(name,new byte[0]);
    }

    static void dress(UUID photo,CompoundTag row,com.abovethememe.client.slice.PhotoDouble player) {
        var sheet=sheets.get(photo);
        Skin skin=null,cape=null,wings=null;
        if (sheet!=null && !row.getBoolean("MissingSkin") && row.hasUUID("Skin")) {
            skin=sheet.skins.get(row.getString(SkinTrack.LAYERS[0]));
            if (skin==null) skin=sheet.skins.get("s/"+row.getUUID("Skin"));
            cape=sheet.skins.get(row.getString(SkinTrack.LAYERS[1]));
            wings=sheet.skins.get(row.getString(SkinTrack.LAYERS[2]));
        }
        player.dress(skin==null?null:skin.id,skin==null?0:skin.flags,cape==null?null:cape.id,wings==null?null:wings.id);
        actors.remove(player);
        if (sheet==null || player.shaped() || row.contains(PhotoFold.KEY) || row.getBoolean("MissingSkin")) return;
        var ref=FilmMotion.ref(row);
        if (sheet.meshes.containsKey(ref.key())) actors.put(player,new Actor(photo,ref,ref.key(),row.getInt("T"),1,1,
                row.getInt("ArtOffset"),row.contains("MotionMin")?row.getInt("MotionMin"):Integer.MIN_VALUE,
                row.contains("MotionMax")?row.getInt("MotionMax"):Integer.MAX_VALUE));
    }
    static LivingEntity stand(UUID photo,CompoundTag frame,LivingEntity previous) {
        var id=frame.getUUID("Key");
        var stand=previous!=null && actors.containsKey(previous)?previous:new ArmorStand(mc.level,0,0,0);
        String type=frame.getString("Mob");
        actors.put(stand,new Actor(photo,FilmMotion.ref(frame),FilmObjects.mobKey(type,id),
                frame.getInt("T"),size(frame.getFloat("Width")),size(frame.getFloat("Height")),frame.getInt("ArtOffset"),
                frame.contains("MotionMin")?frame.getInt("MotionMin"):Integer.MIN_VALUE,
                frame.contains("MotionMax")?frame.getInt("MotionMax"):Integer.MAX_VALUE));
        return stand;
    }
    private static float size(float value) { return value>0 && value<32?value:1; }
    static FilmWindow.Blend poseAt(LivingEntity actor,float time) {
        var info=actors.get(actor);
        var sheet=info==null?null:sheets.get(info.photo);
        return sheet==null?null:sheet.poses.sample(info.ref,time,info.low,info.high);
    }
    static boolean actor(LivingEntity actor,PoseStack pose,MultiBufferSource out,int light) {
        // A recorded avatar replaces the body only. Independent equipment and
        // spell layers are still part of the exposure.
        boolean avatar=AvatarPlayer.draw(actor,pose,out,light);
        var info=actors.get(actor);
        if (info==null) return avatar;
        boolean layersOnly=actor instanceof com.abovethememe.client.slice.PhotoDouble;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-actor.yBodyRot));
        // A paused picture can receive its last model packet after this actor was bound.
        // Never borrow the first animal of the same type: it can have a different coat or equipment.
        var sheet=sheets.get(info.photo);
        var mesh=sheet==null?null:sheet.meshes.get(info.ref.key());
        if (mesh==null && sheet!=null) mesh=sheet.meshes.get(info.role);
        if (mesh!=null) {
            float time=AvatarPlayer.time(actor,info.time);
            var motion=poseAt(actor,time);
            if (motion!=null && !motion.form().isEmpty()) {
                var alternate=sheet.meshes.get(motion.form());
                if (alternate!=null) mesh=alternate; else motion=null;
            }
            var layers=motion==null?null:sheet.bind(mesh,motion);
            if ((!avatar || mesh.art.shape()!=FilmArt.PLAYER_BODY)
                    && (!layersOnly || motion!=null || Math.abs(time+info.offset)<=FilmPose.STEP)) {
                mesh.draw(pose,out,light,time+info.offset,motion,layers);
                if (mesh.art.shape()==FilmArt.PLAYER_BODY) layersOnly=false;
            }
        }
        else if (!layersOnly && !avatar) {
            pose.scale(info.width,info.height,info.width);
            silhouette(pose,out,light,1);
        }
        pose.popPose();
        return avatar || !layersOnly;
    }
    static boolean portrait(GuiGraphics g,LivingEntity e,int x,int y,int scale,float yaw,float pitch) {
        if (!actors.containsKey(e) && !AvatarPlayer.ready(e)) return false;
        g.flush();
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x,y,50);
        // GUI depth grows towards the viewer. The world camera faces +Z at yaw zero.
        boolean avatar=AvatarPlayer.ready(e);
        pose.scale(-scale,-scale,avatar?-scale:scale);
        pose.mulPose(Axis.XP.rotationDegrees(avatar?-pitch:pitch));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        var buffers=mc.renderBuffers().bufferSource();
        boolean full=actor(e,pose,buffers,LightTexture.FULL_BRIGHT);
        buffers.endBatch();
        pose.popPose();
        return full;
    }

    static final class Mesh {
        final FilmArt art;
        final ResourceLocation[] textures;
        private final int[] layouts;
        private final String form;
        private FilmPose.Base base;
        FilmPose.Base base() {
            if (base==null) base=new FilmPose.Base(art,form);
            return base;
        }
        Mesh(FilmArt art) { this(art,""); }
        Mesh(FilmArt art,String form) {
            this.form=form;
            this.art=art;
            layouts=art.frames().stream().mapToInt(f->FilmPose.layout(f.faces())).toArray();
            textures=new ResourceLocation[art.ink().size()];
        }
        void close() {
            for (var id:textures) if (id!=null) mc.getTextureManager().release(id);
            Arrays.fill(textures,null);
        }
        ResourceLocation texture(int i) {
            if (textures[i]!=null) return textures[i];
            return textures[i]=upload(art.ink().get(i));
        }
        private static ResourceLocation upload(FilmArt.Ink ink) {
            var pixels=new NativeImage(ink.width(),ink.height(),false);
            for (int y=0;y<ink.height();y++) for (int x=0;x<ink.width();x++)
                pixels.setPixelRGBA(x,y,ink.rgba()[y*ink.width()+x]);
            return mc.getTextureManager().register("oob_film",new DynamicTexture(pixels));
        }
        void draw(PoseStack pose,MultiBufferSource out,int light,float time) {
            draw(pose,out,light,time,null,null);
        }
        void draw(PoseStack pose,MultiBufferSource out,int light,float time,FilmWindow.Blend motion,ResourceLocation[] layers) {
            var frames=art.frames();
            int l=motion==null?0:frames.size()-1;
            while (l+1<frames.size() && frames.get(l+1).time()<=time) l++;
            int r=Math.min(l+1,frames.size()-1);
            var a=frames.get(l);
            var b=frames.get(r);
            float blend=l==r || layouts[l]!=layouts[r] || a.faces().size()!=b.faces().size() || b.time()-a.time()>4?0:
                    Math.max(0,Math.min(1,(time-a.time())/(b.time()-a.time())));
            float[] xyz=new float[12];
            for (int i=0;i<a.faces().size();i++) {
                var face=a.faces().get(i);
                short[] p=face.points(),q=blend==0 || face.material()!=b.faces().get(i).material()?p:b.faces().get(i).points();
                for (int k=0;k<12;k++) {
                    int j=k/3*5+k%3;
                    xyz[k]=motion==null?p[j]+(q[j]-p[j])*blend:motion.coord(i*12+k);
                }
                float ax=xyz[3]-xyz[0],ay=xyz[4]-xyz[1],az=xyz[5]-xyz[2];
                float bx=xyz[6]-xyz[0],by=xyz[7]-xyz[1],bz=xyz[8]-xyz[2];
                float nx=ay*bz-az*by,ny=az*bx-ax*bz,nz=ax*by-ay*bx;
                float length=(float)Math.sqrt(nx*nx+ny*ny+nz*nz);
                if (length<.001f) continue;
                int color=motion==null?face.color():motion.color(i);
                if ((color>>>24)==0) continue;
                var id=layers==null || layers[face.material()]==null?texture(face.material()):layers[face.material()];
                var ink=art.ink().get(face.material());
                boolean lit=ink.emissive();
                if (lit) {
                    // These texels already contain the light applied by the original material.
                    nx=nz=0;ny=length;
                    if (ink.additive()) color=FilmTint.light(color);
                }
                var v=out.getBuffer(ink.additive()?RenderType.eyes(id):
                        (color>>>24)==255?RenderType.entityCutoutNoCull(id):lit?
                                RenderType.entityTranslucentEmissive(id,false):RenderType.entityTranslucent(id));
                float u=motion==null?0:motion.shift(2*i),w=motion==null?0:motion.shift(2*i+1);
                for (int j=0,k=0;j<20;j+=5,k+=3) FilmVertices.draw(v,pose,
                        xyz[k]/512f,xyz[k+1]/512f,xyz[k+2]/512f,color,
                        (p[j+3]+u)/FilmUv.UNIT,(p[j+4]+w)/FilmUv.UNIT,lit?LightTexture.FULL_BRIGHT:light,nx/length,ny/length,nz/length);
            }
        }
    }

    private static Mesh gray;
    private static Mesh paper() {
        if (gray==null) {
            int[] pixels=new int[256];
            for (int i=0;i<256;i++) {
                int l=(i%16==0 || i%16==15 || i<16 || i>=240)?166:88+(i*31^(i>>2))%18;
                pixels[i]=0xff080400+l*0x10101;
            }
            var faces=new ArrayList<FilmArt.Quad>();
            for (int[] corners:new int[][]{{0,2,3,1},{4,5,7,6},{0,4,6,2},{1,3,7,5},{0,1,5,4},{2,6,7,3}}) {
                var points=new short[20];
                for (int i=0;i<4;i++) {
                    for (int j=0;j<3;j++) points[i*5+j]=(short)(((corners[i]>>j)&1)*512);
                    points[i*5+3]=(short)(i<2?0:16384);
                    points[i*5+4]=(short)(i==0 || i==3?0:16384);
                }
                faces.add(new FilmArt.Quad(0,-1,points));
            }
            gray=new Mesh(new FilmArt("",1,List.of(new FilmArt.Ink(16,16,pixels)),List.of(new FilmArt.Frame(0,faces))));
        }
        return gray;
    }
    static void silhouette(PoseStack pose,MultiBufferSource out,int light,int kind) {
        pose.pushPose();
        if (kind==1) {
            pose.translate(-.43,0,-.34);
            pose.scale(.86f,.67f,.68f);
            paper().draw(pose,out,light,0);
            pose.translate(.17,.94,-.2);
            pose.scale(.66f,.55f,.8f);
        } else {
            pose.translate(.16,.06,.44);
            pose.scale(.68f,.88f,.12f);
        }
        paper().draw(pose,out,light,0);
        pose.popPose();
    }

    private record Section(long tick,List<BlockPos> positions) {}
    private static final Map<LevelChunkSection,Section> sections=new WeakHashMap<>();
    static void falling(UUID photo,CompoundTag state,PoseStack stack,MultiBufferSource out,int light,float time) {
        var sheet=sheets.get(photo);
        var mesh=sheet==null?null:sheet.meshes.get(FilmObjects.blockKey(state));
        if (mesh==null) mesh=paper();
        mesh.draw(stack,out,light,time);
    }

    static void blocks(PoseStack stack,Vec3 eye,MultiBufferSource out,CompoundTag clock) {
        if (!clock.hasUUID("Id")) return;
        var sheet=sheets.get(clock.getUUID("Id"));
        if (sheet==null || sheet.slots.size()<2) return;
        var level=mc.level;
        long now=level.getGameTime();
        int budget=48000;
        for (long key:clock.getLongArray("Area")) {
            var cp=new ChunkPos(key);
            if (Math.abs(cp.getMiddleBlockX()-eye.x)>56 || Math.abs(cp.getMiddleBlockZ()-eye.z)>56) continue;
            var chunk=level.getChunkSource().getChunkNow(cp.x,cp.z);
            if (chunk==null) continue;
            for (int y=Scene.LOW;y<Scene.HIGH;y+=16) {
                if (Math.abs(y+8-eye.y)>56) continue;
                var part=chunk.getSection(chunk.getSectionIndex(y));
                if (part.hasOnlyAir() || !part.maybeHas(s->s.getBlock() instanceof FilmBlock)) continue;
                var section=sections.get(part);
                if (section==null || now-section.tick>=10 || now<section.tick) {
                    var positions=new ArrayList<BlockPos>();
                    for (int i=0;i<4096;i++) if (part.getBlockState(i&15,i>>8,(i>>4)&15).getBlock() instanceof FilmBlock)
                        positions.add(new BlockPos(cp.getMinBlockX()+(i&15),y+(i>>8),cp.getMinBlockZ()+((i>>4)&15)));
                    section=new Section(now,positions);
                    sections.put(part,section);
                }
                for (var pos:section.positions) {
                    if (pos.distToCenterSqr(eye)>48*48) continue;
                    var state=level.getBlockState(pos);
                    if (!(state.getBlock() instanceof FilmBlock)) continue;
                    int slot=state.getValue(FilmBlock.SLOT);
                    var mesh=slot<sheet.slots.size()?sheet.meshes.get(sheet.slots.get(slot)):null;
                    if (mesh==null) mesh=paper();
                    if (state.getValue(FilmBlock.SHAPE)==1 && buried(pos)) continue;
                    stack.pushPose();
                    stack.translate(pos.getX()-eye.x,pos.getY()-eye.y,pos.getZ()-eye.z);
                    mesh.draw(stack,out,LevelRenderer.getLightColor(level,pos.above()),0);
                    stack.popPose();
                    budget-=mesh.art.frames().get(0).faces().size();
                    if (budget<0) return;
                }
            }
        }
    }
    private static boolean buried(BlockPos pos) {
        for (var d:net.minecraft.core.Direction.values()) {
            var at=pos.relative(d);
            var state=mc.level.getBlockState(at);
            if (state.getBlock() instanceof FilmBlock && state.getValue(FilmBlock.SHAPE)==1) continue;
            if (!state.isSolidRender(mc.level,at)) return false;
        }
        return true;
    }
}

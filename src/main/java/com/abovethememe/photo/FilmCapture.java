package com.abovethememe.photo;

import com.abovethememe.client.render.ItemSurface;
import com.abovethememe.client.slice.PaperPlayer;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import java.io.*;
import java.util.*;

/** Bake textures on request. Visible surfaces also supply a bounded, client-local pose history. */
final class FilmCapture {
    private static final Minecraft mc=Minecraft.getInstance();
    private static final Map<UUID,Deque<Sample>> recent=new LinkedHashMap<>();
    private static final Map<UUID,Sample> sampled=new HashMap<>();
    record Sample(long tick,List<FilmAtlas.Layer> textures,List<FilmArt.Quad> mesh,boolean body) {}
    private static final java.util.regex.Pattern LAYER=java.util.regex.Pattern.compile(
            "[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final FilmVertices discard=new FilmVertices(null);

    private static long requestedUntil;
    private static boolean shutter;
    static void authorize(boolean expose) {
        shutter=expose;
        requestedUntil=net.minecraft.Util.getMillis()+12000;
    }
    static void clear() {
        recent.clear();sampled.clear();requestedUntil=0;pending=null;
        emotes=null;heldEmotes=0;
        FilmStudio.clear();FilmObserver.clear();FilmAtlas.clear();SparkRecorder.clear();
        FilmDraws.clear();
    }

    private static net.minecraft.client.KeyMapping[] emotes;
    private static int heldEmotes;
    // Observe public YSM animation actions, without consuming clicks or recording physical keys.
    private static void gestures() {
        if (mc.player==null || mc.level==null) return;
        if (emotes==null) {
            emotes=new net.minecraft.client.KeyMapping[8];
            if (PhotoPort.ysm()) for (var binding:mc.options.keyMappings) {
                String name=binding.getName();
                if (!name.startsWith("key.yes_steve_model.extra_animation.")) continue;
                for (int i=0;i<8;i++)
                    if (name.equals("key.yes_steve_model.extra_animation."+i+".desc")) emotes[i]=binding;
            }
        }
        int active=0;
        for (int i=0;i<emotes.length;i++)
            if (emotes[i]!=null && emotes[i].isDown()) active|=1<<i;
        int pressed=active & ~heldEmotes;
        heldEmotes=active;
        if (pressed==0 || mc.screen!=null || mc.level.dimension()==Photos.STUDIO) return;
        var packet=new CompoundTag();
        packet.putInt("Slot",Integer.numberOfTrailingZeros(pressed));
        Viewer.send("filmEmote",packet);
    }
    static void aim() {
        gestures();
        sampled.clear();
        FilmObserver.tick();
        SkinExposure.tick();
        SparkRecorder.tick();
        develop();
        if (mc.level==null || mc.player==null || mc.player.tickCount%3!=0) return;
        long now=mc.level.getGameTime();
        recent.values().removeIf(q->q.isEmpty() || now-q.getLast().tick>30 || now<q.getLast().tick);
        if (!mc.player.isHolding(PhotoCuts::camera) || mc.screen!=null || !mc.options.keyUse.isDown()) return;
        int budget=5;
        var eye=mc.player.getEyePosition();
        var look=mc.player.getLookAngle();
        for (var e:mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity) && !FilmObjects.extra(e) || e.isInvisible() || !e.isAlive() ||
                    !FilmObjects.foreign(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()))) continue;
            var ray=e.getEyePosition().subtract(eye);
            if (ray.lengthSqr()>96*96 || ray.normalize().dot(look)<.45) continue;
            try {
                var frame=sample(e);
                if (frame==null) continue;
                var q=recent.computeIfAbsent(e.getUUID(),k->new ArrayDeque<>());
                q.addLast(frame);
                while (q.size()>=FilmArt.SAMPLES) q.removeFirst();
                if (recent.size()>12) recent.remove(recent.keySet().iterator().next());
            } catch (RuntimeException | LinkageError incompatible) { /* renderer owns a private pipeline */ }
            if (--budget==0) break;
        }
    }

    // Access only the texture used by an actor draw pass. Do not load missing textures into the GPU.
    private static NativeImage dynamic(ResourceLocation id) {
        var texture=mc.getTextureManager().getTexture(id,null);
        return texture instanceof DynamicTexture dynamic?dynamic.getPixels():null;
    }
    private static boolean available(ResourceLocation id) {
        if (id==null) return false;
        if (mc.getTextureManager().getTexture(id,null) instanceof TextureAtlas) return true;
        String path=id.getPath();
        if (path.equals("missingno") || path.startsWith("textures/atlas/")) return false;
        if (dynamic(id)!=null) return true;
        if (!path.endsWith(".png")) return false;
        if (id.getNamespace().equals("minecraft") && !(path.startsWith("textures/entity/") ||
                path.startsWith("textures/models/") || path.startsWith("textures/block/") ||
                path.startsWith("textures/item/"))) return false;
        return mc.getResourceManager().getResource(id).isPresent();
    }
    static ResourceLocation drawnTexture(RenderType type) { return material(type,null); }
    private static ResourceLocation material(RenderType type,PlayerSurface avatar) {
        var match=LAYER.matcher(type.toString());
        while (match.find()) {
            var id=ResourceLocation.tryParse(match.group());
            if (available(id) || avatar!=null && avatar.worn(id)) return id;
        }
        return null;
    }
    // A renderer can replace a player entirely, draw new geometry using the original
    // skin, or just add accessories. Only a complete body may suppress the normal double.
    private static final class PlayerSurface {
        final ResourceLocation skin,cape,wings;
        final List<FilmArt.Quad> skinFaces=new ArrayList<>();
        final FilmVertices body=new FilmVertices(skinFaces);
        PlayerSurface(net.minecraft.client.player.AbstractClientPlayer player) {
            skin=PaperPlayer.surface(player);
            cape=PaperPlayer.cloak(player);
            wings=PaperPlayer.elytra(player);
        }
        boolean worn(ResourceLocation id) {
            return id!=null && (id.equals(skin) || id.equals(cape) || id.equals(wings));
        }
        private boolean accessory(FilmAtlas.Layer layer) {
            if (layer==FilmAtlas.WHITE) return true;
            var id=layer.sprite()!=null?layer.sprite():layer.texture();
            return !worn(id) && FilmObjects.foreign(id);
        }
        // Equipment may be drawn before a mod adds its last skin layer. Decide only
        // once we know whether the replay will render the vanilla player underneath.
        void keepAccessories(FilmAtlas atlas,List<FilmArt.Quad> faces) {
            if (faces.isEmpty()) return;
            int[] remap=new int[atlas.layers.size()];
            int n=0;
            for (int i=0;i<remap.length;i++) {
                var layer=atlas.layers.get(i);
                if (!accessory(layer)) { remap[i]=-1;continue; }
                remap[i]=n;
                atlas.layers.set(n++,layer);
            }
            if (n==remap.length) return;
            atlas.layers.subList(n,remap.length).clear();
            faces.removeIf(q->remap[q.material()]<0);
            faces.replaceAll(q->new FilmArt.Quad(remap[q.material()],q.color(),q.points()));
        }
        boolean merge(FilmAtlas atlas,List<FilmArt.Quad> extras,float height) {
            body.finish();
            if (body.overflow) return false;
            if (skinFaces.isEmpty()) return fullHeight(extras,height) && atlas.layers.stream().anyMatch(this::accessory);
            // Vanilla's six cuboids and six second layers use at most 72 faces.
            if (skinFaces.size()<=72 || skinFaces.size()+extras.size()>FilmArt.QUADS ||
                    !fullHeight(skinFaces,height)) return false;
            int slot=atlas.slot(new FilmAtlas.Layer(skin,null));
            if (slot<0) return false;
            for (var q:skinFaces) extras.add(new FilmArt.Quad(slot,q.color(),q.points()));
            return true;
        }
        private static boolean fullHeight(List<FilmArt.Quad> faces,float height) {
            if (faces.size()<24 || height<=0) return false;
            int low=Integer.MAX_VALUE,high=Integer.MIN_VALUE;
            for (var q:faces) for (int i=1;i<20;i+=5) {
                low=Math.min(low,q.points()[i]);
                high=Math.max(high,q.points()[i]);
            }
            return low<.22f*height*512 && high>.74f*height*512;
        }
    }
    static Sample sample(Entity mob) {
        // Renderers can ask the dispatcher for its camera before the first world frame.
        // Do not cache a miss during a dimension change. Retry with the next prepared frame.
        if (mc.level==null || mob.level()!=mc.level || mc.getEntityRenderDispatcher().camera==null) return null;
        var hit=sampled.get(mob.getUUID());
        if (hit!=null && hit.tick==mc.level.getGameTime()) return hit;
        var renderer=mc.getEntityRenderDispatcher().getRenderer(mob);
        if (renderer==null) return null;
        var atlas=new FilmAtlas();
        var faces=new ArrayList<FilmArt.Quad>();
        var stream=new FilmVertices(faces);
        var avatar=mob instanceof net.minecraft.client.player.AbstractClientPlayer player?new PlayerSurface(player):null;
        var pose=new PoseStack();
        // Store vertices in body space. The negative supplies position and heading at playback.
        pose.mulPose(Axis.YP.rotationDegrees(FilmObjects.facing(mob)));
        MultiBufferSource capture=type->{
            if (!FilmFaces.accepts(type.mode())) return discard;
            // Resolve the texture bound by each public draw pass. No class or path is supplied by a photo.
            var layer=material(type,avatar);
            if (layer==null) {
                if (!FilmCanvas.coloured(type.format())) return discard;
                int slot=atlas.slot(FilmAtlas.WHITE);
                if (slot<0) return discard;
                stream.layer(slot,type.mode(),0);
                return stream;
            }
            var texture=mc.getTextureManager().getTexture(layer,null);
            int offset=type instanceof FilmOffset shift?shift.above$photoOffset():0;
            if (avatar!=null && layer.equals(avatar.skin)) {
                avatar.body.layer(0,type.mode(),offset);
                return avatar.body;
            }
            if (texture instanceof TextureAtlas sheet) {
                stream.layer(-1,type.mode(),offset,atlas.pass(layer,sheet));
            } else {
                int slot=atlas.slot(new FilmAtlas.Layer(layer,null));
                if (slot<0) return discard;
                stream.layer(slot,type.mode(),offset);
            }
            return stream;
        };
        boolean replacement=false;
        try {
            renderer.render(mob,mob.getYRot(),1,pose,capture,LightTexture.FULL_BRIGHT);
            stream.finish();
            replacement=avatar!=null && avatar.merge(atlas,faces,mob.getBbHeight());
            if (avatar!=null && !replacement) avatar.keepAccessories(atlas,faces);
        } catch (RuntimeException | LinkageError unsupported) {
            // A renderer which requires its own buffer can still contribute
            // the pass observed during the real world draw.
            atlas.layers.clear();
            faces.clear();
        }
        FilmDraws.append(mob,atlas,faces);
        if (faces.isEmpty()) return null;
        var result=new Sample(mc.level.getGameTime(),atlas.layers,faces,replacement);
        sampled.put(mob.getUUID(),result);
        return result;
    }

    private static Batch pending;
    private static final class Batch {
        final UUID token;
        final CompoundTag request;
        Sample shutter;
        final FilmObserver.Book forms=new FilmObserver.Book();
        final SkinExposure.Budget wardrobe=new SkinExposure.Budget();
        final Deque<CompoundTag> rows=new ArrayDeque<>();
        final Map<UUID,Entity> nearby=new HashMap<>();
        final net.minecraft.client.multiplayer.ClientPacketListener connection=mc.getConnection();
        int used;
        Batch(CompoundTag ask) {
            var level=mc.level;
            token=ask.getUUID("Id");
            request=ask;
            var wanted=new HashSet<UUID>();
            for (var raw:ask.getList("Rows",10)) {
                if (rows.size()>=FilmArt.COUNT) break;
                var row=(CompoundTag)raw;
                var spec=row.getCompound("Spec");
                if (spec.hasUUID("Who")) wanted.add(spec.getUUID("Who"));
                rows.add(row);
            }
            if (mc.player!=null && wanted.contains(mc.player.getUUID())) nearby.put(mc.player.getUUID(),mc.player);
            if (!wanted.isEmpty()) for (var e:level.entitiesForRendering())
                if (wanted.contains(e.getUUID()) && !e.isInvisible()) nearby.put(e.getUUID(),e);
        }
    }
    static void answer(CompoundTag ask) {
        if (!ask.hasUUID("Id") || net.minecraft.Util.getMillis()>requestedUntil) return;
        requestedUntil=0;
        if (!shutter) ask.remove("Taken");
        if (shutter && ask.contains("Taken")) SparkRecorder.expose(ask);
        if (mc.level!=null) pending=new Batch(ask);
    }
    // Time-slice large modpacks. A single custom draw cannot be preempted, so yield after each readback.
    private static void develop() {
        var batch=pending;
        if (batch==null) return;
        // A portal replaces ClientLevel, even though the same player and shutter
        // are still connected. Never forward a pending exposure to a new connection.
        if (mc.getConnection()!=batch.connection) { pending=null;return; }
        if (mc.level==null || mc.player==null) return;
        long until=System.nanoTime()+2_000_000;
        boolean readback=false;
        while (!batch.rows.isEmpty() && batch.used<FilmArt.TOTAL) {
            var row=batch.rows.removeFirst();
            String key=row.getString("Key");
            var spec=row.getCompound("Spec");
            if (key.length()>320) continue;
            try {
                byte[] bytes=null;
                if (key.startsWith("s/") && spec.hasUUID("Who")) {
                    var who=spec.getUUID("Who");
                    if (!batch.request.contains("Taken") || !key.equals("s/"+who) ||
                            !(batch.nearby.get(who) instanceof net.minecraft.client.player.AbstractClientPlayer player)) continue;
                    try { bytes=SkinExposure.capture(player); }
                    catch (RuntimeException | LinkageError unsupported) { /* retry when the live skin arrives */ }
                    SkinExposure.watch(batch.request,player,bytes,row.getBoolean("Reuse"),batch.wardrobe);
                    if (row.getBoolean("Reuse")) bytes=null;
                    readback=true;
                } else if (key.startsWith("e/") && spec.hasUUID("Who")) {
                    var who=spec.getUUID("Who");
                    var mob=batch.nearby.get(who);
                    var type=ResourceLocation.tryParse(spec.getString("Type"));
                    boolean gear=mob instanceof net.minecraft.client.player.AbstractClientPlayer &&
                            "minecraft:player".equals(spec.getString("Type")) && batch.request.contains("Taken");
                    boolean dressed=batch.request.contains("Taken") && FilmObjects.foreignEquipment(mob);
                    if (type==null || (!gear && !dressed && !FilmObjects.foreign(type)) ||
                            !key.equals(FilmObjects.mobKey(type.toString(),who))) continue;
                    if (mob!=null && !BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).equals(type)) continue;
                    if (mob==null && !recent.containsKey(who) && BuiltInRegistries.ENTITY_TYPE.containsKey(type))
                        mob=BuiltInRegistries.ENTITY_TYPE.get(type).create(mc.level);
                    var subject=mob;
                    batch.shutter=null;
                    bytes=tryModel(()->actor(who,subject,batch),FilmArt.MAX);
                    // Allow a later change from no attachments to a visible player layer.
                    if (gear && bytes==null && row.getBoolean("Observe")) bytes=emptyLayer();
                    if (bytes!=null && row.getBoolean("Observe") &&
                            (row.getBoolean("Reuse") || batch.used+bytes.length<=FilmArt.TOTAL))
                        FilmObserver.watch(batch.request,key,who,bytes,batch.shutter,row.getBoolean("Reuse"),batch.forms);
                    if (row.getBoolean("Reuse")) {
                        if (System.nanoTime()>=until) break;
                        continue;
                    }
                    if (bytes==null && mob!=null && !gear) {
                        readback=true;
                        bytes=encode(FilmStudio.actor(mob),FilmArt.MAX);
                    }
                } else if (key.startsWith("b/") && key.equals(FilmObjects.blockKey(spec))) {
                    var id=ResourceLocation.tryParse(spec.getString("Name"));
                    if (!FilmObjects.foreign(id) || !BuiltInRegistries.BLOCK.containsKey(id)) continue;
                    var state=PhotoPort.block(mc.level,spec);
                    bytes=tryModel(()->baked(state,ItemStack.EMPTY),FilmArt.MAX);
                    if (bytes==null) {
                        readback=true;
                        bytes=encode(FilmStudio.block(state),FilmArt.MAX);
                    }
                } else if (key.startsWith("i/")) {
                    var id=ResourceLocation.tryParse(key.substring(2));
                    if (!FilmObjects.foreign(id) || !BuiltInRegistries.ITEM.containsKey(id)) continue;
                    var item=new ItemStack(BuiltInRegistries.ITEM.get(id));
                    bytes=tryModel(()->baked(null,item),FilmArt.ITEM);
                    if (bytes==null) {
                        readback=true;
                        bytes=encode(FilmStudio.item(item),FilmArt.ITEM);
                    }
                }
                if (bytes!=null && batch.used+bytes.length<=FilmArt.TOTAL) {
                    batch.used+=bytes.length;
                    FilmLink.split(batch.token,key,bytes,chunk->Viewer.send("filmReply",chunk));
                }
            } catch (IOException | RuntimeException | LinkageError unsupported) {
                com.abovethememe.AboveTheMemeMod.LOGGER.debug("Could not expose {}",key,unsupported);
            }
            if (readback || System.nanoTime()>=until) break;
        }
        if (!batch.rows.isEmpty() && batch.used<FilmArt.TOTAL) return;
        pending=null;
        var done=new CompoundTag();
        done.putUUID("Id",batch.token);
        done.putBoolean("Done",true);
        Viewer.send("filmReply",done);
    }

    private static byte[] emptyLayer() throws IOException {
        var clear=new FilmArt.Ink(1,1,new int[1]);
        var quad=new FilmArt.Quad(0,0,new short[20]);
        return new FilmArt("",0,List.of(clear),List.of(new FilmArt.Frame(0,List.of(quad)))).bytes();
    }

    private interface Bake { FilmArt get() throws IOException; }
    private static byte[] tryModel(Bake bake,int limit) {
        try { return encode(bake.get(),limit); }
        catch (RuntimeException | LinkageError | IOException unsupported) { return null; }
    }
    private static byte[] encode(FilmArt art,int limit) throws IOException {
        if (art==null) return null;
        byte[] bytes=art.bytes();
        return bytes.length<=limit?bytes:null;
    }

    private static FilmArt actor(UUID id,Entity mob,Batch batch) throws IOException {
        var q=recent.remove(id);
        if (q==null) q=new ArrayDeque<>();
        if (mob!=null) {
            var frame=sample(mob);
            if (frame!=null) q.addLast(frame);
        }
        if (q.isEmpty()) return null;
        var last=q.getLast();
        batch.shutter=last;
        return actorArt(mob==null?"":mob.getType().getDescription().getString(),q,List.of());
    }
    // Save mutable images and the displayed frame of animated sprites while they are still current.
    static List<FilmArt.Ink> live(Sample sample) {
        List<FilmArt.Ink> layers=null;
        for (int i=0;i<sample.textures.size();i++) {
            var layer=sample.textures.get(i);
            if (layer.paint()!=null) continue;
            FilmArt.Ink live;
            if (layer.sprite()!=null) live=layer.tile(true);
            else {
                var image=dynamic(layer.texture());
                live=image==null?null:ink(image,image.getWidth(),image.getHeight(),256);
            }
            if (live==null) continue;
            if (layers==null) layers=new ArrayList<>(Collections.nCopies(sample.textures.size(),null));
            layers.set(i,live);
        }
        if (layers==null) return List.of();
        var images=new ArrayList<>(layers);
        images.removeIf(Objects::isNull);
        fit(images);
        int j=0;
        for (int i=0;i<layers.size();i++) if (layers.get(i)!=null) layers.set(i,images.get(j++));
        return layers;
    }
    static byte[] variant(Sample sample,List<FilmArt.Ink> original) {
        return tryModel(()->actorArt("",new ArrayDeque<>(List.of(sample)),original),FilmArt.MAX);
    }
    private static FilmArt actorArt(String label,Deque<Sample> q,List<FilmArt.Ink> original) throws IOException {
        var last=q.getLast();
        var inks=new ArrayList<FilmArt.Ink>();
        for (var layer:last.textures) {
            if (layer.paint()!=null) {
                inks.add(layer.paint());
                continue;
            }
            if (!original.isEmpty() && original.get(inks.size())!=null) {
                inks.add(original.get(inks.size()));
                continue;
            }
            if (layer.sprite()!=null) {
                var tile=layer.tile(false);
                // A resource pack may have removed the attachment while the shutter was pending.
                inks.add(tile==null?new FilmArt.Ink(1,1,new int[1]):tile);
                continue;
            }
            var live=dynamic(layer.texture());
            FilmArt.Ink pixels;
            if (live!=null) {
                // DynamicTexture owns this image. Copy only the sampled pixels and leave its lifetime alone.
                pixels=ink(live,live.getWidth(),live.getHeight(),256);
            } else {
                var resource=mc.getResourceManager().getResource(layer.texture());
                if (resource.isEmpty()) {
                    if (!last.body) return null;
                    pixels=SkinExposure.layer(layer.texture());
                    if (pixels==null) return null;
                } else try (var stream=resource.get().open();var image=NativeImage.read(stream)) {
                    pixels=ink(image,image.getWidth(),image.getHeight(),256);
                }
            }
            inks.add(pixels);
        }
        int used=512+4*fit(inks);
        var frames=new LinkedList<FilmArt.Frame>();
        for (var it=q.descendingIterator();it.hasNext();) {
            var frame=it.next();
            int time=(int)(frame.tick-last.tick);
            if (last.body!=frame.body || !last.textures.equals(frame.textures) || time< -32 || (!frames.isEmpty() && time>=frames.getFirst().time())) continue;
            used+=frame.mesh.size()*45+3;
            if (used>FilmArt.MAX) break;
            frames.addFirst(new FilmArt.Frame(time,frame.mesh));
        }
        return frames.isEmpty()?null:new FilmArt(label,last.body?FilmArt.PLAYER_BODY:1,inks,frames);
    }

    // Small attachments retain their own pixels and return unused space to the larger body layers.
    static int fit(List<FilmArt.Ink> inks) {
        int total=0;
        for (var ink:inks) total+=ink.rgba().length;
        if (total<=65536) return total;
        int left=65536,remaining=inks.size(),cap=65536;
        var indices=new ArrayList<Integer>();
        for (int i=0;i<inks.size();i++) indices.add(i);
        indices.sort(Comparator.comparingInt(i->inks.get(i).rgba().length));
        for (int i:indices) {
            var ink=inks.get(i);
            int allowance=Math.min(cap,left/remaining--);
            if (ink.rgba().length>allowance) {
                cap=allowance;
                double ratio=Math.sqrt((double)allowance/ink.rgba().length);
                int w=Math.max(1,(int)(ink.width()*ratio)),h=Math.max(1,(int)(ink.height()*ratio));
                int[] pixels=new int[w*h];
                for (int y=0;y<h;y++) for (int x=0;x<w;x++)
                    pixels[y*w+x]=ink.rgba()[(y*ink.height()/h)*ink.width()+x*ink.width()/w];
                ink=new FilmArt.Ink(w,h,pixels,ink.emissive(),ink.additive());
                inks.set(i,ink);
            }
            left-=ink.rgba().length;
        }
        return 65536-left;
    }

    static FilmArt.Ink ink(NativeImage image,int width,int height,int max) {
        return ink(image,0,0,width,height,max);
    }
    static FilmArt.Ink ink(NativeImage image,int x0,int y0,int width,int height,int max) {
        double ratio=Math.min(1d,(double)max/Math.max(width,height));
        int w=Math.max(1,(int)(width*ratio)),h=Math.max(1,(int)(height*ratio));
        int[] pixels=new int[w*h];
        for (int y=0;y<h;y++) for (int x=0;x<w;x++)
            pixels[x+y*w]=image.getPixelRGBA(x0+x*width/w,y0+y*height/h);
        return new FilmArt.Ink(w,h,pixels);
    }

    private static FilmArt baked(BlockState state,ItemStack item) {
        boolean block=state!=null;
        var model=block?mc.getBlockRenderer().getBlockModel(state):mc.getItemRenderer().getModel(item,mc.level,null,0);
        if (model==null || model.isCustomRenderer()) return null;
        var ink=new ArrayList<FilmArt.Ink>();
        var indices=new IdentityHashMap<TextureAtlasSprite,Integer>();
        var faces=new ArrayList<FilmArt.Quad>();
        var dirs=new ArrayList<>(Arrays.asList(Direction.values()));
        dirs.add(null);
        for (var face:dirs) for (var q:model.getQuads(state,face,RandomSource.create(42))) {
            var sprite=q.getSprite();
            if (faces.size()>=FilmArt.QUADS) return null;
            if (sprite.contents().name().getPath().equals("missingno")) continue;
            if (!indices.containsKey(sprite)) {
                if (indices.size()>=32) return null;
                var s=sprite.contents();
                indices.put(sprite,ink.size());
                ink.add(FilmAtlas.image(s,block?64:32));
            }
            int tint=-1;
            if (q.isTinted()) tint=0xff000000 | (block?
                    mc.getBlockColors().getColor(state,null,null,q.getTintIndex()):
                    mc.getItemColors().getColor(item,q.getTintIndex()));
            var coords=ItemSurface.local(q).getVertices();
            int stride=coords.length/4;
            short[] points=new short[20];
            for (int i=0;i<4;i++) {
                for (int j=0;j<3;j++) points[i*5+j]=FilmArt.fixed(Float.intBitsToFloat(coords[i*stride+j]),512);
                for (int j=0;j<2;j++) points[i*5+3+j]=FilmArt.fixed(Float.intBitsToFloat(coords[i*stride+4+j]),16384);
            }
            faces.add(new FilmArt.Quad(indices.get(sprite),tint,points));
        }
        if (faces.isEmpty()) return null;
        String label=block?state.getBlock().getName().getString():item.getHoverName().getString();
        return new FilmArt(label,shape(state),ink,List.of(new FilmArt.Frame(0,faces)));
    }
    static int shape(BlockState state) {
        int shape=1;
        if (state!=null) {
            var collision=state.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE,net.minecraft.core.BlockPos.ZERO);
            if (collision.isEmpty()) shape=0;
            else {
                AABB bounds=collision.bounds();
                if (bounds.maxY<=.51) shape=2;
                else if (bounds.minY>=.49) shape=3;
            }
        }
        return shape;
    }
}

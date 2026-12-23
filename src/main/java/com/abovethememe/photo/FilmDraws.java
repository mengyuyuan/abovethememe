package com.abovethememe.photo;

import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Some renderers finish their own buffers after the entity pass. Observe only
 * world geometry. Neither a GUI nor the contents of the main target are read.
 */
public final class FilmDraws {
    private static final Minecraft mc=Minecraft.getInstance();
    private static final Map<RenderType,Optional<ResourceLocation>> textures=new WeakHashMap<>();
    private record Key(int layer,ResourceLocation texture,int primitive,int stride,String pipeline) {}
    private record Draw(Key key,FilmPrint print,List<FilmArt.Quad> faces) {}
    private static final class Reel {
        final Map<Key,FilmPrint> layouts=new LinkedHashMap<>();
        final List<Draw> current=new ArrayList<>();
        final Map<Long,FilmPrint> seen=new HashMap<>();
        long tick;
        int faces;
        void begin(long time) {
            current.clear();
            seen.clear();
            faces=0;
            tick=time;
        }
    }
    private static final Map<UUID,Reel> reels=new LinkedHashMap<>();
    private static final List<Entity> actors=new ArrayList<>();
    private static Level world;
    private static long last=Long.MIN_VALUE;
    private static int budget,passes;
    private static float partial;
    private static Thread drawing;

    static void clear() {
        drawing=null;
        world=null;
        last=Long.MIN_VALUE;
        reels.clear();actors.clear();textures.clear();
        FilmPaint.clear();
    }
    public static void begin(float fraction) {
        drawing=null;
        if (world!=mc.level) { clear(); world=mc.level; }
        if (world==null || mc.player==null || mc.isPaused() || world.dimension()==Photos.STUDIO) return;
        long now=world.getGameTime();
        if (now>=last && last!=Long.MIN_VALUE && now-last<FilmPose.STEP) return;
        last=now;
        partial=fraction;
        budget=60000;
        passes=64;
        actors.clear();
        reels.values().removeIf(r->now<r.tick || now-r.tick>40);
        if (textures.size()>512) textures.clear();
        drawing=Thread.currentThread();
        visible(mc.player);
    }
    public static void end() { drawing=null; actors.clear(); }
    public static boolean active() { return drawing==Thread.currentThread() && budget>0 && passes>0; }
    static void visible(Entity actor) {
        if (!active() || actors.size()>=24 || actor.isInvisible() || actors.contains(actor)) return;
        actors.add(actor);
    }
    private static Optional<ResourceLocation> texture(RenderType type) {
        var id=FilmCapture.drawnTexture(type);
        if (id==null && FilmCanvas.coloured(type.format()) && FilmPaint.colourEffect(type))
            return Optional.of(FilmAtlas.WHITE.texture());
        return FilmObjects.foreign(id)?Optional.of(id):Optional.empty();
    }
    public static void pass(RenderType type,ByteBuffer bytes,VertexFormat format,VertexFormat.Mode mode,int vertices) {
        if (!active() || actors.isEmpty() || vertices<3 || vertices>budget || !FilmFaces.accepts(mode)) return;
        try {
            var id=textures.computeIfAbsent(type,FilmDraws::texture).orElse(null);
            if (id==null) return;
            int primitive=switch(mode) {
                case QUADS -> FilmGeometry.QUADS;
                case TRIANGLES -> FilmGeometry.TRIANGLES;
                case TRIANGLE_STRIP -> FilmGeometry.STRIP;
                case TRIANGLE_FAN -> FilmGeometry.FAN;
                default -> -1;
            };
            var source=FilmCanvas.read(bytes,format,vertices,primitive);
            if (source==null || source.count==0) return;
            passes--;budget-=vertices;
            collect(id,source,FilmPaint.current(type));
        } catch (RuntimeException | LinkageError incompatible) {
            // A nonstandard layout must not interrupt the original renderer.
            textures.put(type,Optional.empty());
        }
    }

    private record Match(Entity actor,Matrix4f space) {}
    private static Match owner(FilmGeometry source) {
        var camera=mc.gameRenderer.getMainCamera();
        var eye=camera.getPosition();
        var centre=new Vector3f();
        var p=new Vector3f();
        int samples=0;
        for (int i=0;i<source.count;i+=Math.max(1,source.count/64)) {
            for (int k=0;k<4;k++) {
                int v=source.vertex(i,k);
                centre.add(source.x(v),source.y(v),source.z(v));
                samples++;
            }
        }
        centre.div(samples);
        if (!centre.isFinite()) return null;
        Match best=null;
        float distance=Float.MAX_VALUE;
        // A world pass can submit either camera-relative or already rotated vertices.
        for (int view=0;view<2;view++) {
            var rotate=new Matrix4f();
            if (view==0) rotate.rotationY((float)Math.toRadians(-180-camera.getYRot()))
                    .rotateX((float)Math.toRadians(-camera.getXRot()));
            for (var actor:actors) {
                var here=actor.getPosition(partial).subtract(eye);
                float height=actor.getBbHeight();
                var local=new Matrix4f().translation((float)-here.x,(float)-here.y,(float)-here.z).mul(rotate);
                local.transformPosition(centre,p);
                float d=p.distanceSquared(0,height*.5f,0);
                if (d>Math.max(36,height*height*4)) continue;
                float score=d*.12f;
                float near=d;
                for (int i=0;i<source.count;i+=Math.max(1,source.count/24)) {
                    int v=source.vertex(i,0);
                    local.transformPosition(source.x(v),source.y(v),source.z(v),p);
                    near=Math.min(near,p.distanceSquared(0,Math.max(0,Math.min(height,p.y)),0));
                }
                score+=near;
                if (score>=distance || score>Math.max(5,height*height)) continue;
                float heading=FilmObjects.facing(actor);
                if (actor instanceof LivingEntity living) heading=net.minecraft.util.Mth.rotLerp(partial,living.yBodyRotO,heading);
                best=new Match(actor,new Matrix4f().rotationY((float)Math.toRadians(heading)).mul(local));
                distance=score;
            }
        }
        return best;
    }
    private static void collect(ResourceLocation id,FilmGeometry source,FilmPaint paint) {
        var hit=owner(source);
        if (hit==null) return;
        var who=hit.actor.getUUID();
        if (reels.size()>=12 && !reels.containsKey(who)) return;
        var reel=reels.computeIfAbsent(who,key->new Reel());
        if (reel.tick!=last || reel.current.isEmpty()) reel.begin(last);
        long signature=source.signature()*31+id.hashCode();
        var earlier=reel.seen.get(signature);
        if (earlier!=null) {
            earlier.highlights(source,paint);
            return;
        }
        if (reel.current.size()>=8) return;
        int order=0;
        for (var draw:reel.current) {
            var k=draw.key;
            if (k.texture.equals(id) && k.primitive==source.primitive && k.stride==source.stride
                    && k.pipeline.equals(paint.pipeline())) order++;
        }
        var key=new Key(order,id,source.primitive,source.stride,paint.pipeline());
        var print=reel.layouts.get(key);
        int room=992-reel.faces;
        if (room<=0) return;
        if (print==null || !print.compatible(source)) {
            boolean fx=paint.additive() || source.ribbons() || paint.custom() && paint.translucent();
            int limit=Math.min(room,fx?source.ribbons()?224:128:512);
            print=new FilmPrint(id,source,paint,fx,limit);
            if (reel.layouts.size()>=12) reel.layouts.remove(reel.layouts.keySet().iterator().next());
            reel.layouts.put(key,print);
        }
        if (print.size()>room) return;
        reel.seen.put(signature,print);
        reel.current.add(new Draw(key,print,print.stamp(source,hit.space)));
        reel.faces+=print.size();
    }
    static void append(Entity actor,FilmAtlas atlas,List<FilmArt.Quad> faces) {
        var reel=reels.get(actor.getUUID());
        if (reel==null || world!=actor.level() || world.getGameTime()-reel.tick>FilmPose.STEP+1) return;
        var existing=new HashSet<ResourceLocation>();
        for (var layer:atlas.layers) existing.add(layer.texture());
        for (var draw:reel.current) {
            if (existing.contains(draw.print.layer.texture()) || faces.size()+draw.faces.size()>FilmArt.QUADS) continue;
            int mat=atlas.slot(draw.print.layer);
            if (mat<0) continue;
            for (var q:draw.faces) faces.add(new FilmArt.Quad(mat,q.color(),q.points()));
        }
    }
}

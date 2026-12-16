package com.abovethememe.photo;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.nio.ByteBuffer;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** One renderer for the studio, the photograph in hand and the framed print. No live particle engine. */
final class SparkDisplay {
    private static final Minecraft mc=Minecraft.getInstance();
    private final Map<Long,byte[]> tiles=new HashMap<>();
    private final Map<Long,ResourceLocation> textures=new HashMap<>();
    private final Map<FilmDust.Slice,Map<Integer,FilmDust.Dot>> samples=new LinkedHashMap<>();
    void close() {
        for (var texture:textures.values()) mc.getTextureManager().release(texture);
        textures.clear();tiles.clear();samples.clear();
    }
    void receive(CompoundTag packet) {
        if (packet.contains("Pixels")) {
            var pixels=packet.getByteArray("Pixels");
            if (tiles.size()<FilmDust.ICON_LIMIT && FilmDust.valid(pixels)) tiles.putIfAbsent(FilmDust.digest(pixels),pixels);
            return;
        }
        var bytes=packet.getByteArray("Points");
        if (!FilmDust.validFrame(bytes)) return;
        var buffer=ByteBuffer.wrap(bytes);
        var dots=new LinkedHashMap<Integer,FilmDust.Dot>();
        while (buffer.hasRemaining()) {
            var dot=FilmDust.Dot.read(buffer);
            if (dot.id()>0 && tiles.containsKey(dot.icon())) dots.put(dot.id(),dot);
        }
        samples.put(new FilmDust.Slice(packet.getInt("T"),packet.getInt("Take")),dots);
        if (samples.size()>FilmDust.CACHE) samples.remove(samples.keySet().iterator().next());
    }
    private ResourceLocation sprite(long id) {
        return textures.computeIfAbsent(id,k->{
            var bytes=tiles.get(k);
            var input=ByteBuffer.wrap(bytes,3,bytes.length-3);
            var image=new NativeImage(bytes[1],bytes[2],false);
            for (int y=0;y<bytes[2];y++) for (int x=0;x<bytes[1];x++) image.setPixelRGBA(x,y,input.getInt());
            return mc.getTextureManager().register("oob_spark",new DynamicTexture(image));
        });
    }
    interface Sink { void add(int take,FilmDust.Dot dot); }
    void sample(CompoundTag clock,double time,Sink draw) {
        int t=(int)Math.floor(time);
        if (t<clock.getInt("SparkFrom") || t>clock.getInt("SparkTo") || clock.getBoolean("Gap")) return;
        float fraction=(float)(time-t);
        for (var entry:samples.entrySet()) {
            var slice=entry.getKey();
            if (slice.tick()!=t) continue;
            var next=fraction<=0 || t>=clock.getInt("SparkTo")?null:samples.get(new FilmDust.Slice(t+1,slice.take()));
            for (var dot:entry.getValue().values())
                draw.add(slice.take(),next==null?dot:dot.between(next.get(dot.id()),fraction));
        }
    }
    static void draw(CompoundTag clock,double time,Vec3 eye,PoseStack stack,MultiBufferSource out,
                     Vec3 aim,Vec3 right,GuiGraphics gui,int cx,int cy) {
        var display=FilmDisplay.sparks(clock);
        if (display==null || display.samples.isEmpty()) return;
        boolean world=aim==null;
        Vec3 up=world?null:right.cross(aim);
        double width=gui==null?.45:117,height=gui==null?.253125:66;
        double tangent=Math.max(.1,clock.getDouble("Tangent")),aspect=Math.max(.1,clock.getDouble("Aspect"));
        display.sample(clock,time,(take,dot)->{
            int color=dot.color();
            if (color>>>24==0) return;
            Vec3 d=new Vec3(dot.x()+clock.getInt("SparkX"),dot.y(),dot.z()+clock.getInt("SparkZ")).subtract(eye);
            double distance=d.lengthSqr();
            if (distance>96*96 || distance>48*48 && (dot.id()&3)!=0) return;
            float r=dot.size();
            double x=d.x,y=d.y,z=d.z;
            if (!world) {
                double depth=d.dot(aim);
                if (depth<.5) return;
                x=d.dot(right)*width/(depth*tangent*aspect);
                y=d.dot(up)*height/(depth*tangent);
                r*=height/(depth*tangent);
                if (Math.abs(x)>width+r || Math.abs(y)>height+r) return;
                if (gui==null && (Math.abs(x)+r>width || Math.abs(y)+r>height)) return;
                if (gui!=null) { x+=cx;y=cy-y;z=220; }
                else { x=-x;z=-.058; }
            }
            stack.pushPose();
            try {
                stack.translate(x,y,z);
                if (world) stack.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
                else if (gui!=null) stack.scale(-1,-1,1);
                stack.mulPose(Axis.ZP.rotation(dot.roll()));
                var v=out.getBuffer(RenderType.entityTranslucent(display.sprite(dot.icon())));
                int light=dot.light();
                PhotoClient.weather(v,stack,r,r,0,0,0,color,light);
                PhotoClient.weather(v,stack,-r,r,0,1,0,color,light);
                PhotoClient.weather(v,stack,-r,-r,0,1,1,color,light);
                PhotoClient.weather(v,stack,r,-r,0,0,1,color,light);
            } finally { stack.popPose(); }
        });
        if (gui!=null) gui.flush();
    }
}

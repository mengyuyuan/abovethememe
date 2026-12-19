package com.abovethememe.fabric.client.render;

import com.mojang.blaze3d.vertex.*;
import com.abovethememe.client.shader.ModShaders;
import com.abovethememe.client.vfx.CalligraphyRenderTypes;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.util.LightCoordsUtil;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** The old geometry emitters also feed clipping, mobile portals, replay capture, and liquid bodies.
 * Keep their vertex API, then submit immutable geometry through the modern feature collector. */
@FunctionalInterface
public interface MultiBufferSource {
    VertexConsumer getBuffer(RenderType layer);
    static BufferSource current() { return Scope.CURRENT.get(); }
    static Scope enter(SubmitNodeCollector collector) { return new Scope(collector); }

    final class Scope implements AutoCloseable {
        private static final ThreadLocal<BufferSource> CURRENT=ThreadLocal.withInitial(()->new BufferSource(null));
        private final BufferSource old;
        private final BufferSource value;
        private Scope(SubmitNodeCollector collector) {
            old=CURRENT.get();
            value=new BufferSource(collector);
            CURRENT.set(value);
        }
        public BufferSource source() { return value; }
        @Override public void close() {
            try {value.endBatch();} finally {CURRENT.set(old);}
        }
    }

    final class BufferSource implements MultiBufferSource {
        private final Map<RenderType,Recorded> layers=new LinkedHashMap<>();
        private final SubmitNodeCollector collector;
        public BufferSource(SubmitNodeCollector collector) { this.collector=collector; }
        public SubmitNodeCollector collector() {return collector;}
        @Override public VertexConsumer getBuffer(RenderType layer) {
            return layers.computeIfAbsent(layer,key->new Recorded());
        }
        public void endBatch() {
            for (var entry:layers.entrySet()) finish(entry.getKey(),entry.getValue());
            layers.clear();
        }
        public void endLastBatch() { endBatch(); }
        public void endBatch(RenderType layer) {
            var stream=layers.remove(layer);
            if (stream!=null) finish(layer,stream);
        }
        private void finish(RenderType layer,Recorded stream) {
            if (stream.size==0) return;
            var dissolve=CalligraphyRenderTypes.dissolve(layer);
            if (collector!=null && dissolve==null) {
                collector.submitCustomGeometry(new PoseStack(),layer,(pose,vertices)->stream.emit(vertices));
                return;
            }
            var arena=Scratch.arena();
            var builder=new BufferBuilder(arena,layer.primitiveTopology(),layer.format());
            stream.emit(builder);
            var mesh=builder.build();
            if (dissolve==null || ModShaders.entityElementalDissolve==null) {
                Effects.drawLayer(mesh,layer);
            } else {
                int previous=Effects.getShaderTexture(0);
                try {
                    Effects.setShader(()->ModShaders.entityElementalDissolve);
                    Effects.setShaderTexture(0,dissolve.texture());
                    Effects.draw(mesh,ShaderInstance.Blend.ALPHA,true,dissolve.depth());
                } finally {
                    Effects.setShaderTexture(0,previous);
                    Effects.setShader(()->null);
                }
            }
        }
    }

    final class Scratch {
        private static final ThreadLocal<ByteBufferBuilder> SPACE=ThreadLocal.withInitial(()->new ByteBufferBuilder(65536));
        public static ByteBufferBuilder arena(){ return SPACE.get(); }
    }

    final class Recorded implements VertexConsumer {
        // XYZ, ARGB, UV, overlay, light, normal, width, glint UV
        private static final int STEP=14;
        private int[] fields=new int[STEP*16];
        private int size;
        private void f(int i,float v){ fields[size-STEP+i]=Float.floatToRawIntBits(v); }
        private float read(int i){ return Float.intBitsToFloat(fields[i]); }
        @Override public VertexConsumer addVertex(float x,float y,float z) {
            if (size+STEP>fields.length) fields=Arrays.copyOf(fields,fields.length*2);
            size+=STEP;
            f(0,x);f(1,y);f(2,z);
            fields[size-STEP+3]=-1;
            fields[size-STEP+6]=net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY;
            fields[size-STEP+7]=LightCoordsUtil.FULL_BRIGHT;
            f(9,1);f(11,1);
            return this;
        }
        @Override public VertexConsumer setColor(int r,int g,int b,int a) {
            return setColor((a&255)<<24|(r&255)<<16|(g&255)<<8|(b&255));
        }
        @Override public VertexConsumer setColor(int argb) { fields[size-STEP+3]=argb; return this; }
        @Override public VertexConsumer setUv(float u,float v) {f(4,u);f(5,v);return this;}
        @Override public VertexConsumer setUv1(int u,int v) {fields[size-STEP+6]=(u&65535)|(v<<16);return this;}
        @Override public VertexConsumer setUv2(int u,int v) {fields[size-STEP+7]=(u&65535)|(v<<16);return this;}
        @Override public VertexConsumer setUv3(float u,float v) {f(12,u);f(13,v);return this;}
        @Override public VertexConsumer setNormal(float x,float y,float z) {f(8,x);f(9,y);f(10,z);return this;}
        @Override public VertexConsumer setLineWidth(float width) {f(11,width);return this;}
        public boolean empty() { return size==0; }
        public void emitGui(VertexConsumer out,boolean triangles) {
            for (int i=0;i<size;i+=STEP) {
                out.addVertex(read(i),read(i+1),0).setColor(fields[i+3]);
                if (triangles && (i/STEP)%3==2) out.addVertex(read(i),read(i+1),0).setColor(fields[i+3]);
            }
        }
        public void emit(PoseStack.Pose pose,VertexConsumer out) {
            for (int i=0;i<size;i+=STEP) {
                out.addVertex(pose,read(i),read(i+1),read(i+2)).setColor(fields[i+3]).setUv(read(i+4),read(i+5))
                    .setOverlay(fields[i+6]).setLight(fields[i+7]).setUv3(read(i+12),read(i+13))
                    .setNormal(pose,read(i+8),read(i+9),read(i+10)).setLineWidth(read(i+11));
            }
        }
        public void emit(VertexConsumer out) {
            for (int i=0;i<size;i+=STEP) {
                out.addVertex(read(i),read(i+1),read(i+2)).setColor(fields[i+3]).setUv(read(i+4),read(i+5))
                    .setOverlay(fields[i+6]).setLight(fields[i+7]).setUv3(read(i+12),read(i+13))
                    .setNormal(read(i+8),read(i+9),read(i+10)).setLineWidth(read(i+11));
            }
        }
    }
}

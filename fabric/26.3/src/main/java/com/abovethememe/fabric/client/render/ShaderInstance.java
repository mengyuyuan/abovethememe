package com.abovethememe.fabric.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import java.util.*;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4fc;
import org.joml.Vector3fc;

/** The shared effects emit the same vertex streams and named parameters on both Fabric versions.
 * On 26.3 pipelines are immutable, and have to be known before the shader reload starts. */
public final class ShaderInstance {
    private static final BindGroupLayout PARAMETERS=BindGroupLayout.builder()
            .withUniform("OobEffects",UniformType.UNIFORM_BUFFER).build();
    public static final ShaderInstance COLOR=vanilla("position_color",DefaultVertexFormat.POSITION_COLOR,false);
    public static final ShaderInstance TEX=vanilla("position_tex",DefaultVertexFormat.POSITION_TEX,true);
    public static final ShaderInstance INK=vanilla("position_tex_color",DefaultVertexFormat.POSITION_TEX_COLOR,true);
    public static final ShaderInstance FILM=film();
    private static ShaderInstance film() {
        var shader=new ShaderInstance(Identifier.fromNamespaceAndPath("abovethememe","film_transfer"),
                DefaultVertexFormat.POSITION_TEX);
        shader.samplers=1;
        shader.uniform("Distance",-1f);
        shader.register(PrimitiveTopology.QUADS);
        return shader;
    }

    public enum Blend {
        OPAQUE(null), ALPHA(BlendFunction.TRANSLUCENT), GLOW(BlendFunction.LIGHTNING),
        PORTAL(new BlendFunction(BlendFactor.ZERO, BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ONE)),
        CLEAR(new BlendFunction(BlendFactor.ZERO, BlendFactor.ZERO, BlendFactor.ZERO, BlendFactor.ZERO)),
        OVER( new BlendFunction(BlendFactor.SRC_ALPHA, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ZERO, BlendFactor.ONE));
        final ColorTargetState state;
        Blend(BlendFunction formula) { state=formula==null?ColorTargetState.DEFAULT:new ColorTargetState(formula); }
    }
    private final Identifier key;
    final VertexFormat format;
    int samplers;
    private final Map<String,Uniform> fields=new LinkedHashMap<>();
    private final Map<Integer,RenderPipeline> pipelines=new HashMap<>();
    private float[] values = new float[0];
    private ShaderInstance(Identifier key,VertexFormat format) { this.key=key;this.format=format; }
    public static ShaderInstance load(Identifier key,VertexFormat format) {
        var shader=new ShaderInstance(key,format);
        EffectLayout.load(shader,key.getPath());
        shader.register(PrimitiveTopology.QUADS);
        return shader;
    }
    private static ShaderInstance vanilla(String name,VertexFormat format,boolean texture) {
        var shader=new ShaderInstance(Identifier.withDefaultNamespace(name),format);
        shader.samplers=texture?1:0;
        shader.register(PrimitiveTopology.QUADS);
        if (!texture) {
            shader.register(PrimitiveTopology.TRIANGLES);
            shader.register(PrimitiveTopology.TRIANGLE_STRIP);
            shader.register(PrimitiveTopology.TRIANGLE_FAN);
        }
        return shader;
    }
    private static int index(PrimitiveTopology topology,Blend blend,int depth) {
        return topology.ordinal()*32+blend.ordinal()*4+depth;
    }
    private void register(PrimitiveTopology topology) {
        boolean base=key.getNamespace().equals("minecraft");
        Identifier source=key.withPrefix("core/");
        var bindings=BindGroupLayout.builder();
        for (int i=0;i<3;i++) if ((samplers&(1<<i))!=0)
            bindings.withUniform("Sampler"+i,UniformType.COMBINED_IMAGE_SAMPLER);
        var textures=bindings.build();
        for (var blend:Blend.values()) {
            if (blend.ordinal()>2 && (!base || topology!=PrimitiveTopology.QUADS)) continue;
            for (int depth=0;depth<3;depth++) {
                if (blend.ordinal()>2 && depth!=0 && blend!=Blend.CLEAR) continue;
                int index=index(topology,blend,depth);
                var builder=RenderPipeline.builder()
                        .withLocation(Identifier.fromNamespaceAndPath("abovethememe","pipeline/"+key.getPath()+"_"+index))
                        .withVertexShader(source).withFragmentShader(source)
                        .withVertexBinding(0,format).withPrimitiveTopology(topology)
                        .withColorTargetState(blend.state).withCull(false)
                        .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                        .withBindGroupLayout(BindGroupLayouts.PROJECTION);
                if (!base) builder.withBindGroupLayout(PARAMETERS);
                if (samplers!=0) builder.withBindGroupLayout(textures);
                if (depth!=0) builder.withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL,depth==2));
                pipelines.put(index,RenderPipelines.register(builder.build()));
            }
        }
    }
    public RenderPipeline pipeline(PrimitiveTopology mode,Blend blend,boolean test,boolean write) {
        return pipelines.get(index(mode,blend,!test || blend.ordinal()>2 && blend!=Blend.CLEAR ? 0 : write ? 2 : 1));
    }
    void uniform(String name,float... defaults) {
        int offset=values.length;
        values=Arrays.copyOf(values,offset+Math.max(4,defaults.length));
        fields.put(name,new Uniform(offset,defaults.length));
        System.arraycopy(defaults,0,values,offset,defaults.length);
    }
    public Uniform safeGetUniform(String name) {
        return Objects.requireNonNull(fields.get(name),()->"Unknown effect parameter "+key+" / "+name);
    }
    float[] snapshot() { return values.length==0 ? values : values.clone(); }
    public final class Uniform {
        private final int offset,size;
        private Uniform(int offset,int size) {this.offset=offset;this.size=size;}
        public void set(float... components) {
            if (components.length!=size) throw new IllegalArgumentException(key+" expects "+size+" components");
            System.arraycopy(components,0,values,offset,size);
        }
        public void set(Matrix4fc mat) {mat.get(values,offset);}
        public void set(Vector3fc v) {set(v.x(),v.y(),v.z());}
    }
}

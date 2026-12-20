package com.abovethememe.fabric.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.*;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/** The spine halo atlas is additive RGB on black. Modern eyes() uses ordinary alpha blending. */
public final class SpineLight {
    private static RenderType light;

    private SpineLight() {}

    public static void register() {
        var pipeline=RenderPipelines.register(RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath("abovethememe","pipeline/spine_halo"))
                .withVertexShader("core/entity").withFragmentShader("core/entity")
                .withShaderDefine("EMISSIVE").withShaderDefine("NO_OVERLAY").withShaderDefine("NO_CARDINAL_LIGHTING")
                .withBindGroupLayout(BindGroupLayouts.GLOBALS).withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS).withBindGroupLayout(BindGroupLayouts.FOG)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0).withVertexBinding(0,DefaultVertexFormat.ENTITY)
                .withPrimitiveTopology(PrimitiveTopology.QUADS).withCull(false)
                .withColorTargetState(new ColorTargetState(BlendFunction.ADDITIVE))
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL,false)).build());
        light=RenderType.create("above_spine_halo",RenderSetup.builder(pipeline)
                .withTexture("Sampler0",Identifier.fromNamespaceAndPath("abovethememe","textures/entity/longji/fire.png"))
                .setOitPipelines(RenderPipelines.OIT_ENERGY_SWIRL).sortOnUpload().createRenderSetup());
    }

    public static RenderType layer() { return light; }
}

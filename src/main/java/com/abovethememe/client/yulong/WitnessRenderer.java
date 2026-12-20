package com.abovethememe.client.yulong;

import com.abovethememe.yulong.StationWitness;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public final class WitnessRenderer extends MobRenderer<StationWitness, HumanoidModel<StationWitness>> {
    private static final ResourceLocation SUIT = ResourceLocation.fromNamespaceAndPath("abovethememe","textures/entity/yulong_d017.png");

    private static final ResourceLocation LAB = ResourceLocation.fromNamespaceAndPath("abovethememe","textures/entity/yulong_lab.png");
    private static final ResourceLocation CITY = ResourceLocation.fromNamespaceAndPath("abovethememe","textures/entity/yulong_city.png");

    public WitnessRenderer(EntityRendererProvider.Context context) {
        super(context,new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)),.32f);
    }

    @Override public ResourceLocation getTextureLocation(StationWitness entity) {
        if (entity.patient()) return SUIT;
        return (entity.getUUID().getLeastSignificantBits() & 1)==0 ? LAB : CITY;
    }
}

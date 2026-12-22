package com.abovethememe.client;

import com.abovethememe.entity.InkFigure;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;

public final class InkFigureRenderer extends MobRenderer<InkFigure,PlayerModel<InkFigure>> {
    public InkFigureRenderer(EntityRendererProvider.Context ctx) {
        super(ctx,new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER),false),.46f);
    }
    @Override public ResourceLocation getTextureLocation(InkFigure entity) {
        var cached=InkPortrait.texture(entity);
        return cached!=null?cached:DefaultPlayerSkin.getDefaultSkin(entity.portrait());
    }
}

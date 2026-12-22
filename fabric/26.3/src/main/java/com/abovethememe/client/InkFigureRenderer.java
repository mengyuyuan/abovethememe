package com.abovethememe.client;

import com.abovethememe.entity.InkFigure;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;

public final class InkFigureRenderer extends MobRenderer<InkFigure,AvatarRenderState,PlayerModel> {
    public InkFigureRenderer(EntityRendererProvider.Context ctx) {
        super(ctx,new PlayerModel(ctx.bakeLayer(ModelLayers.PLAYER),false),.46f);
    }
    public static final class State extends AvatarRenderState { Identifier texture; }
    @Override public State createRenderState() {return new State();}
    @Override public void extractRenderState(InkFigure entity,AvatarRenderState state,float partial) {
        super.extractRenderState(entity,state,partial);
        HumanoidMobRenderer.extractHumanoidRenderState(entity,state,partial,itemModelResolver);
        var cached=InkPortrait.texture(entity);
        ((State)state).texture=cached!=null?cached:DefaultPlayerSkin.get(entity.portrait()).body().texturePath();
    }
    @Override public Identifier getTextureLocation(AvatarRenderState state) {return ((State)state).texture;}
}

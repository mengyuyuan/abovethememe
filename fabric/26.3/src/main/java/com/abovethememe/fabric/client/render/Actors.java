package com.abovethememe.fabric.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.*;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;

/** Keep the owner on its render state. A photo actor can have the same id as a live player. */
public final class Actors {
    private Actors() {}
    public record Frame(Entity owner,float partial,boolean portrait) {
        public Frame(Entity owner,float partial) {
            this(owner,partial,com.abovethememe.client.gui.TraitSeverScreen.isRenderingEntityPreview());
        }
    }
    public static final RenderStateDataKey<Frame> FRAME=RenderStateDataKey.create(()->"abovethememe:actor");
    public static final RenderStateDataKey<com.abovethememe.client.dayun.SurfaceMesh> FOLD=
            RenderStateDataKey.create(()->"abovethememe:surface");
    public static Frame frame(EntityRenderState state) { return state.getData(FRAME); }
    public static Entity owner(EntityRenderState state) {
        var frame=frame(state);
        return frame==null?null:frame.owner;
    }
    public static float partial(EntityRenderState state) {
        var frame=frame(state);
        return frame==null?0:frame.partial;
    }
    public static InteractionHand hand(LivingEntity entity) {
        var swing=entity.getCurrentSwing();
        return swing==null?InteractionHand.MAIN_HAND:swing.hand();
    }
    public static CameraRenderState camera() {
        return Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
    }
    public abstract static class Direct<T extends Entity> extends EntityRenderer<T,Direct.State<T>> {
        public static final class State<E extends Entity> extends EntityRenderState {
            public E actor;
            public float yaw,partial;
        }
        protected Direct(EntityRendererProvider.Context context) {super(context);}
        @Override public State<T> createRenderState() {return new State<>();}
        @Override public void extractRenderState(T actor,State<T> state,float partial) {
            super.extractRenderState(actor,state,partial);
            state.actor=actor;
            state.partial=partial;
            state.yaw=actor.getYRot(partial);
        }
        @Override public void submit(State<T> state,PoseStack poses,SubmitNodeCollector submits,CameraRenderState camera) {
            try (var scope=MultiBufferSource.enter(submits)) {
                render(state.actor,state.yaw,state.partial,poses,scope.source(),state.lightCoords);
            }
            super.submit(state,poses,submits,camera);
        }
        public abstract void render(T entity,float yaw,float partial,PoseStack pose,MultiBufferSource out,int light);
        public abstract Identifier getTextureLocation(T entity);
    }
    public abstract static class Layer<S extends LivingEntityRenderState,M extends EntityModel<? super S>> extends RenderLayer<S,M> {
        private final RenderLayerParent<S,M> parent;
        protected Layer(RenderLayerParent<S,M> parent) {
            super(parent);
            this.parent=parent;
        }
        private S active;
        @SuppressWarnings("unchecked")
        protected final Identifier getTextureLocation(LivingEntity entity) {
            return ((LivingEntityRenderer<?,S,M>)parent).getTextureLocation(active);
        }
        @Override public final void submit(PoseStack pose,SubmitNodeCollector submits,int light,S state,float yaw,float pitch) {
            var frame=frame(state);
            if (frame==null || !(frame.owner instanceof LivingEntity actor)) return;
            var previous=active;
            active=state;
            try (var scope=MultiBufferSource.enter(submits)) {
                render(pose,scope.source(),light,actor,state.walkAnimationPos,state.walkAnimationSpeed,
                       frame.partial,state.ageInTicks,yaw,pitch);
            } finally {active=previous;}
        }
        public abstract void render(PoseStack pose,MultiBufferSource out,int light,LivingEntity owner,
                                    float walk,float speed,float partial,float age,float yaw,float pitch);
    }
}

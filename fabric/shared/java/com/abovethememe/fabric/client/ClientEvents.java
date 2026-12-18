package com.abovethememe.fabric.client;

import com.abovethememe.fabric.Bus.Event;
import com.abovethememe.fabric.VanillaGuiOverlay;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.vertex.*;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.datafixers.util.Either;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.player.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.phys.BlockHitResult;
import org.joml.Matrix4f;
import java.io.IOException;
import java.util.*;
import java.util.function.*;

public final class ClientEvents {
    private ClientEvents() {}
    public static final class FMLClientSetupEvent extends Event {
        public void enqueueWork(Runnable task) { task.run(); }
    }
    public static final class RegisterKeyMappingsEvent extends Event {
        public void register(KeyMapping mapping) { KeyBindingHelper.registerKeyBinding(mapping); }
    }
    public static final class RegisterClientCommandsEvent extends Event {
        private final CommandDispatcher<FabricClientCommandSource> dispatcher;
        public RegisterClientCommandsEvent(CommandDispatcher<FabricClientCommandSource> d) { dispatcher=d; }
        public CommandDispatcher<FabricClientCommandSource> getDispatcher() { return dispatcher; }
    }
    public static final class RegisterClientReloadListenersEvent extends Event {
        private final Consumer<PreparableReloadListener> add;
        public RegisterClientReloadListenersEvent(Consumer<PreparableReloadListener> add) { this.add=add; }
        public void registerReloadListener(PreparableReloadListener listener) { add.accept(listener); }
    }
    public static final class RegisterShadersEvent extends Event {
        private final CoreShaderRegistrationCallback.RegistrationContext context;
        public RegisterShadersEvent(CoreShaderRegistrationCallback.RegistrationContext c) { context=c; }
        public void registerShader(ResourceLocation key,VertexFormat format,Consumer<ShaderInstance> sink) throws IOException {
            context.register(key,format,sink);
        }
    }
    public static final class RegisterClientTooltipComponentFactoriesEvent extends Event {
        public <T extends TooltipComponent> void register(Class<T> type,Function<T,ClientTooltipComponent> factory) {
            TooltipComponentCallback.EVENT.register(data->type.isInstance(data)?factory.apply(type.cast(data)):null);
        }
    }
    public static class EntityRenderersEvent extends Event {
        public static final class RegisterRenderers extends EntityRenderersEvent {
            public <T extends Entity> void registerEntityRenderer(EntityType<T> type,EntityRendererProvider<T> factory) {
                EntityRendererRegistry.register(type,factory);
            }
            public <T extends BlockEntity> void registerBlockEntityRenderer(BlockEntityType<T> type,BlockEntityRendererProvider<T> factory) {
                BlockEntityRendererRegistry.register(type,factory);
            }
        }
        public static final class AddLayers extends EntityRenderersEvent {
            private final Map<Object,EntityRenderer<?>> models=new LinkedHashMap<>();
            private final Map<String,EntityRenderer<? extends Player>> players=new LinkedHashMap<>();
            @SuppressWarnings("unchecked")
            public AddLayers(Map<?,? extends EntityRenderer<?>> models,Map<?,? extends EntityRenderer<?>> players) {
                this.models.putAll(models);
                players.forEach((k,v)->this.players.put(k.toString(),(EntityRenderer<? extends Player>)v));
            }
            public Set<String> getSkins() { return players.keySet(); }
            public EntityRenderer<? extends Player> getSkin(String key) { return players.get(key); }
            public EntityRenderer<? extends Player> getPlayerSkin(String key) { return players.get(key); }
            public EntityRenderer<?> getRenderer(EntityType<?> type) { return models.get(type); }
            public EntityRenderer<?> getEntityRenderer(EntityType<?> type) { return models.get(type); }
        }
    }
    public static class ClientPlayerNetworkEvent extends Event {
        public static final class Clone extends ClientPlayerNetworkEvent {}
        public static final class LoggingOut extends ClientPlayerNetworkEvent {}
    }
    public static final class MovementInputUpdateEvent extends Event {
        private final LocalPlayer player;
        private final Input input;
        public MovementInputUpdateEvent(LocalPlayer p,Input input) { player=p;this.input=input; }
        public LocalPlayer getEntity() { return player; }
        public Input getInput() { return input; }
    }
    public static class InputEvent extends Event {
        public static final class InteractionKeyMappingTriggered extends InputEvent {
            private final boolean attack;
            private boolean swing=true;
            public InteractionKeyMappingTriggered(boolean attack) { this.attack=attack; }
            public boolean isAttack() { return attack; }
            public boolean isUseItem() { return !attack; }
            public void setSwingHand(boolean v) { swing=v; }
            public boolean shouldSwing() { return swing; }
        }
        public static final class Key extends InputEvent {
            private final int key,scan,action;
            public Key(int key,int scan,int action) { this.key=key;this.scan=scan;this.action=action; }
            public int getKey() { return key; }
            public int getScanCode() { return scan; }
            public int getAction() { return action; }
        }
        public static class MouseButton extends InputEvent {
            public static final class Pre extends MouseButton {
                private final int button,action;
                public Pre(int button,int action) { this.button=button;this.action=action; }
                public int getButton() { return button; }
                public int getAction() { return action; }
            }
        }
        public static final class MouseScrollingEvent extends InputEvent {
            private final double scroll;
            public MouseScrollingEvent(double scroll) { this.scroll=scroll; }
            public double getScrollDelta() { return scroll; }
            public double getScrollDeltaY() { return scroll; }
        }
    }
    public static class GuiFrame extends Event {
        private final GuiGraphics gui;
        private final float partial;
        public GuiFrame(GuiGraphics gui,float partial) { this.gui=gui;this.partial=partial; }
        public GuiGraphics getGuiGraphics() { return gui; }
        public Window getWindow() { return Minecraft.getInstance().getWindow(); }
        public float getPartialTick() { return partial; }
    }
    public static class RenderGuiEvent {
        public static final class Post extends GuiFrame { public Post(GuiGraphics gui,float partial) { super(gui,partial); } }
    }
    public static class RenderGuiOverlayEvent extends GuiFrame {
        private final VanillaGuiOverlay layer;
        public RenderGuiOverlayEvent(GuiGraphics gui,float partial,VanillaGuiOverlay layer) { super(gui,partial);this.layer=layer; }
        public VanillaGuiOverlay getOverlay() { return layer; }
        public ResourceLocation getName() { return layer.id(); }
        public static final class Pre extends RenderGuiOverlayEvent {
            public Pre(GuiGraphics g,float t,VanillaGuiOverlay l) { super(g,t,l); }
        }
        public static final class Post extends RenderGuiOverlayEvent {
            public Post(GuiGraphics g,float t,VanillaGuiOverlay l) { super(g,t,l); }
        }
    }
    public static class CustomizeGuiOverlayEvent {
        public static final class BossEventProgress extends GuiFrame {
            private final LerpingBossEvent boss;
            private final int x,y;
            public BossEventProgress(GuiGraphics gui,LerpingBossEvent boss,int x,int y) {
                super(gui,0);this.boss=boss;this.x=x;this.y=y;
            }
            public LerpingBossEvent getBossEvent() { return boss; }
            public int getX() { return x; }
            public int getY() { return y; }
        }
    }
    public static final class PlaySoundEvent extends Event {
        private SoundInstance sound;
        public PlaySoundEvent(SoundInstance s) { sound=s; }
        public SoundInstance getSound() { return sound; }
        public void setSound(SoundInstance value) { sound=value; }
    }
    public static final class RenderLevelStageEvent extends Event {
        public enum Stage { AFTER_SKY, AFTER_SOLID_BLOCKS, AFTER_ENTITIES, AFTER_TRANSLUCENT_BLOCKS, AFTER_PARTICLES, AFTER_LEVEL }
        private final Stage stage;
        private final Camera camera;
        private final PoseStack poses;
        private final Matrix4f projection,view;
        private final Frustum frustum;
        private final float partial;
        public RenderLevelStageEvent(Stage s,Camera camera,PoseStack stack,Matrix4f projection,Matrix4f view,Frustum frustum,float partial) {
            stage=s;this.camera=camera;poses=stack;this.projection=projection;this.view=view;this.frustum=frustum;this.partial=partial;
        }
        public Stage getStage() { return stage; }
        public Camera getCamera() { return camera; }
        public PoseStack getPoseStack() { return poses; }
        public Matrix4f getProjectionMatrix() { return projection; }
        public Matrix4f getModelViewMatrix() { return view; }
        public Frustum getFrustum() { return frustum; }
        public float getPartialTick() { return partial; }
    }
    public static class RenderHighlightEvent {
        public static final class Block extends Event {
            private final BlockHitResult target;
            public Block(BlockHitResult target) { this.target=target; }
            public BlockHitResult getTarget() { return target; }
        }
    }
    public static class Draw extends Event {
        private final PoseStack pose;
        private final MultiBufferSource source;
        private final int light;
        protected Draw(PoseStack pose,MultiBufferSource source,int light) { this.pose=pose;this.source=source;this.light=light; }
        public PoseStack getPoseStack() { return pose; }
        public MultiBufferSource getMultiBufferSource() { return source; }
        public int getPackedLight() { return light; }
    }
    public static final class RenderArmEvent extends Draw {
        private final AbstractClientPlayer player;
        private final HumanoidArm arm;
        public RenderArmEvent(PoseStack p,MultiBufferSource s,int light,AbstractClientPlayer player,HumanoidArm arm) {
            super(p,s,light);this.player=player;this.arm=arm;
        }
        public AbstractClientPlayer getPlayer() { return player; }
        public HumanoidArm getArm() { return arm; }
    }
    public static final class RenderHandEvent extends Draw {
        private final InteractionHand hand;
        private final ItemStack item;
        private final float swing,equip;
        public RenderHandEvent(PoseStack p,MultiBufferSource s,int light,InteractionHand h,ItemStack stack,float swing,float equip) {
            super(p,s,light);hand=h;item=stack;this.swing=swing;this.equip=equip;
        }
        public InteractionHand getHand() { return hand; }
        public ItemStack getItemStack() { return item; }
        public float getSwingProgress() { return swing; }
        public float getEquipProgress() { return equip; }
    }
    public static final class RenderItemInFrameEvent extends Draw {
        private final ItemFrame frame;
        public RenderItemInFrameEvent(PoseStack p,MultiBufferSource s,int light,ItemFrame frame) {
            super(p,s,light);this.frame=frame;
        }
        public ItemFrame getItemFrameEntity() { return frame; }
        public ItemStack getItemStack() { return frame.getItem(); }
    }
    public static class RenderLivingEvent extends Draw {
        private final LivingEntity entity;
        private final LivingEntityRenderer<?,?> renderer;
        private final float partial;
        public RenderLivingEvent(LivingEntity e,LivingEntityRenderer<?,?> r,float t,PoseStack p,MultiBufferSource s,int l) {
            super(p,s,l);entity=e;renderer=r;partial=t;
        }
        public LivingEntity getEntity() { return entity; }
        public LivingEntityRenderer<?,?> getRenderer() { return renderer; }
        public float getPartialTick() { return partial; }
        public static final class Pre extends RenderLivingEvent {
            public Pre(LivingEntity e,LivingEntityRenderer<?,?> r,float t,PoseStack p,MultiBufferSource s,int l) { super(e,r,t,p,s,l); }
        }
        public static final class Post extends RenderLivingEvent {
            public Post(LivingEntity e,LivingEntityRenderer<?,?> r,float t,PoseStack p,MultiBufferSource s,int l) { super(e,r,t,p,s,l); }
        }
    }
    public static class RenderPlayerEvent extends Draw {
        private final Player player;
        private final net.minecraft.client.renderer.entity.player.PlayerRenderer renderer;
        private final float partial;
        protected RenderPlayerEvent(Player e,net.minecraft.client.renderer.entity.player.PlayerRenderer r,float t,PoseStack p,MultiBufferSource s,int l) {
            super(p,s,l);player=e;renderer=r;partial=t;
        }
        public Player getEntity() { return player; }
        public net.minecraft.client.renderer.entity.player.PlayerRenderer getRenderer() { return renderer; }
        public float getPartialTick() { return partial; }
        public static final class Pre extends RenderPlayerEvent {
            public Pre(Player e,net.minecraft.client.renderer.entity.player.PlayerRenderer r,float t,PoseStack p,MultiBufferSource s,int l) { super(e,r,t,p,s,l); }
        }
    }

    public static class ViewportEvent extends Event {
        public static final class ComputeCameraAngles extends Event {
            private float yaw,pitch,roll;
            public ComputeCameraAngles(float yaw,float pitch) { this.yaw=yaw;this.pitch=pitch; }
            public float getYaw() { return yaw; }
            public float getPitch() { return pitch; }
            public float getRoll() { return roll; }
            public void setYaw(float v) { yaw=v; }
            public void setPitch(float v) { pitch=v; }
            public void setRoll(float v) { roll=v; }
        }
        public static final class ComputeFogColor extends Event {
            private float r,g,b;
            public ComputeFogColor(float r,float g,float b) { this.r=r;this.g=g;this.b=b; }
            public float getRed() { return r; }
            public float getGreen() { return g; }
            public float getBlue() { return b; }
            public void setRed(float v) { r=v; }
            public void setGreen(float v) { g=v; }
            public void setBlue(float v) { b=v; }
        }
        public static final class ComputeFov extends Event {
            private double fov;
            public ComputeFov(double v) { fov=v; }
            public double getFOV() { return fov; }
            public void setFOV(double v) { fov=v; }
        }
        public static final class RenderFog extends Event {
            public float near,far;
            private final Camera camera;
            public RenderFog(Camera camera,float near,float far) { this.camera=camera;this.near=near;this.far=far; }
            public Camera getCamera() { return camera; }
            public float getNearPlaneDistance() { return near; }
            public float getFarPlaneDistance() { return far; }
            public void setNearPlaneDistance(float v) { near=v; }
            public void setFarPlaneDistance(float v) { far=v; }
        }
    }
    public static class RenderTooltipEvent extends Event {
        private final ItemStack stack;
        protected RenderTooltipEvent(ItemStack stack) { this.stack=stack; }
        public ItemStack getItemStack() { return stack; }
        public static final class Color extends RenderTooltipEvent {
            public int backTop=0xf0100010,backBottom=0xf0100010,borderTop=0x505000ff,borderBottom=0x5028007f;
            public Color(ItemStack stack) { super(stack); }
            public void setBackgroundStart(int v) { backTop=v; }
            public void setBackgroundEnd(int v) { backBottom=v; }
            public void setBorderStart(int v) { borderTop=v; }
            public void setBorderEnd(int v) { borderBottom=v; }
        }
        public static final class GatherComponents extends RenderTooltipEvent {
            private final List<Either<FormattedText,TooltipComponent>> elements;
            private final int max;
            public GatherComponents(ItemStack stack,List<Either<FormattedText,TooltipComponent>> elements,int max) {
                super(stack);this.elements=elements;this.max=max;
            }
            public int getMaxWidth() { return max; }
            public List<Either<FormattedText,TooltipComponent>> getTooltipElements() { return elements; }
        }
        public static final class Pre extends RenderTooltipEvent {
            public int y;
            private final List<ClientTooltipComponent> parts;
            public Pre(ItemStack stack,List<ClientTooltipComponent> parts,int y) { super(stack);this.parts=parts;this.y=y; }
            public List<ClientTooltipComponent> getComponents() { return parts; }
            public int getScreenHeight() { return Minecraft.getInstance().getWindow().getGuiScaledHeight(); }
            public void setY(int value) { y=value; }
        }
    }
    public static class ScreenEvent extends Event {
        private final Screen screen;
        protected ScreenEvent(Screen screen) { this.screen=screen; }
        public Screen getScreen() { return screen; }
        public static final class Opening extends ScreenEvent {
            public Opening(Screen s) { super(s); }
            public Screen getNewScreen() { return getScreen(); }
        }
        public static final class Closing extends ScreenEvent { public Closing(Screen s) { super(s); } }
        public static class Render extends ScreenEvent {
            private final int x,y;
            private final GuiGraphics graphics;
            private final float partial;
            protected Render(Screen s,GuiGraphics g,int x,int y,float partial) {
                super(s);graphics=g;this.x=x;this.y=y;this.partial=partial;
            }
            public GuiGraphics getGuiGraphics() { return graphics; }
            public int getMouseX() { return x; }
            public int getMouseY() { return y; }
            public float getPartialTick() { return partial; }
            public static final class Pre extends Render {
                public Pre(Screen s,GuiGraphics g,int x,int y,float t) { super(s,g,x,y,t); }
            }
            public static final class Post extends Render {
                public Post(Screen s,GuiGraphics g,int x,int y,float t) { super(s,g,x,y,t); }
            }
        }
        public static class Key extends ScreenEvent {
            private final int key,scan;
            protected Key(Screen s,int k,int sc) { super(s);key=k;scan=sc; }
            public int getKeyCode() { return key; }
            public int getScanCode() { return scan; }
        }
        public static class KeyPressed {
            public static final class Pre extends Key { public Pre(Screen s,int k,int sc) { super(s,k,sc); } }
        }
        public static class KeyReleased {
            public static final class Pre extends Key { public Pre(Screen s,int k,int sc) { super(s,k,sc); } }
        }
        public static class Mouse extends ScreenEvent {
            private final double x,y;
            private final int button;
            protected Mouse(Screen s,double x,double y,int b) { super(s);this.x=x;this.y=y;button=b; }
            public double getMouseX() { return x; }
            public double getMouseY() { return y; }
            public int getButton() { return button; }
        }
        public static class MouseButtonPressed {
            public static final class Pre extends Mouse { public Pre(Screen s,double x,double y,int b) { super(s,x,y,b); } }
        }
        public static class MouseButtonReleased {
            public static final class Pre extends Mouse { public Pre(Screen s,double x,double y,int b) { super(s,x,y,b); } }
        }
        public static class MouseDragged {
            public static final class Pre extends Mouse { public Pre(Screen s,double x,double y,int b) { super(s,x,y,b); } }
        }
        public static class MouseScrolled {
            public static final class Pre extends Mouse {
                private final double scroll;
                public Pre(Screen s,double x,double y,double v) { super(s,x,y,0);scroll=v; }
                public double getScrollDelta() { return scroll; }
                public double getScrollDeltaY() { return scroll; }
            }
        }
    }
}

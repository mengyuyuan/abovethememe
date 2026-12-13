package com.abovethememe.client.impostor;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.entity.ImpostorEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.QuadrupedModel;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * High-craft mimic renderer for MEME-007 OOB-Impostor:
 * - Articulated Player (Steve/Alex), Villager, Sheep, and Cow models physically hide intact parts
 *   and replace them with 3D UV-sliced cracked skulls, split chests, crooked necks, and jointed hyper-arms.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public class ImpostorRenderer extends MobRenderer<ImpostorEntity, PlayerModel<ImpostorEntity>> {

    private static final Map<UUID, ResourceLocation> SAFE_SKIN_CACHE = new ConcurrentHashMap<>();
    private static final Map<UUID, Boolean> SAFE_SLIM_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, LivingEntity> MOB_PROXY_CACHE = new HashMap<>();
    private static Level lastProxyLevel = null;
    private static final ThreadLocal<Boolean> IN_PROXY_RENDER = ThreadLocal.withInitial(() -> false);

    private static final ResourceLocation VILLAGER_BASE_TEX =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/villager/villager.png");
    private static final ResourceLocation WANDERING_TRADER_TEX =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/wandering_trader.png");
    private static final ResourceLocation VILLAGER_PLAINS_TEX =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/villager/type/plains.png");
    private static final ResourceLocation SHEEP_TEX =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/sheep/sheep.png");
    private static final ResourceLocation SHEEP_FUR_TEX =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/sheep/sheep_fur.png");
    private static final ResourceLocation COW_TEX =
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/cow/cow.png");
    private static final ResourceLocation[] VILLAGER_PROFESSION_TEXS = {
            null,
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/villager/profession/farmer.png"),
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/villager/profession/librarian.png"),
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/villager/profession/cleric.png"),
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/villager/profession/weaponsmith.png"),
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/villager/profession/butcher.png"),
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/villager/profession/cartographer.png")
    };

    private final PlayerModel<ImpostorEntity> steveModel;
    private final PlayerModel<ImpostorEntity> alexModel;
    private final ImpostorVillagerModel villagerModel;
    private final ImpostorQuadrupedModel sheepModel;
    private final ImpostorQuadrupedModel sheepFurModel;
    private final ImpostorQuadrupedModel cowModel;

    public ImpostorRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new ImpostorPlayerModel(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
        this.steveModel = this.model;
        this.alexModel = new ImpostorPlayerModel(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        this.villagerModel = new ImpostorVillagerModel(ctx.bakeLayer(ModelLayers.VILLAGER));
        this.sheepModel = new ImpostorQuadrupedModel(ctx.bakeLayer(ModelLayers.SHEEP), true);
        this.sheepFurModel = new ImpostorQuadrupedModel(ctx.bakeLayer(ModelLayers.SHEEP_FUR), true);
        this.cowModel = new ImpostorQuadrupedModel(ctx.bakeLayer(ModelLayers.COW), false);
        this.shadowRadius = 0.5f;
        this.addLayer(new MorphAwareArmorLayer(
                this,
                new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(ctx.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                ctx.getModelManager()));
        this.addLayer(new ItemInHandLayer<>(this, ctx.getItemInHandRenderer()));
        this.addLayer(new ImpostorOrganMorphLayer(this));
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        MOB_PROXY_CACHE.clear();
        lastProxyLevel = null;
        SAFE_SKIN_CACHE.clear();
        SAFE_SLIM_CACHE.clear();
    }

    private static int dimLight(int packedLight) {
        return LightTexture.pack(
                Math.min(LightTexture.block(packedLight), 4),
                Math.min(LightTexture.sky(packedLight), 4));
    }

    private static boolean isSlimSkin(ImpostorEntity entity) {
        UUID mimicId = entity.getMimicProfileUuid();
        Minecraft mc = Minecraft.getInstance();
        if (mimicId == null) {
            return mc.player != null && "slim".equals(mc.player.getSkin().model().id());
        }
        if (mc.player != null && mimicId.equals(mc.player.getUUID())) {
            boolean slim = "slim".equals(mc.player.getSkin().model().id());
            SAFE_SLIM_CACHE.put(mimicId, slim);
            return slim;
        }
        ClientPacketListener conn = mc.getConnection();
        if (conn != null) {
            PlayerInfo info = conn.getPlayerInfo(mimicId);
            if (info != null) {
                boolean slim = "slim".equals(info.getSkin().model().id());
                SAFE_SLIM_CACHE.put(mimicId, slim);
                return slim;
            }
        }
        return SAFE_SLIM_CACHE.computeIfAbsent(mimicId, id -> "slim".equals(DefaultPlayerSkin.get(id).model().id()));
    }

    @Override
    public ResourceLocation getTextureLocation(ImpostorEntity entity) {
        UUID mimicId = entity.getMimicProfileUuid();
        Minecraft mc = Minecraft.getInstance();
        if (mimicId == null) {
            return mc.player != null ? mc.player.getSkin().texture() : DefaultPlayerSkin.getDefaultTexture();
        }
        if (mc.player != null && mimicId.equals(mc.player.getUUID())) {
            ResourceLocation selfSkin = mc.player.getSkin().texture();
            SAFE_SKIN_CACHE.put(mimicId, selfSkin);
            return selfSkin;
        }
        ClientPacketListener conn = mc.getConnection();
        if (conn != null) {
            PlayerInfo info = conn.getPlayerInfo(mimicId);
            if (info != null) {
                ResourceLocation onlineSkin = info.getSkin().texture();
                SAFE_SKIN_CACHE.put(mimicId, onlineSkin);
                return onlineSkin;
            }
        }
        return SAFE_SKIN_CACHE.computeIfAbsent(mimicId, id -> DefaultPlayerSkin.get(id).texture());
    }

    @Override
    public void render(ImpostorEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        float melt = entity.isMelting()
                ? Mth.clamp((entity.getMeltTicks() - 1.0f + partialTick) / 20.0f, 0.0f, 1.0f)
                : 0.0f;
        boolean meltApplied = melt > 0.001f;
        if (meltApplied) {
            poseStack.pushPose();
            float spread = 1.0f + melt * 0.65f;
            float flatten = Math.max(0.06f, 1.0f - melt * 0.92f);
            poseStack.scale(spread, flatten, spread);
        }
        try {
            if (!entity.isPlayerDisguise() && !IN_PROXY_RENDER.get()) {
                if (entity.isVillagerDisguise()) {
                    renderArticulatedVillagerDisguise(entity, partialTick, poseStack, buffer, packedLight);
                    return;
                }
                String kind = entity.getDisguiseKind();
                if (kind.contains("sheep") || kind.contains("cow")) {
                    renderArticulatedQuadrupedDisguise(entity, kind.contains("sheep"), partialTick, poseStack, buffer, packedLight);
                    return;
                }
                if (tryRenderMobDisguiseProxy(entity, entityYaw, partialTick, poseStack, buffer, packedLight)) {
                    if (this.shouldShowName(entity)) {
                        this.renderNameTag(entity, entity.getDisplayName(), poseStack, buffer, packedLight, partialTick);
                    }
                    return;
                }
            }

            PlayerModel<ImpostorEntity> chosen = isSlimSkin(entity) ? this.alexModel : this.steveModel;
            this.model = chosen;
            chosen.crouching = entity.isCrouchMimicking();

            boolean lockBody = entity.getGazeFreezeTicks() > 0 || entity.isExposed()
                    || Math.abs(entity.getNeckTiltDeg()) > 10.0f;
            float savedBodyYaw = entity.yBodyRot;
            float savedBodyYawO = entity.yBodyRotO;
            poseStack.pushPose();
            try {
                if (lockBody) {
                    entity.yBodyRot = entity.getLockedBodyYaw();
                    entity.yBodyRotO = entity.getLockedBodyYaw();
                }
                if (entity.getGazeFreezeTicks() > 0 && !entity.isExposed()) {
                    float jitter = ((entity.tickCount % 2) == 0 ? 0.01f : -0.01f);
                    poseStack.translate(jitter, 0.0f, 0.0f);
                }
                super.render(entity, entityYaw, partialTick, poseStack, buffer,
                        entity.isExposed() ? dimLight(packedLight) : packedLight);
            } finally {
                entity.yBodyRot = savedBodyYaw;
                entity.yBodyRotO = savedBodyYawO;
                poseStack.popPose();
            }
        } finally {
            if (meltApplied) {
                poseStack.popPose();
            }
        }
    }

    // The articulated models bypass MobRenderer.render, including its death roll.
    private void rotateDisguise(ImpostorEntity entity, PoseStack pose, float age, float yaw, float partialTick, float tilt) {
        if (entity.deathTime > 0) {
            super.setupRotations(entity, pose, age, yaw, partialTick,entity.getScale());
            return;
        }
        pose.mulPose(Axis.YP.rotationDegrees(180.0f - yaw));
        if (entity.isExposed()) pose.mulPose(Axis.ZP.rotationDegrees(tilt));
    }

    private void renderArticulatedVillagerDisguise(ImpostorEntity entity, float partialTick,
                                                   PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        boolean lockedTorso = entity.getGazeFreezeTicks() > 0 || entity.isExposed()
                || (entity.getMutationMask() & (ImpostorEntity.MUT_ELONGATED_NECK | ImpostorEntity.MUT_RIBCAGE_SPLIT)) != 0
                || Math.abs(entity.getNeckTiltDeg()) > 10.0f;

        float bodyYaw = lockedTorso ? entity.getLockedBodyYaw() : Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        float headYaw = Mth.rotLerp(partialTick, entity.yHeadRotO, entity.yHeadRot);
        float netHeadYaw = Mth.wrapDegrees(headYaw - bodyYaw);
        float headPitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        float ageInTicks = entity.tickCount + partialTick;
        float limbSwingAmount = Math.min(1.0f, entity.walkAnimation.speed(partialTick));
        float limbSwing = entity.walkAnimation.position(partialTick);
        int light = entity.isExposed() ? dimLight(packedLight) : packedLight;
        int overlay = getOverlayCoords(entity, 0.0f);

        poseStack.pushPose();
        try {
            rotateDisguise(entity, poseStack, ageInTicks, bodyYaw, partialTick, 3.5f);
            poseStack.scale(-1.0f, -1.0f, 1.0f);
            poseStack.scale(0.9375f, 0.9375f, 0.9375f);
            poseStack.translate(0.0f, -1.501f, 0.0f);

            this.villagerModel.prepareMobModel(entity, limbSwing, limbSwingAmount, partialTick);
            this.villagerModel.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);

            boolean trader = entity.getDisguiseKind().contains("wandering_trader");
            ResourceLocation baseTex = trader ? WANDERING_TRADER_TEX : VILLAGER_BASE_TEX;
            VertexConsumer baseVc = buffer.getBuffer(RenderType.entityCutoutNoCull(baseTex));
            float cr = entity.isExposed() ? 0.88f : 1.0f;
            float cg = entity.isExposed() ? 0.80f : 1.0f;
            float cb = entity.isExposed() ? 0.80f : 1.0f;
            this.villagerModel.renderToBuffer(poseStack, baseVc, light, overlay, net.minecraft.util.FastColor.ARGB32.colorFromFloat(1f, cr, cg, cb));

            if (!trader) {
                VertexConsumer robeVc = buffer.getBuffer(RenderType.entityCutoutNoCull(VILLAGER_PLAINS_TEX));
                this.villagerModel.renderToBuffer(poseStack, robeVc, light, overlay, net.minecraft.util.FastColor.ARGB32.colorFromFloat(1f, cr, cg, cb));
                int profIdx = entity.getVillagerVariant();
                if (profIdx > 0 && profIdx < VILLAGER_PROFESSION_TEXS.length && VILLAGER_PROFESSION_TEXS[profIdx] != null) {
                    VertexConsumer profVc = buffer.getBuffer(RenderType.entityCutoutNoCull(VILLAGER_PROFESSION_TEXS[profIdx]));
                    this.villagerModel.renderToBuffer(poseStack, profVc, light, overlay, net.minecraft.util.FastColor.ARGB32.colorFromFloat(1f, cr, cg, cb));
                }
            }

            ResourceLocation torsoTex = trader ? baseTex
                    : ((entity.getVillagerVariant() > 0 && entity.getVillagerVariant() < VILLAGER_PROFESSION_TEXS.length
                    && VILLAGER_PROFESSION_TEXS[entity.getVillagerVariant()] != null)
                    ? VILLAGER_PROFESSION_TEXS[entity.getVillagerVariant()] : VILLAGER_PLAINS_TEX);
            ImpostorOrganMorphLayer.renderVillager3dMutations(
                    entity, this.villagerModel.vHead, this.villagerModel.vBody,
                    baseTex, torsoTex, trader,
                    limbSwing, limbSwingAmount, partialTick, ageInTicks, poseStack, buffer, light);
        } finally {
            poseStack.popPose();
        }
        if (this.shouldShowName(entity)) {
            this.renderNameTag(entity, entity.getDisplayName(), poseStack, buffer, packedLight, partialTick);
        }
    }

    private void renderArticulatedQuadrupedDisguise(ImpostorEntity entity, boolean isSheep, float partialTick,
                                                     PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        int mask = entity.getMutationMask();
        boolean lockedTorso = entity.getGazeFreezeTicks() > 0 || entity.isExposed()
                || (mask & ImpostorEntity.MUT_RIBCAGE_SPLIT) != 0;

        float bodyYaw = lockedTorso ? entity.getLockedBodyYaw() : Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        float headYaw = Mth.rotLerp(partialTick, entity.yHeadRotO, entity.yHeadRot);
        float netHeadYaw = Mth.wrapDegrees(headYaw - bodyYaw);
        float headPitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
        float ageInTicks = entity.tickCount + partialTick;
        float limbSwingAmount = Math.min(1.0f, entity.walkAnimation.speed(partialTick));
        float limbSwing = entity.walkAnimation.position(partialTick);
        int light = entity.isExposed() ? dimLight(packedLight) : packedLight;
        int overlay = getOverlayCoords(entity, 0.0f);

        poseStack.pushPose();
        try {
            rotateDisguise(entity, poseStack, ageInTicks, bodyYaw, partialTick, 2.5f);
            poseStack.scale(-1.0f, -1.0f, 1.0f);
            poseStack.translate(0.0f, -1.501f, 0.0f);

            ImpostorQuadrupedModel baseModel = isSheep ? this.sheepModel : this.cowModel;
            baseModel.prepareMobModel(entity, limbSwing, limbSwingAmount, partialTick);
            baseModel.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);

            ResourceLocation baseTex = isSheep ? SHEEP_TEX : COW_TEX;
            VertexConsumer baseVc = buffer.getBuffer(RenderType.entityCutoutNoCull(baseTex));
            float cr = entity.isExposed() ? 0.88f : 1.0f;
            float cg = entity.isExposed() ? 0.80f : 1.0f;
            float cb = entity.isExposed() ? 0.80f : 1.0f;
            baseModel.renderToBuffer(poseStack, baseVc, light, overlay, net.minecraft.util.FastColor.ARGB32.colorFromFloat(1f, cr, cg, cb));

            if (isSheep) {
                this.sheepFurModel.prepareMobModel(entity, limbSwing, limbSwingAmount, partialTick);
                this.sheepFurModel.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
                VertexConsumer furVc = buffer.getBuffer(RenderType.entityCutoutNoCull(SHEEP_FUR_TEX));
                this.sheepFurModel.renderToBuffer(poseStack, furVc, light, overlay, net.minecraft.util.FastColor.ARGB32.colorFromFloat(1f, cr, cg, cb));
            }

            ImpostorOrganMorphLayer.renderQuadruped3dMutations(
                    entity, baseModel.getHeadPart(), baseModel.getBodyPart(),
                    baseTex, isSheep ? SHEEP_FUR_TEX : null, isSheep,
                    ageInTicks, poseStack, buffer, light);
        } finally {
            poseStack.popPose();
        }
        if (this.shouldShowName(entity)) {
            this.renderNameTag(entity, entity.getDisplayName(), poseStack, buffer, packedLight, partialTick);
        }
    }

    private boolean tryRenderMobDisguiseProxy(ImpostorEntity entity, float entityYaw, float partialTick,
                                              PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return false;
        }
        if (lastProxyLevel != mc.level) {
            MOB_PROXY_CACHE.clear();
            lastProxyLevel = mc.level;
        }
        String kind = entity.getDisguiseKind();
        LivingEntity proxy = MOB_PROXY_CACHE.get(kind);
        if (proxy == null || proxy.level() != mc.level) {
            if (MOB_PROXY_CACHE.size() >= 32) {
                MOB_PROXY_CACHE.clear();
            }
            ResourceLocation rl = ResourceLocation.tryParse(kind);
            EntityType<?> et = rl != null ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(rl).orElse(null) : EntityType.VILLAGER;
            if (et == null) {
                et = EntityType.VILLAGER;
            }
            Entity created = et.create(mc.level);
            if (!(created instanceof LivingEntity le)) {
                return false;
            }
            MOB_PROXY_CACHE.put(kind, le);
            proxy = le;
        }

        boolean newTick = proxy.tickCount != entity.tickCount;
        proxy.tickCount = entity.tickCount;
        proxy.hurtTime = entity.hurtTime;
        proxy.hurtDuration = entity.hurtDuration;
        proxy.deathTime = entity.deathTime;
        proxy.walkAnimation.setSpeed(entity.walkAnimation.speed());
        if (newTick) {
            proxy.walkAnimation.update(entity.walkAnimation.speed(), 1.0f);
        }
        int mask = entity.getMutationMask();
        float mutProg = entity.getMutationProgress();
        boolean lockedTorso = entity.getGazeFreezeTicks() > 0 || entity.isExposed()
                || Math.abs(entity.getNeckTiltDeg()) > 10.0f;
        proxy.yBodyRot = lockedTorso ? entity.getLockedBodyYaw() : entity.yBodyRot;
        proxy.yBodyRotO = lockedTorso ? entity.getLockedBodyYaw() : entity.yBodyRotO;
        proxy.yHeadRot = entity.yHeadRot;
        proxy.yHeadRotO = entity.yHeadRotO;
        proxy.setXRot(entity.getXRot());
        proxy.xRotO = entity.xRotO;
        proxy.setShiftKeyDown(entity.isShiftKeyDown());

        IN_PROXY_RENDER.set(true);
        poseStack.pushPose();
        try {
            if (entity.isQuadrupedAnimalDisguise() && (mask & ImpostorEntity.MUT_ANIMAL_BIPEDAL) != 0 && mutProg > 0.02f) {
                float bodyYaw = Mth.lerp(partialTick, proxy.yBodyRotO, proxy.yBodyRot);
                poseStack.translate(0.0, 0.24 * mutProg, 0.0);
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - bodyYaw));
                poseStack.mulPose(Axis.XP.rotationDegrees(-48.0f * mutProg));
                poseStack.mulPose(Axis.YP.rotationDegrees(-(180.0f - bodyYaw)));
            }
            EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
            dispatcher.setRenderShadow(false);
            int light = entity.isExposed() ? dimLight(packedLight) : packedLight;
            dispatcher.render(proxy, 0.0, 0.0, 0.0, entityYaw, partialTick, poseStack, buffer, light);
            return true;
        } finally {
            mc.getEntityRenderDispatcher().setRenderShadow(mc.options.entityShadows().get());
            poseStack.popPose();
            IN_PROXY_RENDER.set(false);
        }
    }

    @Override
    protected boolean shouldShowName(ImpostorEntity entity) {
        if (entity.isMelting()) {
            return false;
        }
        if (!entity.isExposed() && !entity.isPlayerDisguise()) {
            return false;
        }
        if (entity.isPlayerDisguise() && !entity.isExposed() && entity.isCrouchMimicking()) {
            return false;
        }
        return super.shouldShowName(entity);
    }

    @Override
    protected void scale(ImpostorEntity entity, PoseStack poseStack, float partialTick) {
        boolean onlyDarkEyes = !entity.isExposed() && (entity.getMutationMask() & ~ImpostorEntity.MUT_DARK_EYES) == 0;
        if (onlyDarkEyes || (!entity.isExposed() && entity.getMutationProgress() <= 0.05f)) {
            poseStack.scale(0.9375f, 0.9375f, 0.9375f);
            return;
        }
        float p = entity.isExposed() ? 1.0f : entity.getMutationProgress();
        float sxz = Mth.lerp(p, 0.9375f, 0.95f);
        float sy = Mth.lerp(p, 0.9375f, 1.02f);
        poseStack.scale(sxz, sy, sxz);
        if (entity.isExposed()) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(3.5f));
        }
    }

    /**
     * Sudden Jacob's-Ladder head spasm: silent during normal disguise, then snaps +-11 deg for 2 ticks every ~34 ticks.
     */
    private static float computeHorrorTwitchDeg(ImpostorEntity entity, float ageInTicks) {
        float p = entity.getMutationProgress();
        boolean onlyDarkEyes = !entity.isExposed() && (entity.getMutationMask() & ~ImpostorEntity.MUT_DARK_EYES) == 0;
        if (onlyDarkEyes || (!entity.isExposed() && p <= 0.15f)) {
            return 0.0f;
        }
        int phase = (int) Math.floor(ageInTicks + entity.getId() * 7) % 34;
        if (phase < 0) {
            phase += 34;
        }
        if (phase == 0) {
            return 11.0f * (entity.isExposed() ? 1.0f : p);
        }
        if (phase == 1) {
            return -10.5f * (entity.isExposed() ? 1.0f : p);
        }
        return 0.0f;
    }

    /**
     * Articulated Quadruped model for Sheep/Cow disguises: hides intact head when splitting open,
     * and articulates bones into a hunched stalker bipedal stance with hooves planted on the ground.
     */
    private static final class ImpostorQuadrupedModel extends QuadrupedModel<ImpostorEntity> {
        private final boolean isSheep;
        private final float initHeadX, initHeadY, initHeadZ;
        private final float initBodyX, initBodyY, initBodyZ;
        private final float initRHindX, initRHindY, initRHindZ;
        private final float initLHindX, initLHindY, initLHindZ;
        private final float initRFrontX, initRFrontY, initRFrontZ;
        private final float initLFrontX, initLFrontY, initLFrontZ;

        public ImpostorQuadrupedModel(ModelPart root, boolean isSheep) {
            super(root, false, 8.0f, 4.0f, 2.0f, 2.0f, 24);
            this.isSheep = isSheep;
            this.initHeadX = this.head.x;
            this.initHeadY = this.head.y;
            this.initHeadZ = this.head.z;
            this.initBodyX = this.body.x;
            this.initBodyY = this.body.y;
            this.initBodyZ = this.body.z;
            this.initRHindX = this.rightHindLeg.x;
            this.initRHindY = this.rightHindLeg.y;
            this.initRHindZ = this.rightHindLeg.z;
            this.initLHindX = this.leftHindLeg.x;
            this.initLHindY = this.leftHindLeg.y;
            this.initLHindZ = this.leftHindLeg.z;
            this.initRFrontX = this.rightFrontLeg.x;
            this.initRFrontY = this.rightFrontLeg.y;
            this.initRFrontZ = this.rightFrontLeg.z;
            this.initLFrontX = this.leftFrontLeg.x;
            this.initLFrontY = this.leftFrontLeg.y;
            this.initLFrontZ = this.leftFrontLeg.z;
        }

        public ModelPart getHeadPart() {
            return this.head;
        }

        public ModelPart getBodyPart() {
            return this.body;
        }

        private static void resetPart(ModelPart part, float x, float y, float z) {
            part.x = x;
            part.y = y;
            part.z = z;
            part.xRot = 0.0f;
            part.yRot = 0.0f;
            part.zRot = 0.0f;
            part.xScale = 1.0f;
            part.yScale = 1.0f;
            part.zScale = 1.0f;
        }

        @Override
        public void setupAnim(ImpostorEntity entity, float limbSwing, float limbSwingAmount,
                              float ageInTicks, float netHeadYaw, float headPitch) {
            this.head.visible = true;
            resetPart(this.head, this.initHeadX, this.initHeadY, this.initHeadZ);
            resetPart(this.body, this.initBodyX, this.initBodyY, this.initBodyZ);
            resetPart(this.rightHindLeg, this.initRHindX, this.initRHindY, this.initRHindZ);
            resetPart(this.leftHindLeg, this.initLHindX, this.initLHindY, this.initLHindZ);
            resetPart(this.rightFrontLeg, this.initRFrontX, this.initRFrontY, this.initRFrontZ);
            resetPart(this.leftFrontLeg, this.initLFrontX, this.initLFrontY, this.initLFrontZ);

            super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);

            int mask = entity.getMutationMask();
            float p = entity.getMutationProgress();
            float tiltDeg = entity.getNeckTiltDeg();
            boolean bipedal = (mask & ImpostorEntity.MUT_ANIMAL_BIPEDAL) != 0 && p > 0.02f;
            if (Math.abs(tiltDeg) > 1.0f && !bipedal) {
                this.head.zRot += tiltDeg * Mth.DEG_TO_RAD * Math.max(0.35f, p);
            }
            if (p > 0.02f) {
                boolean headSplit = (mask & (ImpostorEntity.MUT_PETAL_MAW | ImpostorEntity.MUT_JAW_UNHINGE)) != 0
                        || entity.isExposed();
                this.head.visible = !headSplit;
                if ((mask & ImpostorEntity.MUT_ANIMAL_BIPEDAL) != 0) {
                    float hindSwing = Mth.cos(limbSwing * 0.6662f) * 0.65f * limbSwingAmount;
                    this.rightHindLeg.y = Mth.lerp(p, this.initRHindY, 10.0f);
                    this.rightHindLeg.z = Mth.lerp(p, this.initRHindZ, 0.5f);
                    this.rightHindLeg.yScale = 1.0f + 0.18f * p;
                    this.rightHindLeg.xRot = Mth.lerp(p, this.rightHindLeg.xRot, hindSwing);

                    this.leftHindLeg.y = Mth.lerp(p, this.initLHindY, 10.0f);
                    this.leftHindLeg.z = Mth.lerp(p, this.initLHindZ, 0.5f);
                    this.leftHindLeg.yScale = 1.0f + 0.18f * p;
                    this.leftHindLeg.xRot = Mth.lerp(p, this.leftHindLeg.xRot, -hindSwing);

                    this.body.xRot = Mth.lerp(p, Mth.HALF_PI, 0.16f);
                    this.body.y = Mth.lerp(p, this.initBodyY, 4.0f);
                    this.body.z = Mth.lerp(p, this.initBodyZ, 4.5f);

                    float frontX = this.isSheep ? 4.2f : 5.4f;
                    float frontSway = Mth.sin(ageInTicks * 0.07f) * 0.05f;
                    this.rightFrontLeg.y = Mth.lerp(p, this.initRFrontY, -3.5f);
                    this.rightFrontLeg.z = Mth.lerp(p, this.initRFrontZ, -1.0f);
                    this.rightFrontLeg.x = Mth.lerp(p, this.initRFrontX, -frontX);
                    this.rightFrontLeg.yScale = 1.0f + 0.30f * p;
                    this.rightFrontLeg.xRot = Mth.lerp(p, this.rightFrontLeg.xRot, 0.14f + frontSway);
                    this.rightFrontLeg.zRot = 0.12f * p;

                    this.leftFrontLeg.y = Mth.lerp(p, this.initLFrontY, -3.5f);
                    this.leftFrontLeg.z = Mth.lerp(p, this.initLFrontZ, -1.0f);
                    this.leftFrontLeg.x = Mth.lerp(p, this.initLFrontX, frontX);
                    this.leftFrontLeg.yScale = 1.0f + 0.30f * p;
                    this.leftFrontLeg.xRot = Mth.lerp(p, this.leftFrontLeg.xRot, 0.14f - frontSway);
                    this.leftFrontLeg.zRot = -0.12f * p;

                    this.head.y = Mth.lerp(p, this.initHeadY, -6.8f);
                    this.head.z = Mth.lerp(p, this.initHeadZ, -1.6f);
                    this.head.xRot = headPitch * Mth.DEG_TO_RAD;
                    this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
                    float neckTilt = Math.abs(entity.getNeckTiltDeg()) > 0.5f ? entity.getNeckTiltDeg() : 16.0f;
                    this.head.zRot += neckTilt * Mth.DEG_TO_RAD * p;
                }
            }
            float twitchRad = computeHorrorTwitchDeg(entity, ageInTicks) * Mth.DEG_TO_RAD;
            if (twitchRad != 0.0f) {
                this.head.zRot += twitchRad;
                this.head.yRot += twitchRad * 0.45f;
            }
        }
    }

    /**
     * Articulated Villager model for MEME-007: hides intact head/body/arms when splitting open
     * so 3D cracked skull, split ribcage, and 2-segment hyper-arms replace them cleanly.
     */
    private static final class ImpostorVillagerModel extends VillagerModel<ImpostorEntity> {
        final ModelPart vHead;
        final ModelPart vBody;
        final ModelPart vArms;
        final ModelPart vNose;

        public ImpostorVillagerModel(ModelPart root) {
            super(root);
            this.vHead = root.getChild("head");
            this.vBody = root.getChild("body");
            this.vArms = root.getChild("arms");
            this.vNose = this.vHead.getChild("nose");
        }

        @Override
        public void setupAnim(ImpostorEntity entity, float limbSwing, float limbSwingAmount,
                              float ageInTicks, float netHeadYaw, float headPitch) {
            this.vHead.visible = true;
            this.vBody.visible = true;
            this.vArms.visible = true;
            this.vNose.visible = true;
            this.vHead.y = 0.0f;
            this.vHead.yScale = 1.0f;
            this.vHead.zRot = 0.0f;

            super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);

            int mask = entity.getMutationMask();
            float p = entity.getMutationProgress();
            float tiltDeg = entity.getNeckTiltDeg();
            if (Math.abs(tiltDeg) > 1.0f) {
                this.vHead.zRot += (tiltDeg * Mth.DEG_TO_RAD) * Math.max(0.25f, p);
            }
            if (p > 0.02f) {
                boolean headSplit = (mask & (ImpostorEntity.MUT_JAW_UNHINGE | ImpostorEntity.MUT_PETAL_MAW)) != 0
                        || entity.isExposed();
                boolean torsoSplit = (mask & ImpostorEntity.MUT_RIBCAGE_SPLIT) != 0;
                boolean hyperArms = (mask & ImpostorEntity.MUT_HYPER_ARMS) != 0;

                if ((mask & ImpostorEntity.MUT_ELONGATED_NECK) != 0) {
                    this.vHead.y = -9.5f * p;
                    this.vHead.zRot += (entity.isExposed() ? 0.55f : 0.32f) * p;
                }
                this.vHead.visible = !headSplit;
                this.vBody.visible = !torsoSplit;
                this.vArms.visible = !hyperArms;
            }
            float twitchRad = computeHorrorTwitchDeg(entity, ageInTicks) * Mth.DEG_TO_RAD;
            if (twitchRad != 0.0f) {
                this.vHead.zRot += twitchRad;
                this.vHead.yRot += twitchRad * 0.45f;
            }
        }
    }

    /**
     * Custom PlayerModel subclass that hides intact head, torso, and arms when replaced
     * by 3D UV-sliced cracked skulls, split chests, and articulated 2-segment hyper-arms.
     */
    private static final class ImpostorPlayerModel extends PlayerModel<ImpostorEntity> {
        public ImpostorPlayerModel(ModelPart root, boolean slim) {
            super(root, slim);
        }

        @Override
        public void setupAnim(ImpostorEntity entity, float limbSwing, float limbSwingAmount,
                              float ageInTicks, float netHeadYaw, float headPitch) {
            this.head.visible = true;
            this.hat.visible = true;
            this.body.visible = true;
            this.jacket.visible = true;
            this.leftArm.visible = true;
            this.rightArm.visible = true;
            this.leftSleeve.visible = true;
            this.rightSleeve.visible = true;
            this.head.zRot = 0.0f;
            this.hat.zRot = 0.0f;

            super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);

            int mask = entity.getMutationMask();
            float p = entity.getMutationProgress();
            float tiltDeg = entity.getNeckTiltDeg();
            if (Math.abs(tiltDeg) > 1.0f) {
                this.head.zRot += (tiltDeg * Mth.DEG_TO_RAD) * Math.max(0.25f, p);
                this.hat.zRot = this.head.zRot;
            }
            if (p > 0.02f) {
                boolean headSplit = (mask & (ImpostorEntity.MUT_JAW_UNHINGE | ImpostorEntity.MUT_PETAL_MAW)) != 0
                        || entity.isExposed();
                boolean torsoSplit = (mask & ImpostorEntity.MUT_RIBCAGE_SPLIT) != 0;
                boolean hyperArms = (mask & ImpostorEntity.MUT_HYPER_ARMS) != 0;

                if ((mask & ImpostorEntity.MUT_ELONGATED_NECK) != 0) {
                    this.head.y -= 10.0f * p;
                    this.hat.y = this.head.y;
                    this.head.zRot += (entity.isExposed() ? 0.55f : 0.32f) * p;
                    this.hat.zRot = this.head.zRot;
                }
                this.head.visible = !headSplit;
                this.hat.visible = !headSplit;
                this.body.visible = !torsoSplit;
                this.jacket.visible = !torsoSplit;
                this.leftArm.visible = !hyperArms;
                this.rightArm.visible = !hyperArms;
                this.leftSleeve.visible = !hyperArms;
                this.rightSleeve.visible = !hyperArms;
            }
            float twitchRad = computeHorrorTwitchDeg(entity, ageInTicks) * Mth.DEG_TO_RAD;
            if (twitchRad != 0.0f) {
                this.head.zRot += twitchRad;
                this.head.yRot += twitchRad * 0.45f;
                this.hat.zRot = this.head.zRot;
                this.hat.yRot = this.head.yRot;
            }
        }
    }

    private static final class MorphAwareArmorLayer
            extends HumanoidArmorLayer<ImpostorEntity, PlayerModel<ImpostorEntity>, HumanoidModel<ImpostorEntity>> {

        MorphAwareArmorLayer(RenderLayerParent<ImpostorEntity, PlayerModel<ImpostorEntity>> parent,
                             HumanoidModel<ImpostorEntity> inner,
                             HumanoidModel<ImpostorEntity> outer,
                             ModelManager modelManager) {
            super(parent, inner, outer, modelManager);
        }

        @Override
        protected void setPartVisibility(HumanoidModel<ImpostorEntity> armorModel, EquipmentSlot slot) {
            super.setPartVisibility(armorModel, slot);
            PlayerModel<ImpostorEntity> parent = this.getParentModel();
            if (slot == EquipmentSlot.HEAD && !parent.head.visible) {
                armorModel.head.visible = false;
                armorModel.hat.visible = false;
            } else if (slot == EquipmentSlot.CHEST) {
                if (!parent.body.visible) {
                    armorModel.body.visible = false;
                }
                if (!parent.leftArm.visible) {
                    armorModel.leftArm.visible = false;
                }
                if (!parent.rightArm.visible) {
                    armorModel.rightArm.visible = false;
                }
            }
        }
    }
}

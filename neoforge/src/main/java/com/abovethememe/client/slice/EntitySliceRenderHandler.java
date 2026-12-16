package com.abovethememe.client.slice;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.madubiao.IMadubiaoCapability;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.BlockPhysicsTraitHandler;
import com.abovethememe.core.conceptknife.EntityConceptRulesHandler;
import com.abovethememe.core.conceptknife.FluidBody;
import com.abovethememe.core.conceptknife.LivingLiquefactionHandler;
import com.abovethememe.core.conceptknife.ModEntityDeepInspector;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public class EntitySliceRenderHandler {
    private record PushedPose(PoseStack stack, int entityId) {
    }

    private record LiquidTrailDrop(double x, double y, double z, long bornMs, float radius, float seed) {
    }

    private static final long MELT_DURATION_MS = 550L;
    private static final long WATER_TRAIL_LIFETIME_MS = 1400L;
    private static final long LAVA_TRAIL_LIFETIME_MS = 2400L;
    private static final int MAX_TRAIL_DROPS_PER_ENTITY = 8;

    private static final ThreadLocal<Boolean> IS_CLIP_PASS = ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Integer> DISGUISE_LIQUID_FORM = ThreadLocal.withInitial(() -> LivingLiquefactionHandler.LIQUID_NONE);
    private static final ThreadLocal<Deque<PushedPose>> PUSHED_PRE_TRANSFORM = ThreadLocal.withInitial(ArrayDeque::new);
    private static final Map<String, LivingEntity> DISGUISE_PROXIES = new HashMap<>();
    private static final Map<String, Long> FAILED_DISGUISE_KEYS = new HashMap<>();
    private static final Set<String> LOGGED_DISGUISE_ERRORS = new HashSet<>();
    private static final ConcurrentHashMap<Class<?>, List<Field>> ANIM_STATE_FIELDS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, List<Field>> CITADEL_CHAIN_FIELDS = new ConcurrentHashMap<>();
    private static final Map<Integer, Float> LAST_MINE_PROGRESS = new HashMap<>();
    private static final Map<Integer, Long> MINE_HIT_MS = new HashMap<>();
    private static final Map<Integer, Long> MELT_START_MS = new HashMap<>();
    private static final Map<Integer, Deque<LiquidTrailDrop>> LIQUID_TRAILS = new HashMap<>();
    private static Level cachedLevel;

    private record ResolvedRenderState(
            String disguiseId,
            net.minecraft.nbt.CompoundTag disguiseNbt,
            String explicitCacheKey,
            String failureKey,
            boolean hasDisguise,
            boolean splitHalf,
            boolean severedTexture,
            int liquidForm,
            @Nullable FluidAppearance fluid,
            boolean activelyLiquid,
            boolean obsidianCrust,
            float customScale,
            boolean hasCustomScale,
            float mineProg
    ) {
    }

    private static void resetLevelCacheIfNeeded(Entity entity) {
        if (entity.level() != cachedLevel) {
            DISGUISE_PROXIES.clear();
            FAILED_DISGUISE_KEYS.clear();
            LAST_MINE_PROGRESS.clear();
            MINE_HIT_MS.clear();
            MELT_START_MS.clear();
            LIQUID_TRAILS.clear();
            cachedLevel = entity.level();
        }
    }

    private static boolean isInternalWitherStormNonBody(Entity entity) {
        ResourceLocation selfRl = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (selfRl == null || !"witherstormmod".equals(selfRl.getNamespace())) {
            return false;
        }
        String p = selfRl.getPath();
        return "block_cluster".equals(p) || p.startsWith("wither_storm_");
    }

    private static ResolvedRenderState resolveRenderState(LivingEntity entity, ISeveredCapability cap, boolean trackMineProgress) {
        float mineProg = cap.getEntityMineProgress();
        if (trackMineProgress) {
            if (mineProg > 0.01f) {
                if (LAST_MINE_PROGRESS.size() >= 256 && !LAST_MINE_PROGRESS.containsKey(entity.getId())) {
                    LAST_MINE_PROGRESS.clear();
                    MINE_HIT_MS.clear();
                }
                float prevProg = LAST_MINE_PROGRESS.getOrDefault(entity.getId(), 0.0f);
                if (mineProg > prevProg + 0.005f) {
                    MINE_HIT_MS.put(entity.getId(), System.currentTimeMillis());
                }
                LAST_MINE_PROGRESS.put(entity.getId(), mineProg);
            } else {
                LAST_MINE_PROGRESS.remove(entity.getId());
                MINE_HIT_MS.remove(entity.getId());
            }
        }

        String disguiseId = cap.hasBorrowedTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE)
                ? cap.getBorrowedDisguiseEntityId() : "";
        net.minecraft.nbt.CompoundTag disguiseNbt = cap.getBorrowedDisguiseNbt();
        if (disguiseId.isEmpty()) {
            net.minecraft.nbt.CompoundTag itemDisguise = com.abovethememe.core.conceptknife.ConceptItemGrafting.getGraftedDisguiseInfo(entity);
            if (itemDisguise != null) {
                disguiseId = itemDisguise.getString(com.abovethememe.item.JsonTraitPaperItem.TAG_ENTITY_TYPE);
                disguiseNbt = itemDisguise.getCompound(com.abovethememe.item.JsonTraitPaperItem.TAG_APPEARANCE_NBT);
            }
        }
        String explicitCacheKey = null;
        if (disguiseId.isEmpty()) {
            IMadubiaoCapability mCap = MadubiaoCapabilityProvider.get(entity).orElse(null);
            if (mCap != null && mCap.isFullyTransformed()
                    && !entity.getPersistentData().getBoolean(com.abovethememe.core.anomaly.Loan.VEIL)) {
                disguiseId = "minecraft:horse";
                explicitCacheKey = "minecraft:horse#v" + mCap.getHorseVariant() + "#s" + (mCap.isSaddled() ? 1 : 0);
                if (!DISGUISE_PROXIES.containsKey(entity.getId() + "|" + explicitCacheKey)) {
                    net.minecraft.nbt.CompoundTag horseTag = new net.minecraft.nbt.CompoundTag();
                    horseTag.putInt("Variant", mCap.getHorseVariant());
                    horseTag.putBoolean("Tame", true);
                    if (mCap.isSaddled()) {
                        net.minecraft.nbt.CompoundTag saddleTag = new net.minecraft.nbt.CompoundTag();
                        saddleTag.putString("id", "minecraft:saddle");
                        saddleTag.putByte("Count", (byte) 1);
                        horseTag.put("SaddleItem", saddleTag);
                    }
                    disguiseNbt = horseTag;
                }
            }
        }
        String failureKey = disguiseId.isEmpty() ? ""
                : entity.getId() + "|" + (explicitCacheKey != null ? explicitCacheKey
                : (disguiseId + "#" + java.util.Objects.hashCode(disguiseNbt)));
        Long retryAfter = failureKey.isEmpty() ? null : FAILED_DISGUISE_KEYS.get(failureKey);
        boolean disguiseBackedOff = retryAfter != null && System.currentTimeMillis() < retryAfter;
        boolean hasDisguise = !disguiseId.isEmpty() && !disguiseBackedOff;
        boolean splitHalf = cap.getSliceHalfSign() != 0;
        boolean severedTexture = cap.hasSeveredTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE)
                || com.abovethememe.photo.Viewer.missingSkin(entity);
        boolean suppressLiquidVisual = entity.isPassenger() || LivingLiquefactionHandler.isEntitySleepingSafe(entity)
                || entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon;
        int liquidForm = suppressLiquidVisual ? LivingLiquefactionHandler.LIQUID_NONE : LivingLiquefactionHandler.getLiquidForm(cap);
        boolean activelyLiquid = liquidForm != LivingLiquefactionHandler.LIQUID_NONE && cap.getLiquidSolidifyTicks() <= 0;
        boolean obsidianCrust = liquidForm == LivingLiquefactionHandler.LIQUID_LAVA && cap.getLiquidSolidifyTicks() > 0;
        if (!activelyLiquid) {
            MELT_START_MS.remove(entity.getId());
            LIQUID_TRAILS.remove(entity.getId());
        }
        float rawScale = cap.getCustomScaleFactor();
        float customScale = Float.isFinite(rawScale) && rawScale > 0.0f ? Mth.clamp(rawScale, 0.20f, 5.0f) : 1.0f;
        boolean hasCustomScale = !activelyLiquid && Math.abs(customScale - 1.0f) > 0.01f;
        return new ResolvedRenderState(disguiseId, disguiseNbt, explicitCacheKey, failureKey, hasDisguise,
                splitHalf, severedTexture, liquidForm, activelyLiquid ? FluidAppearance.resolve(entity, liquidForm) : null,
                activelyLiquid, obsidianCrust, customScale, hasCustomScale, mineProg);
    }

    /**
     * Universal dispatcher hook for GeckoLib (GeoEntityRenderer), WitherStormRenderer, Citadel,
     * and any modded EntityRenderer that does not extend vanilla LivingEntityRenderer.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean tryInterceptNonLivingRenderer(EntityRenderer<?> rawBaseRenderer, Entity rawEntity,
                                                        float yaw, float partialTicks,
                                                        PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        if (IS_CLIP_PASS.get() || !(rawEntity instanceof LivingEntity entity) || isInternalWitherStormNonBody(entity)) {
            return false;
        }
        if (rawBaseRenderer instanceof LivingEntityRenderer<?, ?>) {
            return false;
        }
        EntityRenderer<? super LivingEntity> baseRenderer = (EntityRenderer<? super LivingEntity>) rawBaseRenderer;
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (cap == null) {
            return false;
        }
        resetLevelCacheIfNeeded(entity);
        ResolvedRenderState st = resolveRenderState(entity, cap, true);
        boolean hasGlass = BlockPhysicsTraitHandler.isEntityBodyInvisible(entity);
        boolean hasBeacon = cap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL) && cap.hasBorrowedBlockSpecial("beacon");
        if (!st.hasDisguise() && !st.splitHalf() && !st.severedTexture() && !st.activelyLiquid()
                && cap.getPigment() < 0 && !ReactionSurface.frozen(cap, st.liquidForm())
                && !st.hasCustomScale() && !st.obsidianCrust() && st.mineProg() <= 0.01f && !hasGlass && !hasBeacon) {
            return false;
        }
        LivingEntity disguiseProxy = st.hasDisguise()
                ? getOrCreateDisguiseProxy(entity, st.disguiseId(), st.disguiseNbt(), st.explicitCacheKey()) : null;
        if (disguiseProxy == null && !st.splitHalf() && !st.severedTexture() && !st.activelyLiquid()
                && cap.getPigment() < 0 && !ReactionSurface.frozen(cap, st.liquidForm())
                && !st.hasCustomScale() && !st.obsidianCrust() && st.mineProg() <= 0.01f && !hasGlass && !hasBeacon) {
            return false;
        }

        poseStack.pushPose();
        try {
            float meltProgress = st.activelyLiquid() ? getMeltProgress(entity) : 0.0f;
            boolean disguiseIsLivingRenderer = disguiseProxy != null
                    && Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(disguiseProxy) instanceof LivingEntityRenderer<?, ?>;
            boolean applyBodyLiquidSquash = st.activelyLiquid() && !st.hasCustomScale() && !disguiseIsLivingRenderer;
            poseStack.pushPose();
            try {
                if (st.hasCustomScale()) {
                    poseStack.scale(st.customScale(), st.customScale(), st.customScale());
                } else if (applyBodyLiquidSquash) {
                    applyLiquidSquashTransform(entity, st.liquidForm(), partialTicks, poseStack);
                }
                if (st.mineProg() > 0.01f) {
                    applyMineShakeTransform(entity, st.mineProg(), poseStack);
                }
                executeCustomEntityRenderPass(entity, cap, st, disguiseProxy, baseRenderer, yaw, partialTicks,
                        poseStack, bufferSource, packedLight, meltProgress, st.hasCustomScale());
            } finally {
                poseStack.popPose();
            }
            renderPostBodyOverlays(entity, cap, st, meltProgress, partialTicks, poseStack, bufferSource, packedLight);
        } finally {
            poseStack.popPose();
        }
        return true;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = false)
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void onRenderLivingPre(RenderLivingEvent.Pre event) {
        if (IS_CLIP_PASS.get() || event.isCanceled()) {
            return;
        }
        LivingEntity entity = event.getEntity();
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (cap == null) {
            return;
        }
        resetLevelCacheIfNeeded(entity);
        if (isInternalWitherStormNonBody(entity)) {
            return;
        }
        ResolvedRenderState st = resolveRenderState(entity, cap, true);

        if (!st.hasDisguise() && !st.splitHalf() && !st.severedTexture() && !st.activelyLiquid()
                && cap.getPigment() < 0 && !ReactionSurface.frozen(cap, st.liquidForm())) {
            if (st.mineProg() > 0.01f) {
                pushPreMineShake(entity, st.mineProg(), event.getPoseStack());
            }
            return;
        }

        LivingEntity disguiseProxy = st.hasDisguise()
                ? getOrCreateDisguiseProxy(entity, st.disguiseId(), st.disguiseNbt(), st.explicitCacheKey()) : null;
        if (disguiseProxy == null && !st.splitHalf() && !st.severedTexture() && !st.activelyLiquid()
                && cap.getPigment() < 0 && !ReactionSurface.frozen(cap, st.liquidForm())) {
            if (st.mineProg() > 0.01f) {
                pushPreMineShake(entity, st.mineProg(), event.getPoseStack());
            }
            return;
        }

        event.setCanceled(true);
        boolean pushedLocalTransform = false;
        if (st.mineProg() > 0.01f || (disguiseProxy != null && st.hasCustomScale())) {
            event.getPoseStack().pushPose();
            pushedLocalTransform = true;
            if (disguiseProxy != null && st.hasCustomScale()) {
                event.getPoseStack().scale(st.customScale(), st.customScale(), st.customScale());
            }
            if (st.mineProg() > 0.01f) {
                applyMineShakeTransform(entity, st.mineProg(), event.getPoseStack());
            }
        }
        float meltProgress = st.activelyLiquid() ? getMeltProgress(entity) : 0.0f;
        try {
            float pt = event.getPartialTick();
            float yaw = disguiseProxy != null
                    ? Mth.lerp(pt, disguiseProxy.yRotO, disguiseProxy.getYRot())
                    : Mth.lerp(pt, entity.yRotO, entity.getYRot());
            executeCustomEntityRenderPass(entity, cap, st, disguiseProxy, event.getRenderer(), yaw, pt,
                    event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), meltProgress,
                    disguiseProxy != null && st.hasCustomScale());
        } finally {
            if (pushedLocalTransform) {
                event.getPoseStack().popPose();
            }
        }
        renderPostBodyOverlays(entity, cap, st, meltProgress, event.getPartialTick(),
                event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void executeCustomEntityRenderPass(LivingEntity entity, ISeveredCapability cap, ResolvedRenderState st,
                                                      LivingEntity disguiseProxy, EntityRenderer originalRenderer,
                                                      float passedYaw, float pt, PoseStack poseStack,
                                                      MultiBufferSource origSource, int packedLight, float meltProgress,
                                                      boolean poseAlreadyScaled) {
        if (ReactionSurface.frozen(cap, st.liquidForm())) {
            poseStack = copyPoseStack(poseStack);
            float size = Math.max(.6f, Math.max(entity.getType().getHeight(), entity.getType().getWidth()));
            float scale = .68f / (size * st.customScale());
            poseStack.translate(0, .08, 0);
            poseStack.scale(scale, scale, scale);
        }
        MultiBufferSource targetSource = cap.getPigment() >= 0 && !st.activelyLiquid()
                ? ReactionSurface.stained(origSource, cap.getPigment()) : origSource;
        if (st.activelyLiquid()) {
            // Fully dissolve the model before its flattened quads can intersect the surface.
            float fade = meltProgress;
            if (st.fluid() != null) {
                float progress = Math.min(1.0f, meltProgress / 0.76f);
                fade = progress * progress * (3.0f - 2.0f * progress);
            }
            if (fade >= 0.98f) return;
            targetSource = new LiquidBodyMultiBufferSource(
                    targetSource, st.liquidForm(), entity.tickCount + pt, entity.getId(), 1.0f - fade, st.fluid());
        } else if (st.severedTexture() && disguiseProxy == null) {
            final RenderType missingRt = RenderType.entityTranslucent(MissingTextureAtlasSprite.getLocation());
            targetSource = rt -> com.abovethememe.client.shader.ShaderCompatBridge.isEntityVertexFormat(rt.format())
                    ? origSource.getBuffer(missingRt)
                    : origSource.getBuffer(rt);
        }

        LivingEntity renderEntity = disguiseProxy != null ? disguiseProxy : entity;
        if (disguiseProxy != null) {
            syncDisguiseState(entity, disguiseProxy);
        }
        EntityRenderer renderer = disguiseProxy != null
                ? Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(renderEntity)
                : originalRenderer;
        float renderYaw = disguiseProxy != null
                ? Mth.lerp(pt, renderEntity.yRotO, renderEntity.getYRot())
                : passedYaw;

        if (!st.splitHalf()) {
            IS_CLIP_PASS.set(true);
            DISGUISE_LIQUID_FORM.set(st.activelyLiquid() ? st.liquidForm() : LivingLiquefactionHandler.LIQUID_NONE);
            try {
                renderer.render(renderEntity, renderYaw, pt, copyPoseStack(poseStack), targetSource, packedLight);
            } catch (Throwable err) {
                if (disguiseProxy != null) {
                    handleDisguiseRenderFailure(st.failureKey(), st.disguiseId(), err);
                    try {
                        MultiBufferSource fbSource = st.activelyLiquid() ? targetSource : origSource;
                        PoseStack fbPose = copyPoseStack(poseStack);
                        if (poseAlreadyScaled && st.hasCustomScale()) {
                            float inv = 1.0f / Math.max(0.05f, st.customScale());
                            fbPose.scale(inv, inv, inv);
                        }
                        originalRenderer.render(entity, Mth.lerp(pt, entity.yRotO, entity.getYRot()), pt,
                                fbPose, fbSource, packedLight);
                    } catch (Throwable ignoredFallback) {
                    }
                }
            } finally {
                DISGUISE_LIQUID_FORM.set(LivingLiquefactionHandler.LIQUID_NONE);
                IS_CLIP_PASS.set(false);
            }
            return;
        }

        Matrix4f basePose = poseStack.last().pose();
        Matrix3f baseNorm = poseStack.last().normal();
        float centerY;
        if (st.activelyLiquid()) {
            float unscaledH = EntityConceptRulesHandler.getUnscaledHeight(renderEntity);
            centerY = (poseAlreadyScaled ? unscaledH : Math.max(0.25f, unscaledH * st.customScale()))
                    * Mth.lerp(meltProgress, 0.5f, 0.02f);
        } else if (poseAlreadyScaled) {
            centerY = (disguiseProxy != null
                    ? renderEntity.getBbHeight()
                    : EntityConceptRulesHandler.getUnscaledHeight(renderEntity)) * 0.5f;
        } else {
            centerY = renderEntity.getBbHeight() * 0.5f;
        }
        Vector4f viewCenter = basePose.transform(new Vector4f(0.0f, centerY, 0.0f, 1.0f));
        Vector3f viewNormal = baseNorm.transform(new Vector3f(
                cap.getSliceNormalX(), cap.getSliceNormalY(), cap.getSliceNormalZ()
        ));
        if (viewNormal.lengthSquared() < 1e-6f) {
            viewNormal.set(1.0f, 0.0f, 0.0f);
        } else {
            viewNormal.normalize();
        }
        float d = -(viewNormal.x * viewCenter.x + viewNormal.y * viewCenter.y + viewNormal.z * viewCenter.z);

        ClippingMultiBufferSource clippedBuffer = new ClippingMultiBufferSource(
                targetSource, viewNormal.x, viewNormal.y, viewNormal.z, d, cap.getSliceHalfSign());

        IS_CLIP_PASS.set(true);
        DISGUISE_LIQUID_FORM.set(st.activelyLiquid() ? st.liquidForm() : LivingLiquefactionHandler.LIQUID_NONE);
        try {
            renderer.render(renderEntity, renderYaw, pt, copyPoseStack(poseStack), clippedBuffer, packedLight);
        } catch (Throwable err) {
            if (disguiseProxy != null) {
                handleDisguiseRenderFailure(st.failureKey(), st.disguiseId(), err);
                try {
                    PoseStack fbPose = copyPoseStack(poseStack);
                    if (poseAlreadyScaled && st.hasCustomScale()) {
                        float inv = 1.0f / Math.max(0.05f, st.customScale());
                        fbPose.scale(inv, inv, inv);
                    }
                    originalRenderer.render(entity, Mth.lerp(pt, entity.yRotO, entity.getYRot()), pt,
                            fbPose, st.activelyLiquid() ? clippedBuffer : origSource, packedLight);
                } catch (Throwable ignoredFallback) {
                }
            }
        } finally {
            DISGUISE_LIQUID_FORM.set(LivingLiquefactionHandler.LIQUID_NONE);
            IS_CLIP_PASS.set(false);
        }

        List<float[]> segments = clippedBuffer.getCutSegments();
        if (!segments.isEmpty()) {
            renderCutCapAndSear(origSource, segments, viewNormal, cap.getSliceHalfSign());
        }
    }

    private static void handleDisguiseRenderFailure(String failureKey, String disguiseId, Throwable err) {
        if (!failureKey.isEmpty()) {
            FAILED_DISGUISE_KEYS.put(failureKey, System.currentTimeMillis() + 10_000L);
            DISGUISE_PROXIES.remove(failureKey);
        }
        if (LOGGED_DISGUISE_ERRORS.add(disguiseId)) {
            AboveTheMemeMod.LOGGER.warn("Disguise proxy renderer failed for {} (falling back safely): {}",
                    disguiseId, err.toString());
        }
    }

    private static void renderPostBodyOverlays(LivingEntity entity, ISeveredCapability cap, ResolvedRenderState st,
                                               float meltProgress, float partialTick, PoseStack poseStack,
                                               MultiBufferSource bufferSource, int packedLight) {
        if (st.activelyLiquid()) {
            if (cap.getSteamTicks() > 0) SteamMist.draw(entity,cap,partialTick,poseStack,bufferSource);
            if (!com.abovethememe.core.conceptknife.SteamPhase.active(cap)) {
                if (entity instanceof net.minecraft.client.player.AbstractClientPlayer p
                        && (st.liquidForm()==LivingLiquefactionHandler.LIQUID_WATER || st.liquidForm()==LivingLiquefactionHandler.LIQUID_LAVA)) {
                    if (!p.isInvisible()) FluidBlockView.draw(p,cap,st.liquidForm(),partialTick,meltProgress,poseStack,bufferSource,packedLight);
                } else {
                    renderLiquidPuddleSurface(entity,cap,st.liquidForm(),st.fluid(),meltProgress,partialTick,poseStack,bufferSource,packedLight);
                }
            }
        } else if (BlockPhysicsTraitHandler.isEntityBodyInvisible(entity)) {
            renderGlassBodyShell(entity, partialTick, poseStack, bufferSource, packedLight);
        }
        if (cap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL) && cap.hasBorrowedBlockSpecial("beacon")) {
            renderBeaconBeam(entity, partialTick, poseStack, bufferSource);
        }
        if (ReactionSurface.frozen(cap, st.liquidForm()))
            ReactionSurface.crystal(entity, cap, poseStack, bufferSource, partialTick, packedLight);
        if (st.obsidianCrust()) {
            renderObsidianCrustShell(entity, poseStack, bufferSource, packedLight);
        }
        if (st.mineProg() > 0.01f) {
            renderCrackShell(entity, st.mineProg(), poseStack, bufferSource, packedLight);
        }
    }

    private static void pushPreMineShake(LivingEntity entity, float mineProg, PoseStack poseStack) {
        poseStack.pushPose();
        try {
            applyMineShakeTransform(entity, mineProg, poseStack);
            PUSHED_PRE_TRANSFORM.get().push(new PushedPose(poseStack, entity.getId()));
        } catch (Throwable t) {
            try {
                poseStack.popPose();
            } catch (Throwable ignored) {
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onRenderLivingPost(RenderLivingEvent.Post event) {
        if (IS_CLIP_PASS.get()) {
            return;
        }
        LivingEntity entity = event.getEntity();
        Deque<PushedPose> preStack = PUSHED_PRE_TRANSFORM.get();
        boolean hasMatch = false;
        for (PushedPose candidate : preStack) {
            if (candidate.stack() == event.getPoseStack() && candidate.entityId() == entity.getId()) {
                hasMatch = true;
                break;
            }
        }
        if (hasMatch) {
            while (!preStack.isEmpty()) {
                PushedPose popped = preStack.pop();
                try {
                    popped.stack().popPose();
                } catch (Throwable ignored) {
                }
                if (popped.stack() == event.getPoseStack() && popped.entityId() == entity.getId()) {
                    break;
                }
            }
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (cap == null) {
            return;
        }
        boolean suppressLiquidVisual = entity.isPassenger() || LivingLiquefactionHandler.isEntitySleepingSafe(entity)
                || entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon;
        int liquidForm = suppressLiquidVisual ? LivingLiquefactionHandler.LIQUID_NONE : LivingLiquefactionHandler.getLiquidForm(cap);
        if (liquidForm != LivingLiquefactionHandler.LIQUID_NONE && cap.getLiquidSolidifyTicks() <= 0) {
            renderLiquidPuddleSurface(entity, cap, liquidForm, FluidAppearance.resolve(entity, liquidForm),
                    getMeltProgress(entity), event.getPartialTick(),
                    event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
        } else if (liquidForm == LivingLiquefactionHandler.LIQUID_LAVA && cap.getLiquidSolidifyTicks() > 0) {
            renderObsidianCrustShell(entity, event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
        } else if (BlockPhysicsTraitHandler.isEntityBodyInvisible(entity)) {
            renderGlassBodyShell(entity, event.getPartialTick(),
                    event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
        }
        if (cap.hasBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL) && cap.hasBorrowedBlockSpecial("beacon")) {
            renderBeaconBeam(entity, event.getPartialTick(), event.getPoseStack(), event.getMultiBufferSource());
        }
        float prog = cap.getEntityMineProgress();
        if (prog > 0.01f) {
            renderCrackShell(entity, prog, event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            Deque<PushedPose> preStack = PUSHED_PRE_TRANSFORM.get();
            while (!preStack.isEmpty()) {
                PushedPose pp = preStack.pop();
                try {
                    pp.stack().popPose();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clearClientCaches();
    }

    @SubscribeEvent
    public static void onClientLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof Level lvl && lvl.isClientSide) {
            clearClientCaches();
        }
    }

    private static void clearClientCaches() {
        DISGUISE_PROXIES.clear();
        FAILED_DISGUISE_KEYS.clear();
        LAST_MINE_PROGRESS.clear();
        MINE_HIT_MS.clear();
        MELT_START_MS.clear();
        LIQUID_TRAILS.clear();
        PUSHED_PRE_TRANSFORM.get().clear();
        DISGUISE_LIQUID_FORM.set(LivingLiquefactionHandler.LIQUID_NONE);
        cachedLevel = null;
    }

    @SubscribeEvent
    public static void onFrozenInput(net.neoforged.neoforge.client.event.MovementInputUpdateEvent event) {
        var cap = SeveredCapabilityProvider.get(event.getEntity()).orElse(null);
        if (cap == null || !ReactionSurface.frozen(cap, LivingLiquefactionHandler.getLiquidForm(cap))) return;
        var input = event.getInput();
        // A crystal can still slide out of a cold patch and reach a heat source.
        input.forwardImpulse *= .18f;
        input.leftImpulse *= .18f;
        input.jumping = false;
    }

    @SubscribeEvent
    public static void onReactionTooltip(ItemTooltipEvent event) {
        if (!ConceptSight.canSee(event.getEntity())) return;
        String hint = switch (com.abovethememe.core.conceptknife.ConceptRules.key(event.getItemStack())) {
            case "fluid_flow_water" -> "液态反应 · 冰冻可凝固，铁砧重力可震地，染料可传色";
            case "gravity:sand" -> "沙落 · 贴给玩家后再挖下，或潜行贴给已放置的玩家方块";
            case "gravity:anvil" -> "重水 · 与液化叠加，高处落地激起冲击波";
            case "ice", "slippery_ice", "climate_cold" -> "结晶 · 水人遇冷结冰，靠近火光可融化";
            default -> "";
        };
        if (!hint.isEmpty()) event.getToolTip().add(Component.literal(hint).withStyle(ChatFormatting.AQUA));
    }

    @SubscribeEvent
    public static void onLiquidBucketTooltip(ItemTooltipEvent event) {
        if (!ConceptSight.canSee(event.getEntity())) return;
        ItemStack stack = event.getItemStack();
        boolean player = LivingLiquefactionHandler.isLiquidPlayerBucket(stack);
        if (!player && !LivingLiquefactionHandler.isLiquidMobBucket(stack)) {
            return;
        }
        String name = StackData.getTag(stack).getString(player
                ? LivingLiquefactionHandler.TAG_LIQUID_PLAYER_NAME : LivingLiquefactionHandler.TAG_LIQUID_MOB_NAME);
        Fluid fluid = FluidBody.fluid(stack);
        boolean lava = stack.is(Items.LAVA_BUCKET);
        String typeLabel = fluid == null ? (lava ? "熔岩态" : "水态") : FluidBody.name(FluidBody.key(fluid)) + "态";
        String label = player ? "液化玩家" : "液化生物";
        String action = player ? "无法挣脱 · 右键方块倒出" : "右键方块倒出实体";
        event.getToolTip().add(Component.literal("内含" + typeLabel + label + " ["
                        + (name.isEmpty() ? (player ? "未知玩家" : "未知实体") : name) + "] · " + action)
                .withStyle(fluid != null ? ChatFormatting.GREEN : lava ? ChatFormatting.GOLD : ChatFormatting.AQUA));
    }

    @SubscribeEvent
    public static void onRenderFog(ViewportEvent.RenderFog event) {
        if (event.getCamera().getFluidInCamera() != FogType.LAVA) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && LivingLiquefactionHandler.getLiquidForm(mc.player) == LivingLiquefactionHandler.LIQUID_LAVA) {
            event.setNearPlaneDistance(4.0f);
            event.setFarPlaneDistance(32.0f);
            event.setCanceled(true);
        }
    }

    public static int resolveLiquidFormForRender(LivingEntity entity) {
        int overrideForm = DISGUISE_LIQUID_FORM.get();
        if (overrideForm != LivingLiquefactionHandler.LIQUID_NONE) {
            return overrideForm;
        }
        if (entity.isPassenger() || LivingLiquefactionHandler.isEntitySleepingSafe(entity)
                || entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) {
            return LivingLiquefactionHandler.LIQUID_NONE;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        return LivingLiquefactionHandler.isActivelyLiquefied(cap)
                ? LivingLiquefactionHandler.getLiquidForm(cap)
                : LivingLiquefactionHandler.LIQUID_NONE;
    }

    public static boolean shouldHideShadowForLiquid(LivingEntity entity) {
        // The dispatcher still attempts to draw the rider's shadow after RenderPlayerEvent.Pre.
        if (entity.getVehicle() instanceof com.abovethememe.entity.WirePulseEntity) return true;
        return resolveLiquidFormForRender(entity) != LivingLiquefactionHandler.LIQUID_NONE
                && getMeltProgress(entity) >= 0.45f;
    }

    public static float getMeltProgress(LivingEntity entity) {
        long now = System.currentTimeMillis();
        Long start = MELT_START_MS.get(entity.getId());
        if (start == null) {
            // Entities loaded or poured out of a bucket already liquefied start flat as a puddle
            start = entity.tickCount <= 8 ? now - MELT_DURATION_MS : now;
            if (MELT_START_MS.size() >= 256) {
                MELT_START_MS.entrySet().removeIf(e -> now - e.getValue() > MELT_DURATION_MS * 10L);
                if (MELT_START_MS.size() >= 256) {
                    MELT_START_MS.clear();
                }
            }
            MELT_START_MS.put(entity.getId(), start);
        }
        return Mth.clamp((now - start) / (float) MELT_DURATION_MS, 0.0f, 1.0f);
    }

    public static void applyLiquidSquashTransform(LivingEntity entity, int liquidForm, float partialTick, PoseStack poseStack) {
        float t = entity.tickCount + partialTick;
        float idPhase = entity.getId() * 0.7f;
        float melt = getMeltProgress(entity);
        float e = melt * melt * (3.0f - 2.0f * melt);
        float spread = liquidForm == LivingLiquefactionHandler.LIQUID_MODDED ? 1.56f : 2.05f;
        float sxz = Mth.lerp(e, 1.0f, spread) + 0.08f * Mth.sin(t * 0.25f + idPhase);
        float sy = Mth.lerp(e, 1.0f, 0.025f);
        poseStack.scale(sxz, sy, sxz);
    }

    private static void renderLiquidPuddleSurface(LivingEntity entity, ISeveredCapability cap, int liquidForm,
                                                  @Nullable FluidAppearance fluid, float meltProgress, float partialTick,
                                                  PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        TextureAtlasSprite baseSprite;
        TextureAtlasSprite flowSprite;
        if (fluid != null) {
            baseSprite = fluid.still();
            flowSprite = fluid.flow();
        } else {
            String baseSpritePath = switch (liquidForm) {
                case LivingLiquefactionHandler.LIQUID_LAVA -> "block/lava_still";
                case LivingLiquefactionHandler.LIQUID_FIRE -> "block/fire_0";
                default -> "block/water_still";
            };
            String flowSpritePath = switch (liquidForm) {
                case LivingLiquefactionHandler.LIQUID_LAVA -> "block/lava_flow";
                case LivingLiquefactionHandler.LIQUID_FIRE -> "block/fire_1";
                default -> "block/water_flow";
            };
            baseSprite = Minecraft.getInstance()
                    .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                    .apply(ResourceLocation.tryBuild("minecraft", baseSpritePath));
            flowSprite = Minecraft.getInstance()
                    .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                    .apply(ResourceLocation.tryBuild("minecraft", flowSpritePath));
        }
        if (baseSprite == null) {
            return;
        }

        float t = entity.tickCount + partialTick;
        float idPhase = (entity.getId() & 63) * 0.63f;
        float e = meltProgress * meltProgress * (3.0f - 2.0f * meltProgress);
        float scale = Mth.clamp(cap.getCustomScaleFactor(), EntityConceptRulesHandler.MIN_SCALE, EntityConceptRulesHandler.MAX_SCALE);
        float origW = Math.max(0.45f, Math.max(entity.getType().getWidth() * scale, entity.getBbWidth() * 0.65f));
        float fullR = Mth.clamp(origW * 1.48f, 0.55f, 3.60f);
        float spread = Mth.lerp(e, 0.28f, 1.0f);
        float splash = t < 10.0f
                ? 1.0f + 0.14f * Mth.sin(t * 0.65f) * (1.0f - t / 10.0f)
                : 1.0f;
        float baseR = fullR * spread * splash;

        double lerpX = Mth.lerp(partialTick, entity.xOld, entity.getX());
        double lerpY = Mth.lerp(partialTick, entity.yOld, entity.getY());
        double lerpZ = Mth.lerp(partialTick, entity.zOld, entity.getZ());
        Level level = entity.level();

        // Directional flow stretch along horizontal velocity
        double vx = entity.getX() - entity.xo;
        double vz = entity.getZ() - entity.zo;
        double speed = Math.sqrt(vx * vx + vz * vz);
        float moveDirX = speed > 0.005 ? (float) (vx / speed) : 0.0f;
        float moveDirZ = speed > 0.005 ? (float) (vz / speed) : 0.0f;
        float stretchAmp = (float) Math.min(0.45, speed * 2.4);

        boolean splitHalf = cap.getSliceHalfSign() != 0;
        int sliceSign = cap.getSliceHalfSign();
        float cutNx = cap.getSliceNormalX();
        float cutNz = cap.getSliceNormalZ();
        float cutLenSq = cutNx * cutNx + cutNz * cutNz;
        if (splitHalf) {
            if (cutLenSq > 1e-5f) {
                float inv = 1.0f / (float) Math.sqrt(cutLenSq);
                cutNx *= inv;
                cutNz *= inv;
            } else {
                cutNx = 1.0f;
                cutNz = 0.0f;
            }
        }

        final int sectors = fluid == null ? 32 : 48;
        final int rings = 5;
        float[] ringFrac = fluid == null
                ? new float[]{0.20f, 0.42f, 0.65f, 0.85f, 1.0f}
                : new float[]{0.24f, 0.55f, 0.78f, 0.93f, 1.0f};
        float[][] vxArr = new float[rings][sectors];
        float[][] vyArr = new float[rings][sectors];
        float[][] vzArr = new float[rings][sectors];
        float[][] groundSurfArr = new float[rings][sectors];
        float[][] rawGroundArr = new float[rings][sectors];
        float[] sectorFoamBoost = new float[sectors];

        boolean isLava = liquidForm == LivingLiquefactionHandler.LIQUID_LAVA;
        boolean isFire = liquidForm == LivingLiquefactionHandler.LIQUID_FIRE;
        boolean isWater = liquidForm == LivingLiquefactionHandler.LIQUID_WATER;

        float centerGroundY = sampleGroundOffsetY(level, lerpX, lerpY, lerpZ);
        float centerThick = isLava ? 0.235f : (isFire ? 0.095f : 0.165f);
        float rimThick = isLava ? 0.068f : (isFire ? 0.018f : 0.032f);
        float waveSpeed = isLava ? 0.085f : (isFire ? 0.34f : 0.28f);
        float waveAmp = isLava ? 0.014f : (isFire ? 0.012f : 0.022f);
        if (fluid != null) {
            t *= fluid.mobility();
            float thickness = 1.0f - Math.min(1.0f, fluid.mobility());
            centerThick = 0.201f + thickness * 0.032f;
            rimThick = 0.022f + thickness * 0.018f;
            waveAmp *= 0.9f - thickness * 0.52f;
        }
        float centerY = centerGroundY + centerThick + Mth.sin(t * waveSpeed + idPhase) * (waveAmp * 0.5f);
        float uvScale = fluid == null ? 1.05f : baseR;

        for (int s = 0; s < sectors; s++) {
            float theta = (Mth.TWO_PI * s) / sectors;
            float cosT = Mth.cos(theta);
            float sinT = Mth.sin(theta);

            float lobe = isLava
                    ? 1.0f
                    + 0.12f * Mth.sin(3.0f * theta + idPhase + t * 0.018f)
                    + 0.08f * Mth.cos(5.0f * theta - t * 0.024f + idPhase * 1.7f)
                    : 1.0f
                    + 0.16f * Mth.sin(3.0f * theta + idPhase + t * 0.045f)
                    + 0.11f * Mth.cos(5.0f * theta - t * 0.065f + idPhase * 1.7f)
                    + 0.055f * Mth.sin(7.0f * theta + t * 0.09f);
            if (fluid != null) lobe = Mth.lerp(0.74f, 1.0f, lobe);
            float along = cosT * moveDirX + sinT * moveDirZ;
            sectorFoamBoost[s] = speed > 0.01 ? Mth.clamp(0.45f + 0.55f * along, 0.2f, 1.0f) : 0.45f;
            float flowStretch = along >= 0.0f
                    ? (1.0f + stretchAmp * (isLava ? 0.35f : 0.55f) * along)
                    : (1.0f + stretchAmp * (isLava ? 0.65f : 0.95f) * (-along));
            float lateralSquish = 1.0f - stretchAmp * 0.26f * (1.0f - along * along);
            float sectorMaxR = Math.max(0.28f, baseR * lobe * flowStretch * lateralSquish);

            boolean wallBlocked = false;
            float clampedR = sectorMaxR;
            float innerLedgeY = centerGroundY;
            for (int rIdx = 0; rIdx < rings; rIdx++) {
                float rad = Math.min(clampedR, sectorMaxR * ringFrac[rIdx]);
                float lx = cosT * rad;
                float lz = sinT * rad;

                if (splitHalf) {
                    float dot = lx * cutNx + lz * cutNz;
                    if (dot * sliceSign < 0.0f) {
                        lx -= cutNx * dot;
                        lz -= cutNz * dot;
                    }
                }

                if (!wallBlocked && level != null && isSolidWallBlocking(level, lerpX + lx, lerpY, lerpZ + lz)) {
                    wallBlocked = true;
                    float prevRad = rIdx == 0 ? 0.12f : Math.min(clampedR, sectorMaxR * ringFrac[rIdx - 1]);
                    clampedR = Mth.lerp(0.65f, prevRad, rad);
                    rad = clampedR;
                    lx = cosT * rad;
                    lz = sinT * rad;
                    if (splitHalf) {
                        float dot = lx * cutNx + lz * cutNz;
                        if (dot * sliceSign < 0.0f) {
                            lx -= cutNx * dot;
                            lz -= cutNz * dot;
                        }
                    }
                }

                float rawG = sampleGroundOffsetY(level, lerpX + lx, lerpY, lerpZ + lz);
                rawGroundArr[rIdx][s] = rawG;
                // Keep ledge shelf level before dropping vertically as a cascade curtain over cliffs
                float surfG = rawG;
                if (rawG < innerLedgeY - 0.18f) {
                    surfG = innerLedgeY - 0.05f;
                } else {
                    innerLedgeY = rawG;
                }
                groundSurfArr[rIdx][s] = surfG;

                float f = ringFrac[rIdx];
                float curve = isLava ? (f * f * f) : (f * f);
                if (fluid != null) {
                    // Surface tension rounds over sharply at the contact line.
                    curve = 0.31f * f * f + 0.69f * (1.0f - Mth.sqrt(1.0f - f * f));
                }
                float dome = Mth.lerp(curve, centerThick, rimThick);
                float ripple = isLava
                        ? Mth.sin(t * waveSpeed - f * 2.4f + theta * 2.0f + idPhase) * waveAmp * (1.1f - f * 0.45f)
                        : (Mth.sin(t * waveSpeed - f * 4.2f + theta * 2.0f + idPhase)
                        + 0.45f * Mth.cos(t * (waveSpeed * 1.35f) + lx * 3.1f - lz * 2.7f)) * (waveAmp * 0.72f * (1.15f - f * 0.55f));
                if (fluid != null) {
                    float centerRipple = centerY - centerGroundY - centerThick;
                    ripple = Mth.lerp(Math.min(1, f * 2.0f), centerRipple, ripple) * (1 - f * f * 0.6f);
                    // Fit the moving footprint into the sprite once, with room for UV drift.
                    uvScale = Math.max(uvScale, 1.24f * Math.max(Math.abs(lx), Math.abs(lz)));
                }
                vxArr[rIdx][s] = lx;
                vzArr[rIdx][s] = lz;
                vyArr[rIdx][s] = surfG + Math.max(isLava ? 0.036f : 0.012f, dome + ripple);
            }
        }

        // Color & lighting profiles per fluid type
        int cR, cG, cB, cA;
        int mR, mG, mB, mA;
        int oR, oG, oB, oA;
        int light;
        if (fluid != null) {
            mR = fluid.red(); mG = fluid.green(); mB = fluid.blue(); mA = Math.round(0.89f * fluid.alpha());
            cR = Math.round(mR * 0.91f); cG = Math.round(mG * 0.91f); cB = Math.round(mB * 0.91f);
            cA = fluid.alpha();
            oR = mR * 4 / 5; oG = mG * 4 / 5; oB = mB * 4 / 5;
            oA = Math.round(0.72f * fluid.alpha());
            light = fluid.light(packedLight);
        } else if (isLava) {
            cR = 255; cG = 248; cB = 175; cA = 252;
            mR = 255; mG = 134; mB = 20;  mA = 248;
            oR = 218; oG = 46;  oB = 8;   oA = 232;
            light = LightTexture.FULL_BRIGHT;
        } else if (isFire) {
            cR = 255; cG = 242; cB = 175; cA = 232;
            mR = 255; mG = 135; mB = 24;  mA = 185;
            oR = 225; oG = 52;  oB = 10;  oA = 48;
            light = LightTexture.FULL_BRIGHT;
        } else {
            int biomeRgb = 0x3F76E4;
            if (level != null) {
                try {
                    biomeRgb = BiomeColors.getAverageWaterColor(level, BlockPos.containing(lerpX, lerpY, lerpZ));
                } catch (Throwable ignored) {
                }
            }
            int bR = (biomeRgb >> 16) & 0xFF;
            int bG = (biomeRgb >> 8) & 0xFF;
            int bB = biomeRgb & 0xFF;
            int wR = Mth.clamp(Math.round(bR * 0.60f + 48.0f * 0.40f), 20, 210);
            int wG = Mth.clamp(Math.round(bG * 0.60f + 175.0f * 0.40f), 90, 235);
            int wB = Mth.clamp(Math.round(bB * 0.60f + 255.0f * 0.40f), 165, 255);
            cR = Math.max(12, Math.round(wR * 0.78f));
            cG = Math.max(80, Math.round(wG * 0.88f));
            cB = Math.min(255, Math.round(wB * 0.98f));
            cA = 214;
            mR = wR; mG = wG; mB = wB; mA = 186;
            oR = Math.min(255, wR + 65);
            oG = Math.min(255, wG + 45);
            oB = 255;
            oA = 64;
            light = packedLight;
        }

        if (cap.getPigment() >= 0) {
            int dye = cap.getPigment();
            mR = dye >> 16;
            mG = (dye >> 8) & 255;
            mB = dye & 255;
            cR = mR * 4 / 5;
            cG = mG * 4 / 5;
            cB = mB * 4 / 5;
            oR = (mR + 255) / 2;
            oG = (mG + 255) / 2;
            oB = (mB + 255) / 2;
        }
        int[] ringR = {cR, Mth.lerpInt(0.45f, cR, mR), mR, Mth.lerpInt(0.55f, mR, oR), oR};
        int[] ringG = {cG, Mth.lerpInt(0.45f, cG, mG), mG, Mth.lerpInt(0.55f, mG, oG), oG};
        int[] ringB = {cB, Mth.lerpInt(0.45f, cB, mB), mB, Mth.lerpInt(0.55f, mB, oB), oB};
        int[] ringA = {cA, Mth.lerpInt(0.45f, cA, mA), mA, Mth.lerpInt(0.55f, mA, oA), oA};

        float u0 = baseSprite.getU0();
        float u1 = baseSprite.getU1();
        float v0 = baseSprite.getV0();
        float v1 = baseSprite.getV1();
        float uvOsc = isLava ? 0.03f * Mth.sin(t * 0.035f + idPhase) : 0.04f * Mth.sin(t * 0.06f + idPhase);

        poseStack.pushPose();
        try {
            Matrix4f mat = poseStack.last().pose();
            Matrix3f norm = poseStack.last().normal();
            VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));

            float cu = mapPlanarCoord(0.0f, uvScale, u0, u1, uvOsc);
            float cv = mapPlanarCoord(0.0f, uvScale, v0, v1, -uvOsc);

            // Layer 0 (Water only): Optical depth absorption bed right above floor under the clear water pool
            if (isWater) {
                int dR = cap.getPigment() >= 0 ? cR / 2 : 10;
                int dG = cap.getPigment() >= 0 ? cG / 2 : 62;
                int dB = cap.getPigment() >= 0 ? cB / 2 : 128;
                int[] depthA = {152, 128, 88, 36, 0};
                float bedCenterY = centerGroundY + 0.010f;
                for (int s = 0; s < sectors; s++) {
                    int sNext = (s + 1) % sectors;
                    emitGradientQuad(vc, mat, norm, light,
                            0.0f, bedCenterY, 0.0f, cu, cv, dR, dG, dB, depthA[0],
                            0.0f, bedCenterY, 0.0f, cu, cv, dR, dG, dB, depthA[0],
                            vxArr[0][sNext], rawGroundArr[0][sNext] + 0.010f, vzArr[0][sNext], cu, cv, dR, dG, dB, depthA[0],
                            vxArr[0][s], rawGroundArr[0][s] + 0.010f, vzArr[0][s], cu, cv, dR, dG, dB, depthA[0],
                            0.0f, 1.0f, 0.0f);
                    for (int rIdx = 0; rIdx < rings - 1; rIdx++) {
                        int rNext = rIdx + 1;
                        emitGradientQuad(vc, mat, norm, light,
                                vxArr[rIdx][s], rawGroundArr[rIdx][s] + 0.010f, vzArr[rIdx][s], cu, cv, dR, dG, dB, depthA[rIdx],
                                vxArr[rIdx][sNext], rawGroundArr[rIdx][sNext] + 0.010f, vzArr[rIdx][sNext], cu, cv, dR, dG, dB, depthA[rIdx],
                                vxArr[rNext][sNext], rawGroundArr[rNext][sNext] + 0.010f, vzArr[rNext][sNext], cu, cv, dR, dG, dB, depthA[rNext],
                                vxArr[rNext][s], rawGroundArr[rNext][s] + 0.010f, vzArr[rNext][s], cu, cv, dR, dG, dB, depthA[rNext],
                                0.0f, 1.0f, 0.0f);
                    }
                }
            }

            // Layer 1: Main volumetric fluid surface + rounded outer meniscus + waterfall/lavafall cliff cascades
            int outerIdx = rings - 1;
            for (int s = 0; s < sectors; s++) {
                int sNext = (s + 1) % sectors;

                float uA = mapPlanarCoord(vxArr[0][s], uvScale, u0, u1, uvOsc);
                float vA = mapPlanarCoord(vzArr[0][s], uvScale, v0, v1, -uvOsc);
                float uB = mapPlanarCoord(vxArr[0][sNext], uvScale, u0, u1, uvOsc);
                float vB = mapPlanarCoord(vzArr[0][sNext], uvScale, v0, v1, -uvOsc);
                emitGradientQuad(vc, mat, norm, light,
                        0.0f, centerY, 0.0f, cu, cv, cR, cG, cB, cA,
                        0.0f, centerY, 0.0f, cu, cv, cR, cG, cB, cA,
                        vxArr[0][sNext], vyArr[0][sNext], vzArr[0][sNext], uB, vB, ringR[0], ringG[0], ringB[0], ringA[0],
                        vxArr[0][s], vyArr[0][s], vzArr[0][s], uA, vA, ringR[0], ringG[0], ringB[0], ringA[0],
                        0.0f, 1.0f, 0.0f);

                for (int rIdx = 0; rIdx < rings - 1; rIdx++) {
                    int rNext = rIdx + 1;
                    float iu0 = mapPlanarCoord(vxArr[rIdx][s], uvScale, u0, u1, uvOsc);
                    float iv0 = mapPlanarCoord(vzArr[rIdx][s], uvScale, v0, v1, -uvOsc);
                    float iu1 = mapPlanarCoord(vxArr[rIdx][sNext], uvScale, u0, u1, uvOsc);
                    float iv1 = mapPlanarCoord(vzArr[rIdx][sNext], uvScale, v0, v1, -uvOsc);
                    float ou0 = mapPlanarCoord(vxArr[rNext][s], uvScale, u0, u1, uvOsc);
                    float ov0 = mapPlanarCoord(vzArr[rNext][s], uvScale, v0, v1, -uvOsc);
                    float ou1 = mapPlanarCoord(vxArr[rNext][sNext], uvScale, u0, u1, uvOsc);
                    float ov1 = mapPlanarCoord(vzArr[rNext][sNext], uvScale, v0, v1, -uvOsc);
                    emitGradientQuad(vc, mat, norm, light,
                            vxArr[rIdx][s], vyArr[rIdx][s], vzArr[rIdx][s], iu0, iv0, ringR[rIdx], ringG[rIdx], ringB[rIdx], ringA[rIdx],
                            vxArr[rIdx][sNext], vyArr[rIdx][sNext], vzArr[rIdx][sNext], iu1, iv1, ringR[rIdx], ringG[rIdx], ringB[rIdx], ringA[rIdx],
                            vxArr[rNext][sNext], vyArr[rNext][sNext], vzArr[rNext][sNext], ou1, ov1, ringR[rNext], ringG[rNext], ringB[rNext], ringA[rNext],
                            vxArr[rNext][s], vyArr[rNext][s], vzArr[rNext][s], ou0, ov0, ringR[rNext], ringG[rNext], ringB[rNext], ringA[rNext],
                            0.0f, 1.0f, 0.0f);
                }

                // Rounded outer edge skirt + cliff waterfall / lavafall vertical cascade sheet
                float u0Sk = Mth.lerp(s / (float) sectors, u0, u1);
                float u1Sk = Mth.lerp((s + 1) / (float) sectors, u0, u1);
                float nxOut = Mth.cos((s + 0.5f) * (Mth.TWO_PI / sectors));
                float nzOut = Mth.sin((s + 0.5f) * (Mth.TWO_PI / sectors));
                boolean cliffCascade = rawGroundArr[outerIdx][s] < groundSurfArr[outerIdx][s] - 0.12f
                        || rawGroundArr[outerIdx][sNext] < groundSurfArr[outerIdx][sNext] - 0.12f;
                if (cliffCascade && flowSprite != null) {
                    float fallScroll = (t * (isLava ? 0.025f : 0.08f)) % 1.0f;
                    float fu0 = flowSprite.getU0();
                    float fu1 = flowSprite.getU1();
                    if (fluid != null) {
                        fu0 = flowSprite.getU(0.20f + 15.60f * s / sectors);
                        fu1 = flowSprite.getU(0.20f + 15.60f * (s + 1) / sectors);
                    }
                    float fv0 = flowSprite.getV0();
                    float fv1 = flowSprite.getV1();
                    float fTopV = Mth.lerp(0.15f + 0.35f * fallScroll, fv0, fv1);
                    float fBotV = Mth.lerp(0.55f + 0.35f * fallScroll, fv0, fv1);
                    int fallAlpha = fluid != null ? oA : Math.max(95, oA);
                    emitGradientQuad(vc, mat, norm, light,
                            vxArr[outerIdx][s], vyArr[outerIdx][s], vzArr[outerIdx][s], fu0, fTopV, mR, mG, mB, mA,
                            vxArr[outerIdx][sNext], vyArr[outerIdx][sNext], vzArr[outerIdx][sNext], fu1, fTopV, mR, mG, mB, mA,
                            vxArr[outerIdx][sNext], rawGroundArr[outerIdx][sNext] + 0.008f, vzArr[outerIdx][sNext], fu1, fBotV, oR, oG, oB, fallAlpha,
                            vxArr[outerIdx][s], rawGroundArr[outerIdx][s] + 0.008f, vzArr[outerIdx][s], fu0, fBotV, oR, oG, oB, fallAlpha,
                            nxOut, 0.0f, nzOut);
                } else {
                    float vSkBot = Mth.lerp(0.24f, v0, v1);
                    float botY0 = groundSurfArr[outerIdx][s] + 0.005f;
                    float botY1 = groundSurfArr[outerIdx][sNext] + 0.005f;
                    int skirtBotA = fluid != null ? oA / 3 : isLava ? 210 : 18;
                    emitGradientQuad(vc, mat, norm, light,
                            vxArr[outerIdx][s], vyArr[outerIdx][s], vzArr[outerIdx][s], u0Sk, v0, oR, oG, oB, oA,
                            vxArr[outerIdx][sNext], vyArr[outerIdx][sNext], vzArr[outerIdx][sNext], u1Sk, v0, oR, oG, oB, oA,
                            vxArr[outerIdx][sNext], botY1, vzArr[outerIdx][sNext], u1Sk, vSkBot, oR, oG, oB, skirtBotA,
                            vxArr[outerIdx][s], botY0, vzArr[outerIdx][s], u0Sk, vSkBot, oR, oG, oB, skirtBotA,
                            nxOut, 0.18f, nzOut);
                }
            }

            // Layer 2: Scrolling caustics / molten magma veins + Water outer seafoam crest
            if (fluid == null && flowSprite != null) {
                float fu0 = flowSprite.getU0();
                float fu1 = flowSprite.getU1();
                float fv0 = flowSprite.getV0();
                float fv1 = flowSprite.getV1();
                float uShift = (isLava ? 0.045f : 0.085f) * Mth.sin(t * (isLava ? 0.032f : 0.07f) + idPhase);
                float vShift = (isLava ? 0.045f : 0.085f) * Mth.cos(t * (isLava ? 0.028f : 0.065f) + idPhase);
                float fcu = mapPlanarCoord(0.0f, uvScale, fu0, fu1, uShift);
                float fcv = mapPlanarCoord(0.0f, uvScale, fv0, fv1, vShift);
                int sR = isWater ? 185 : 255;
                int sG = isWater ? 238 : 235;
                int sB = isWater ? 255 : 120;
                int[] sheenA = isLava
                        ? new int[]{132, 112, 82, 42, 0}
                        : new int[]{108, 86, 56, 26, 0};
                float sheenOff = 0.007f;

                for (int s = 0; s < sectors; s++) {
                    int sNext = (s + 1) % sectors;
                    float iu0 = mapPlanarCoord(vxArr[0][s], uvScale, fu0, fu1, uShift);
                    float iv0 = mapPlanarCoord(vzArr[0][s], uvScale, fv0, fv1, vShift);
                    float iu1 = mapPlanarCoord(vxArr[0][sNext], uvScale, fu0, fu1, uShift);
                    float iv1 = mapPlanarCoord(vzArr[0][sNext], uvScale, fv0, fv1, vShift);
                    emitGradientQuad(vc, mat, norm, light,
                            0.0f, centerY + sheenOff, 0.0f, fcu, fcv, sR, sG, sB, sheenA[0],
                            0.0f, centerY + sheenOff, 0.0f, fcu, fcv, sR, sG, sB, sheenA[0],
                            vxArr[0][sNext], vyArr[0][sNext] + sheenOff, vzArr[0][sNext], iu1, iv1, sR, sG, sB, sheenA[1],
                            vxArr[0][s], vyArr[0][s] + sheenOff, vzArr[0][s], iu0, iv0, sR, sG, sB, sheenA[1],
                            0.0f, 1.0f, 0.0f);

                    for (int rIdx = 0; rIdx < rings - 1; rIdx++) {
                        int rNext = rIdx + 1;
                        float a0 = mapPlanarCoord(vxArr[rIdx][s], uvScale, fu0, fu1, uShift);
                        float b0 = mapPlanarCoord(vzArr[rIdx][s], uvScale, fv0, fv1, vShift);
                        float a1 = mapPlanarCoord(vxArr[rIdx][sNext], uvScale, fu0, fu1, uShift);
                        float b1 = mapPlanarCoord(vzArr[rIdx][sNext], uvScale, fv0, fv1, vShift);
                        float c0 = mapPlanarCoord(vxArr[rNext][s], uvScale, fu0, fu1, uShift);
                        float d0 = mapPlanarCoord(vzArr[rNext][s], uvScale, fv0, fv1, vShift);
                        float c1 = mapPlanarCoord(vxArr[rNext][sNext], uvScale, fu0, fu1, uShift);
                        float d1 = mapPlanarCoord(vzArr[rNext][sNext], uvScale, fv0, fv1, vShift);
                        emitGradientQuad(vc, mat, norm, light,
                                vxArr[rIdx][s], vyArr[rIdx][s] + sheenOff, vzArr[rIdx][s], a0, b0, sR, sG, sB, sheenA[rIdx + 1],
                                vxArr[rIdx][sNext], vyArr[rIdx][sNext] + sheenOff, vzArr[rIdx][sNext], a1, b1, sR, sG, sB, sheenA[rIdx + 1],
                                vxArr[rNext][sNext], vyArr[rNext][sNext] + sheenOff, vzArr[rNext][sNext], c1, d1, sR, sG, sB, sheenA[Math.min(4, rNext + 1)],
                                vxArr[rNext][s], vyArr[rNext][s] + sheenOff, vzArr[rNext][s], c0, d0, sR, sG, sB, sheenA[Math.min(4, rNext + 1)],
                                0.0f, 1.0f, 0.0f);
                    }

                    // White-cyan shoreline foam crest on Water (stronger on bow wave)
                    if (isWater) {
                        int fInner = rings - 2;
                        int fOuter = rings - 1;
                        float foamWave0 = 0.65f + 0.35f * Mth.sin(t * 0.25f + s * 0.5f + idPhase);
                        float foamWave1 = 0.65f + 0.35f * Mth.sin(t * 0.25f + sNext * 0.5f + idPhase);
                        int fa0 = Math.round(135 * sectorFoamBoost[s] * foamWave0);
                        int fa1 = Math.round(135 * sectorFoamBoost[sNext] * foamWave1);
                        emitGradientQuad(vc, mat, norm, light,
                                vxArr[fInner][s], vyArr[fInner][s] + 0.010f, vzArr[fInner][s], u0, v0, 225, 250, 255, 0,
                                vxArr[fInner][sNext], vyArr[fInner][sNext] + 0.010f, vzArr[fInner][sNext], u1, v0, 225, 250, 255, 0,
                                vxArr[fOuter][sNext], vyArr[fOuter][sNext] + 0.010f, vzArr[fOuter][sNext], u1, v1, 238, 252, 255, fa1,
                                vxArr[fOuter][s], vyArr[fOuter][s] + 0.010f, vzArr[fOuter][s], u0, v1, 238, 252, 255, fa0,
                                0.0f, 1.0f, 0.0f);
                    }
                }
            }

            // Layer 3 & 4: Type-specific 3D physical surface details!
            if (isLava) {
                renderFloatingLavaCrusts(vc, mat, norm, centerGroundY + centerThick * 0.78f, baseR, t, idPhase);
                renderPoppingLavaBubbles(vc, mat, norm, baseSprite, centerGroundY + centerThick * 0.80f, baseR, t, idPhase);
            } else if (isFire) {
                renderLiquidFireTongues(vc, mat, norm, baseSprite, flowSprite, centerGroundY + centerThick * 0.65f, baseR, t, idPhase, moveDirX, moveDirZ, speed);
            } else if (isWater) {
                renderWaterDroplets(vc, mat, norm, baseSprite, light, centerGroundY + centerThick * 0.72f, baseR, t, idPhase, speed, wColorOrDefault(cR, cG, cB));
            }

            // Dynamic Trailing Wet / Cooling Magma Wake drops
            recordAndRenderLiquidTrail(entity, vc, mat, norm, baseSprite, light,
                    liquidForm, meltProgress, fullR, lerpX, lerpY, lerpZ, cR, cG, cB, cA, oR, oG, oB);
            if (fluid != null) {
                FluidSurfaceOverlay.render(entity,partialTick,poseStack.last(),bufferSource,light,fluid,
                        meltProgress,t,uvScale,centerY,vxArr,vyArr,vzArr);
            }
        } catch (Throwable ignored) {
        } finally {
            poseStack.popPose();
        }
    }

    private static int[] wColorOrDefault(int r, int g, int b) {
        return new int[]{Math.min(255, r + 55), Math.min(255, g + 45), 255};
    }

    private static void renderFloatingLavaCrusts(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                                 float surfaceY, float baseR, float t, float idPhase) {
        TextureAtlasSprite crustSprite = Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(ResourceLocation.tryBuild("minecraft", "block/basalt_top"));
        if (crustSprite == null || "missingno".equals(crustSprite.contents().name().getPath())) {
            crustSprite = Minecraft.getInstance()
                    .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                    .apply(ResourceLocation.tryBuild("minecraft", "block/obsidian"));
        }
        if (crustSprite == null) {
            return;
        }
        float u0 = crustSprite.getU0(), u1 = crustSprite.getU1();
        float v0 = crustSprite.getV0(), v1 = crustSprite.getV1();
        float uc = Mth.lerp(0.5f, u0, u1);
        float vcCoord = Mth.lerp(0.5f, v0, v1);
        float ur = (u1 - u0) * 0.40f;
        float vr = (v1 - v0) * 0.40f;
        final int plateSides = 7;

        for (int i = 0; i < 6; i++) {
            float orbitAngle = (Mth.TWO_PI * i) / 6.0f + idPhase + t * (0.012f * (i % 2 == 0 ? 1.0f : -1.0f));
            float dist = baseR * (0.28f + 0.14f * ((i * 37) % 4));
            float px = Mth.cos(orbitAngle) * dist;
            float pz = Mth.sin(orbitAngle) * dist;
            float py = surfaceY + 0.014f + 0.008f * Mth.sin(t * 0.11f + i * 1.4f + idPhase);
            float plateR = Mth.clamp(baseR * (0.16f + 0.03f * (i % 3)), 0.14f, 0.34f);
            float rot = t * 0.02f * (i % 2 == 0 ? 1 : -1) + i * 1.1f;

            for (int s = 0; s < plateSides; s++) {
                float a0 = rot + (Mth.TWO_PI * s) / plateSides;
                float a1 = rot + (Mth.TWO_PI * (s + 1)) / plateSides;
                float r0 = plateR * (0.85f + 0.25f * Mth.sin(a0 * 2.0f + i));
                float r1 = plateR * (0.85f + 0.25f * Mth.sin(a1 * 2.0f + i));
                float x0 = px + Mth.cos(a0) * r0;
                float z0 = pz + Mth.sin(a0) * r0;
                float x1 = px + Mth.cos(a1) * r1;
                float z1 = pz + Mth.sin(a1) * r1;
                emitGradientQuad(vc, mat, norm, LightTexture.FULL_BRIGHT,
                        px, py + 0.012f, pz, uc, vcCoord, 42, 30, 36, 245,
                        px, py + 0.012f, pz, uc, vcCoord, 42, 30, 36, 245,
                        x1, py, z1, uc + Mth.cos(a1) * ur, vcCoord + Mth.sin(a1) * vr, 68, 36, 32, 238,
                        x0, py, z0, uc + Mth.cos(a0) * ur, vcCoord + Mth.sin(a0) * vr, 68, 36, 32, 238,
                        0.0f, 1.0f, 0.0f);
            }
        }
    }

    private static void renderPoppingLavaBubbles(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                                 TextureAtlasSprite lavaSprite, float surfaceY, float baseR,
                                                 float t, float idPhase) {
        float u0 = lavaSprite.getU0(), u1 = lavaSprite.getU1();
        float v0 = lavaSprite.getV0(), v1 = lavaSprite.getV1();
        float uc = Mth.lerp(0.5f, u0, u1);
        float vcCoord = Mth.lerp(0.5f, v0, v1);
        float ur = (u1 - u0) * 0.35f;
        float vr = (v1 - v0) * 0.35f;
        final int domeSides = 8;

        for (int i = 0; i < 4; i++) {
            float cycle = ((t * 0.022f + i * 0.25f + idPhase * 0.1f) % 1.0f);
            if (cycle > 0.88f) {
                continue; // Popped pause before next bubble swells
            }
            float swell = cycle / 0.88f;
            float angle = idPhase * 1.3f + i * 1.57f + Mth.floor((t * 0.022f + i * 0.25f)) * 1.9f;
            float radDist = baseR * (0.22f + 0.36f * ((i * 29) % 3) * 0.5f);
            float bx = Mth.cos(angle) * radDist;
            float bz = Mth.sin(angle) * radDist;
            float by = surfaceY;
            float bRadius = Mth.lerp(swell, 0.06f, 0.17f);
            float bHeight = Mth.lerp(swell * swell, 0.015f, 0.14f);

            int peakR = 255;
            int peakG = Mth.lerpInt(swell, 130, 248);
            int peakB = Mth.lerpInt(swell, 20, 175);
            int baseG = Mth.lerpInt(swell, 60, 150);

            for (int s = 0; s < domeSides; s++) {
                float a0 = (Mth.TWO_PI * s) / domeSides;
                float a1 = (Mth.TWO_PI * (s + 1)) / domeSides;
                float x0 = bx + Mth.cos(a0) * bRadius;
                float z0 = bz + Mth.sin(a0) * bRadius;
                float x1 = bx + Mth.cos(a1) * bRadius;
                float z1 = bz + Mth.sin(a1) * bRadius;
                emitGradientQuad(vc, mat, norm, LightTexture.FULL_BRIGHT,
                        bx, by + bHeight, bz, uc, vcCoord, peakR, peakG, peakB, 252,
                        bx, by + bHeight, bz, uc, vcCoord, peakR, peakG, peakB, 252,
                        x1, by, z1, uc + Mth.cos(a1) * ur, vcCoord + Mth.sin(a1) * vr, 255, baseG, 18, 238,
                        x0, by, z0, uc + Mth.cos(a0) * ur, vcCoord + Mth.sin(a0) * vr, 255, baseG, 18, 238,
                        0.0f, 1.0f, 0.0f);
            }
        }
    }

    private static void renderWaterDroplets(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                            TextureAtlasSprite waterSprite, int light, float surfaceY, float baseR,
                                            float t, float idPhase, double speed, int[] tintRgb) {
        float u0 = waterSprite.getU0(), u1 = waterSprite.getU1();
        float v0 = waterSprite.getV0(), v1 = waterSprite.getV1();
        float uc = Mth.lerp(0.5f, u0, u1);
        float vcCoord = Mth.lerp(0.5f, v0, v1);
        float dScale = 0.036f;
        float hopAmp = 0.08f + (float) Math.min(0.14, speed * 0.9);
        int dr = tintRgb[0], dg = tintRgb[1], db = tintRgb[2];

        for (int i = 0; i < 5; i++) {
            float cyc = (t * 0.085f + i * 0.21f + idPhase * 0.15f) % 1.0f;
            float arc = 4.0f * cyc * (1.0f - cyc);
            float ang = i * 1.25f + idPhase + t * 0.03f;
            float dist = baseR * (0.25f + 0.50f * cyc);
            float dx = Mth.cos(ang) * dist;
            float dz = Mth.sin(ang) * dist;
            float dy = surfaceY + 0.03f + hopAmp * arc;

            // Crossed translucent water splash bead
            emitGradientQuad(vc, mat, norm, light,
                    dx, dy + dScale, dz, uc, v0, 225, 250, 255, 215,
                    dx + dScale, dy, dz, u1, vcCoord, dr, dg, db, 185,
                    dx, dy - dScale, dz, uc, v1, dr, dg, db, 165,
                    dx - dScale, dy, dz, u0, vcCoord, dr, dg, db, 185,
                    0.0f, 0.5f, 1.0f);
            emitGradientQuad(vc, mat, norm, light,
                    dx, dy + dScale, dz, uc, v0, 225, 250, 255, 215,
                    dx, dy, dz + dScale, u1, vcCoord, dr, dg, db, 185,
                    dx, dy - dScale, dz, uc, v1, dr, dg, db, 165,
                    dx, dy, dz - dScale, u0, vcCoord, dr, dg, db, 185,
                    1.0f, 0.5f, 0.0f);
        }
    }

    private static void renderLiquidFireTongues(VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                                TextureAtlasSprite fire0, TextureAtlasSprite fire1,
                                                float surfaceY, float baseR, float t, float idPhase,
                                                float moveDirX, float moveDirZ, double speed) {
        TextureAtlasSprite fSpr = (((int) (t * 0.4f)) & 1) == 0 || fire1 == null ? fire0 : fire1;
        if (fSpr == null) {
            return;
        }
        float u0 = fSpr.getU0(), u1 = fSpr.getU1();
        float v0 = fSpr.getV0(), v1 = fSpr.getV1();
        float lean = (float) Math.min(0.28, speed * 1.4);

        for (int i = 0; i < 6; i++) {
            float ang = (Mth.TWO_PI * i) / 6.0f + idPhase + 0.25f * Mth.sin(t * 0.14f + i);
            float dist = (i == 0) ? 0.0f : baseR * 0.42f;
            float fx = Mth.cos(ang) * dist;
            float fz = Mth.sin(ang) * dist;
            float fy = surfaceY;
            float fw = Mth.clamp(baseR * 0.24f, 0.18f, 0.36f);
            float fh = (i == 0 ? 0.64f : 0.42f) + 0.10f * Mth.sin(t * 0.38f + i * 1.7f);
            float swayX = -moveDirX * lean + 0.06f * Mth.sin(t * 0.42f + i * 2.1f);
            float swayZ = -moveDirZ * lean + 0.06f * Mth.cos(t * 0.39f + i * 1.9f);

            emitGradientQuad(vc, mat, norm, LightTexture.FULL_BRIGHT,
                    fx - fw * 0.7f + swayX, fy + fh, fz + swayZ, u0, v0, 255, 245, 175, 225,
                    fx + fw * 0.7f + swayX, fy + fh, fz + swayZ, u1, v0, 255, 245, 175, 225,
                    fx + fw, fy, fz, u1, v1, 255, 115, 18, 215,
                    fx - fw, fy, fz, u0, v1, 255, 115, 18, 215,
                    0.0f, 0.0f, 1.0f);
            emitGradientQuad(vc, mat, norm, LightTexture.FULL_BRIGHT,
                    fx + swayX, fy + fh, fz - fw * 0.7f + swayZ, u0, v0, 255, 245, 175, 225,
                    fx + swayX, fy + fh, fz + fw * 0.7f + swayZ, u1, v0, 255, 245, 175, 225,
                    fx, fy, fz + fw, u1, v1, 255, 115, 18, 215,
                    fx, fy, fz - fw, u0, v1, 255, 115, 18, 215,
                    1.0f, 0.0f, 0.0f);
        }
    }

    private static void recordAndRenderLiquidTrail(LivingEntity entity, VertexConsumer vc, Matrix4f mat, Matrix3f norm,
                                                   TextureAtlasSprite sprite, int light, int liquidForm, float meltProgress,
                                                   float fullR, double lerpX, double lerpY, double lerpZ,
                                                   int cR, int cG, int cB, int cA, int oR, int oG, int oB) {
        long now = System.currentTimeMillis();
        boolean isLava = liquidForm == LivingLiquefactionHandler.LIQUID_LAVA;
        long maxAgeMs = isLava ? LAVA_TRAIL_LIFETIME_MS : WATER_TRAIL_LIFETIME_MS;
        if (LIQUID_TRAILS.size() >= 256 && !LIQUID_TRAILS.containsKey(entity.getId())) {
            LIQUID_TRAILS.entrySet().removeIf(e -> e.getValue().isEmpty()
                    || (now - e.getValue().peekLast().bornMs() > LAVA_TRAIL_LIFETIME_MS));
            if (LIQUID_TRAILS.size() >= 256) {
                LIQUID_TRAILS.clear();
            }
        }
        Deque<LiquidTrailDrop> trail = LIQUID_TRAILS.computeIfAbsent(entity.getId(), k -> new ArrayDeque<>());
        while (!trail.isEmpty() && now - trail.peekFirst().bornMs() > maxAgeMs) {
            trail.pollFirst();
        }

        if (meltProgress >= 0.85f && entity.onGround()) {
            LiquidTrailDrop last = trail.peekLast();
            double dx = last == null ? 99.0 : lerpX - last.x();
            double dz = last == null ? 99.0 : lerpZ - last.z();
            if (last == null || (dx * dx + dz * dz) >= 0.075) {
                double dropGroundY = lerpY + sampleGroundOffsetY(entity.level(), lerpX, lerpY, lerpZ);
                float dropRadius = Mth.clamp(fullR * (isLava ? 0.38f : 0.34f), 0.24f, 0.56f);
                if (trail.size() >= MAX_TRAIL_DROPS_PER_ENTITY) {
                    trail.pollFirst();
                }
                trail.addLast(new LiquidTrailDrop(lerpX, dropGroundY, lerpZ, now, dropRadius,
                        ((entity.getId() * 17 + trail.size() * 31) & 255) * 0.1f));
            }
        }

        if (trail.isEmpty()) {
            return;
        }
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();
        float uc = Mth.lerp(0.5f, u0, u1);
        float vcCoord = Mth.lerp(0.5f, v0, v1);
        float ur = (u1 - u0) * 0.38f;
        float vr = (v1 - v0) * 0.38f;
        final int dropSectors = 10;

        for (LiquidTrailDrop drop : trail) {
            float age = (now - drop.bornMs()) / (float) maxAgeMs;
            if (age >= 1.0f || age < 0.0f) {
                continue;
            }
            float fade = (1.0f - age) * (1.0f - age);
            float r = drop.radius() * Mth.lerp(age, 1.0f, isLava ? 0.42f : 0.30f);
            float cx = (float) (drop.x() - lerpX);
            float cy = (float) (drop.y() - lerpY) + (isLava ? 0.032f : 0.015f);
            float cz = (float) (drop.z() - lerpZ);
            if (cx * cx + cz * cz < 0.04f) {
                continue;
            }

            int dcR = cR, dcG = cG, dcB = cB;
            int doR = oR, doG = oG, doB = oB;
            if (isLava) {
                // Magma drops cool from bright orange -> dark crimson -> cooled volcanic basalt
                float cool = Mth.clamp(age * 1.15f, 0.0f, 1.0f);
                dcR = Mth.lerpInt(cool, 255, 55);
                dcG = Mth.lerpInt(cool, 165, 34);
                dcB = Mth.lerpInt(cool, 45, 38);
                doR = Mth.lerpInt(cool, 185, 42);
                doG = Mth.lerpInt(cool, 40, 28);
                doB = Mth.lerpInt(cool, 10, 34);
            }

            int centerAlpha = Math.max(12, Math.round(cA * (isLava ? 0.85f : 0.72f) * fade));
            int edgeAlpha = Math.max(4, Math.round((isLava ? 115 : 28) * fade));

            for (int s = 0; s < dropSectors; s++) {
                float a0 = (Mth.TWO_PI * s) / dropSectors;
                float a1 = (Mth.TWO_PI * (s + 1)) / dropSectors;
                float r0 = r * (1.0f + 0.18f * Mth.sin(3.0f * a0 + drop.seed()));
                float r1 = r * (1.0f + 0.18f * Mth.sin(3.0f * a1 + drop.seed()));
                float x0 = cx + Mth.cos(a0) * r0;
                float z0 = cz + Mth.sin(a0) * r0;
                float x1 = cx + Mth.cos(a1) * r1;
                float z1 = cz + Mth.sin(a1) * r1;
                emitGradientQuad(vc, mat, norm, light,
                        cx, cy, cz, uc, vcCoord, dcR, dcG, dcB, centerAlpha,
                        cx, cy, cz, uc, vcCoord, dcR, dcG, dcB, centerAlpha,
                        x1, cy - (isLava ? 0.012f : 0.004f), z1, uc + Mth.cos(a1) * ur, vcCoord + Mth.sin(a1) * vr, doR, doG, doB, edgeAlpha,
                        x0, cy - (isLava ? 0.012f : 0.004f), z0, uc + Mth.cos(a0) * ur, vcCoord + Mth.sin(a0) * vr, doR, doG, doB, edgeAlpha,
                        0.0f, 1.0f, 0.0f);
            }
        }
    }

    private static boolean isSolidWallBlocking(Level level, double wx, double baseY, double wz) {
        BlockPos wallPos = BlockPos.containing(wx, baseY + 0.35, wz);
        BlockState st = level.getBlockState(wallPos);
        VoxelShape shape = st.getCollisionShape(level, wallPos);
        return !shape.isEmpty() && (wallPos.getY() + shape.max(Direction.Axis.Y)) > baseY + 0.35;
    }

    private static float sampleGroundOffsetY(Level level, double wx, double baseY, double wz) {
        if (level == null) {
            return 0.0f;
        }
        int bx = Mth.floor(wx);
        int by = Mth.floor(baseY + 0.05);
        int bz = Mth.floor(wz);
        for (int dy = 1; dy >= -2; dy--) {
            BlockPos p = new BlockPos(bx, by + dy, bz);
            VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
            if (!shape.isEmpty()) {
                double topY = p.getY() + shape.max(Direction.Axis.Y);
                if (topY <= baseY + 0.55) {
                    return Mth.clamp((float) (topY - baseY), -1.10f, 0.52f);
                }
            }
        }
        return 0.0f;
    }

    private static float mapPlanarCoord(float localCoord, float halfSpan, float minUv, float maxUv, float shift) {
        float t = Mth.clamp(0.5f + localCoord / (halfSpan * 2.0f) + shift, 0.04f, 0.96f);
        return Mth.lerp(t, minUv, maxUv);
    }

    private static void emitGradientQuad(VertexConsumer vc, Matrix4f mat, Matrix3f norm, int light,
                                         float x0, float y0, float z0, float u0, float v0, int r0, int g0, int b0, int a0,
                                         float x1, float y1, float z1, float u1, float v1, int r1, int g1, int b1, int a1,
                                         float x2, float y2, float z2, float u2, float v2, int r2, int g2, int b2, int a2,
                                         float x3, float y3, float z3, float u3, float v3, int r3, int g3, int b3, int a3,
                                         float nx, float ny, float nz) {
        Meshes.normal(Meshes.vertex(vc, mat, x0, y0, z0).setColor(r0, g0, b0, a0).setUv(u0, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, mat, x1, y1, z1).setColor(r1, g1, b1, a1).setUv(u1, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, mat, x2, y2, z2).setColor(r2, g2, b2, a2).setUv(u2, v2)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, mat, x3, y3, z3).setColor(r3, g3, b3, a3).setUv(u3, v3)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
    }

    private static void renderGlassBodyShell(LivingEntity entity, float partialTick, PoseStack poseStack,
                                             MultiBufferSource bufferSource, int packedLight) {
        TextureAtlasSprite sprite = Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(ResourceLocation.tryBuild("minecraft", "block/glass"));
        if (sprite == null) {
            return;
        }
        float hw = Math.max(0.28f, entity.getBbWidth() * 0.48f);
        float h = Math.max(0.45f, entity.getBbHeight());
        float u0 = sprite.getU0(), u1 = sprite.getU1(), v0 = sprite.getV0(), v1 = sprite.getV1();
        int r = 195, g = 238, b = 255, a = 78;

        poseStack.pushPose();
        try {
            Matrix4f mat = poseStack.last().pose();
            Matrix3f norm = poseStack.last().normal();
            VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
            emitSpriteQuad(vc, mat, norm, packedLight, r, g, b, a,
                    -hw, h, -hw, hw, h, -hw, hw, 0.02f, -hw, -hw, 0.02f, -hw, 0, 0, -1, u0, v0, u1, v1);
            emitSpriteQuad(vc, mat, norm, packedLight, r, g, b, a,
                    hw, h, hw, -hw, h, hw, -hw, 0.02f, hw, hw, 0.02f, hw, 0, 0, 1, u0, v0, u1, v1);
            emitSpriteQuad(vc, mat, norm, packedLight, r, g, b, a,
                    -hw, h, hw, -hw, h, -hw, -hw, 0.02f, -hw, -hw, 0.02f, hw, -1, 0, 0, u0, v0, u1, v1);
            emitSpriteQuad(vc, mat, norm, packedLight, r, g, b, a,
                    hw, h, -hw, hw, h, hw, hw, 0.02f, hw, hw, 0.02f, -hw, 1, 0, 0, u0, v0, u1, v1);
            emitSpriteQuad(vc, mat, norm, packedLight, r, g, b, a,
                    -hw, h, -hw, -hw, h, hw, hw, h, hw, hw, h, -hw, 0, 1, 0, u0, v0, u1, v1);
        } catch (Throwable ignored) {
        } finally {
            poseStack.popPose();
        }
    }

    private static void renderBeaconBeam(LivingEntity entity, float partialTick, PoseStack poseStack,
                                         MultiBufferSource bufferSource) {
        TextureAtlasSprite sprite = Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(ResourceLocation.tryBuild("minecraft", "block/beacon"));
        if (sprite == null) {
            return;
        }
        float bw = 0.14f;
        float yStart = Math.max(0.4f, entity.getBbHeight() * 0.7f);
        float yTop = yStart + 18.0f;
        float u0 = sprite.getU0(), u1 = sprite.getU1(), v0 = sprite.getV0(), v1 = sprite.getV1();
        int r = 135, g = 245, b = 255, a = 145;
        poseStack.pushPose();
        try {
            Matrix4f mat = poseStack.last().pose();
            Matrix3f norm = poseStack.last().normal();
            VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
            emitSpriteQuad(vc, mat, norm, LightTexture.FULL_BRIGHT, r, g, b, a,
                    -bw, yTop, 0.0f, bw, yTop, 0.0f, bw, yStart, 0.0f, -bw, yStart, 0.0f, 0, 0, 1, u0, v0, u1, v1);
            emitSpriteQuad(vc, mat, norm, LightTexture.FULL_BRIGHT, r, g, b, a,
                    0.0f, yTop, -bw, 0.0f, yTop, bw, 0.0f, yStart, bw, 0.0f, yStart, -bw, 1, 0, 0, u0, v0, u1, v1);
        } catch (Throwable ignored) {
        } finally {
            poseStack.popPose();
        }
    }

    private static void renderObsidianCrustShell(LivingEntity entity, PoseStack poseStack,
                                                 MultiBufferSource bufferSource, int packedLight) {
        TextureAtlasSprite sprite = Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(ResourceLocation.tryBuild("minecraft", "block/obsidian"));
        if (sprite == null) {
            return;
        }
        float hw = Math.max(0.32f, entity.getBbWidth() * 0.5f) + 0.03f;
        float h = Math.max(0.55f, entity.getBbHeight()) + 0.03f;
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();
        int r = 210, g = 200, b = 235, a = 185;

        poseStack.pushPose();
        try {
            Matrix4f mat = poseStack.last().pose();
            Matrix3f norm = poseStack.last().normal();
            VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS));
            for (float y0 = 0.01f; y0 < h; y0 += 1.0f) {
                float y1 = Math.min(h, y0 + 1.0f);
                float vSub = v0 + (v1 - v0) * Mth.clamp(y1 - y0, 0.05f, 1.0f);
                emitSpriteQuad(vc, mat, norm, packedLight, r, g, b, a,
                        -hw, y1, -hw, hw, y1, -hw, hw, y0, -hw, -hw, y0, -hw,
                        0.0f, 0.0f, -1.0f, u0, v0, u1, vSub);
                emitSpriteQuad(vc, mat, norm, packedLight, r, g, b, a,
                        hw, y1, hw, -hw, y1, hw, -hw, y0, hw, hw, y0, hw,
                        0.0f, 0.0f, 1.0f, u0, v0, u1, vSub);
                emitSpriteQuad(vc, mat, norm, packedLight, r, g, b, a,
                        -hw, y1, hw, -hw, y1, -hw, -hw, y0, -hw, -hw, y0, hw,
                        -1.0f, 0.0f, 0.0f, u0, v0, u1, vSub);
                emitSpriteQuad(vc, mat, norm, packedLight, r, g, b, a,
                        hw, y1, -hw, hw, y1, hw, hw, y0, hw, hw, y0, -hw,
                        1.0f, 0.0f, 0.0f, u0, v0, u1, vSub);
            }
            emitSpriteQuad(vc, mat, norm, packedLight, r, g, b, a,
                    -hw, h, -hw, -hw, h, hw, hw, h, hw, hw, h, -hw,
                    0.0f, 1.0f, 0.0f, u0, v0, u1, v1);
        } catch (Throwable ignored) {
        } finally {
            poseStack.popPose();
        }
    }

    private static void emitSpriteQuad(VertexConsumer vc, Matrix4f mat, Matrix3f norm, int light,
                                       int r, int g, int b, int a,
                                       float x0, float y0, float z0,
                                       float x1, float y1, float z1,
                                       float x2, float y2, float z2,
                                       float x3, float y3, float z3,
                                       float nx, float ny, float nz,
                                       float u0, float v0, float u1, float v1) {
        Meshes.normal(Meshes.vertex(vc, mat, x0, y0, z0).setColor(r, g, b, a).setUv(u0, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, mat, x1, y1, z1).setColor(r, g, b, a).setUv(u0, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, mat, x2, y2, z2).setColor(r, g, b, a).setUv(u1, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, mat, x3, y3, z3).setColor(r, g, b, a).setUv(u1, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
    }

    private static void applyMineShakeTransform(LivingEntity entity, float mineProg, PoseStack poseStack) {
        long hitMs = MINE_HIT_MS.getOrDefault(entity.getId(), 0L);
        float hitT = 1.0f - Mth.clamp((System.currentTimeMillis() - hitMs) / 160.0f, 0.0f, 1.0f);
        float amp = 0.025f * (hitT + 0.28f * mineProg);
        float seed = (System.currentTimeMillis() * 0.06f) + entity.getId() * 1.7f;
        float jx = Mth.sin(seed * 3.1f) * amp;
        float jz = Mth.cos(seed * 2.7f) * amp;
        poseStack.translate(jx, 0.0f, jz);
        if (hitT > 0.01f) {
            float sxz = 1.0f + 0.05f * hitT;
            float sy = 1.0f - 0.05f * hitT;
            poseStack.scale(sxz, sy, sxz);
        }
    }

    private static void renderCrackShell(LivingEntity entity, float prog, PoseStack poseStack,
                                         MultiBufferSource bufferSource, int packedLight) {
        int stage = Mth.clamp((int) (prog * 10.0f), 0, 9);
        ResourceLocation crackTex = ResourceLocation.tryBuild("minecraft", "textures/block/destroy_stage_" + stage + ".png");
        if (crackTex == null) {
            return;
        }

        float hw = Math.max(0.32f, entity.getBbWidth() * 0.5f) + 0.045f;
        float minH = LivingLiquefactionHandler.isActivelyLiquefied(entity) ? 0.30f : 0.55f;
        float h = Math.max(minH, entity.getBbHeight()) + 0.045f;
        int alpha = Math.min(250, 210 + Math.round(prog * 40.0f));

        poseStack.pushPose();
        try {
            Matrix4f mat = poseStack.last().pose();
            Matrix3f norm = poseStack.last().normal();
            VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucent(crackTex));

            for (float y0 = 0.01f; y0 < h; y0 += 1.0f) {
                float y1 = Math.min(h, y0 + 1.0f);
                float vSpan = Mth.clamp(y1 - y0, 0.05f, 1.0f);
                // -Z face
                emitCrackQuad(vc, mat, norm, packedLight, alpha,
                        -hw, y1, -hw, hw, y1, -hw, hw, y0, -hw, -hw, y0, -hw,
                        0.0f, 0.0f, -1.0f, vSpan);
                // +Z face
                emitCrackQuad(vc, mat, norm, packedLight, alpha,
                        hw, y1, hw, -hw, y1, hw, -hw, y0, hw, hw, y0, hw,
                        0.0f, 0.0f, 1.0f, vSpan);
                // -X face
                emitCrackQuad(vc, mat, norm, packedLight, alpha,
                        -hw, y1, hw, -hw, y1, -hw, -hw, y0, -hw, -hw, y0, hw,
                        -1.0f, 0.0f, 0.0f, vSpan);
                // +X face
                emitCrackQuad(vc, mat, norm, packedLight, alpha,
                        hw, y1, -hw, hw, y1, hw, hw, y0, hw, hw, y0, -hw,
                        1.0f, 0.0f, 0.0f, vSpan);
            }
            // Top & bottom caps
            emitCrackQuad(vc, mat, norm, packedLight, alpha,
                    -hw, h, -hw, -hw, h, hw, hw, h, hw, hw, h, -hw,
                    0.0f, 1.0f, 0.0f, 1.0f);
            emitCrackQuad(vc, mat, norm, packedLight, alpha,
                    -hw, 0.01f, hw, -hw, 0.01f, -hw, hw, 0.01f, -hw, hw, 0.01f, hw,
                    0.0f, -1.0f, 0.0f, 1.0f);

            // Crisp fracture wireframe outline around target bounds
            boolean critical = prog >= 0.75f;
            float lineAlpha = Math.min(0.95f, 0.35f + prog * 0.60f);
            float pulse = critical ? (0.65f + 0.35f * Mth.sin(System.currentTimeMillis() * 0.02f)) : 0.0f;
            float r = critical ? 1.0f : 0.15f + prog * 0.85f;
            float g = critical ? (0.75f + 0.25f * pulse) : 0.12f + prog * 0.65f;
            float b = critical ? (0.35f + 0.65f * pulse) : 0.10f + prog * 0.25f;
            VertexConsumer lineVc = bufferSource.getBuffer(RenderType.lines());
            LevelRenderer.renderLineBox(poseStack, lineVc,
                    new AABB(-hw - 0.01f, 0.0, -hw - 0.01f, hw + 0.01f, h + 0.01f, hw + 0.01f),
                    r, g, b, lineAlpha);
        } catch (Throwable ignored) {
        } finally {
            poseStack.popPose();
        }
    }

    private static void emitCrackQuad(VertexConsumer vc, Matrix4f mat, Matrix3f norm, int light, int alpha,
                                      float x0, float y0, float z0,
                                      float x1, float y1, float z1,
                                      float x2, float y2, float z2,
                                      float x3, float y3, float z3,
                                      float nx, float ny, float nz, float vMax) {
        Meshes.normal(Meshes.vertex(vc, mat, x0, y0, z0).setColor(255, 255, 255, alpha).setUv(0.0f, 0.0f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, mat, x1, y1, z1).setColor(255, 255, 255, alpha).setUv(1.0f, 0.0f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, mat, x2, y2, z2).setColor(255, 255, 255, alpha).setUv(1.0f, vMax)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
        Meshes.normal(Meshes.vertex(vc, mat, x3, y3, z3).setColor(255, 255, 255, alpha).setUv(0.0f, vMax)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light),norm, nx, ny, nz);
    }

    private static PoseStack copyPoseStack(PoseStack src) {
        PoseStack copy = new PoseStack();
        copy.last().pose().set(src.last().pose());
        copy.last().normal().set(src.last().normal());
        return copy;
    }

    private static LivingEntity getOrCreateDisguiseProxy(LivingEntity holder, String disguiseId,
                                                        net.minecraft.nbt.CompoundTag nbt, String explicitCacheKey) {
        if ("minecraft:player".equals(disguiseId)) {
            if (!(holder.level() instanceof ClientLevel clientLevel)) {
                return null;
            }
            String uuidStr = nbt != null ? nbt.getString("abovethememe:player_uuid") : "";
            String playerName = nbt != null ? nbt.getString("abovethememe:player_name") : "";
            if (holder instanceof Player hp && !uuidStr.isEmpty() && uuidStr.equals(hp.getUUID().toString())) {
                return null;
            }
            UUID profileUuid = null;
            try {
                if (!uuidStr.isEmpty()) {
                    profileUuid = UUID.fromString(uuidStr);
                }
            } catch (IllegalArgumentException ignored) {
            }
            if (profileUuid == null) {
                profileUuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + (playerName.isEmpty() ? "Steve" : playerName))
                        .getBytes(StandardCharsets.UTF_8));
            }
            String safeName = playerName.isEmpty() ? "Steve" : playerName;
            String pKey = holder.getId() + "|player|" + profileUuid + "|" + safeName + "#" + java.util.Objects.hashCode(nbt);
            LivingEntity cached = DISGUISE_PROXIES.get(pKey);
            if (cached != null && cached.level() == holder.level()) {
                return cached;
            }
            try {
                ClientPacketListener conn = Minecraft.getInstance().getConnection();
                PlayerInfo online = conn != null ? conn.getPlayerInfo(profileUuid) : null;
                if (online == null && conn != null && !playerName.isEmpty()) {
                    online = conn.getPlayerInfo(playerName);
                }
                GameProfile profile = online != null ? online.getProfile() : new GameProfile(profileUuid, safeName);
                RemotePlayer remote = new RemotePlayer(clientLevel, profile);
                remote.setId(-(Math.abs(pKey.hashCode()) % 1_000_000 + 1000));
                if (nbt != null && !nbt.isEmpty()) {
                    try {
                        net.minecraft.nbt.CompoundTag copy = new net.minecraft.nbt.CompoundTag();
                        remote.saveWithoutId(copy);
                        if (nbt.contains("ArmorItems")) {
                            copy.put("ArmorItems", nbt.get("ArmorItems").copy());
                        }
                        if (nbt.contains("HandItems")) {
                            copy.put("HandItems", nbt.get("HandItems").copy());
                        }
                        remote.load(copy);
                    } catch (Throwable ignored) {
                    }
                }
                if (DISGUISE_PROXIES.size() >= 128) {
                    DISGUISE_PROXIES.clear();
                }
                DISGUISE_PROXIES.put(pKey, remote);
                return remote;
            } catch (Throwable ignored) {
                return null;
            }
        }
        ResourceLocation selfKey = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(holder.getType());
        if (selfKey != null && selfKey.toString().equals(disguiseId) && (nbt == null || nbt.isEmpty())) {
            return null;
        }
        if (disguiseId.startsWith("witherstormmod:") && !"witherstormmod:wither_storm".equals(disguiseId)
                && !"witherstormmod:withered_symbiont".equals(disguiseId) && !disguiseId.contains("sickened")) {
            String fallbackKey = holder.getId() + "|safe_proxy:" + disguiseId;
            LivingEntity cached = DISGUISE_PROXIES.get(fallbackKey);
            if (cached != null && cached.level() == holder.level()) {
                return cached;
            }
            try {
                Entity created = EntityType.WITHER.create(holder.level());
                if (created instanceof LivingEntity living) {
                    living.setId(-(Math.abs(fallbackKey.hashCode()) % 1_000_000 + 1000));
                    if (DISGUISE_PROXIES.size() >= 128) {
                        DISGUISE_PROXIES.clear();
                    }
                    DISGUISE_PROXIES.put(fallbackKey, living);
                    return living;
                }
            } catch (Throwable ignored) {
            }
            return null;
        }
        String cacheKey = holder.getId() + "|" + (explicitCacheKey != null
                ? explicitCacheKey
                : (disguiseId + "#" + java.util.Objects.hashCode(nbt)));
        LivingEntity cached = DISGUISE_PROXIES.get(cacheKey);
        if (cached != null && cached.level() == holder.level()) {
            return cached;
        }
        ResourceLocation id = ResourceLocation.tryParse(disguiseId);
        EntityType<?> type = id != null ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null) : null;
        if (type == null || type == EntityType.PLAYER) {
            return null;
        }
        try {
            Entity created = type.create(holder.level());
            if (created instanceof LivingEntity living) {
                living.setId(-(Math.abs(cacheKey.hashCode()) % 1_000_000 + 1000));
                if (nbt != null && !nbt.isEmpty()) {
                    try {
                        net.minecraft.nbt.CompoundTag base = new net.minecraft.nbt.CompoundTag();
                        living.saveWithoutId(base);
                        for (String key : nbt.getAllKeys()) {
                            var val = nbt.get(key);
                            if (val == null) {
                                continue;
                            }
                            if ("ForgeData".equals(key) && val instanceof net.minecraft.nbt.CompoundTag srcForge) {
                                net.minecraft.nbt.CompoundTag dstForge = base.contains("ForgeData", net.minecraft.nbt.Tag.TAG_COMPOUND)
                                        ? base.getCompound("ForgeData").copy() : new net.minecraft.nbt.CompoundTag();
                                for (String fk : srcForge.getAllKeys()) {
                                    var fv = srcForge.get(fk);
                                    if (fv != null) {
                                        dstForge.put(fk, fv.copy());
                                    }
                                }
                                base.put("ForgeData", dstForge);
                            } else {
                                base.put(key, val.copy());
                            }
                        }
                        base.remove("UUID");
                        base.remove("Pos");
                        base.remove("Motion");
                        base.remove("Rotation");
                        living.load(base);
                    } catch (Throwable ignored) {
                    }
                    living.refreshDimensions();
                    com.abovethememe.client.render.MinedEntityBlockRenderer.syncPrevProgressFields(living);
                }
                if (DISGUISE_PROXIES.size() >= 128) {
                    DISGUISE_PROXIES.clear();
                }
                DISGUISE_PROXIES.put(cacheKey, living);
                return living;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void syncDisguiseState(LivingEntity src, LivingEntity dst) {
        dst.setPos(src.getX(), src.getY(), src.getZ());
        dst.xo = src.xo;
        dst.yo = src.yo;
        dst.zo = src.zo;
        dst.xOld = src.xOld;
        dst.yOld = src.yOld;
        dst.zOld = src.zOld;
        dst.setDeltaMovement(src.getDeltaMovement());
        dst.tickCount = src.tickCount;
        dst.setYRot(src.getYRot());
        dst.yRotO = src.yRotO;
        dst.setXRot(src.getXRot());
        dst.xRotO = src.xRotO;
        dst.yBodyRot = src.yBodyRot;
        dst.yBodyRotO = src.yBodyRotO;
        dst.yHeadRot = src.yHeadRot;
        dst.yHeadRotO = src.yHeadRotO;
        dst.hurtTime = src.hurtTime;
        dst.hurtDuration = src.hurtDuration;
        dst.deathTime = src.deathTime;
        dst.setShiftKeyDown(src.isShiftKeyDown());
        dst.setSprinting(src.isSprinting());
        dst.setSwimming(src.isSwimming());
        dst.setPose(src.getPose());
        dst.swinging = src.swinging;
        dst.swingTime = src.swingTime;
        dst.attackAnim = src.attackAnim;
        dst.oAttackAnim = src.oAttackAnim;
        dst.setOnGround(src.onGround());

        float walkSpd = src.walkAnimation.speed();
        dst.walkAnimation.setSpeed(walkSpd);
        int lastSyncTick = dst.getPersistentData().getInt("abovethememe:last_walk_sync");
        if (lastSyncTick != src.tickCount) {
            dst.getPersistentData().putInt("abovethememe:last_walk_sync", src.tickCount);
            dst.walkAnimation.update(walkSpd, 0.4f);
            tickDisguiseAnimations(src, dst, walkSpd);
        }
    }

    private static void tickDisguiseAnimations(LivingEntity src, LivingEntity dst, float walkSpd) {
        com.abovethememe.client.render.MinedEntityBlockRenderer.syncPrevProgressFields(dst);
        List<Field> animFields = ANIM_STATE_FIELDS.computeIfAbsent(dst.getClass(), cls -> {
            List<Field> found = new ArrayList<>();
            for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (AnimationState.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        found.add(f);
                    }
                }
            }
            return found;
        });
        for (Field f : animFields) {
            try {
                if (!(f.get(dst) instanceof AnimationState state)) {
                    continue;
                }
                String fn = f.getName().toLowerCase(java.util.Locale.ROOT);
                if (fn.contains("walk") || fn.contains("move") || fn.contains("run") || fn.contains("fly")) {
                    state.animateWhen(walkSpd > 0.04f, dst.tickCount);
                } else if (fn.contains("attack") || fn.contains("bite") || fn.contains("swing") || fn.contains("roar")) {
                    state.animateWhen(src.swinging, dst.tickCount);
                } else if (fn.contains("idle")) {
                    state.startIfStopped(dst.tickCount);
                }
            } catch (Throwable ignored) {
            }
        }
        List<Field> chainFields = CITADEL_CHAIN_FIELDS.computeIfAbsent(dst.getClass(), cls -> {
            List<Field> found = new ArrayList<>();
            for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if ("com.github.alexthe666.citadel.client.model.ChainBuffer".equals(f.getType().getName())) {
                        f.setAccessible(true);
                        found.add(f);
                    }
                }
            }
            return found;
        });
        for (Field cf : chainFields) {
            try {
                Object cb = cf.get(dst);
                if (cb != null) {
                    Method calc = cb.getClass().getMethod("calculateChainSwingBuffer", float.class, int.class, float.class, LivingEntity.class);
                    calc.invoke(cb, 45.0f, 8, 2.0f, dst);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void renderCutCapAndSear(MultiBufferSource bufferSource, List<float[]> segments, Vector3f viewNormal, int sign) {
        if (com.abovethememe.client.shader.ShaderCompatBridge.isRenderingShadowPass()) {
            return;
        }
        float cx = 0.0f, cy = 0.0f, cz = 0.0f;
        int n = segments.size();
        for (float[] s : segments) {
            cx += (s[0] + s[3]) * 0.5f;
            cy += (s[1] + s[4]) * 0.5f;
            cz += (s[2] + s[5]) * 0.5f;
        }
        cx /= n;
        cy /= n;
        cz /= n;

        // Solid dark crimson-void cross-section cap (double-sided) using shader-safe entityTranslucent + normal/lightmap
        float cnx = viewNormal.x * sign;
        float cny = viewNormal.y * sign;
        float cnz = viewNormal.z * sign;
        VertexConsumer capVc = bufferSource.getBuffer(RenderType.entityTranslucent(
                com.abovethememe.client.vfx.CalligraphyVfxTextures.getWhitePixelRl()));
        for (float[] s : segments) {
            Meshes.vertex(capVc, s[0], s[1], s[2]).setColor(44, 10, 26, 235).setUv(0.5f, 0.5f)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(cnx, cny, cnz);
            Meshes.vertex(capVc, s[3], s[4], s[5]).setColor(44, 10, 26, 235).setUv(0.5f, 0.5f)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(cnx, cny, cnz);
            Meshes.vertex(capVc, cx, cy, cz).setColor(28, 6, 18, 240).setUv(0.5f, 0.5f)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(cnx, cny, cnz);
            Meshes.vertex(capVc, cx, cy, cz).setColor(28, 6, 18, 240).setUv(0.5f, 0.5f)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(cnx, cny, cnz);

            Meshes.vertex(capVc, s[3], s[4], s[5]).setColor(44, 10, 26, 235).setUv(0.5f, 0.5f)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(-cnx, -cny, -cnz);
            Meshes.vertex(capVc, s[0], s[1], s[2]).setColor(44, 10, 26, 235).setUv(0.5f, 0.5f)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(-cnx, -cny, -cnz);
            Meshes.vertex(capVc, cx, cy, cz).setColor(28, 6, 18, 240).setUv(0.5f, 0.5f)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(-cnx, -cny, -cnz);
            Meshes.vertex(capVc, cx, cy, cz).setColor(28, 6, 18, 240).setUv(0.5f, 0.5f)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(-cnx, -cny, -cnz);
        }

        // Thin glowing katana-sear rim extruded slightly along cut normal
        float ox = cnx * 0.025f;
        float oy = cny * 0.025f;
        float oz = cnz * 0.025f;
        VertexConsumer rimVc = bufferSource.getBuffer(RenderType.lightning());
        for (float[] s : segments) {
            Meshes.vertex(rimVc, s[0], s[1], s[2]).setColor(255, 190, 255, 220);
            Meshes.vertex(rimVc, s[3], s[4], s[5]).setColor(255, 190, 255, 220);
            Meshes.vertex(rimVc, s[3] + ox, s[4] + oy, s[5] + oz).setColor(255, 255, 255, 190);
            Meshes.vertex(rimVc, s[0] + ox, s[1] + oy, s[2] + oz).setColor(255, 255, 255, 190);
        }
    }
}

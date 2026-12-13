package com.abovethememe.client.render;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.block.MinedEntityBlockEntity;
import com.abovethememe.config.ClientConfig;
import com.abovethememe.core.conceptknife.EntityBlockMiningHandler;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.MinedEntityBlockItem;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public class MinedEntityBlockRenderer implements BlockEntityRenderer<MinedEntityBlockEntity> {

    private static final int MAX_CACHED_ENTITIES = 64;
    private static final Map<String, Entity> ENTITY_CACHE = new LinkedHashMap<>(MAX_CACHED_ENTITIES, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Entity> eldest) {
            return size() > MAX_CACHED_ENTITIES;
        }
    };
    private static ClientLevel cachedLevel = null;
    private static int renderDepth = 0;

    public MinedEntityBlockRenderer(BlockEntityRendererProvider.Context ctx) {
    }

    @Override
    public boolean shouldRenderOffScreen(MinedEntityBlockEntity be) {
        return be.getModelScale() > 1.05f;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public void render(MinedEntityBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        poseStack.pushPose();
        try {
            var offset = be.slideOffset(partialTick);
            poseStack.translate(offset.x, offset.y, offset.z);
            renderEntityBlockModel(
                    poseStack, buffer, packedLight, packedOverlay,
                    be.getEntityType(), be.getPlayerName(), be.getPlayerUuid(),
                    be.getMimicBlockId(), be.getAppearanceNbt(), be.getFacingYaw(),
                    be.getPoseIndex(), be.getPlayerArmorNbt(),
                    be.isShowBase(), be.getModelScale(), be.getYOffset(), be.getPlayerMainHandNbt()
            );
        } finally {
            poseStack.popPose();
        }
    }

    public static void renderEntityBlockModel(
            PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay,
            String entityType, String playerName, @Nullable UUID playerUuid,
            String mimicBlockId, @Nullable CompoundTag appearanceNbt, float facingYaw) {
        renderEntityBlockModel(
                poseStack, buffer, packedLight, packedOverlay,
                entityType, playerName, playerUuid, mimicBlockId, appearanceNbt, facingYaw, 0, null, true, 1.0f, 0.0f, null
        );
    }

    public static void renderEntityBlockModel(
            PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay,
            String entityType, String playerName, @Nullable UUID playerUuid,
            String mimicBlockId, @Nullable CompoundTag appearanceNbt, float facingYaw,
            int poseIndex, @Nullable ListTag playerArmorNbt) {
        renderEntityBlockModel(
                poseStack, buffer, packedLight, packedOverlay,
                entityType, playerName, playerUuid, mimicBlockId, appearanceNbt, facingYaw,
                poseIndex, playerArmorNbt, true, 1.0f, 0.0f, null
        );
    }

    public static void renderEntityBlockModel(
            PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay,
            String entityType, String playerName, @Nullable UUID playerUuid,
            String mimicBlockId, @Nullable CompoundTag appearanceNbt, float facingYaw,
            int poseIndex, @Nullable ListTag playerArmorNbt,
            boolean showBase, float modelScale) {
        renderEntityBlockModel(
                poseStack, buffer, packedLight, packedOverlay,
                entityType, playerName, playerUuid, mimicBlockId, appearanceNbt, facingYaw,
                poseIndex, playerArmorNbt, showBase, modelScale, 0.0f, null
        );
    }

    public static void renderEntityBlockModel(
            PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay,
            String entityType, String playerName, @Nullable UUID playerUuid,
            String mimicBlockId, @Nullable CompoundTag appearanceNbt, float facingYaw,
            int poseIndex, @Nullable ListTag playerArmorNbt,
            boolean showBase, float modelScale,
            float yOffset, @Nullable CompoundTag playerMainHandNbt) {
        if (renderDepth > 0) {
            return;
        }
        renderDepth++;
        try {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;

        boolean renderBase = showBase && !(ClientConfig.SPEC.isLoaded() && ClientConfig.HIDE_MINED_ENTITY_BASE.get());

        // 1. Render mimic block plinth base at the bottom of the 1x1x1 block space (unless hidden)
        if (renderBase) {
            BlockState mimicState = EntityBlockMiningHandler.resolveMimicState(mimicBlockId);
            poseStack.pushPose();
            try {
                poseStack.scale(1.0f, 0.12f, 1.0f);
                mc.getBlockRenderer().renderSingleBlock(mimicState, poseStack, buffer, packedLight, packedOverlay);
            } catch (Throwable ignored) {
            } finally {
                poseStack.popPose();
            }
        }

        if (level == null) {
            return;
        }
        if (cachedLevel != level) {
            ENTITY_CACHE.clear();
            cachedLevel = level;
        }

        Entity renderTarget = resolveRenderEntity(mc, level, entityType, playerName, playerUuid, appearanceNbt);
        if (renderTarget == null) {
            return;
        }

        float maxDim = Math.max(0.6f, Math.max(renderTarget.getBbWidth(), renderTarget.getBbHeight()));
        float fitScale = Math.min(0.84f, 0.86f / maxDim);

        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        boolean prevShadow = mc.options.entityShadows().get();

        float savedYaw = renderTarget.getYRot();
        float savedYawO = renderTarget.yRotO;
        float savedPitch = renderTarget.getXRot();
        float savedPitchO = renderTarget.xRotO;
        float savedBody = 0f, savedBodyO = 0f, savedHead = 0f, savedHeadO = 0f, savedSwing = 0f, savedSwingO = 0f;
        Pose savedPose = renderTarget.getPose();
        boolean savedShift = renderTarget.isShiftKeyDown();
        if (renderTarget instanceof LivingEntity liv) {
            savedBody = liv.yBodyRot;
            savedBodyO = liv.yBodyRotO;
            savedHead = liv.yHeadRot;
            savedHeadO = liv.yHeadRotO;
            savedSwing = liv.attackAnim;
            savedSwingO = liv.oAttackAnim;
            liv.yBodyRot = 0.0f;
            liv.yBodyRotO = 0.0f;
            liv.yHeadRot = 0.0f;
            liv.yHeadRotO = 0.0f;
            if (poseIndex == 1) {
                liv.attackAnim = 0.55f;
                liv.oAttackAnim = 0.55f;
            } else if (poseIndex == 3) {
                liv.attackAnim = 0.35f;
                liv.oAttackAnim = 0.35f;
            } else {
                liv.attackAnim = 0.0f;
                liv.oAttackAnim = 0.0f;
            }
        }
        renderTarget.setYRot(0.0f);
        renderTarget.yRotO = 0.0f;
        if (poseIndex == 2) {
            renderTarget.setPose(Pose.CROUCHING);
            renderTarget.setShiftKeyDown(true);
            renderTarget.setXRot(0.0f);
            renderTarget.xRotO = 0.0f;
        } else if (poseIndex == 3) {
            renderTarget.setPose(Pose.STANDING);
            renderTarget.setShiftKeyDown(false);
            renderTarget.setXRot(-22.0f);
            renderTarget.xRotO = -22.0f;
        } else {
            renderTarget.setPose(Pose.STANDING);
            renderTarget.setShiftKeyDown(false);
            renderTarget.setXRot(0.0f);
            renderTarget.xRotO = 0.0f;
        }

        boolean appliedArmor = false;
        boolean appliedMainHand = false;
        EquipmentSlot[] armorSlots = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
        if (renderTarget instanceof RemotePlayer rp) {
            if (playerArmorNbt != null && !playerArmorNbt.isEmpty()) {
                appliedArmor = true;
                for (int i = 0; i < armorSlots.length && i < playerArmorNbt.size(); i++) {
                    try {
                        rp.setItemSlot(armorSlots[i], StackData.load(playerArmorNbt.getCompound(i)));
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (playerMainHandNbt != null && !playerMainHandNbt.isEmpty()) {
                try {
                    ItemStack mh = StackData.load(playerMainHandNbt);
                    if (!mh.isEmpty() && !(mh.getItem() instanceof MinedEntityBlockItem)) {
                        rp.setItemSlot(EquipmentSlot.MAINHAND, mh);
                        appliedMainHand = true;
                    }
                } catch (Throwable ignored) {
                }
            }
        }

        float effectiveScale = fitScale * Mth.clamp(modelScale, 0.25f, 4.0f);
        double baseYOffset = (renderBase ? 0.12 : 0.0) + Mth.clamp(yOffset, -0.5f, 1.0f);

        poseStack.pushPose();
        try {
            poseStack.translate(0.5, baseYOffset, 0.5);
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - facingYaw));
            poseStack.scale(effectiveScale, effectiveScale, effectiveScale);
            PoseStack renderPose = new PoseStack();
            renderPose.last().pose().set(poseStack.last().pose());
            renderPose.last().normal().set(poseStack.last().normal());
            dispatcher.setRenderShadow(false);
            dispatcher.render(renderTarget, 0.0, 0.0, 0.0, 0.0f, 1.0f, renderPose, buffer, packedLight);
        } catch (Throwable ignored) {
            // Safe fallback on any exotic modded entity renderer edge cases
        } finally {
            if (appliedArmor && renderTarget instanceof RemotePlayer rp) {
                for (EquipmentSlot slot : armorSlots) {
                    rp.setItemSlot(slot, ItemStack.EMPTY);
                }
            }
            if (appliedMainHand && renderTarget instanceof RemotePlayer rp) {
                rp.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
            }
            dispatcher.setRenderShadow(prevShadow);
            poseStack.popPose();
            renderTarget.setPose(savedPose);
            renderTarget.setShiftKeyDown(savedShift);
            renderTarget.setYRot(savedYaw);
            renderTarget.yRotO = savedYawO;
            renderTarget.setXRot(savedPitch);
            renderTarget.xRotO = savedPitchO;
            if (renderTarget instanceof LivingEntity liv) {
                liv.yBodyRot = savedBody;
                liv.yBodyRotO = savedBodyO;
                liv.yHeadRot = savedHead;
                liv.yHeadRotO = savedHeadO;
                liv.attackAnim = savedSwing;
                liv.oAttackAnim = savedSwingO;
            }
        }
        } finally {
            renderDepth--;
        }
    }

    @Nullable
    private static Entity resolveRenderEntity(Minecraft mc, ClientLevel level, String entityType,
                                              String playerName, @Nullable UUID playerUuid,
                                              @Nullable CompoundTag appearanceNbt) {
        if ("minecraft:player".equals(entityType) || entityType == null || entityType.isEmpty()) {
            boolean isLocalPlayer = mc.player != null
                    && ((playerUuid == null && (playerName == null || playerName.isEmpty()
                            || playerName.equals(mc.player.getGameProfile().getName())))
                        || (playerUuid != null && playerUuid.equals(mc.player.getUUID())));
            String pName = isLocalPlayer
                    ? mc.player.getGameProfile().getName()
                    : ((playerName == null || playerName.isEmpty()) ? "Steve" : playerName);
            UUID uid = isLocalPlayer
                    ? mc.player.getUUID()
                    : (playerUuid != null ? playerUuid : UUID.nameUUIDFromBytes(pName.getBytes()));
            GameProfile profile = isLocalPlayer ? mc.player.getGameProfile() : new GameProfile(uid, pName);
            String cacheKey = "player:" + uid + ":" + pName;
            return ENTITY_CACHE.computeIfAbsent(cacheKey, k -> new RemotePlayer(level, profile));
        }

        if (NativeMobMechanicEngine.isUnsafeWitherStormInternalEntity(entityType)) {
            return ENTITY_CACHE.computeIfAbsent("safe_proxy:" + entityType, k -> {
                try {
                    return EntityType.WITHER.create(level);
                } catch (Throwable ignored) {
                    return null;
                }
            });
        }
        String cacheKey = entityType + ":" + (appearanceNbt != null ? Objects.hashCode(appearanceNbt) : 0);
        return ENTITY_CACHE.computeIfAbsent(cacheKey, k -> {
            ResourceLocation rl = ResourceLocation.tryParse(entityType);
            EntityType<?> type = rl != null ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(rl).orElse(null) : null;
            if (type == null) {
                return null;
            }
            try {
                Entity created = type.create(level);
                if (created != null && appearanceNbt != null && !appearanceNbt.isEmpty()) {
                    try {
                        CompoundTag base = new CompoundTag();
                        created.saveWithoutId(base);
                        for (String key : appearanceNbt.getAllKeys()) {
                            var val = appearanceNbt.get(key);
                            if (val == null) {
                                continue;
                            }
                            if ("ForgeData".equals(key) && val instanceof CompoundTag srcForge) {
                                CompoundTag dstForge = base.contains("ForgeData", net.minecraft.nbt.Tag.TAG_COMPOUND)
                                        ? base.getCompound("ForgeData").copy() : new CompoundTag();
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
                        created.load(base);
                    } catch (Throwable ignored) {
                    }
                    created.refreshDimensions();
                    syncPrevProgressFields(created);
                }
                return created;
            } catch (Throwable ignored) {
                return null;
            }
        });
    }

    public static void syncPrevProgressFields(@Nullable Entity entity) {
        if (entity == null) {
            return;
        }
        Class<?> cls = entity.getClass();
        while (cls != null && cls != Entity.class && cls != Object.class) {
            for (Field prevField : cls.getDeclaredFields()) {
                String name = prevField.getName();
                if (prevField.getType() != float.class || !name.startsWith("prev") || name.length() <= 4) {
                    continue;
                }
                String curName = Character.toLowerCase(name.charAt(4)) + name.substring(5);
                Field curField = findFloatField(entity.getClass(), curName);
                if (curField != null) {
                    try {
                        prevField.setAccessible(true);
                        curField.setAccessible(true);
                        prevField.setFloat(entity, curField.getFloat(entity));
                    } catch (Throwable ignored) {
                    }
                }
            }
            cls = cls.getSuperclass();
        }
    }

    @Nullable
    private static Field findFloatField(Class<?> leafClass, String name) {
        Class<?> c = leafClass;
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                if (f.getType() == float.class) {
                    return f;
                }
            } catch (NoSuchFieldException ignored) {
            }
            c = c.getSuperclass();
        }
        return null;
    }

    public static void clearClientCache() {
        ENTITY_CACHE.clear();
        cachedLevel = null;
        renderDepth = 0;
    }

    @net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
    public static class ClientCleanup {
        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            clearClientCache();
        }

        @SubscribeEvent
        public static void onLevelUnload(LevelEvent.Unload event) {
            if (event.getLevel() instanceof net.minecraft.world.level.Level lvl && lvl.isClientSide) {
                clearClientCache();
            }
        }
    }
    @Override public net.minecraft.world.phys.AABB getRenderBoundingBox(MinedEntityBlockEntity entity) {
        return entity.getRenderBoundingBox();
    }
}

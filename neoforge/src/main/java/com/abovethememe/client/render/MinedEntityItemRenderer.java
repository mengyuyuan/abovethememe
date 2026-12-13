package com.abovethememe.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

public final class MinedEntityItemRenderer extends BlockEntityWithoutLevelRenderer {

    private static MinedEntityItemRenderer instance;

    private MinedEntityItemRenderer(BlockEntityRenderDispatcher dispatcher, EntityModelSet models) {
        super(dispatcher, models);
    }

    public static MinedEntityItemRenderer getInstance() {
        if (instance == null) {
            Minecraft mc = Minecraft.getInstance();
            instance = new MinedEntityItemRenderer(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels());
        }
        return instance;
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext displayContext, PoseStack poseStack,
                             MultiBufferSource buffer, int packedLight, int packedOverlay) {
        CompoundTag bet = com.abovethememe.port.StackData.blockEntityData(stack);
        String entityType = "minecraft:player";
        String playerName = "";
        UUID playerUuid = null;
        String mimicBlockId = "minecraft:stone";
        CompoundTag appearanceNbt = null;
        ListTag playerArmorNbt = null;
        CompoundTag playerMainHandNbt = null;
        int poseIndex = 0;
        float yaw = 0.0f;
        boolean showBase = true;
        float rawScale = 1.0f;
        if (bet != null) {
            if (bet.contains("entityType") && !bet.getString("entityType").isEmpty()) {
                entityType = bet.getString("entityType");
            }
            playerName = bet.getString("playerName");
            if (bet.hasUUID("playerUuid")) {
                playerUuid = bet.getUUID("playerUuid");
            }
            if (bet.contains("mimicBlockId") && !bet.getString("mimicBlockId").isEmpty()) {
                mimicBlockId = bet.getString("mimicBlockId");
            }
            if (bet.contains("appearanceNbt")) {
                appearanceNbt = bet.getCompound("appearanceNbt");
            }
            if (bet.contains("playerArmorNbt", Tag.TAG_LIST)) {
                playerArmorNbt = bet.getList("playerArmorNbt", Tag.TAG_COMPOUND);
            }
            if (bet.contains("playerMainHandNbt", Tag.TAG_COMPOUND)) {
                playerMainHandNbt = bet.getCompound("playerMainHandNbt");
            }
            poseIndex = bet.getInt("poseIndex");
            yaw = bet.getFloat("facingYaw");
            showBase = !bet.contains("showBase") || bet.getBoolean("showBase");
            rawScale = bet.contains("modelScale") ? bet.getFloat("modelScale") : 1.0f;
        }
        float previewScale = Mth.clamp(rawScale, 0.45f, 1.35f);
        MinedEntityBlockRenderer.renderEntityBlockModel(
                poseStack, buffer, packedLight, packedOverlay,
                entityType, playerName, playerUuid, mimicBlockId, appearanceNbt, yaw, poseIndex, playerArmorNbt,
                showBase, previewScale, 0.0f, playerMainHandNbt
        );
    }
}

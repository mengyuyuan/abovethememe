package com.abovethememe.client.render;

import com.abovethememe.core.conceptknife.BorrowedEquipment;
import com.abovethememe.core.conceptknife.FlightInheritance;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ElytraModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.QuadrupedModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.List;

/** Present the original source to the renderer that owns its animation and texture. */
public final class BorrowedFlightLayers {
    private static final ResourceLocation ELYTRA = ResourceLocation.fromNamespaceAndPath("minecraft", "textures/entity/elytra.png");
    private static final ResourceLocation INFINITY_ITEM = ResourceLocation.fromNamespaceAndPath("avaritia", "infinity_elytra");
    private static final ResourceLocation INFINITY_TEXTURE = ResourceLocation.fromNamespaceAndPath("avaritia", "textures/entity/infinity_elytra.png");

    private final ElytraModel<LivingEntity> wings =
            new ElytraModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.ELYTRA));

    @Nullable
    public static BorrowedEquipment view(RenderLayer<?, ?> layer, Entity entity) {
        if (!(entity instanceof LivingEntity owner) || (!(owner instanceof Player) && !owner.isFallFlying())) return null;
        var source = FlightInheritance.visual(owner);
        if (source.isEmpty()) return null;

        // InfinityElytraLayer and Spore's CustomArmorLayer are independent of
        // vanilla's layers. Keep unrelated layers and real equipment untouched.
        String name = layer.getClass().getSimpleName();
        boolean flightLayer = layer instanceof ElytraLayer<?, ?> || name.endsWith("ElytraLayer")
                || name.endsWith("WingLayer") || name.endsWith("WingsLayer") || name.endsWith("GliderLayer");
        boolean armorLayer = source.getItem() instanceof ArmorItem
                && (layer instanceof HumanoidArmorLayer<?, ?, ?> || name.endsWith("CustomArmorLayer")
                || name.endsWith("ChestplateLayer"));
        boolean cape = layer instanceof CapeLayer && source.is(Items.ELYTRA);
        if (!flightLayer && !armorLayer && !cape) return null;
        return BorrowedEquipment.open(owner, BorrowedEquipment.index(owner, EquipmentSlot.CHEST), source);
    }

    /** Only these two sources actually use the baked vanilla wing mesh. Avaritia's
     * own layer handles players exclusively. Leave other modded models to their layers. */
    @Nullable
    public static ResourceLocation mobTexture(ItemStack source, List<? extends RenderLayer<?, ?>> layers) {
        if (source.isEmpty()) return null;
        if (source.is(Items.ELYTRA)) {
            for (var layer : layers) if (layer instanceof ElytraLayer<?, ?>) return null;
            return ELYTRA;
        }
        return INFINITY_ITEM.equals(ForgeRegistries.ITEMS.getKey(source.getItem())) ? INFINITY_TEXTURE : null;
    }

    public void draw(LivingEntity owner, EntityModel<?> parent, ItemStack source, ResourceLocation texture,
                     float partial, PoseStack pose, MultiBufferSource buffer, int light) {
        pose.pushPose();
        try {
            // LivingEntityRenderer leaves the feet at model Y=1.501. For a horizontal
            // torso the wing roots sit above the shoulders and trail toward the tail.
            if (parent instanceof HumanoidModel<?> humanoid) {
                humanoid.body.translateAndRotate(pose);
                pose.translate(0.0F, 0.0F, 0.125F);
                wings.young = parent.young;
            } else {
                var size = owner.getDimensions(Pose.STANDING);
                boolean horizontal = parent instanceof QuadrupedModel<?> || parent instanceof HorseModel<?>
                        || size.width >= size.height * 0.75F;
                if (horizontal) {
                    pose.translate(0, 1.501F - size.height * 0.91F, -size.width * 0.18F);
                    pose.mulPose(Axis.XP.rotationDegrees(90.0F));
                } else {
                    pose.translate(0, 1.501F - size.height * 0.83F, size.width * 0.23F);
                }
                float scale = Mth.clamp(size.width * 0.8F + size.height * 0.24F, 0.35F, 2.5F);
                pose.scale(scale, scale, scale);
                wings.young = false;
            }
            wings.setupAnim(owner, 0, 0, owner.tickCount + partial, 0, 0);
            var vertices = ItemRenderer.getArmorFoilBuffer(buffer, RenderType.armorCutoutNoCull(texture),
                    false, source.hasFoil());
            wings.renderToBuffer(pose, vertices, light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        } finally {
            pose.popPose();
        }
    }
}

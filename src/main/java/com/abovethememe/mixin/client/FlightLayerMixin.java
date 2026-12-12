package com.abovethememe.mixin.client;

import com.abovethememe.client.render.BorrowedFlightLayers;
import com.abovethememe.core.conceptknife.FlightInheritance;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(LivingEntityRenderer.class)
public abstract class FlightLayerMixin<T extends LivingEntity, M extends EntityModel<T>> {
    @Unique private static final String ABOVE_RENDER = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @Shadow protected M model;
    @Shadow @Final protected List<RenderLayer<T, M>> layers;

    // Renderers are recreated when resource packs reload, as are these baked wings.
    @Unique private BorrowedFlightLayers abovethememe$mobWings;

    @WrapOperation(method = ABOVE_RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/layers/RenderLayer;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Entity;FFFFFF)V"))
    private void abovethememe$drawFlightLayer(RenderLayer<?, ?> layer, PoseStack pose, MultiBufferSource buffer,
                                               int light, Entity entity, float swing, float amount, float partial,
                                               float age, float yaw, float pitch, Operation<Void> original) {
        try (var view = BorrowedFlightLayers.view(layer, entity)) {
            original.call(layer, pose, buffer, light, entity, swing, amount, partial, age, yaw, pitch);
        }
    }

    @Inject(method = ABOVE_RENDER, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
    private void abovethememe$drawMobWings(T wearer, float yaw, float partial, PoseStack pose,
                                          MultiBufferSource buffer, int light, CallbackInfo ci) {
        if (wearer instanceof Player || !wearer.isFallFlying() || wearer.isSpectator()) return;
        var source = FlightInheritance.visual(wearer);
        var texture = BorrowedFlightLayers.mobTexture(source, layers);
        if (texture == null) return;
        if (abovethememe$mobWings == null) abovethememe$mobWings = new BorrowedFlightLayers();
        abovethememe$mobWings.draw(wearer, model, source, texture, partial, pose, buffer, light);
    }
}

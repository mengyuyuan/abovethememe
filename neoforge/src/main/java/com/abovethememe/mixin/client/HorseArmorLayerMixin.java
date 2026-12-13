package com.abovethememe.mixin.client;

import com.abovethememe.core.conceptknife.BorrowedEquipment;
import com.abovethememe.core.conceptknife.MountArmor;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.Horse;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(LivingEntityRenderer.class)
public abstract class HorseArmorLayerMixin {
    // Vanilla's dyed layer calls Horse.getArmor(), while mod layers such as Spore
    // read CHEST directly. The same source must be visible to all layers for one draw.
    @WrapMethod(method="render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V")
    private void abovethememe$horseLayers(LivingEntity wearer,float yaw,float partial,PoseStack pose,
                                          MultiBufferSource buffers,int light,Operation<Void> original) {
        if (wearer instanceof Horse horse) {
            var host=horse.getBodyArmorItem();
            var armor=MountArmor.effective(host);
            if (armor!=host) {
                try (var view=BorrowedEquipment.open(horse,BorrowedEquipment.index(horse,EquipmentSlot.CHEST),armor)) {
                    original.call(wearer,yaw,partial,pose,buffers,light);
                }
                return;
            }
        }
        original.call(wearer,yaw,partial,pose,buffers,light);
    }
}

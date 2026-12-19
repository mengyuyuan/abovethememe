package com.abovethememe.fabric.mixin;

import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.NativeMeal;
import com.abovethememe.fabric.Meals;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.consume_effects.ConsumeEffect;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Consumable.class)
abstract class ConsumableMixin {
    @ModifyExpressionValue(method="onConsume",at=@At(value="FIELD",
        target="Lnet/minecraft/world/item/component/Consumable;onConsumeEffects:Ljava/util/List;"))
    private List<ConsumeEffect> oob$filter(List<ConsumeEffect> actions, Level level, LivingEntity user, ItemStack stack) {
        return ItemMechanicInspector.hasSeveredFoodEffects(stack)
                ? Meals.filter(actions,ItemMechanicInspector.getSeveredFoodEffectIndices(stack)) : actions;
    }

    @Inject(method="onConsume",at=@At(value="INVOKE",
        target="Lnet/minecraft/world/item/ItemStack;consume(ILnet/minecraft/world/entity/LivingEntity;)V"))
    private void oob$grafts(Level level,LivingEntity user,ItemStack stack,CallbackInfoReturnable<ItemStack> ci) {
        if (!level.isClientSide() && !ConceptItemGrafting.getGraftedEffectSpecs(stack).isEmpty())
            ConceptItemGrafting.applyAllGraftedEffectsOnConsume(level,user,stack);
    }

    @ModifyExpressionValue(method="emitParticlesAndSounds",at=@At(value="FIELD",
        target="Lnet/minecraft/world/item/component/Consumable;sound:Lnet/minecraft/core/Holder;"))
    private Holder<SoundEvent> oob$mealSound(Holder<SoundEvent> sound,RandomSource random,LivingEntity user,
                                             ItemStack stack,int count) {
        var nativeMeal=NativeMeal.preview(stack).get(DataComponents.CONSUMABLE);
        return nativeMeal==null ? sound : nativeMeal.sound();
    }
}

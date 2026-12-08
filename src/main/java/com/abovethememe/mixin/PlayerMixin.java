package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.HudConceptHandler;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.ModMechanicSeverHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerMixin {

    @Shadow
    public abstract void startFallFlying();

    @Inject(method = "tryToStartFallFlying", at = @At("HEAD"), cancellable = true)
    private void abovethememe$conceptElytraStart(CallbackInfoReturnable<Boolean> cir) {
        Player self = (Player) (Object) this;
        if (!self.onGround() && !self.isFallFlying() && !self.isInWater() && !self.hasEffect(MobEffects.LEVITATION)) {
            if (ModMechanicSeverHandler.hasActiveSkillOrGrafted(self, "skill:elytra")) {
                this.startFallFlying();
                cir.setReturnValue(true);
                return;
            }
            if (ModMechanicSeverHandler.isSeveredElytra(self.getItemBySlot(EquipmentSlot.CHEST))) {
                cir.setReturnValue(false);
            }
        }
    }

    @Inject(method = "causeFoodExhaustion", at = @At("HEAD"), cancellable = true)
    private void abovethememe$freezeExhaustionWhenHungerSevered(float exhaustion, CallbackInfo ci) {
        if (HudConceptHandler.isHungerSevered((Player) (Object) this)) {
            ci.cancel();
        }
    }

    @WrapOperation(
            method = "tick",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;stillValid(Lnet/minecraft/world/entity/player/Player;)Z")
    )
    private boolean abovethememe$wrapProxiedStillValid(AbstractContainerMenu menu, Player player, Operation<Boolean> original) {
        if (BlockUiGraftManager.isProxiedMenuInstance(player, menu)) {
            return BlockUiGraftManager.isProxiedAnchorValid(player);
        }
        return original.call(menu, player);
    }

    @WrapOperation(
            method = "attack",
            at = @At(value = "INVOKE", target = "Lnet/minecraftforge/common/ForgeHooks;onPlayerAttackTarget(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;)Z", remap = false),
            require = 0
    )
    private boolean abovethememe$bypassSeveredLeftClickEntity(Player player, Entity target, Operation<Boolean> original) {
        if (ItemMechanicInspector.isSpecialSevered(player.getMainHandItem())) {
            if (!MinecraftForge.EVENT_BUS.post(new AttackEntityEvent(player, target))) {
                if (!ConceptItemGrafting.isInItemPowerProxy()
                        && ConceptItemGrafting.hasGraftedItemPower(player.getMainHandItem())
                        && ConceptItemGrafting.executeGraftedLeftClickEntity(player, target, player.getMainHandItem())) {
                    return false;
                }
                return true;
            }
            return false;
        }
        if (!ConceptItemGrafting.isInItemPowerProxy()
                && ConceptItemGrafting.hasGraftedItemPower(player.getMainHandItem())) {
            if (!original.call(player, target)) {
                return false;
            }
            return !ConceptItemGrafting.executeGraftedLeftClickEntity(player, target, player.getMainHandItem());
        }
        return original.call(player, target);
    }

    @WrapOperation(
            method = "attack",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z")
    )
    private boolean abovethememe$bypassModDamageCapAndInvuln(Entity target, DamageSource source, float amount, Operation<Boolean> original) {
        if (!target.level().isClientSide) {
            LivingEntity resolved = com.abovethememe.util.EntityUtils.unwrapLiving(target);
            if (resolved != null && ModMechanicSeverHandler.shouldBypassSubclassDamageCap(resolved)) {
                return ModMechanicSeverHandler.executeDamageCapBypassHit(
                        resolved, source, amount, () -> original.call(target, source, amount));
            }
        }
        return original.call(target, source, amount);
    }
}

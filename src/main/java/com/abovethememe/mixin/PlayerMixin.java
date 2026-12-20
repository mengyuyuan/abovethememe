package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.EnchantmentInheritance;
import com.abovethememe.core.conceptknife.HitEffects;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.HudConceptHandler;
import com.abovethememe.core.conceptknife.InPlaceReviveHelper;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.ModMechanicSeverHandler;
import com.abovethememe.core.conceptknife.PlayerMeleeSkill;
import com.abovethememe.core.kindness.KindnessDamageGuard;
import com.abovethememe.registry.ModDamageTypes;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.abovethememe.core.longji.InchStrike;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Mixin(Player.class)
public abstract class PlayerMixin {
    @org.spongepowered.asm.mixin.Unique private float oob$lastWrittenScale = 1;

    @Inject(method="tick", at=@At("HEAD"))
    private void oob$resizeAfterSync(CallbackInfo ci) {
        var player = (Player)(Object)this;
        float scale = com.abovethememe.core.authorbrush.WrittenMotion.scale(player);
        if (scale != oob$lastWrittenScale) {
            oob$lastWrittenScale = scale;
            player.refreshDimensions();
        }
    }

    @ModifyArg(method="attack", at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getDamageBonus(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/MobType;)F"),index=0)
    private ItemStack abovethememe$enchantedTool(ItemStack stack) {
        return EnchantmentInheritance.tool((Player)(Object)this,stack,true);
    }


    @Inject(method = "actuallyHurt", at = @At("HEAD"), cancellable = true)
    private void abovethememe$blockPlayerDesktopWalkAndKindnessHurt(DamageSource source, float amount, CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (self.level() == null || self.level().isClientSide) {
            return;
        }
        if (SeveredCapabilityProvider.get(self).map(c -> c.getDesktopWalkTicks() > 0).orElse(false)) {
            ci.cancel();
            return;
        }
        if (source.typeHolder().unwrapKey().map(k -> k.equals(ModDamageTypes.OVER_KINDNESS)).orElse(false)) {
            return;
        }
        if (KindnessDamageGuard.isKindnessAttacker(source.getEntity(), source.getDirectEntity())) {
            KindnessCapabilityProvider.get(self).ifPresent(cap -> cap.setProtectHurtUntilTick(self.level().getGameTime() + 2));
            ci.cancel();
        }
    }

    @WrapOperation(method="tryToStartFallFlying", at=@At(value="INVOKE",remap=false,
            target="Lnet/minecraft/world/item/ItemStack;canElytraFly(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private boolean abovethememe$conceptElytraStart(ItemStack chest, LivingEntity pilot, Operation<Boolean> op) {
        return op.call(chest,pilot) || com.abovethememe.core.conceptknife.FlightInheritance.select(pilot)!=null;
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

    // Sample the requested value before Player.hurt scales it for difficulty.
    @WrapMethod(method="hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z")
    private boolean above$directUseDamage(DamageSource source,float amount,Operation<Boolean> original) {
        return HitEffects.damage((Player)(Object)this,source,amount,()->original.call(source,amount));
    }

    @WrapMethod(method = "attack")
    private void abovethememe$observePlayerMelee(Entity target, Operation<Void> original) {
        PlayerMeleeSkill.observe((Player) (Object) this, target, () -> original.call(target));
    }

    // Leave Forge's item left-click callback and concept interactions intact.
    @Inject(method = "attack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isAttackable()Z"), cancellable = true)
    private void abovethememe$checkPlayerMelee(Entity target, CallbackInfo ci) {
        if (PlayerMeleeSkill.disabled((Player) (Object) this)) ci.cancel();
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
    private boolean abovethememe$bypassModDamageCapAndInvuln(Entity target, DamageSource source, float amount,
            Operation<Boolean> original, @Share("inchHit") LocalRef<InchStrike.Pending> hit) {
        if (target == null || target.level() == null) return false;
        if (target.level().isClientSide) return original.call(target, source, amount);
        LivingEntity resolved = com.abovethememe.util.EntityUtils.unwrapLiving(target);
        var pending=InchStrike.begin((Player)(Object)this,target,resolved,source);
        boolean applied=resolved!=null && ModMechanicSeverHandler.shouldBypassSubclassDamageCap(resolved)
                ? ModMechanicSeverHandler.executeDamageCapBypassHit(
                        resolved,source,amount,()->original.call(target,source,amount))
                : original.call(target,source,amount);
        if(applied && pending!=null) hit.set(pending);
        return applied;
    }

    @Inject(method="attack",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/player/Player;crit(Lnet/minecraft/world/entity/Entity;)V"))
    private void above$inchCritical(Entity target,CallbackInfo ci,@Share("inchCrit") LocalBooleanRef critical) {
        critical.set(true);
    }

    @Inject(method="attack",at=@At("RETURN"))
    private void above$inchImpact(Entity target,CallbackInfo ci,
            @Share("inchHit") LocalRef<InchStrike.Pending> hit,@Share("inchCrit") LocalBooleanRef critical) {
        if(hit.get()!=null) hit.get().confirm(critical.get());
    }

    @Inject(method = "findRespawnPositionAndUseSpawnBlock", at = @At("HEAD"), cancellable = true)
    private static void abovethememe$forceInPlaceReviveSpot(
            ServerLevel level, BlockPos pos, float angle, boolean forced, boolean alive,
            CallbackInfoReturnable<Optional<Vec3>> cir) {
        Vec3 inPlace = InPlaceReviveHelper.getPendingInPlacePos();
        if (inPlace != null) {
            cir.setReturnValue(Optional.of(inPlace));
        }
    }
}

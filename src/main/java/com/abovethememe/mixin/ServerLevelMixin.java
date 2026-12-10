package com.abovethememe.mixin;

import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import com.abovethememe.core.conceptknife.WorldConceptSavedData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {

    @Shadow
    protected abstract void tickPassenger(Entity vehicle, Entity passenger);

    @Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
    private void abovethememe$timeFreezeEntity(Entity entity, CallbackInfo ci) {
        abovethememe$handleTimeStopTick(entity, ci);
        if (ci.isCancelled() && !entity.getPassengers().isEmpty()) {
            abovethememe$forwardServerPlayerPassengers(entity);
        }
    }

    @Inject(method = "tickPassenger", at = @At("HEAD"), cancellable = true)
    private void abovethememe$timeFreezePassenger(Entity vehicle, Entity passenger, CallbackInfo ci) {
        abovethememe$handleTimeStopTick(passenger, ci);
        if (ci.isCancelled() && !passenger.getPassengers().isEmpty()) {
            abovethememe$forwardServerPlayerPassengers(passenger);
        }
    }

    private void abovethememe$forwardServerPlayerPassengers(Entity vehicle) {
        for (Entity p : new java.util.ArrayList<>(vehicle.getPassengers())) {
            if (p instanceof ServerPlayer) {
                this.tickPassenger(vehicle, p);
            } else if (!p.getPassengers().isEmpty() && abovethememe$hasServerPlayerDescendant(p)) {
                this.tickPassenger(vehicle, p);
            }
        }
    }

    private static boolean abovethememe$hasServerPlayerDescendant(Entity root) {
        for (Entity child : root.getPassengers()) {
            if (child instanceof ServerPlayer || abovethememe$hasServerPlayerDescendant(child)) {
                return true;
            }
        }
        return false;
    }

    private void abovethememe$handleTimeStopTick(Entity entity, CallbackInfo ci) {
        ServerLevel sl = (ServerLevel) (Object) this;
        if (!(entity instanceof LivingEntity)) {
            if (!WorldConceptSavedData.hasActiveTimeStopZones()) {
                if (entity.getPersistentData().getBoolean(WorldConceptHandler.TAG_TS_SUSPENDED)) {
                    WorldConceptHandler.thawNonLivingIfSuspended(entity);
                }
                return;
            }
            if (entity.isAlive() && WorldConceptHandler.isInsideActiveTimeStop(sl, entity)) {
                WorldConceptHandler.suspendEntityInTimeStop(entity);
                ci.cancel();
                return;
            }
            if (entity.getPersistentData().getBoolean(WorldConceptHandler.TAG_TS_SUSPENDED)) {
                WorldConceptHandler.thawNonLivingIfSuspended(entity);
            }
            return;
        }
        if (entity instanceof LivingEntity living && !(living instanceof ServerPlayer) && living.isAlive()) {
            ISeveredCapability cap = SeveredCapabilityProvider.get(living).orElse(null);
            if (cap == null || cap.getTimeFreezeTicks() <= 0) {
                return;
            }
            int next = cap.getTimeFreezeTicks() - 1;
            cap.setTimeFreezeTicks(next);
            if (next == 0) {
                WorldConceptHandler.detonateTimeStopBurst(sl, living, cap);
                ConceptKnifeDispatcher.syncAndPersist(living, cap);
                if (!living.isAlive()) {
                    ci.cancel();
                }
            } else {
                ci.cancel();
            }
        }
    }
}

package com.abovethememe.capability.sever;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.EntityConceptRulesHandler;
import com.abovethememe.core.conceptknife.HudConceptHandler;
import com.abovethememe.core.conceptknife.MiningGrants;
import com.abovethememe.core.conceptknife.ModMechanicSeverHandler;
import com.abovethememe.core.conceptknife.SharedDesktopRoomManager;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import com.abovethememe.core.conceptknife.WorldConceptSavedData;
import com.abovethememe.item.SeveredHealthBarItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public class SeveredCapabilityEvents {

    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof LivingEntity living && !living.getCapability(SeveredCapabilityProvider.CAPABILITY).isPresent()) {
            SeveredCapabilityProvider provider = new SeveredCapabilityProvider();
            CompoundTag mirror = living.getPersistentData().getCompound("abovethememe:severed");
            if (!mirror.isEmpty()) {
                provider.deserializeNBT(mirror);
            }
            event.addCapability(SeveredCapabilityProvider.ID, provider);
            event.addListener(provider::invalidate);
        }
    }

    @SubscribeEvent
    public static void onLivingJoin(EntityJoinLevelEvent event) {
        // Player login, dimension changes and respawns restore their own modifiers below.
        if (event.getLevel().isClientSide || !(event.getEntity() instanceof LivingEntity living)
                || living instanceof Player) return;
        SeveredCapabilityProvider.get(living).ifPresent(cap ->
                ConceptKnifeDispatcher.reapplyHealthBarCut(living, cap));
    }

    /** A new body neither owes the old body's queued damage nor inherits its wounds. */
    public static void clearPreviousBodyDamage(ISeveredCapability cap) {
        cap.setDelayedBurstDamage(0.0f);
        cap.setTimeFreezeTicks(0);
        cap.setZoneFreezeTicks(0);
        cap.setHalfDeadTicks(0);
        cap.setNoGravityOverrideTicks(0);
        cap.setBypassDamageCapUntilTick(0);
        cap.setSliceHalfSign(0);
        cap.setSplitDepth(0);
        cap.setMaxHealthCutFactor(1.0);
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        event.getOriginal().reviveCaps();
        try {
            SeveredCapabilityProvider.get(event.getOriginal()).ifPresent(oldCap ->
                    SeveredCapabilityProvider.get(event.getEntity()).ifPresent(newCap -> {
                        newCap.copyFrom(oldCap);
                        if (event.isWasDeath()) {
                            clearPreviousBodyDamage(newCap);
                            newCap.setDesktopWalkTicks(0);
                            newCap.setPhaseWalkTicks(0);
                            newCap.setLiquidSolidifyTicks(0);
                            newCap.setSeveredJsonMask(0);
                            newCap.setEntityMineProgress(0.0f);
                            newCap.setStarvationDrainTicks(0);
                            newCap.setDrySuffocateTicks(0);
                            newCap.getSeveredKeys().remove(com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.KEY_MINED_AS_BLOCK);
                            newCap.getSeveredKeys().remove(com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.KEY_BUCKETED_LIQUID);
                            newCap.getSeveredKeys().remove(com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager.KEY_CAPTIVE_LOCKED);
                            newCap.getSeveredKeys().remove(EntityConceptRulesHandler.KEY_SEVERED_ATTACK);
                            newCap.getSeveredKeys().remove(EntityConceptRulesHandler.KEY_SEVERED_DEFENSE);
                            newCap.getSeveredKeys().remove(EntityConceptRulesHandler.KEY_SEVERED_INVULN);
                        }
                        SeveredCapabilityProvider.syncToPersistentData(event.getEntity(), newCap);
                    })
            );
            CompoundTag oldPd = event.getOriginal().getPersistentData();
            CompoundTag newPd = event.getEntity().getPersistentData();
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
                com.abovethememe.core.conceptknife.ActionInheritance.restore(player,oldPd);
                MiningGrants.restore(oldPd,newPd);
            }
            if (oldPd.getBoolean("abovethememe:keep_knife_respawn")) {
                newPd.putBoolean("abovethememe:keep_knife_respawn", true);
            }
            if (oldPd.contains("abovethememe:kept_blade_stacks", net.minecraft.nbt.Tag.TAG_LIST)) {
                newPd.put("abovethememe:kept_blade_stacks",
                        oldPd.getList("abovethememe:kept_blade_stacks", net.minecraft.nbt.Tag.TAG_COMPOUND).copy());
            }
            for (String beaconKey : new String[]{
                    "abovethememe:beacon_levels",
                    "abovethememe:beacon_primary",
                    "abovethememe:beacon_secondary"
            }) {
                if (oldPd.contains(beaconKey, net.minecraft.nbt.Tag.TAG_INT)) {
                    newPd.putInt(beaconKey, oldPd.getInt(beaconKey));
                }
            }
            AttributeInstance oldHp = event.getOriginal().getAttribute(Attributes.MAX_HEALTH);
            AttributeInstance newHp = event.getEntity().getAttribute(Attributes.MAX_HEALTH);
            if (oldHp != null && newHp != null) {
                if (oldHp.getBaseValue() != oldHp.getAttribute().getDefaultValue()) {
                    newHp.setBaseValue(oldHp.getBaseValue());
                }
                AttributeModifier bonusMod = oldHp.getModifier(SeveredHealthBarItem.BONUS_HP_UUID);
                if (bonusMod != null) {
                    newHp.removeModifier(SeveredHealthBarItem.BONUS_HP_UUID);
                    newHp.addPermanentModifier(new AttributeModifier(
                            SeveredHealthBarItem.BONUS_HP_UUID,
                            bonusMod.getName(),
                            bonusMod.getAmount(),
                            bonusMod.getOperation()));
                }
            }
            ModMechanicSeverHandler.refreshPermanentBorrowedAttributes(event.getEntity());
            ConceptKnifeDispatcher.reapplySeveredTransientAttributes(event.getEntity());
            SeveredCapabilityProvider.get(event.getEntity()).ifPresent(c ->
                    EntityConceptRulesHandler.refreshScaleAttributes(event.getEntity(), c.getCustomScaleFactor()));
            if (event.isWasDeath()) {
                event.getEntity().setHealth(event.getEntity().getMaxHealth());
            }
        } finally {
            event.getOriginal().invalidateCaps();
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) {
            boolean walking = SeveredCapabilityProvider.get(sp).map(c -> c.getDesktopWalkTicks() > 0).orElse(false);
            if (walking || sp.getPersistentData().contains("abovethememe:desktop_anchor_x")
                    || sp.getPersistentData().hasUUID("abovethememe:desktop_anchor_rift")) {
                ConceptKnifeDispatcher.forceExitDesktopWalk(sp, true);
            }
            WorldConceptHandler.clearTimeStopPlayerTags(sp.getPersistentData());
            if (HudConceptHandler.isGameModeSevered(sp)) HudConceptHandler.enforceModeCut(sp);
            var pendingUnlocks = WorldConceptSavedData.get(sp.getServer()).consumePendingHudUnlocks(sp.getUUID());
            if (!pendingUnlocks.isEmpty()) {
                SeveredCapabilityProvider.get(sp).ifPresent(c -> {
                    if (pendingUnlocks.contains(HudConceptHandler.KEY_HUD_GAMEMODE)) HudConceptHandler.forgetModeCut(sp);
                    if (c.getSeveredKeys().removeAll(pendingUnlocks)) {
                        SeveredCapabilityProvider.syncToPersistentData(sp, c);
                    }
                });
            }
            WorldConceptSavedData.syncToPlayer(sp);
        }
        ModMechanicSeverHandler.refreshPermanentBorrowedAttributes(event.getEntity());
        ConceptKnifeDispatcher.reapplySeveredTransientAttributes(event.getEntity());
        SeveredCapabilityProvider.get(event.getEntity()).ifPresent(c -> {
            EntityConceptRulesHandler.refreshScaleAttributes(event.getEntity(), c.getCustomScaleFactor());
            if (c.hasSeveredKey("bio:" + EntityConceptRulesHandler.BIO_VOICE)) {
                event.getEntity().setSilent(true);
            }
        });
        event.getEntity().refreshDimensions();
        ConceptKnifeDispatcher.syncSever(event.getEntity());
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) {
            WorldConceptHandler.clearTimeStopPlayerTags(sp.getPersistentData());
            WorldConceptSavedData.syncToPlayer(sp);
        }
        ModMechanicSeverHandler.refreshPermanentBorrowedAttributes(event.getEntity());
        ConceptKnifeDispatcher.reapplySeveredTransientAttributes(event.getEntity());
        SeveredCapabilityProvider.get(event.getEntity()).ifPresent(c -> {
            EntityConceptRulesHandler.refreshScaleAttributes(event.getEntity(), c.getCustomScaleFactor());
            if (c.hasSeveredKey("bio:" + EntityConceptRulesHandler.BIO_VOICE)) {
                event.getEntity().setSilent(true);
            }
        });
        event.getEntity().refreshDimensions();
        ConceptKnifeDispatcher.syncSever(event.getEntity());
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp) {
            if (SharedDesktopRoomManager.getRemoteVisitorCount(sp.getUUID()) > 0) {
                SharedDesktopRoomManager.onHostLoggedOut(sp);
            }
            boolean walking = SeveredCapabilityProvider.get(sp).map(c -> c.getDesktopWalkTicks() > 0).orElse(false);
            if (walking || SharedDesktopRoomManager.getRoomHost(sp.getUUID()) != null) {
                ConceptKnifeDispatcher.forceExitDesktopWalk(sp, true);
            }
            WorldConceptSavedData.syncToPlayer(sp);
        }
        ModMechanicSeverHandler.refreshPermanentBorrowedAttributes(event.getEntity());
        ConceptKnifeDispatcher.reapplySeveredTransientAttributes(event.getEntity());
        SeveredCapabilityProvider.get(event.getEntity()).ifPresent(c -> {
            EntityConceptRulesHandler.refreshScaleAttributes(event.getEntity(), c.getCustomScaleFactor());
            if (c.hasSeveredKey("bio:" + EntityConceptRulesHandler.BIO_VOICE)) {
                event.getEntity().setSilent(true);
            }
        });
        event.getEntity().refreshDimensions();
        ConceptKnifeDispatcher.syncSever(event.getEntity());
    }

    @Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class ModBusEvents {
        @SubscribeEvent
        public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
            event.register(ISeveredCapability.class);
        }
    }
}

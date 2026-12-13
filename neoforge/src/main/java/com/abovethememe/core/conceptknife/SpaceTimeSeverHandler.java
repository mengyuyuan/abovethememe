package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.item.SeveredHealthBarItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.SkyTearSyncPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public class SpaceTimeSeverHandler {
    private static final UUID HALF_DEAD_HP_UUID = UUID.fromString("e2412c0a-3a94-41d5-b5a4-0f32b6f19901");
    public static final UUID PLAYER_ZERO_G_UUID = UUID.fromString("e2412c0a-3a94-41d5-b5a4-0f32b6f19902");

    public static class SkyTearZone {
        public final ResourceKey<Level> dimension;
        public final Vec3 center;
        public final boolean sunMode;
        public int remainingTicks;

        public SkyTearZone(ResourceKey<Level> dimension, Vec3 center, boolean sunMode, int remainingTicks) {
            this.dimension = dimension;
            this.center = center;
            this.sunMode = sunMode;
            this.remainingTicks = remainingTicks;
        }
    }

    public static class SilenceZone {
        public final ResourceKey<Level> dimension;
        public final Vec3 center;
        public int remainingTicks;

        public SilenceZone(ResourceKey<Level> dimension, Vec3 center, int remainingTicks) {
            this.dimension = dimension;
            this.center = center;
            this.remainingTicks = remainingTicks;
        }
    }

    private static final List<SkyTearZone> SKY_TEARS = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final List<SilenceZone> SILENCE_ZONES = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void addSkyTear(ServerLevel level, Vec3 center, boolean sunMode) {
        if (SKY_TEARS.size() >= 32) {
            SKY_TEARS.remove(0);
        }
        SKY_TEARS.add(new SkyTearZone(level.dimension(), center, sunMode, 400)); // 20s
        String dimId = level.dimension().location().toString();
        for (ServerPlayer sp : level.players()) {
            if (sp.position().distanceToSqr(center) <= 96.0 * 96.0) {
                ModNetwork.sendToPlayer(sp, new SkyTearSyncPacket(center.x, center.y, center.z, sunMode, 400, dimId));
            }
        }
    }

    public static void addSilenceZone(ServerLevel level, Vec3 center) {
        if (SILENCE_ZONES.size() >= 32) {
            SILENCE_ZONES.remove(0);
        }
        SILENCE_ZONES.add(new SilenceZone(level.dimension(), center, 200)); // 10s
    }

    public static int getActiveSkyTearCount() {
        return SKY_TEARS.size();
    }

    public static int getActiveSilenceZoneCount() {
        return SILENCE_ZONES.size();
    }

    public static void tickZones(@javax.annotation.Nullable net.minecraft.server.MinecraftServer server) {
        if (server == null) {
            return;
        }
        // Tick sky tear zones (CopyOnWriteArrayList cannot use Iterator.remove())
        SKY_TEARS.removeIf(zone -> {
            zone.remainingTicks--;
            ServerLevel level = server.getLevel(zone.dimension);
            if (level != null && zone.remainingTicks % 10 == 0) {
                if (zone.sunMode) {
                    AABB box = new AABB(zone.center.x - 16, zone.center.y - 8, zone.center.z - 16,
                            zone.center.x + 16, zone.center.y + 16, zone.center.z + 16);
                    for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box)) {
                        if (e.getType().is(net.minecraft.tags.EntityTypeTags.UNDEAD) && e.isAlive()) {
                            e.igniteForSeconds(4);
                        }
                    }
                    level.sendParticles(ParticleTypes.END_ROD, zone.center.x, zone.center.y + 10.0, zone.center.z, 6, 6.0, 0.5, 6.0, 0.01);
                } else {
                    level.sendParticles(ParticleTypes.PORTAL, zone.center.x, zone.center.y + 10.0, zone.center.z, 8, 6.0, 0.5, 6.0, 0.02);
                }
            }
            return zone.remainingTicks <= 0;
        });

        // Tick silence zones
        SILENCE_ZONES.removeIf(zone -> {
            zone.remainingTicks--;
            return zone.remainingTicks <= 0;
        });
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!event.getEntity().level().isClientSide) {
            SeveredCapabilityProvider.get(event.getEntity()).ifPresent(cap -> cap.getSnapshotHistory().clear());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        SKY_TEARS.clear();
        SILENCE_ZONES.clear();
    }

    public static boolean isPlayerInDesktopWalk(@javax.annotation.Nullable Player player) {
        if (!(player instanceof ServerPlayer sp)) {
            return false;
        }
        return SeveredCapabilityProvider.get(sp).map(c -> c.getDesktopWalkTicks() > 0).orElse(false);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDesktopWalkAttack(AttackEntityEvent event) {
        if (!event.getEntity().level().isClientSide && isPlayerInDesktopWalk(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDesktopWalkLeftBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (!event.getLevel().isClientSide() && isPlayerInDesktopWalk(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDesktopWalkRightBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide() && isPlayerInDesktopWalk(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDesktopWalkRightItem(PlayerInteractEvent.RightClickItem event) {
        if (!event.getLevel().isClientSide() && isPlayerInDesktopWalk(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDesktopWalkInteractEntity(PlayerInteractEvent.EntityInteract event) {
        if (!event.getLevel().isClientSide() && isPlayerInDesktopWalk(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDesktopWalkBreakBlock(BlockEvent.BreakEvent event) {
        if (!event.getLevel().isClientSide() && isPlayerInDesktopWalk(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDesktopWalkPlaceBlock(BlockEvent.EntityPlaceEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Player p && isPlayerInDesktopWalk(p)) {
            event.setCanceled(true);
        }
    }

    public static boolean rewindPlayerTwoSeconds(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || !(player.level() instanceof ServerLevel sl)) {
            return false;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(player).orElse(null);
        if (cap == null) {
            return false;
        }
        long now = sl.getGameTime();
        if (now < cap.getRewindCooldownEndTick()) {
            long rem = (cap.getRewindCooldownEndTick() - now + 19) / 20;
            player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".concept_knife.cooldown", rem)
                    .withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        ISeveredCapability.PlayerSnapshot oldest = cap.getSnapshotHistory().peekFirst();
        String curDim = sl.dimension().location().toString();
        if (oldest == null || (oldest.dimension() != null && !oldest.dimension().isEmpty() && !curDim.equals(oldest.dimension()))) {
            return false;
        }
        player.teleportTo(sl, oldest.x(), oldest.y(), oldest.z(), oldest.yRot(), oldest.xRot());
        player.setHealth(Math.max(player.getHealth(), oldest.health()));
        player.getFoodData().setFoodLevel(Math.max(player.getFoodData().getFoodLevel(), oldest.foodLevel()));
        player.fallDistance = 0.0f;
        cap.getSnapshotHistory().clear();
        ConceptKnifeDispatcher.severPlayerUiCurseAndCooldown(player);

        cap.setRewindCooldownEndTick(now + ServerConfig.TIME_REWIND_COOLDOWN_SEC.get() * 20L);
        SeveredCapabilityProvider.syncToPersistentData(player, cap);
        sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(), 25, 0.5, 0.8, 0.5, 0.08);
        sl.playSound(null, player.blockPosition(), SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.PLAYERS, 1.0f, 1.5f);
        player.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".concept_knife.rewind")
                .withStyle(ChatFormatting.AQUA), true);
        return true;
    }

    @SubscribeEvent
    public static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        tickZones(event.getServer());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onVanillaGameEvent(VanillaGameEvent event) {
        if (SILENCE_ZONES.isEmpty() || event.getLevel().isClientSide) {
            return;
        }
        ResourceKey<Level> dim = event.getLevel().dimension();
        Vec3 pos = event.getEventPosition();
        for (SilenceZone zone : SILENCE_ZONES) {
            if (zone.dimension.equals(dim) && zone.center.distanceToSqr(pos) <= 16.0 * 16.0) {
                event.setCanceled(true);
                return;
            }
        }
    }

    @SubscribeEvent
    public static void onLivingTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity entity = Port.living(event);
        if (entity.level().isClientSide || !(entity.level() instanceof ServerLevel sl)) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(entity).orElse(null);
        if (cap == null) {
            return;
        }

        if (entity instanceof ServerPlayer sp && cap.getTimeFreezeTicks() > 0) {
            int next = cap.tickTimeFreeze();
            net.minecraft.nbt.CompoundTag pd = sp.getPersistentData();
            if (next == 0) {
                pd.remove("abovethememe:single_tf_active");
                pd.remove("abovethememe:single_tf_px");
                pd.remove("abovethememe:single_tf_py");
                pd.remove("abovethememe:single_tf_pz");
                WorldConceptHandler.detonateTimeStopBurst(sl, sp, cap);
                SeveredCapabilityProvider.syncToPersistentData(sp, cap);
                ConceptKnifeDispatcher.syncSever(sp);
            } else {
                if (!WorldConceptHandler.isInsideActiveTimeStop(sl, sp) && !sp.isPassenger()) {
                    if (!pd.getBoolean("abovethememe:single_tf_active")) {
                        pd.putBoolean("abovethememe:single_tf_active", true);
                        pd.putDouble("abovethememe:single_tf_px", sp.getX());
                        pd.putDouble("abovethememe:single_tf_py", sp.getY());
                        pd.putDouble("abovethememe:single_tf_pz", sp.getZ());
                    } else {
                        double px = pd.getDouble("abovethememe:single_tf_px");
                        double py = pd.getDouble("abovethememe:single_tf_py");
                        double pz = pd.getDouble("abovethememe:single_tf_pz");
                        if (sp.distanceToSqr(px, py, pz) > 0.01) {
                            if (sp.connection != null && !(sp instanceof net.neoforged.neoforge.common.util.FakePlayer)) {
                                sp.connection.teleport(px, py, pz, sp.getYRot(), sp.getXRot());
                            } else {
                                sp.moveTo(px, py, pz, sp.getYRot(), sp.getXRot());
                            }
                        }
                    }
                }
                sp.setDeltaMovement(0.0, 0.0, 0.0);
                sp.fallDistance = 0.0f;
                sp.hurtMarked = true;
            }
        } else if (entity instanceof ServerPlayer sp && sp.getPersistentData().getBoolean("abovethememe:single_tf_active")) {
            net.minecraft.nbt.CompoundTag pd = sp.getPersistentData();
            pd.remove("abovethememe:single_tf_active");
            pd.remove("abovethememe:single_tf_px");
            pd.remove("abovethememe:single_tf_py");
            pd.remove("abovethememe:single_tf_pz");
        }

        if (cap.getNoGravityOverrideTicks() > 0) {
            cap.setNoGravityOverrideTicks(cap.getNoGravityOverrideTicks() - 1);
            if (cap.getNoGravityOverrideTicks() > 0 && !entity.isNoGravity()) {
                entity.addDeltaMovement(new Vec3(0.0, 0.04, 0.0));
                entity.hurtMarked = true;
            }
        }

        // Real TRAIT_ATTRIBUTES paralysis on victim: stop horizontal motion & modded nav on mobs
        if (cap.hasSeveredTrait(ISeveredCapability.TRAIT_ATTRIBUTES) && !(entity instanceof Player)) {
            Vec3 vel = entity.getDeltaMovement();
            entity.setDeltaMovement(0.0, vel.y, 0.0);
            if (entity instanceof Mob mob) {
                mob.getNavigation().stop();
            }
        }

        // Real TRAIT_AI_GOALS paralysis on victim: scrub aggro & halt pathfinding on mobs, or stun/slow players
        if (cap.hasSeveredTrait(ISeveredCapability.TRAIT_AI_GOALS)) {
            if (entity instanceof Mob mob) {
                mob.setTarget(null);
                mob.getNavigation().stop();
                var brain = mob.getBrain();
                brain.eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.ATTACK_TARGET);
                brain.eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.ANGRY_AT);
                brain.eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.NEAREST_ATTACKABLE);
                Vec3 vel = mob.getDeltaMovement();
                mob.setDeltaMovement(vel.x * 0.15, vel.y, vel.z * 0.15);
                if ((entity.tickCount + entity.getId()) % 12 == 0) {
                    sl.sendParticles(ParticleTypes.ENCHANT, mob.getX(), mob.getY() + mob.getBbHeight() + 0.15, mob.getZ(),
                            3, 0.25, 0.1, 0.25, 0.02);
                }
            } else if (entity instanceof ServerPlayer sp && !sp.isSpectator()) {
                sp.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 40, 4, true, false));
                Vec3 vel = sp.getDeltaMovement();
                sp.setDeltaMovement(vel.x * 0.15, vel.y, vel.z * 0.15);
                sp.hurtMarked = true;
                if ((sp.tickCount + sp.getId()) % 12 == 0) {
                    sl.sendParticles(ParticleTypes.ENCHANT, sp.getX(), sp.getY() + sp.getBbHeight() + 0.15, sp.getZ(),
                            3, 0.25, 0.1, 0.25, 0.02);
                }
            }
        }

        boolean isCorpse = com.abovethememe.util.EntityUtils.isModelDeadCorpse(entity);
        if (isCorpse) {
            if (cap.hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS)
                    || cap.hasBorrowedTrait(ISeveredCapability.TRAIT_PHYSICS)) {
                entity.setNoGravity(true);
                boolean airAtFeet = sl.isEmptyBlock(net.minecraft.core.BlockPos.containing(
                        entity.getBlockX(), entity.getBoundingBox().minY, entity.getBlockZ()));
                entity.move(net.minecraft.world.entity.MoverType.SELF, new Vec3(0.0, airAtFeet ? 0.26 : 0.08, 0.0));
                Vec3 v = entity.getDeltaMovement();
                entity.setDeltaMovement(v.x, 0.06, v.z);
                entity.hurtMarked = true;
            } else if (NativeMobMechanicEngine.hasBioPassiveOrGrafted(entity, cap, EntityConceptRulesHandler.BIO_HEAVY_GRAVITY)) {
                entity.setNoGravity(false);
                entity.move(net.minecraft.world.entity.MoverType.SELF, new Vec3(0.0, -0.35, 0.0));
                entity.hurtMarked = true;
            }
        } else {
            // Real TRAIT_PHYSICS disruption on victim: flying mobs plummet, grounded mobs float upward, players enter zero-G drift (or lose flight)!
            if (entity instanceof Player pl) {
                AttributeInstance grav = entity.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.GRAVITY);
                if (cap.hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS)) {
                    if (pl.getPersistentData().getBoolean("abovethememe:severed_flight")) {
                        if (grav != null && Port.getModifier(grav, PLAYER_ZERO_G_UUID) != null) {
                            Port.removeModifier(grav, PLAYER_ZERO_G_UUID);
                        }
                        if (!pl.isSpectator() && !pl.onGround()) {
                            pl.addDeltaMovement(new Vec3(0.0, -0.18, 0.0));
                            pl.hurtMarked = true;
                        }
                    } else {
                        if (grav != null && Port.getModifier(grav, PLAYER_ZERO_G_UUID) == null) {
                            grav.addTransientModifier(Port.modifier(
                                    PLAYER_ZERO_G_UUID, "Concept Knife ZeroG", -0.92, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                        }
                        entity.fallDistance = 0.0f;
                        if (!entity.isShiftKeyDown() && !entity.onGround()) {
                            entity.addDeltaMovement(new Vec3(0.0, 0.022, 0.0));
                            entity.hurtMarked = true;
                        }
                    }
                } else if (grav != null && Port.getModifier(grav, PLAYER_ZERO_G_UUID) != null) {
                    Port.removeModifier(grav, PLAYER_ZERO_G_UUID);
                }
            } else if (cap.hasSeveredTrait(ISeveredCapability.TRAIT_PHYSICS)) {
                if (entity instanceof Mob mob && mob.isNoGravity()) {
                    mob.setNoGravity(false);
                }
                boolean isFlier = entity instanceof FlyingMob
                        || entity.getAttributes().hasAttribute(Attributes.FLYING_SPEED);
                if (isFlier) {
                    entity.addDeltaMovement(new Vec3(0.0, -0.22, 0.0));
                } else {
                    entity.addDeltaMovement(new Vec3(0.0, 0.045, 0.0));
                }
            }

            if (NativeMobMechanicEngine.hasBioPassiveOrGrafted(entity, cap, EntityConceptRulesHandler.BIO_HEAVY_GRAVITY)) {
                entity.setNoGravity(false);
                entity.removeEffect(net.minecraft.world.effect.MobEffects.LEVITATION);
                if (entity instanceof FlyingMob || entity.getAttributes().hasAttribute(Attributes.FLYING_SPEED) || !entity.onGround()) {
                    entity.addDeltaMovement(new Vec3(0.0, -0.18, 0.0));
                    entity.hurtMarked = true;
                }
                if (entity instanceof Player p && !p.isSpectator() && p.getAbilities().flying) {
                    p.getAbilities().flying = false;
                    p.onUpdateAbilities();
                }
            }
        }

        // Piercing fire/lava damage when TRAIT_IMMUNITIES is severed (burns through fireImmune(), Creative, and damage-capped bosses)
        if (cap.hasSeveredTrait(ISeveredCapability.TRAIT_IMMUNITIES)
                && !(entity instanceof Player p && p.isSpectator())
                && (entity.tickCount + entity.getId()) % 10 == 0) {
            boolean inLava = entity.isInLava();
            if (entity.getRemainingFireTicks() > 0 || inLava) {
                float burnDmg = inLava ? 4.0f : 1.0f;
                net.minecraft.world.damagesource.DamageSource burnSrc = inLava ? sl.damageSources().lava() : sl.damageSources().onFire();
                ModMechanicSeverHandler.executeConceptBypassHit(
                        entity, burnSrc, burnDmg,
                        () -> entity.hurt(burnSrc, burnDmg), true);
                sl.sendParticles(ParticleTypes.FLAME, entity.getX(), entity.getY() + entity.getBbHeight() * 0.5, entity.getZ(), 4, 0.25, 0.25, 0.25, 0.02);
            }
        }

        boolean hadDisguise = cap.hasBorrowedTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE);
        boolean hadLiquid = LivingLiquefactionHandler.isActivelyLiquefied(cap);
        cap.tickBorrowedTraits();
        if (hadDisguise && !cap.hasBorrowedTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE)) {
            cap.setBorrowedDisguiseEntityId("");
            cap.setBorrowedDisguiseNbt(new net.minecraft.nbt.CompoundTag());
            entity.refreshDimensions();
            SeveredCapabilityProvider.syncToPersistentData(entity, cap);
            ConceptKnifeDispatcher.syncSever(entity);
        } else if (hadLiquid && !LivingLiquefactionHandler.isActivelyLiquefied(cap)) {
            entity.refreshDimensions();
            SeveredCapabilityProvider.syncToPersistentData(entity, cap);
            ConceptKnifeDispatcher.syncSever(entity);
        }

        if (!(entity instanceof ServerPlayer)) {
            if (entity.getPersistentData().contains(SeveredHealthBarItem.TAG_EXPIRE_TICK)) {
                entity.getPersistentData().remove(SeveredHealthBarItem.TAG_EXPIRE_TICK);
            }
        }
        if (entity instanceof ServerPlayer player) {
            cap.pushSnapshot(new ISeveredCapability.PlayerSnapshot(
                    player.getX(), player.getY(), player.getZ(),
                    player.getHealth(), player.getFoodData().getFoodLevel(),
                    player.getYRot(), player.getXRot(),
                    sl.dimension().location().toString()
            ));

            if (player.getPersistentData().contains(SeveredHealthBarItem.TAG_EXPIRE_TICK)) {
                player.getPersistentData().remove(SeveredHealthBarItem.TAG_EXPIRE_TICK);
            }

            // Manage temporary borrowed JSON stats expiration
            long armorExpire = player.getPersistentData().getLong(JsonTraitPaperItem.TAG_ARMOR_EXPIRE);
            if (armorExpire > 0 && sl.getGameTime() >= armorExpire) {
                player.getPersistentData().remove(JsonTraitPaperItem.TAG_ARMOR_EXPIRE);
                AttributeInstance armor = player.getAttribute(Attributes.ARMOR);
                if (armor != null) {
                    Port.removeModifier(armor, JsonTraitPaperItem.BORROWED_ARMOR_UUID);
                }
                AttributeInstance atk = player.getAttribute(Attributes.ATTACK_DAMAGE);
                if (atk != null) {
                    Port.removeModifier(atk, JsonTraitPaperItem.BORROWED_ATK_UUID);
                }
                AttributeInstance spd = player.getAttribute(Attributes.MOVEMENT_SPEED);
                if (spd != null) {
                    Port.removeModifier(spd, JsonTraitPaperItem.BORROWED_SPEED_UUID);
                }
            }

            // Manage Desktop Walk anchor lock & countdown
            if (cap.getDesktopWalkTicks() > 0) {
                if (player.getPersistentData().contains("abovethememe:desktop_anchor_x")) {
                    String anchorDim = player.getPersistentData().getString("abovethememe:desktop_anchor_dim");
                    if (anchorDim.isEmpty() || anchorDim.equals(sl.dimension().location().toString())) {
                        double ax = player.getPersistentData().getDouble("abovethememe:desktop_anchor_x");
                        double ay = player.getPersistentData().getDouble("abovethememe:desktop_anchor_y");
                        double az = player.getPersistentData().getDouble("abovethememe:desktop_anchor_z");
                        if (player.distanceToSqr(ax, ay, az) > 2.25) {
                            player.teleportTo(sl, ax, ay, az, player.getYRot(), player.getXRot());
                        }
                    }
                }
                player.setInvisible(true);
                player.setDeltaMovement(Vec3.ZERO);
                player.fallDistance = 0.0f;
                player.invulnerableTime = Math.max(player.invulnerableTime, 40);
                if (cap.getDesktopWalkTicks() < 100_000_000) {
                    cap.setDesktopWalkTicks(cap.getDesktopWalkTicks() - 1);
                    if (cap.getDesktopWalkTicks() == 0) {
                        ConceptKnifeDispatcher.forceExitDesktopWalk(player, true);
                    }
                }
            }

            // Manage half-dead state after slashing "You Died!"
            if (cap.getHalfDeadTicks() > 0) {
                cap.setHalfDeadTicks(cap.getHalfDeadTicks() - 1);
                AttributeInstance hp = player.getAttribute(Attributes.MAX_HEALTH);
                if (hp != null && Port.getModifier(hp, HALF_DEAD_HP_UUID) == null) {
                    hp.addTransientModifier(Port.modifier(HALF_DEAD_HP_UUID, "Half Dead Penalty", -0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                }
                if (cap.getHalfDeadTicks() == 0 && hp != null) {
                    Port.removeModifier(hp, HALF_DEAD_HP_UUID);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity attacker = event.getEntity();
        if (attacker.level().isClientSide) {
            return;
        }
        if (SeveredCapabilityProvider.get(attacker).map(c -> c.hasSeveredTrait(ISeveredCapability.TRAIT_AI_GOALS)).orElse(false)) {
            event.setCanceled(true);
            return;
        }
        if (event.getNewAboutToBeSetTarget() instanceof Player targetPlayer) {
            boolean blockTarget = SeveredCapabilityProvider.get(targetPlayer)
                    .map(c -> c.hasBorrowedTrait(ISeveredCapability.TRAIT_AI_GOALS)
                            || (c.hasBorrowedTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE)
                            && attacker.distanceToSqr(targetPlayer) > 16.0))
                    .orElse(false);
            if (blockTarget) {
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onEntitySize(EntityEvent.Size event) {
        if (!(event.getEntity() instanceof Player player) || player.level() == null || player.getInventory() == null) {
            return;
        }
        ISeveredCapability cap = SeveredCapabilityProvider.get(player).orElse(null);
        String disguiseId = (cap != null && cap.hasBorrowedTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE))
                ? cap.getBorrowedDisguiseEntityId() : "";
        if (disguiseId == null || disguiseId.isEmpty()) {
            net.minecraft.nbt.CompoundTag itemDisguise = ConceptItemGrafting.getGraftedDisguiseInfo(player);
            if (itemDisguise != null) {
                disguiseId = itemDisguise.getString(com.abovethememe.item.JsonTraitPaperItem.TAG_ENTITY_TYPE);
            }
        }
        if (disguiseId == null || disguiseId.isEmpty()) {
            return;
        }
        ResourceLocation id = ResourceLocation.tryParse(disguiseId);
        EntityType<?> type = id != null ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null) : null;
        if (type == null) {
            return;
        }
        EntityDimensions dims = type.getDimensions();
        float w = Math.max(0.4f, Math.min(2.2f, dims.width()));
        float h = Math.max(0.5f, Math.min(3.0f, dims.height()));
        event.setNewSize(EntityDimensions.scalable(w, h));
        event.setNewSize(event.getNewSize().withEyeHeight(Math.max(0.35f, h * 0.85f)));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingHurtAttributes(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        if (event.getSource().getEntity() instanceof LivingEntity attacker) {
            if (SeveredCapabilityProvider.get(attacker)
                    .map(c -> c.hasSeveredTrait(ISeveredCapability.TRAIT_ATTRIBUTES))
                    .orElse(false)) {
                event.setAmount(0.0f);
                event.setCanceled(true);
            }
        }
    }
}

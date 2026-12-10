package com.abovethememe.core.bitter;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.bitter.BitterMelancholyCapabilityEvents;
import com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider;
import com.abovethememe.capability.bitter.IBitterMelancholyCapability;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.conceptknife.ModMechanicSeverHandler;
import com.abovethememe.core.sin.SinScoreTracker;
import com.abovethememe.item.BitterPotatoAshItem;
import com.abovethememe.item.BitterPotatoItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.SyncBitterMelancholyPacket;
import com.abovethememe.registry.ModDamageTypes;
import com.abovethememe.registry.ModItems;
import com.abovethememe.world.BitterPotatoWorldData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.item.ItemExpireEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingConversionEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * MEME-004: OOB-Bitter Potato (苦闷马铃薯) anomaly lifecycle manager.
 * - Unkillable: burning, destruction, or consumption regrows it in nearby potato crop roots.
 * - Lethal melancholy: curable via Concept Knife before 100%, strictly irreversible once 100% until death.
 */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class BitterPotatoManager {

    private static final UUID MELANCHOLY_SPEED_UUID = UUID.nameUUIDFromBytes("abovethememe:bitter_speed".getBytes(StandardCharsets.UTF_8));
    private static final UUID MELANCHOLY_ATK_UUID = UUID.nameUUIDFromBytes("abovethememe:bitter_atk".getBytes(StandardCharsets.UTF_8));
    private static final DustParticleOptions ASH_SORROW_DUST = new DustParticleOptions(new Vector3f(0.45f, 0.48f, 0.54f), 0.95f);
    private static boolean suppressRegrowOnContain = false;

    private BitterPotatoManager() {
    }

    public static void withSuppressRegrow(Runnable action) {
        suppressRegrowOnContain = true;
        try {
            action.run();
        } finally {
            suppressRegrowOnContain = false;
        }
    }

    public static boolean isTrulyContained(@Nullable ServerLevel level) {
        return level != null && BitterPotatoWorldData.get(level.getServer()).getState() == BitterPotatoWorldData.PotatoState.CONTAINED;
    }

    public static boolean isSpreadOrContagionBlocked() {
        return com.abovethememe.core.conceptknife.WorldConceptSavedData.isContagionSevered(
                com.abovethememe.core.conceptknife.WorldContagionRuleHandler.KEY_MEME_CONTAGION)
                || com.abovethememe.core.authorbrush.AuthorWorldLawManager.isModInfectionSpreadBlocked();
    }

    public static boolean isWorldContained(@Nullable ServerLevel level) {
        return level != null && (isTrulyContained(level) || isSpreadOrContagionBlocked());
    }

    public static boolean isEligibleTarget(@Nullable LivingEntity entity) {
        if (entity == null || !entity.isAlive() || entity.isRemoved()) {
            return false;
        }
        if ((Entity) entity instanceof PartEntity<?> || SinScoreTracker.isExemptEntity(entity)) {
            return false;
        }
        if (entity instanceof Player p && ServerConfig.EXEMPT_FAKE_PLAYERS.get() && p instanceof FakePlayer) {
            return false;
        }
        return BitterMelancholyCapabilityProvider.get(entity).isPresent();
    }

    public static void syncEntity(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide) {
            return;
        }
        BitterMelancholyCapabilityProvider.get(entity).ifPresent(cap ->
                ModNetwork.sendToTracking(entity, new SyncBitterMelancholyPacket(entity.getId(), cap.serializeNBT()))
        );
    }

    public static void playFaintWeepAt(ServerLevel level, double x, double y, double z, float volume) {
        if (level == null) {
            return;
        }
        level.playSound(null, x, y, z, SoundEvents.CAT_AMBIENT, SoundSource.AMBIENT, volume, 0.56f);
        level.playSound(null, x, y, z, SoundEvents.GHAST_AMBIENT, SoundSource.AMBIENT, volume * 0.65f, 0.62f);
    }

    public static boolean afflictEntity(ServerLevel level, LivingEntity target, float initialProgress) {
        if (level == null || !isEligibleTarget(target)) {
            return false;
        }
        if (target instanceof Player p && p.isSpectator()) {
            return false;
        }
        IBitterMelancholyCapability cap = BitterMelancholyCapabilityProvider.get(target).orElse(null);
        if (cap == null) {
            return false;
        }
        boolean wasAfflicted = cap.isAfflicted();
        cap.setAfflicted(true);
        if (!cap.isFullyTransformed()) {
            cap.setProgress(Math.max(initialProgress, cap.getProgress()));
        }
        BitterMelancholyCapabilityProvider.syncToPersistentData(target, cap);
        syncEntity(target);
        com.abovethememe.core.authorbrush.RealityLogLedger.recordAnomalyEvent(
                level, target, "OOB-BitterPotato", cap.getStage(), cap.getProgress());

        level.sendParticles(ParticleTypes.FALLING_WATER, target.getX(), target.getEyeY(), target.getZ(),
                8, 0.25, 0.18, 0.25, 0.02);
        playFaintWeepAt(level, target.getX(), target.getY() + 1.0, target.getZ(), 0.45f);
        if (!wasAfflicted && target instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".bitter_potato.eaten_sorrow")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        }
        return true;
    }

    public static boolean cureMelancholy(ServerLevel level, LivingEntity entity) {
        if (level == null || entity == null) {
            return false;
        }
        IBitterMelancholyCapability cap = BitterMelancholyCapabilityProvider.get(entity).orElse(null);
        if (cap == null || cap.isFullyTransformed() || (!cap.isAfflicted() && cap.getProgress() <= 0.0f)) {
            return false;
        }
        cap.setAfflicted(false);
        cap.setProgress(0.0f);
        cap.setDespairTicks(0);
        removeMelancholyAttributes(entity);
        BitterMelancholyCapabilityProvider.syncToPersistentData(entity, cap);
        syncEntity(entity);
        return true;
    }

    public static void onEatenBy(ServerLevel level, LivingEntity eater, int cookStage) {
        if (level == null || eater == null) {
            return;
        }
        regrowInNearbyPotatoRoots(level, eater.blockPosition());
        float initial = switch (cookStage) {
            case 2 -> 18.0f;
            case 1 -> 15.0f;
            default -> 12.0f;
        };
        afflictEntity(level, eater, initial);
    }

    public static void handlePotatoItemDestroyed(ServerLevel level, BlockPos origin) {
        handleDestroyedOrBurned(level, origin, true);
    }

    public static void handleDestroyedOrBurned(ServerLevel level, BlockPos origin, boolean ashParticles) {
        if (level == null || suppressRegrowOnContain || isTrulyContained(level)) {
            return;
        }
        BitterPotatoWorldData worldData = BitterPotatoWorldData.get(level.getServer());
        if (worldData.getState() == BitterPotatoWorldData.PotatoState.ACTIVE_ITEM) {
            long delay = isSpreadOrContagionBlocked() ? 400L : 20L;
            worldData.setSeekingRoots(level.getServer().overworld().getGameTime() + delay);
        }
        if (isSpreadOrContagionBlocked()) {
            return;
        }
        if (ashParticles) {
            level.sendParticles(ParticleTypes.ASH, origin.getX() + 0.5, origin.getY() + 0.4, origin.getZ() + 0.5,
                    16, 0.35, 0.25, 0.35, 0.02);
            level.sendParticles(ParticleTypes.SMOKE, origin.getX() + 0.5, origin.getY() + 0.4, origin.getZ() + 0.5,
                    8, 0.25, 0.2, 0.25, 0.02);
            playFaintWeepAt(level, origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5, 0.45f);
        }
        regrowInNearbyPotatoRoots(level, origin);
    }

    public static boolean regrowInNearbyPotatoRoots(ServerLevel level, BlockPos origin) {
        if (level == null || !ServerConfig.BITTER_POTATO_ENABLED.get() || isWorldContained(level)) {
            return false;
        }
        BitterPotatoWorldData worldData = BitterPotatoWorldData.get(level.getServer());
        int radius = ServerConfig.BITTER_POTATO_ROOT_SEARCH_RADIUS.get();
        List<BlockPos> candidates = new ArrayList<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int inner = Math.min(radius, 8);
        outerInner:
        for (int dx = -inner; dx <= inner; dx++) {
            for (int dz = -inner; dz <= inner; dz++) {
                for (int dy = -4; dy <= 4; dy++) {
                    cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                    if (level.isLoaded(cursor) && level.getBlockState(cursor).is(Blocks.POTATOES)) {
                        candidates.add(cursor.immutable());
                        if (candidates.size() >= 16) {
                            break outerInner;
                        }
                    }
                }
            }
        }
        if (candidates.isEmpty() && radius > 8) {
            for (int i = 0; i < 512; i++) {
                int dx = level.random.nextInt(radius * 2 + 1) - radius;
                int dz = level.random.nextInt(radius * 2 + 1) - radius;
                int dy = level.random.nextInt(9) - 4;
                cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                if (level.isLoaded(cursor) && level.getBlockState(cursor).is(Blocks.POTATOES)) {
                    candidates.add(cursor.immutable());
                    if (candidates.size() >= 8) {
                        break;
                    }
                }
            }
        }
        if (!candidates.isEmpty()) {
            BlockPos chosen = candidates.get(level.random.nextInt(candidates.size()));
            worldData.setInfestedRoot(level.dimension().location().toString(), chosen);
            spawnAshTrail(level, Vec3.atCenterOf(origin), Vec3.atCenterOf(chosen));
            return true;
        }
        ServerLevel ow = level.getServer() != null ? level.getServer().overworld() : null;
        worldData.setSeekingRoots((ow != null ? ow.getGameTime() : level.getGameTime()) + 400L);
        return false;
    }

    private static void spawnAshTrail(ServerLevel level, Vec3 from, Vec3 to) {
        int steps = 12;
        for (int i = 0; i <= steps; i++) {
            Vec3 p = from.lerp(to, i / (double) steps);
            level.sendParticles(ASH_SORROW_DUST, p.x, p.y, p.z, 2, 0.08, 0.08, 0.08, 0.01);
        }
    }

    @SubscribeEvent
    public static void onItemSmelted(PlayerEvent.ItemSmeltedEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp
                && sp.level() instanceof ServerLevel sl
                && !event.getSmelting().isEmpty()
                && event.getSmelting().getItem() instanceof BitterPotatoAshItem) {
            event.getSmelting().setCount(0);
            handleDestroyedOrBurned(sl, sp.blockPosition(), true);
            sp.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".bitter_potato.burned_to_ash")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        }
    }

    @SubscribeEvent
    public static void onItemExpire(ItemExpireEvent event) {
        ItemEntity itemEnt = event.getEntity();
        if (itemEnt.level() instanceof ServerLevel sl && itemEnt.getItem().getItem() instanceof BitterPotatoItem) {
            handleDestroyedOrBurned(sl, itemEnt.blockPosition(), true);
        }
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel sl
                && event.getEntity() instanceof ItemEntity itemEnt
                && itemEnt.getItem().getItem() instanceof BitterPotatoItem
                && itemEnt.getRemovalReason() == Entity.RemovalReason.KILLED) {
            handleDestroyedOrBurned(sl, itemEnt.blockPosition(), true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)
                || !ServerConfig.BITTER_POTATO_ENABLED.get()
                || isWorldContained(level)) {
            return;
        }
        BlockState state = event.getState();
        if (!state.is(Blocks.POTATOES)) {
            return;
        }
        BitterPotatoWorldData worldData = BitterPotatoWorldData.get(level.getServer());
        BitterPotatoWorldData.PotatoState st = worldData.getState();
        if (st == BitterPotatoWorldData.PotatoState.CONTAINED || st == BitterPotatoWorldData.PotatoState.ACTIVE_ITEM) {
            return;
        }
        BlockPos broken = event.getPos();
        String dimId = level.dimension().location().toString();
        boolean matchesInfested = st == BitterPotatoWorldData.PotatoState.INFESTED_ROOT
                && worldData.hasRootPos()
                && dimId.equals(worldData.getDimensionId())
                && broken.equals(worldData.getRootPos());
        if (matchesInfested || st == BitterPotatoWorldData.PotatoState.SEEKING_ROOTS) {
            worldData.setActiveItem();
            ItemEntity drop = new ItemEntity(level, broken.getX() + 0.5, broken.getY() + 0.35, broken.getZ() + 0.5,
                    new ItemStack(ModItems.BITTER_POTATO.get()));
            drop.setDefaultPickUpDelay();
            level.addFreshEntity(drop);
            level.sendParticles(ASH_SORROW_DUST, broken.getX() + 0.5, broken.getY() + 0.4, broken.getZ() + 0.5,
                    14, 0.25, 0.2, 0.25, 0.02);
            playFaintWeepAt(level, broken.getX() + 0.5, broken.getY() + 0.4, broken.getZ() + 0.5, 0.55f);
            if (event.getPlayer() instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable(
                        "message." + AboveTheMemeMod.MOD_ID + ".bitter_potato.harvested_from_roots")
                        .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
            }
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !ServerConfig.BITTER_POTATO_ENABLED.get()) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (server == null || server.overworld() == null) {
            return;
        }
        if (server.getTickCount() % 40 != 0) {
            return;
        }
        BitterPotatoWorldData worldData = BitterPotatoWorldData.get(server);
        BitterPotatoWorldData.PotatoState st = worldData.getState();
        if (st == BitterPotatoWorldData.PotatoState.CONTAINED || st == BitterPotatoWorldData.PotatoState.ACTIVE_ITEM) {
            return;
        }
        if (st == BitterPotatoWorldData.PotatoState.INFESTED_ROOT && worldData.hasRootPos()) {
            ResourceLocation dimRl = ResourceLocation.tryParse(worldData.getDimensionId());
            if (dimRl == null) {
                return;
            }
            ServerLevel sl = server.getLevel(ResourceKey.create(Registries.DIMENSION, dimRl));
            if (sl == null) {
                worldData.setSeekingRoots(server.overworld().getGameTime() + 400L);
                return;
            }
            BlockPos rootPos = worldData.getRootPos();
            if (!sl.isLoaded(rootPos)) {
                return;
            }
            if (!sl.getBlockState(rootPos).is(Blocks.POTATOES)) {
                worldData.setActiveItem();
                ItemEntity drop = new ItemEntity(sl, rootPos.getX() + 0.5, rootPos.getY() + 0.35, rootPos.getZ() + 0.5,
                        new ItemStack(ModItems.BITTER_POTATO.get()));
                drop.setDefaultPickUpDelay();
                sl.addFreshEntity(drop);
                return;
            }
            sl.sendParticles(ASH_SORROW_DUST, rootPos.getX() + 0.5, rootPos.getY() + 0.35, rootPos.getZ() + 0.5,
                    3, 0.22, 0.15, 0.22, 0.01);
            if (sl.isNight() && server.getTickCount() % 200 == 0) {
                playFaintWeepAt(sl, rootPos.getX() + 0.5, rootPos.getY() + 0.5, rootPos.getZ() + 0.5, 0.3f);
            }
            return;
        }
        if (st == BitterPotatoWorldData.PotatoState.SEEKING_ROOTS) {
            long gameTime = server.overworld().getGameTime();
            if (gameTime < worldData.getNextScanTick()) {
                return;
            }
            List<ServerPlayer> players = server.getPlayerList().getPlayers();
            if (players.isEmpty()) {
                return;
            }
            ServerPlayer anchor = players.get(server.overworld().random.nextInt(players.size()));
            regrowInNearbyPotatoRoots(anchor.serverLevel(), anchor.blockPosition());
        }
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        if (entity instanceof Player && entity.isAlive()
                && entity.getPersistentData().getBoolean(BitterMelancholyCapabilityEvents.TAG_DIED_OF_MELANCHOLY)) {
            entity.getPersistentData().remove(BitterMelancholyCapabilityEvents.TAG_DIED_OF_MELANCHOLY);
        }
        IBitterMelancholyCapability cap = BitterMelancholyCapabilityProvider.get(entity).orElse(null);
        if (cap == null || (!cap.isAfflicted() && cap.getProgress() <= 0.0f && !cap.isFullyTransformed())) {
            return;
        }

        int idOff = Math.abs(entity.getId());
        if (entity instanceof Player p && p.isSpectator()) {
            removeMelancholyAttributes(entity);
            return;
        }
        if (cap.isAfflicted() && !cap.isFullyTransformed() && !isWorldContained(level)) {
            float step = entity instanceof Player
                    ? (100.0f / Math.max(200, ServerConfig.BITTER_POTATO_PLAYER_TRANSFORM_TICKS.get()))
                    : (100.0f / Math.max(100, ServerConfig.BITTER_POTATO_MOB_TRANSFORM_TICKS.get()));
            int prevStage = cap.getStage();
            double spreadRate = Math.max(0.0, com.abovethememe.core.authorbrush.AuthorWorldLawManager.getInfectionSpreadRate());
            float next = cap.getProgress() + (float) (step * spreadRate);
            cap.setProgress(next);
            int newStage = cap.getStage();
            if (newStage != prevStage || (entity.tickCount + idOff) % 20 == 0) {
                BitterMelancholyCapabilityProvider.syncToPersistentData(entity, cap);
                syncEntity(entity);
            }
            if (newStage != prevStage) {
                com.abovethememe.core.authorbrush.RealityLogLedger.recordAnomalyEvent(
                        level, entity, "OOB-BitterPotato", newStage, cap.getProgress());
            }
            if (newStage != prevStage && entity instanceof ServerPlayer sp) {
                String key = cap.isFullyTransformed()
                        ? "message." + AboveTheMemeMod.MOD_ID + ".bitter_potato.stage_final"
                        : "message." + AboveTheMemeMod.MOD_ID + ".bitter_potato.stage2";
                sp.displayClientMessage(Component.translatable(key).withStyle(
                        cap.isFullyTransformed() ? ChatFormatting.DARK_RED : ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
            }
        }

        int stage = cap.getStage();
        if ((entity.tickCount + idOff) % 20 == 0 && stage >= 1) {
            applyMelancholyAttributes(entity, stage);
        }
        if (stage >= 1 && (entity.tickCount + idOff) % 50 == 0) {
            level.sendParticles(ParticleTypes.FALLING_WATER, entity.getX(), entity.getEyeY() - 0.1, entity.getZ(),
                    stage >= 2 ? 4 : 2, 0.18, 0.1, 0.18, 0.01);
        }
        if (stage == 2 && (entity.tickCount + idOff) % 140 == 0) {
            playFaintWeepAt(level, entity.getX(), entity.getEyeY(), entity.getZ(), 0.35f);
            if (entity instanceof Mob mob && level.random.nextFloat() < 0.45f) {
                mob.setTarget(null);
                mob.getNavigation().stop();
            }
        }

        // Stage 3 (100% irreversible): profound hopelessness -> eventual death by melancholy
        if (cap.isFullyTransformed()) {
            if (entity instanceof Mob mob && mob.getTarget() != null) {
                mob.setTarget(null);
                mob.getNavigation().stop();
            }
            if (!(entity instanceof Player p && p.isSpectator())) {
                cap.setDespairTicks(cap.getDespairTicks() + 1);
                if ((entity.tickCount + idOff) % 40 == 0) {
                    DamageSource src = ModDamageTypes.bitterMelancholy(level);
                    float dmg = Math.max(1.5f, entity.getMaxHealth() * 0.08f);
                    float hpBefore = entity.getHealth();
                    float absBefore = entity.getAbsorptionAmount();
                    float effPool = hpBefore + absBefore;
                    if (entity instanceof Player) {
                        entity.invulnerableTime = 0;
                        float lethalAmt = (effPool - dmg <= 0.0f) ? Math.max(dmg, effPool + 4.0f) : dmg;
                        ModMechanicSeverHandler.executeConceptBypassHit(
                                entity, src, lethalAmt,
                                () -> entity.hurt(src, lethalAmt), true);
                        if (effPool - dmg <= 0.0f && entity.isAlive() && !entity.isRemoved()
                                && (entity.getHealth() + entity.getAbsorptionAmount()) >= effPool) {
                            ModMechanicSeverHandler.forceConceptKill(entity, src);
                        }
                    } else {
                        boolean hurt = entity.hurt(src, dmg);
                        if (entity.isAlive() && (!hurt || entity.getHealth() >= hpBefore)) {
                            ModMechanicSeverHandler.executeDamageCapBypassHit(entity, src, dmg, () -> entity.hurt(src, dmg));
                        }
                    }
                    playFaintWeepAt(level, entity.getX(), entity.getEyeY(), entity.getZ(), 0.48f);
                }
            }
        }
    }

    private static void applyMelancholyAttributes(LivingEntity entity, int stage) {
        double speedDebuff = switch (stage) {
            case 1 -> -0.10;
            case 2 -> -0.26;
            case 3 -> -0.45;
            default -> 0.0;
        };
        AttributeInstance spd = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (spd != null) {
            AttributeModifier cur = spd.getModifier(MELANCHOLY_SPEED_UUID);
            if (cur == null || Math.abs(cur.getAmount() - speedDebuff) > 1e-5) {
                if (cur != null) {
                    spd.removeModifier(MELANCHOLY_SPEED_UUID);
                }
                if (speedDebuff < 0.0) {
                    spd.addTransientModifier(new AttributeModifier(
                            MELANCHOLY_SPEED_UUID, "Bitter Potato Melancholy", speedDebuff, AttributeModifier.Operation.MULTIPLY_TOTAL));
                }
            }
        }
        double atkDebuff = switch (stage) {
            case 2 -> -0.25;
            case 3 -> -0.65;
            default -> 0.0;
        };
        AttributeInstance atk = entity.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atk != null) {
            AttributeModifier cur = atk.getModifier(MELANCHOLY_ATK_UUID);
            if (cur == null || Math.abs(cur.getAmount() - atkDebuff) > 1e-5) {
                if (cur != null) {
                    atk.removeModifier(MELANCHOLY_ATK_UUID);
                }
                if (atkDebuff < 0.0) {
                    atk.addTransientModifier(new AttributeModifier(
                            MELANCHOLY_ATK_UUID, "Bitter Potato Hopelessness", atkDebuff, AttributeModifier.Operation.MULTIPLY_TOTAL));
                }
            }
        }
    }

    private static void removeMelancholyAttributes(LivingEntity entity) {
        AttributeInstance spd = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (spd != null) {
            spd.removeModifier(MELANCHOLY_SPEED_UUID);
        }
        AttributeInstance atk = entity.getAttribute(Attributes.ATTACK_DAMAGE);
        if (atk != null) {
            atk.removeModifier(MELANCHOLY_ATK_UUID);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        IBitterMelancholyCapability cap = BitterMelancholyCapabilityProvider.get(event.getEntity()).orElse(null);
        if (cap != null && cap.isFullyTransformed()) {
            event.setNewTarget(null);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onFoodEaten(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!event.getItem().isEdible() || event.getItem().getItem() instanceof BitterPotatoItem) {
            return;
        }
        IBitterMelancholyCapability cap = BitterMelancholyCapabilityProvider.get(player).orElse(null);
        if (cap == null || cap.getStage() < 1) {
            return;
        }
        float sat = player.getFoodData().getSaturationLevel();
        if (sat > 0.5f) {
            player.getFoodData().setSaturation(sat * 0.5f);
        }
    }

    @SubscribeEvent
    public static void onServerChat(ServerChatEvent event) {
        ServerPlayer sp = event.getPlayer();
        IBitterMelancholyCapability cap = BitterMelancholyCapabilityProvider.get(sp).orElse(null);
        if (cap == null || cap.getStage() < 2) {
            return;
        }
        float chance = cap.isFullyTransformed() ? 0.80f : 0.35f;
        if (sp.getRandom().nextFloat() >= chance) {
            return;
        }
        String suffix = switch (sp.getRandom().nextInt(3)) {
            case 0 -> " ……好苦……";
            case 1 -> " ……算了……";
            default -> " ……真的好累……";
        };
        event.setMessage(event.getMessage().copy().append(Component.literal(suffix)
                .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.isCanceled()) {
            return;
        }
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        if (entity instanceof Player && event.getSource().typeHolder().unwrapKey()
                .map(k -> k.equals(ModDamageTypes.BITTER_MELANCHOLY)).orElse(false)) {
            entity.getPersistentData().putBoolean(BitterMelancholyCapabilityEvents.TAG_DIED_OF_MELANCHOLY, true);
        }
    }

    @SubscribeEvent
    public static void onLivingConversionPost(LivingConversionEvent.Post event) {
        LivingEntity oldEnt = event.getEntity();
        LivingEntity outcome = event.getOutcome();
        if (!(oldEnt.level() instanceof ServerLevel) || outcome == null || !outcome.isAlive()) {
            return;
        }
        IBitterMelancholyCapability oldCap = BitterMelancholyCapabilityProvider.get(oldEnt).orElse(null);
        if (oldCap == null || (!oldCap.isAfflicted() && !oldCap.isFullyTransformed() && oldCap.getProgress() <= 0.0f)) {
            return;
        }
        BitterMelancholyCapabilityProvider.get(outcome).ifPresent(newCap -> {
            newCap.copyFrom(oldCap);
            BitterMelancholyCapabilityProvider.syncToPersistentData(outcome, newCap);
            applyMelancholyAttributes(outcome, newCap.getStage());
            syncEntity(outcome);
        });
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncEntity(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncEntity(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncEntity(sp);
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof LivingEntity living && event.getEntity() instanceof ServerPlayer tracker) {
            BitterMelancholyCapabilityProvider.get(living).ifPresent(cap -> {
                if (cap.isAfflicted() || cap.isFullyTransformed() || cap.getProgress() > 0.0f) {
                    ModNetwork.sendToPlayer(tracker, new SyncBitterMelancholyPacket(living.getId(), cap.serializeNBT()));
                }
            });
        }
    }
}

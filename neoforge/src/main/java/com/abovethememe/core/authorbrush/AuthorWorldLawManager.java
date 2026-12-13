package com.abovethememe.core.authorbrush;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.core.conceptknife.WorldContagionRuleHandler;
import com.abovethememe.world.AuthorRealityWorldData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Pillar 3: Cross-Mod World Law Ledger & High-Priority Rule Interceptor.
 * Dynamically enumerates all vanilla & modded GameRules and overrides cross-mod spawning,
 * terrain griefing, infection spread, evolution locks, weather/time, damage scale, gravity, and AI aggression,
 * while emitting throttled [LAW_OVERRIDE] conflict rejection logs.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class AuthorWorldLawManager {

    private static final UUID AUTHOR_GRAVITY_UUID = UUID.fromString("e91c4042-77b5-4c8d-9311-005005005001");
    private static final ThreadLocal<Boolean> AUTHOR_SELF_ACTION = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final ThreadLocal<Boolean> AUTHOR_SPAWNING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private static volatile long lastObservedDayTime = Long.MIN_VALUE;
    private static volatile Boolean lastObservedRain = null;
    private static volatile Boolean lastObservedThunder = null;

    public record GameRuleEntry(String name, String value, boolean isBoolean) {
        public void write(FriendlyByteBuf buf) {
            buf.writeUtf(com.abovethememe.network.PacketWireUtil.clampUtf(name, 128), 128);
            buf.writeUtf(com.abovethememe.network.PacketWireUtil.clampUtf(value, 64), 64);
            buf.writeBoolean(isBoolean);
        }

        public static GameRuleEntry read(FriendlyByteBuf buf) {
            return new GameRuleEntry(buf.readUtf(128), buf.readUtf(64), buf.readBoolean());
        }
    }

    private AuthorWorldLawManager() {
    }

    public static void withAuthorSpawning(Runnable r) {
        boolean prev = AUTHOR_SPAWNING.get();
        AUTHOR_SPAWNING.set(Boolean.TRUE);
        try {
            r.run();
        } finally {
            AUTHOR_SPAWNING.set(prev);
        }
    }

    public static void withAuthorSelfAction(Runnable r) {
        boolean prev = AUTHOR_SELF_ACTION.get();
        AUTHOR_SELF_ACTION.set(Boolean.TRUE);
        try {
            r.run();
        } finally {
            AUTHOR_SELF_ACTION.set(prev);
        }
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        lastObservedDayTime = Long.MIN_VALUE;
        lastObservedRain = null;
        lastObservedThunder = null;
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        lastObservedDayTime = Long.MIN_VALUE;
        lastObservedRain = null;
        lastObservedThunder = null;
    }

    public static boolean isModInfectionSpreadBlocked() {
        MinecraftServer srv = ServerLifecycleHooks.getCurrentServer();
        if (srv == null || srv.overworld() == null) {
            return false;
        }
        return AuthorRealityWorldData.get(srv).isModInfectionSpreadDisabled();
    }

    public static double getInfectionSpreadRate() {
        MinecraftServer srv = ServerLifecycleHooks.getCurrentServer();
        if (srv == null || srv.overworld() == null) {
            return 1.0;
        }
        return AuthorRealityWorldData.get(srv).getInfectionSpreadRate();
    }

    /**
     * Dynamically enumerates EVERY vanilla & modded GameRule registered in the server.
     */
    public static List<GameRuleEntry> collectAllGameRules(MinecraftServer server) {
        List<GameRuleEntry> list = new ArrayList<>();
        if (server == null) {
            return list;
        }
        GameRules rules = server.getGameRules();
        GameRules.visitGameRuleTypes(new GameRules.GameRuleTypeVisitor() {
            @Override
            public void visitBoolean(GameRules.Key<GameRules.BooleanValue> key, GameRules.Type<GameRules.BooleanValue> type) {
                boolean v = rules.getBoolean(key);
                list.add(new GameRuleEntry(key.getId(), String.valueOf(v), true));
            }

            @Override
            public void visitInteger(GameRules.Key<GameRules.IntegerValue> key, GameRules.Type<GameRules.IntegerValue> type) {
                int v = rules.getInt(key);
                list.add(new GameRuleEntry(key.getId(), String.valueOf(v), false));
            }
        });
        return list;
    }

    public static boolean setGameRule(MinecraftServer server, String ruleName, String newValue) {
        if (server == null || ruleName == null || ruleName.isEmpty() || newValue == null) {
            return false;
        }
        String target = ruleName.trim();
        String val = newValue.trim();
        GameRules rules = server.getGameRules();
        AtomicBoolean updated = new AtomicBoolean(false);
        GameRules.visitGameRuleTypes(new GameRules.GameRuleTypeVisitor() {
            @Override
            public void visitBoolean(GameRules.Key<GameRules.BooleanValue> key, GameRules.Type<GameRules.BooleanValue> type) {
                if (key.getId().equalsIgnoreCase(target)) {
                    boolean b = parseBooleanLoose(val);
                    rules.getRule(key).set(b, server);
                    updated.set(true);
                }
            }

            @Override
            public void visitInteger(GameRules.Key<GameRules.IntegerValue> key, GameRules.Type<GameRules.IntegerValue> type) {
                if (key.getId().equalsIgnoreCase(target)) {
                    try {
                        int n = Integer.parseInt(val);
                        if ("randomTickSpeed".equalsIgnoreCase(key.getId())) {
                            n = net.minecraft.util.Mth.clamp(n, 0, 4096);
                        } else if ("spawnRadius".equalsIgnoreCase(key.getId())) {
                            n = net.minecraft.util.Mth.clamp(n, 0, 1024);
                        }
                        rules.getRule(key).set(n, server);
                        updated.set(true);
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        });
        if (updated.get()) {
            ExternalRealityLogWatcher.markDirty();
        }
        return updated.get();
    }

    private static boolean parseBooleanLoose(String val) {
        String low = val.trim().toLowerCase(Locale.ROOT);
        return "true".equals(low) || "1".equals(low) || "yes".equals(low) || "on".equals(low) || "是".equals(low) || "开启".equals(low);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLevelTick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {
        if (event.getLevel().isClientSide || !(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        MinecraftServer server = sl.getServer();
        AuthorRealityWorldData data = AuthorRealityWorldData.get(server);

        if (sl.dimension() == net.minecraft.world.level.Level.OVERWORLD) {
            // 1. Time Lock
            AuthorRealityWorldData.TimeLock timeLock = data.getLockTime();
            if (timeLock != AuthorRealityWorldData.TimeLock.NONE) {
                long targetDay = timeLock == AuthorRealityWorldData.TimeLock.DAY ? 6000L : 18000L;
                long curMod = sl.getDayTime() % 24000L;
                if (Math.abs(curMod - targetDay) > 40L && Math.abs(curMod - targetDay) < 23960L) {
                    if (lastObservedDayTime != Long.MIN_VALUE && Math.abs(curMod - lastObservedDayTime) > 40L) {
                        RealityLogLedger.recordLawOverride(sl, "lock_time=" + timeLock.name(), "world/mod", "attempt to alter time");
                    }
                    long baseDay = (sl.getDayTime() / 24000L) * 24000L;
                    sl.setDayTime(baseDay + targetDay);
                }
                lastObservedDayTime = sl.getDayTime() % 24000L;
            } else {
                lastObservedDayTime = Long.MIN_VALUE;
            }

            // 2. Weather Lock
            AuthorRealityWorldData.WeatherLock weatherLock = data.getLockWeather();
            if (weatherLock != AuthorRealityWorldData.WeatherLock.NONE) {
                boolean wantRain = weatherLock == AuthorRealityWorldData.WeatherLock.RAIN || weatherLock == AuthorRealityWorldData.WeatherLock.THUNDER;
                boolean wantThunder = weatherLock == AuthorRealityWorldData.WeatherLock.THUNDER;
                if (sl.isRaining() != wantRain || sl.isThundering() != wantThunder) {
                    if (lastObservedRain != null && (sl.isRaining() != lastObservedRain || sl.isThundering() != Boolean.TRUE.equals(lastObservedThunder))) {
                        RealityLogLedger.recordLawOverride(sl, "lock_weather=" + weatherLock.name(), "world/mod", "attempt to alter weather");
                    }
                    if (weatherLock == AuthorRealityWorldData.WeatherLock.CLEAR) {
                        sl.setWeatherParameters(6000, 0, false, false);
                        sl.setRainLevel(0.0f);
                        sl.setThunderLevel(0.0f);
                    } else if (weatherLock == AuthorRealityWorldData.WeatherLock.RAIN) {
                        sl.setWeatherParameters(0, 6000, true, false);
                        sl.setRainLevel(1.0f);
                        sl.setThunderLevel(0.0f);
                    } else {
                        sl.setWeatherParameters(0, 6000, true, true);
                        sl.setRainLevel(1.0f);
                        sl.setThunderLevel(1.0f);
                    }
                }
                lastObservedRain = wantRain;
                lastObservedThunder = wantThunder;
            } else {
                lastObservedRain = null;
                lastObservedThunder = null;
            }
        }

        // 3. Periodic Evolution Lock & CHAOS AI Brawl across all loaded dimensions (every 20/40 ticks)
        long gameTime = sl.getGameTime();
        if (data.isModEvolutionLocked() && gameTime % 40L == 0L) {
            enforceModEvolutionLock(sl);
        }
        if (data.getAiAggressionMode() == AuthorRealityWorldData.AiAggressionMode.CHAOS && gameTime % 20L == 0L) {
            enforceChaosAggression(sl);
        }
    }

    public static void enforceChaosAggression(ServerLevel sl) {
        List<Mob> candidates = new ArrayList<>();
        for (Entity e : sl.getAllEntities()) {
            if (e instanceof Mob mob && mob.isAlive() && (mob instanceof Enemy || isExternalHostileOrNeutralModMob(mob))) {
                candidates.add(mob);
                if (candidates.size() >= 64) {
                    break;
                }
            }
        }
        for (Mob mob : candidates) {
            if (mob.getPersistentData().hasUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER)
                    || AuthorEntityProfileManager.isPacifiedOrAlly(mob)
                    || AuthorSpeciesRuleManager.isPacifiedOrAlly(mob)) {
                continue;
            }
            LivingEntity cur = mob.getTarget();
            if (cur != null && cur.isAlive() && !(cur instanceof Player) && cur.getType() != mob.getType()) {
                continue;
            }
            Mob best = null;
            double bestD = 32.0 * 32.0;
            for (Mob other : candidates) {
                if (other == mob || other.getType() == mob.getType()
                        || AuthorEntityProfileManager.isPacifiedOrAlly(other)
                        || AuthorSpeciesRuleManager.isPacifiedOrAlly(other)) {
                    continue;
                }
                double d = mob.distanceToSqr(other);
                if (d < bestD) {
                    bestD = d;
                    best = other;
                }
            }
            if (best != null) {
                mob.setTarget(best);
            }
        }
    }

    private static boolean isExternalHostileOrNeutralModMob(Mob mob) {
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        if (id == null) {
            return false;
        }
        String ns = id.getNamespace();
        return !"minecraft".equals(ns) && !AboveTheMemeMod.MOD_ID.equals(ns) && mob.getMaxHealth() >= 14.0f;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void enforceModEvolutionLock(ServerLevel sl) {
        if (ModList.get().isLoaded("sculkhorde")) {
            try {
                Class<?> modSavedDataCls = Class.forName("com.github.sculkhorde.core.ModSavedData");
                Object saveData = modSavedDataCls.getMethod("getSaveData").invoke(null);
                if (saveData != null) {
                    Method getHordeState = modSavedDataCls.getMethod("getHordeState");
                    Object cur = getHordeState.invoke(saveData);
                    if (cur instanceof Enum<?> curEnum && !"DEFEATED".equals(curEnum.name())) {
                        Class<? extends Enum> hordeStateCls = (Class<? extends Enum>) Class.forName("com.github.sculkhorde.core.ModSavedData$HordeState");
                        Object stateVal = Enum.valueOf(hordeStateCls, "DEFEATED");
                        modSavedDataCls.getMethod("setHordeState", hordeStateCls).invoke(saveData, stateVal);
                        RealityLogLedger.recordLawOverride(sl, "mod_evolution_lock=true", "sculkhorde", "evolution escalation");
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (ModList.get().isLoaded("phayriosisreborn")) {
            try {
                Class<?> mapVarsCls = Class.forName("net.mcreator.phayriosisreborn.network.PhayriosisrebornModVariables$MapVariables");
                Object mapVars = mapVarsCls.getMethod("get", LevelAccessor.class).invoke(null, sl);
                if (mapVars != null) {
                    Field frozenF = mapVarsCls.getField("phasefrozen");
                    if (!frozenF.getBoolean(mapVars)) {
                        frozenF.setBoolean(mapVars, true);
                        mapVarsCls.getField("blockspread").setBoolean(mapVars, false);
                        mapVarsCls.getField("conversions").setBoolean(mapVars, false);
                        mapVarsCls.getMethod("syncData", LevelAccessor.class).invoke(mapVars, sl);
                        RealityLogLedger.recordLawOverride(sl, "mod_evolution_lock=true", "phayriosisreborn", "evolution phase progression");
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public static boolean isHostileEntity(@Nullable Entity entity) {
        return entity != null && (entity instanceof Enemy || entity.getType().getCategory() == net.minecraft.world.entity.MobCategory.MONSTER);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMobFinalizeSpawn(net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent event) {
        if (AUTHOR_SPAWNING.get() || event.getLevel().isClientSide() || !(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        Mob mob = event.getEntity();
        AuthorRealityWorldData data = AuthorRealityWorldData.get(sl.getServer());
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        if (id == null) {
            return;
        }
        String ns = id.getNamespace();
        boolean blockAllHostile = data.getBlockedSpawnNamespaces().contains("all_hostile") && isHostileEntity(mob);
        if (data.isSpawnNamespaceBlocked(ns) || blockAllHostile) {
            event.setSpawnCancelled(true);
            event.setCanceled(true);
            RealityLogLedger.recordLawOverride(sl, "mod_spawn:" + (blockAllHostile ? "all_hostile" : ns) + "=false", ns, "spawn " + id.getPath());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (AUTHOR_SPAWNING.get() || event.loadedFromDisk() || event.getLevel().isClientSide || !(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        Entity ent = event.getEntity();
        if (ent instanceof Player) {
            return;
        }
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(ent.getType());
        if (id == null) {
            return;
        }
        AuthorRealityWorldData data = AuthorRealityWorldData.get(sl.getServer());
        String ns = id.getNamespace();
        boolean blockAllHostile = data.getBlockedSpawnNamespaces().contains("all_hostile") && isHostileEntity(ent);
        if ((ent instanceof LivingEntity) && (data.isSpawnNamespaceBlocked(ns) || blockAllHostile)) {
            event.setCanceled(true);
            RealityLogLedger.recordLawOverride(sl, "mod_spawn:" + (blockAllHostile ? "all_hostile" : ns) + "=false", ns, "spawn " + id.getPath());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMobGriefing(EntityMobGriefingEvent event) {
        if (event.getEntity() == null || event.getEntity().level().isClientSide || !(event.getEntity().level() instanceof ServerLevel sl)) {
            return;
        }
        if (event.getEntity() instanceof Player) {
            return;
        }
        if (AuthorRealityWorldData.get(sl.getServer()).isModTerrainGriefDisabled()) {
            event.setCanGrief(false);
            ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType());
            String ns = id != null ? id.getNamespace() : "mob";
            RealityLogLedger.recordLawOverride(sl, "mod_terrain_grief=false", ns, "mob griefing");
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        if (AUTHOR_SELF_ACTION.get() || event.getLevel().isClientSide || !(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        AuthorRealityWorldData data = AuthorRealityWorldData.get(sl.getServer());
        if (!data.isModTerrainGriefDisabled()) {
            return;
        }
        Entity directSrc = event.getExplosion().getDirectSourceEntity();
        Entity indirectSrc = event.getExplosion().getIndirectSourceEntity();
        if (directSrc instanceof Player || indirectSrc instanceof Player) {
            return;
        }
        Entity src = directSrc != null ? directSrc : indirectSrc;
        if (!event.getAffectedBlocks().isEmpty()) {
            event.getAffectedBlocks().clear();
            String ns = src != null && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(src.getType()) != null
                    ? net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(src.getType()).getNamespace() : "world";
            RealityLogLedger.recordLawOverride(sl, "mod_terrain_grief=false", ns, "explosion terrain break");
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onNonPlayerBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (AUTHOR_SELF_ACTION.get() || event.getLevel().isClientSide() || !(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        if (event.getEntity() != null && !(event.getEntity() instanceof Player)
                && AuthorRealityWorldData.get(sl.getServer()).isModTerrainGriefDisabled()) {
            event.setCanceled(true);
            ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType());
            String ns = id != null ? id.getNamespace() : "mob";
            RealityLogLedger.recordLawOverride(sl, "mod_terrain_grief=false", ns, "entity block place");
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMobEffectApplicable(MobEffectEvent.Applicable event) {
        if (AUTHOR_SELF_ACTION.get() || event.getEntity().level().isClientSide || !(event.getEntity().level() instanceof ServerLevel sl)) {
            return;
        }
        if (!AuthorRealityWorldData.get(sl.getServer()).isModInfectionSpreadDisabled()) {
            return;
        }
        MobEffect eff = event.getEffectInstance().getEffect().value();
        ResourceLocation effId = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(eff);
        if (effId == null) {
            return;
        }
        if (WorldContagionRuleHandler.isViralOrInfectionEffect(eff, effId)
                || WorldContagionRuleHandler.isParasitismEffect(eff, effId)) {
            event.setResult(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            RealityLogLedger.recordLawOverride(sl, "mod_infection_spread=false", effId.getNamespace(), "apply effect " + effId.getPath());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingConversion(LivingConversionEvent.Pre event) {
        if (AUTHOR_SELF_ACTION.get() || event.getEntity().level().isClientSide || !(event.getEntity().level() instanceof ServerLevel sl)) {
            return;
        }
        if (!AuthorRealityWorldData.get(sl.getServer()).isModInfectionSpreadDisabled()) {
            return;
        }
        var outcome = event.getOutcome();
        ResourceLocation outId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(outcome);
        String ns = outId != null ? outId.getNamespace() : "mod";
        boolean isInfectionOutcome = outcome == net.minecraft.world.entity.EntityType.ZOMBIE_VILLAGER
                || outcome == net.minecraft.world.entity.EntityType.ZOMBIFIED_PIGLIN
                || outcome == net.minecraft.world.entity.EntityType.ZOGLIN
                || outcome == net.minecraft.world.entity.EntityType.DROWNED
                || outcome == net.minecraft.world.entity.EntityType.HUSK
                || outcome == net.minecraft.world.entity.EntityType.STRAY
                || outcome == net.minecraft.world.entity.EntityType.WITHER_SKELETON
                || outcome == net.minecraft.world.entity.EntityType.WITCH;
        boolean hasInfectionBuff = false;
        for (var inst : event.getEntity().getActiveEffects()) {
            ResourceLocation effId = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(inst.getEffect().value());
            if (effId != null && (WorldContagionRuleHandler.isViralOrInfectionEffect(inst.getEffect().value(), effId)
                    || WorldContagionRuleHandler.isParasitismEffect(inst.getEffect().value(), effId))) {
                hasInfectionBuff = true;
                break;
            }
        }
        boolean isModParasiteOrSculk = com.abovethememe.core.conceptknife.ModMechanicInspector.isParasiteOrFungalOrSculk(event.getEntity());
        if (!isModParasiteOrSculk && outId != null) {
            String outStr = outId.toString().toLowerCase(Locale.ROOT);
            isModParasiteOrSculk = outStr.contains("parasit") || outStr.contains("infect")
                    || outStr.contains("fungal") || outStr.contains("spore")
                    || outStr.contains("sculk") || outStr.contains("assimilat")
                    || outStr.contains("plague") || outStr.contains("virus");
        }
        if (!isInfectionOutcome && !hasInfectionBuff && !isModParasiteOrSculk) {
            return;
        }
        event.setCanceled(true);
        RealityLogLedger.recordLawOverride(sl, "mod_infection_spread=false", ns, "host conversion");
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingHurt(LivingIncomingDamageEvent event) {
        if (AUTHOR_SELF_ACTION.get() || event.getEntity().level().isClientSide || !(event.getEntity().level() instanceof ServerLevel sl)) {
            return;
        }
        double scale = AuthorRealityWorldData.get(sl.getServer()).getGlobalDamageScale();
        if (Math.abs(scale - 1.0) > 1e-3) {
            if (scale <= 0.001) {
                event.setCanceled(true);
                RealityLogLedger.recordLawOverride(sl, "global_damage_scale=0.0", "combat", "hurt event");
            } else {
                double scaled = (double) event.getAmount() * scale;
                if (Double.isFinite(scaled)) {
                    event.setAmount((float) Math.min(Float.MAX_VALUE, Math.max(0.0, scaled)));
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (AUTHOR_SELF_ACTION.get() || event.getEntity().level().isClientSide || !(event.getEntity().level() instanceof ServerLevel sl)) {
            return;
        }
        AuthorRealityWorldData data = AuthorRealityWorldData.get(sl.getServer());
        if (data.getAiAggressionMode() == AuthorRealityWorldData.AiAggressionMode.PEACEFUL && event.getNewAboutToBeSetTarget() != null) {
            event.setNewAboutToBeSetTarget(null);
            event.setCanceled(true);
            ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType());
            String ns = id != null ? id.getNamespace() : "mob";
            RealityLogLedger.recordLawOverride(sl, "mod_ai_aggression=PEACEFUL", ns, "hostile targeting");
        }
    }

    @SubscribeEvent
    public static void onLivingTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity living = Port.living(event);
        if (living.level().isClientSide || !(living.level() instanceof ServerLevel sl) || (living.tickCount + living.getId()) % 10 != 0) {
            return;
        }
        AuthorRealityWorldData data = AuthorRealityWorldData.get(sl.getServer());
        if (data.getAiAggressionMode() == AuthorRealityWorldData.AiAggressionMode.PEACEFUL && living instanceof Mob mob && mob.getTarget() != null) {
            mob.setTarget(null);
        }

        double gScale = data.getGlobalGravityScale();
        AttributeInstance gravAttr = living.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.GRAVITY);
        if (gravAttr != null) {
            AttributeModifier existing = Port.getModifier(gravAttr, AUTHOR_GRAVITY_UUID);
            double desiredDelta = gScale - 1.0;
            if (Math.abs(desiredDelta) < 0.02) {
                if (existing != null) {
                    Port.removeModifier(gravAttr, AUTHOR_GRAVITY_UUID);
                }
            } else if (existing == null || Math.abs(existing.amount() - desiredDelta) > 0.01) {
                if (existing != null) {
                    Port.removeModifier(gravAttr, AUTHOR_GRAVITY_UUID);
                }
                gravAttr.addTransientModifier(Port.modifier(
                        AUTHOR_GRAVITY_UUID, "Author World Gravity", desiredDelta, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
    }
}

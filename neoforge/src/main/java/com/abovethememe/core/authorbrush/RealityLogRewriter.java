package com.abovethememe.core.authorbrush;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.anomaly.AnomalyDepth;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.WorldConceptHandler;
import com.abovethememe.core.conceptknife.EntityConceptRulesHandler;
import com.abovethememe.core.conceptknife.ModMechanicSeverHandler;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.KindnessSwordItem;
import com.abovethememe.world.AuthorRealityWorldData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Executes server-authoritative reality log mutations (EDIT / REDACT / WORLD_LAW / DEATH_REVIVE)
 * and manages Narrative Tension costs and backlash.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class RealityLogRewriter {

    private static final Pattern NUM_PATTERN = Pattern.compile("(-?\\d+(?:\\.\\d+)?)");
    private static final Pattern POS_PATTERN = Pattern.compile("pos=\\((-?\\d+),\\s*(-?\\d+),\\s*(-?\\d+)\\)");
    private static final Pattern HP_PATTERN = Pattern.compile("hp=([0-9]+(?:\\.[0-9]+)?)");
    private static final Pattern ENTITY_FIELD = Pattern.compile(
            "(?i)(?<!\\S)(?:(?:hp=FULL|" + HP_PATTERN.pattern() + ")(?:/\\d+(?:\\.\\d+)?)?|status=DEAD|"
                    + "faction=(?:ALLY|HOSTILE|NEUTRAL)|frozen=(?:true|false)|" + POS_PATTERN.pattern() + ")(?!\\S)");
    private static final Pattern COUNT_PATTERN = Pattern.compile("\\bx(\\d+)\\b");

    private RealityLogRewriter() {
    }

    public static boolean hasPermission(MinecraftServer server, @Nullable ServerPlayer actor) {
        return canObserve(server, actor, true);
    }

    static boolean canObserve(MinecraftServer server, @Nullable ServerPlayer actor, boolean feedback) {
        if (!ServerConfig.AUTHOR_BRUSH_ENABLED.get()) {
            return false;
        }
        if (actor == null) {
            return true;
        }
        boolean multiplayerRestricted = server != null && (server.isDedicatedServer()
                || (server.isPublished() && !server.isSingleplayerOwner(actor.getGameProfile())));
        if (multiplayerRestricted && ServerConfig.AUTHOR_BRUSH_REQUIRE_OP_IN_MULTIPLAYER.get()) {
            if (!actor.hasPermissions(2)) {
                if (feedback && !(actor instanceof FakePlayer)) {
                    actor.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".author_brush.no_permission")
                            .withStyle(ChatFormatting.RED), true);
                }
                return false;
            }
        }
        return true;
    }

    public static boolean consumeTension(@Nullable ServerPlayer actor, int cost) {
        return checkTension(actor, cost, true);
    }

    /** Preview the exhaustion gate before operations which may be rejected by a third-party mod. */
    static boolean canSpendTension(@Nullable ServerPlayer actor) {
        return checkTension(actor, 1, false);
    }

    private static boolean checkTension(@Nullable ServerPlayer actor, int cost, boolean commit) {
        if (actor == null || cost <= 0 || actor.getAbilities().instabuild
                || !ServerConfig.AUTHOR_BRUSH_ENABLE_NARRATIVE_TENSION.get()) {
            return true;
        }
        MinecraftServer server = actor.getServer();
        if (server == null) {
            return true;
        }
        AuthorRealityWorldData data = AuthorRealityWorldData.get(server);
        AuthorRealityWorldData.PlayerNarrativeState st = data.getOrCreatePlayerState(actor.getUUID());
        ServerLevel ow = server.overworld();
        long now = ow != null ? ow.getGameTime() : actor.serverLevel().getGameTime();
        if (now < st.getExhaustionEndTick()) {
            long sec = Math.max(1L, (st.getExhaustionEndTick() - now + 19L) / 20L);
            actor.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".author_brush.exhausted", sec)
                    .withStyle(ChatFormatting.DARK_RED), true);
            return false;
        }
        if (!commit) return true;
        int next = Math.min(100, st.getTension() + cost);
        st.setTension(next);
        if (next >= 75 && next < 100 && actor.getRandom().nextFloat() < 0.45f) {
            actor.sendSystemMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".author_brush.backlash")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
        if (next >= 100) {
            st.setExhaustionEndTick(now + 300L); // 15s exhaustion
            actor.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 80, 0, false, false));
            actor.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false));
            actor.sendSystemMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".author_brush.backlash")
                    .withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC));
        }
        data.markStateDirty();
        return true;
    }

    @SubscribeEvent
    public static void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event.getEntity().level().isClientSide
                || !(event.getEntity() instanceof ServerPlayer sp) || (sp.tickCount % 20 != 0)) {
            return;
        }
        MinecraftServer server = sp.getServer();
        if (server == null) {
            return;
        }
        AuthorRealityWorldData data = AuthorRealityWorldData.get(server);
        AuthorRealityWorldData.PlayerNarrativeState st = data.getOrCreatePlayerState(sp.getUUID());
        ServerLevel ow = server.overworld();
        long now = ow != null ? ow.getGameTime() : sp.serverLevel().getGameTime();
        if (st.getTension() > 0 && now >= st.getExhaustionEndTick()) {
            st.setTension(Math.max(0, st.getTension() - 2));
            data.markStateDirty();
        }
    }

    public static boolean applyWorldLawEdit(MinecraftServer server, @Nullable ServerPlayer actor, String key, String value) {
        if (!hasPermission(server, actor)) {
            return false;
        }
        if (!consumeTension(actor, 16)) {
            return false;
        }
        return AuthoredLaws.apply(server,actor,key,value);
    }

    static boolean setLawValue(MinecraftServer server,String key,String value) {
        AuthorRealityWorldData data = AuthorRealityWorldData.get(server);
        String k = key.trim().toLowerCase(Locale.ROOT);
        String v = value.trim();
        if ("lock_time".equals(k)) {
            data.setLockTime(AuthorRealityWorldData.TimeLock.parse(v));
        } else if ("lock_weather".equals(k)) {
            data.setLockWeather(AuthorRealityWorldData.WeatherLock.parse(v));
        } else if ("mod_terrain_grief".equals(k)) {
            boolean allowGrief = parseBool(v, true);
            data.setModTerrainGriefDisabled(!allowGrief);
        } else if ("mod_infection_spread".equals(k)) {
            boolean allowSpread = parseBool(v, true);
            data.setModInfectionSpreadDisabled(!allowSpread);
        } else if ("spread_rate".equals(k)) {
            data.setInfectionSpreadRate(parseDouble(v, 1.0));
        } else if ("mod_evolution_lock".equals(k)) {
            data.setModEvolutionLocked(parseBool(v, false));
        } else if ("global_damage_scale".equals(k)) {
            data.setGlobalDamageScale(parseDouble(v, 1.0));
        } else if ("global_gravity_scale".equals(k) || "global_gravity".equals(k)) {
            data.setGlobalGravityScale(parseDouble(v, 1.0));
        } else if ("mod_ai_aggression".equals(k)) {
            data.setAiAggressionMode(AuthorRealityWorldData.AiAggressionMode.parse(v));
        } else if (k.startsWith("mod_spawn:")) {
            String ns = k.substring("mod_spawn:".length()).trim();
            boolean allow = parseBool(v, true);
            data.setSpawnNamespaceBlocked(ns, !allow);
        } else if (k.startsWith("gamerule:")) {
            return AuthorWorldLawManager.setGameRule(server, k.substring("gamerule:".length()), v);
        } else {
            return AuthorWorldLawManager.setGameRule(server, key.trim(), v);
        }
        ExternalRealityLogWatcher.markDirty();
        return true;
    }

    public static boolean applyEdit(MinecraftServer server, @Nullable ServerPlayer actor, int entryId, String rawNewLine) {
        if (server == null || !hasPermission(server, actor)) {
            return false;
        }
        String clean = stripLogPrefix(rawNewLine);
        if (entryId == 0) {
            return applyEnvEdit(server, actor, clean);
        }
        RealityLogEntry entry = RealityLogLedger.findById(entryId);
        if (entry == null || entry.redacted()) {
            return false;
        }
        if (entry.locked()) {
            if (actor != null && entry.category() == RealityLogEntry.Category.ANOMALY) {
                actor.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".author_brush.locked_anomaly")
                        .withStyle(ChatFormatting.DARK_RED), true);
            }
            return false;
        }

        ServerLevel level = resolveDim(server, entry.dimensionId());
        boolean ok = switch (entry.category()) {
            case ENV -> applyEnvEdit(server, actor, clean);
            case ENTITY -> editEntityEntry(level, actor, entry, clean);
            case SPAWN -> editSpawnEntry(level, actor, entry, clean);
            case DAMAGE -> editDamageEntry(level, actor, entry, clean);
            case DEATH -> editDeathEntry(level, actor, entry, clean);
            case TARGET -> editTargetEntry(level, actor, entry, clean);
            case ITEM -> editItemEntry(server, actor, entry, clean);
            case EXPLOSION -> editExplosionEntry(level, actor, entry, clean);
            case ANOMALY -> editAnomalyEntry(level, actor, entry, clean);
            case WORLD_LAW, LAW_OVERRIDE, STORY -> {
                entry.setText(clean);
                yield true;
            }
        };
        if (ok) {
            entry.setTimestamp(RealityLogLedger.nowTimestamp());
            ExternalRealityLogWatcher.markDirty();
            if (actor != null) {
                level.playSound(null, actor.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, 0.8f, 1.15f);
            }
        }
        return ok;
    }

    public static boolean applyRedact(MinecraftServer server, @Nullable ServerPlayer actor, int entryId) {
        if (server == null || !hasPermission(server, actor)) {
            return false;
        }
        if (entryId == 0) {
            AuthorRealityWorldData.get(server).resetAllForDefaults();
            ExternalRealityLogWatcher.markDirty();
            return true;
        }
        RealityLogEntry entry = RealityLogLedger.findById(entryId);
        if (entry == null || entry.redacted()) {
            return false;
        }
        if (entry.locked()) {
            if (actor != null && entry.category() == RealityLogEntry.Category.ANOMALY) {
                actor.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".author_brush.locked_anomaly")
                        .withStyle(ChatFormatting.DARK_RED), true);
            }
            return false;
        }

        ServerLevel level = resolveDim(server, entry.dimensionId());
        boolean ok = switch (entry.category()) {
            case ENV -> {
                AuthorRealityWorldData.get(server).resetAllForDefaults();
                yield true;
            }
            case ENTITY -> redactEntityEntry(level, actor, entry);
            case SPAWN -> redactSpawnEntry(level, actor, entry);
            case DAMAGE -> redactDamageEntry(level, actor, entry);
            case DEATH -> editDeathEntry(level, actor, entry, "survived");
            case TARGET -> redactTargetEntry(level, actor, entry);
            case ITEM -> redactItemEntry(server, actor, entry);
            case EXPLOSION -> restoreExplosionBlocks(level, actor, entry);
            case ANOMALY -> redactAnomalyEntry(level, actor, entry);
            case LAW_OVERRIDE, STORY, WORLD_LAW -> true;
        };
        if (ok) {
            entry.setRedacted(true);
            entry.setTimestamp(RealityLogLedger.nowTimestamp());
            ExternalRealityLogWatcher.markDirty();
            if (actor != null) {
                // The held brush already crosses out the text at its origin. Keep ink out of the writer's eyes.
                if (!BrushTraces.held(actor))
                    level.sendParticles(ParticleTypes.SQUID_INK, actor.getX(), actor.getY() + 1.0, actor.getZ(), 12, 0.35, 0.35, 0.35, 0.04);
                level.playSound(null, actor.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, 0.85f, 0.85f);
            }
        }
        return ok;
    }

    private static boolean applyEnvEdit(MinecraftServer server, @Nullable ServerPlayer actor, String clean) {
        if (!consumeTension(actor, 10)) {
            return false;
        }
        ServerLevel sl = actor != null ? actor.serverLevel() : server.overworld();
        AuthorRealityWorldData data = AuthorRealityWorldData.get(server);
        Matcher tm = Pattern.compile("time=(\\d+)").matcher(clean);
        if (tm.find()) {
            long t = safeParseLong(tm.group(1), sl.getDayTime() % 24000L);
            long baseDay = (sl.getDayTime() / 24000L) * 24000L;
            sl.setDayTime(baseDay + Math.floorMod(t, 24000L));
        }
        Matcher wm = Pattern.compile("weather=([a-zA-Z\\u4e00-\\u9fa5]+)").matcher(clean);
        if (wm.find()) {
            String w = wm.group(1).toUpperCase(Locale.ROOT);
            if (w.contains("THUNDER") || w.contains("雷")) {
                sl.setWeatherParameters(0, 6000, true, true);
                sl.setRainLevel(1.0f);
                sl.setThunderLevel(1.0f);
            } else if (w.contains("RAIN") || w.contains("雨")) {
                sl.setWeatherParameters(0, 6000, true, false);
                sl.setRainLevel(1.0f);
                sl.setThunderLevel(0.0f);
            } else {
                sl.setWeatherParameters(6000, 0, false, false);
                sl.setRainLevel(0.0f);
                sl.setThunderLevel(0.0f);
            }
        }
        Matcher gm = Pattern.compile("gravity=([0-9]+(?:\\.[0-9]+)?)").matcher(clean);
        if (gm.find()) {
            data.setGlobalGravityScale(parseDouble(gm.group(1), 1.0));
        }
        Matcher fm = Pattern.compile("fire=(true|false)").matcher(clean.toLowerCase(Locale.ROOT));
        if (fm.find()) {
            sl.getGameRules().getRule(GameRules.RULE_DOFIRETICK).set(Boolean.parseBoolean(fm.group(1)), server);
        }
        Matcher mm = Pattern.compile("mob_spawn=(true|false)").matcher(clean.toLowerCase(Locale.ROOT));
        if (mm.find()) {
            sl.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(Boolean.parseBoolean(mm.group(1)), server);
        }
        ExternalRealityLogWatcher.markDirty();
        return true;
    }

    private static Map<String, String> entityFields(String text, String type) {
        // Do not interpret tokens in custom names as instructions.
        String marker = "(" + type + ") ";
        int prefix = text.lastIndexOf(marker);
        Matcher tokens = ENTITY_FIELD.matcher(prefix < 0 ? text : text.substring(prefix + marker.length()));
        Map<String, String> fields = new HashMap<>();
        while (tokens.find()) {
            String token = tokens.group();
            int split = token.indexOf('=');
            String key = token.substring(0, split).toLowerCase(Locale.ROOT);
            String value = token.substring(split + 1).toUpperCase(Locale.ROOT);
            if (key.equals("hp") && value.contains("/")) value = value.substring(0, value.indexOf('/'));
            fields.put(key, value);
        }
        return fields;
    }

    private static boolean editEntityEntry(ServerLevel level, @Nullable ServerPlayer actor, RealityLogEntry entry, String clean) {
        LivingEntity target = findLivingByUuids(level.getServer(), entry.entityUuids());
        if (target == null) {
            return false;
        }
        String type = entry.meta().getString("entityType");
        var fields = entityFields(clean, type);
        // The external editor and earlier clients submit an entire historical line.
        // A single explicit instruction (including frozen=false) must always take effect.
        if (fields.size() > 1) fields.entrySet().removeAll(entityFields(entry.text(), type).entrySet());
        if (fields.isEmpty()) return false;
        String hp = fields.containsKey("status") ? "0" : fields.get("hp");
        float wantHp = Float.NaN;
        if (hp != null) {
            wantHp = "FULL".equals(hp) ? target.getMaxHealth() : safeParseFloat(hp, Float.NaN, 0.0f, 100000.0f);
            if (!Float.isFinite(wantHp)) return false;
        }
        int cost = (target.getMaxHealth() >= 80.0f && wantHp == 0.0f) ? 50 : 25;
        if (!consumeTension(actor, cost)) {
            return false;
        }
        if (Float.isFinite(wantHp)) {
            forceSetHealthOrKill(level, target, actor, wantHp);
        }
        Matcher pm = POS_PATTERN.matcher("pos=" + fields.getOrDefault("pos", ""));
        if (pm.matches()) {
            double x = safeParseInt(pm.group(1), target.blockPosition().getX()) + 0.5;
            double y = safeParseInt(pm.group(2), target.blockPosition().getY());
            double z = safeParseInt(pm.group(3), target.blockPosition().getZ()) + 0.5;
            double clampedX = net.minecraft.util.Mth.clamp(x, target.getX() - 128.0, target.getX() + 128.0);
            double clampedY = net.minecraft.util.Mth.clamp(y, level.getMinBuildHeight() + 1.0, level.getMaxBuildHeight() - 2.0);
            double clampedZ = net.minecraft.util.Mth.clamp(z, target.getZ() - 128.0, target.getZ() + 128.0);
            target.teleportTo(clampedX, clampedY, clampedZ);
        }
        String faction = fields.get("faction");
        if ("ALLY".equals(faction) && actor != null && !(target instanceof Player)) {
            target.getPersistentData().putUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER, actor.getUUID());
            if (target instanceof Mob mob) {
                mob.setTarget(null);
            }
        } else if ("HOSTILE".equals(faction) || "NEUTRAL".equals(faction)) {
            target.getPersistentData().remove(NativeMobMechanicEngine.TAG_ALLIED_OWNER);
        }
        String frozen = fields.get("frozen");
        if (frozen != null) {
            SeveredCapabilityProvider.get(target).ifPresent(cap -> {
                if (Boolean.parseBoolean(frozen)) {
                    cap.extendTimeFreeze(120);
                } else {
                    cap.setTimeFreezeTicks(0);
                    if (target.level() instanceof ServerLevel targetLevel) {
                        WorldConceptHandler.detonateTimeStopBurst(targetLevel, target, cap);
                    }
                }
                SeveredCapabilityProvider.syncToPersistentData(target, cap);
                ConceptKnifeDispatcher.syncSever(target);
            });
        }
        entry.setText(RealityLogLedger.describeEntity(target, actor, type));
        return true;
    }

    private static boolean redactEntityEntry(ServerLevel level, @Nullable ServerPlayer actor, RealityLogEntry entry) {
        LivingEntity target = findLivingByUuids(level.getServer(), entry.entityUuids());
        if (target == null || target instanceof Player) {
            return false;
        }
        int cost = target.getMaxHealth() >= 80.0f ? 50 : 22;
        if (!consumeTension(actor, cost)) {
            return false;
        }
        forceDiscardOrKillBoss(level, target);
        return true;
    }

    /**
     * Bypasses mod Boss damage caps & tick-heal locks cleanly.
     */
    public static void forceSetHealthOrKill(ServerLevel level, LivingEntity target, @Nullable ServerPlayer actor, float wantHp) {
        if (target == null) {
            return;
        }
        float clamped = Math.min(target.getMaxHealth(), Math.max(0.0f, wantHp));
        if (clamped <= 0.0f) {
            ModMechanicSeverHandler.forceConceptKill(target,
                    actor != null ? level.damageSources().playerAttack(actor) : level.damageSources().generic());
            if (target.isAlive() && !(target instanceof Player)) {
                target.remove(Entity.RemovalReason.KILLED);
            }
        } else {
            ModMechanicSeverHandler.runWithArcaneBypass(target, () -> {
                // Bypass guards for this assignment only. No concept was cut or restored.
                var cap = SeveredCapabilityProvider.get(target).orElse(null);
                long previous = cap == null ? 0L : cap.getBypassDamageCapUntilTick();
                long now = target.level().getGameTime();
                if (cap != null && previous < now) cap.setBypassDamageCapUntilTick(now);
                try {
                    target.setHealth(clamped);
                } finally {
                    if (cap != null && previous < now && cap.getBypassDamageCapUntilTick() == now)
                        cap.setBypassDamageCapUntilTick(previous);
                }
                if (target instanceof Player p && ModMechanicSeverHandler.isArcaneProtectedPlayer(p)) {
                    ModMechanicSeverHandler.suppressArcaneProtection(p, 100L, clamped, false);
                }
            });
        }
        level.sendParticles(ParticleTypes.SQUID_INK, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                14, 0.35, 0.4, 0.35, 0.04);
    }

    public static void forceDiscardOrKillBoss(ServerLevel level, LivingEntity target) {
        if (target instanceof Player) {
            return;
        }
        level.sendParticles(ParticleTypes.SQUID_INK, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                22, 0.45, 0.5, 0.45, 0.06);
        target.discard();
    }

    private static boolean editSpawnEntry(ServerLevel level, @Nullable ServerPlayer actor, RealityLogEntry entry, String clean) {
        if (!consumeTension(actor, 20)) {
            return false;
        }
        String firstToken = clean.split("\\s+")[0];
        EntityType<?> desiredType = StoryDictionary.resolveEntityType(firstToken);
        if (desiredType == null) {
            // Try scanning words in clean
            for (String tok : clean.split("\\s+")) {
                desiredType = StoryDictionary.resolveEntityType(tok);
                if (desiredType != null) break;
            }
        }
        int desiredCount = 1;
        Matcher cm = COUNT_PATTERN.matcher(clean);
        if (cm.find()) {
            desiredCount = Math.max(1, Math.min(8, safeParseInt(cm.group(1), 1)));
        }
        BlockPos pos = entry.originPos();
        Matcher pm = POS_PATTERN.matcher(clean);
        if (pm.find()) {
            BlockPos parsed = new BlockPos(
                    safeParseInt(pm.group(1), pos.getX()),
                    safeParseInt(pm.group(2), pos.getY()),
                    safeParseInt(pm.group(3), pos.getZ()));
            if (parsed.distSqr(entry.originPos()) <= 128 * 128 && level.isInWorldBounds(parsed)) {
                pos = parsed;
            }
        }
        float wantHp = -1.0f;
        Matcher hm = HP_PATTERN.matcher(clean);
        if (hm.find()) {
            wantHp = safeParseFloat(hm.group(1), -1.0f, 0.5f, 100000.0f);
        }

        String oldTypeStr = entry.meta().getString("entityType");
        EntityType<?> finalType = desiredType;
        if (finalType != null && !String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(finalType)).equals(oldTypeStr)) {
            // Replace existing spawned entities with new species!
            List<BlockPos> spawnSpots = new java.util.ArrayList<>();
            for (UUID uid : entry.entityUuids()) {
                LivingEntity old = findLivingByUuids(level.getServer(), List.of(uid));
                if (old != null) {
                    spawnSpots.add(old.blockPosition());
                    old.discard();
                }
            }
            if (spawnSpots.isEmpty()) {
                spawnSpots.add(pos);
            }
            entry.entityUuids().clear();
            int toSpawn = Math.max(desiredCount, spawnSpots.size());
            toSpawn = Math.min(8, toSpawn);
            final BlockPos fallbackPos = pos;
            final EntityType<?> spawnType = finalType;
            final float hpArg = wantHp;
            final int totalSpawn = toSpawn;
            AuthorWorldLawManager.withAuthorSpawning(() -> RealityLogLedger.withSuppressedRecording(() -> {
                for (int i = 0; i < totalSpawn; i++) {
                    BlockPos spSpot = i < spawnSpots.size() ? spawnSpots.get(i) : fallbackPos;
                    Entity spawned = spawnType.create(level);
                    if (spawned instanceof LivingEntity le) {
                        le.moveTo(spSpot.getX() + 0.5, spSpot.getY(), spSpot.getZ() + 0.5, 0.0f, 0.0f);
                        if (hpArg > 0) {
                            le.setHealth(Math.min(le.getMaxHealth(), hpArg));
                        }
                        level.addFreshEntity(le);
                        entry.entityUuids().add(le.getUUID());
                        level.sendParticles(ParticleTypes.SQUID_INK, le.getX(), le.getY() + 0.7, le.getZ(), 14, 0.3, 0.4, 0.3, 0.05);
                    }
                }
            }));
            ResourceLocation newKey = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(finalType);
            if (newKey != null) {
                entry.meta().putString("entityType", newKey.toString());
            }
        } else {
            for (UUID uid : entry.entityUuids()) {
                LivingEntity cur = findLivingByUuids(level.getServer(), List.of(uid));
                if (cur != null) {
                    if (pm.reset().find()) {
                        cur.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                    }
                    if (wantHp > 0) {
                        forceSetHealthOrKill(level, cur, actor, wantHp);
                    }
                }
            }
        }
        entry.setText(clean);
        return true;
    }

    private static boolean redactSpawnEntry(ServerLevel level, @Nullable ServerPlayer actor, RealityLogEntry entry) {
        if (!consumeTension(actor, 10)) {
            return false;
        }
        for (UUID uid : entry.entityUuids()) {
            LivingEntity cur = findLivingByUuids(level.getServer(), List.of(uid));
            if (cur != null && !(cur instanceof Player)) {
                cur.discard();
            }
        }
        return true;
    }

    private static boolean editDamageEntry(ServerLevel level, @Nullable ServerPlayer actor, RealityLogEntry entry, String clean) {
        if (entry.entityUuids().isEmpty()) {
            return false;
        }
        LivingEntity victim = findLivingByUuids(level.getServer(), List.of(entry.entityUuids().get(0)));
        if (victim == null) {
            return false;
        }
        if (!consumeTension(actor, 15)) {
            return false;
        }
        float recordedDmg = entry.meta().getFloat("damageAmount");
        String low = clean.toLowerCase(Locale.ROOT);
        Matcher hm = Pattern.compile("healed\\s+(\\d+(?:\\.\\d+)?)").matcher(low);
        if (hm.find()) {
            float h = safeParseFloat(hm.group(1), 0.0f, 0.0f, 10000.0f);
            victim.heal(recordedDmg + h);
            entry.meta().putFloat("damageAmount", 0.0F);
            entry.meta().putString("inkResult", "healed");
            entry.setText(clean);
            return true;
        }
        Matcher dm = Pattern.compile("dealt\\s+(-?\\d+(?:\\.\\d+)?)").matcher(low);
        if (dm.find()) {
            float newDmg = safeParseFloat(dm.group(1), recordedDmg, 0.0f, 10000.0f);
            float delta = newDmg - recordedDmg;
            if (delta < 0) {
                victim.heal(-delta);
            } else if (delta > 0) {
                forceSetHealthOrKill(level, victim, actor, victim.getHealth() - delta);
            }
            entry.meta().putFloat("damageAmount", newDmg);
            entry.meta().remove("inkResult");
            entry.setText(clean);
            return true;
        }
        return false;
    }

    private static boolean redactDamageEntry(ServerLevel level, @Nullable ServerPlayer actor, RealityLogEntry entry) {
        if (entry.entityUuids().isEmpty() || !consumeTension(actor, 14)) {
            return false;
        }
        LivingEntity victim = findLivingByUuids(level.getServer(), List.of(entry.entityUuids().get(0)));
        if (victim == null) {
            return false;
        }
        float recordedDmg = entry.meta().getFloat("damageAmount");
        if (recordedDmg > 0.0f) {
            victim.heal(recordedDmg);
        }
        return true;
    }

    private static boolean editDeathEntry(ServerLevel level, @Nullable ServerPlayer actor, RealityLogEntry entry, String clean) {
        if (!clean.toLowerCase(Locale.ROOT).contains("survived")) {
            return false;
        }
        boolean isPlayerDeath = entry.meta().getBoolean("isPlayer");
        if (isPlayerDeath && !entry.entityUuids().isEmpty()) {
            ServerPlayer deadPlayer = resolvePlayer(level.getServer(), actor, entry.entityUuids().get(0));
            if (deadPlayer != null && deadPlayer.isDeadOrDying()) {
                return tryRewritePlayerDeathAndRevive(actor, deadPlayer);
            }
        }
        String typeStr = entry.meta().getString("entityType");
        EntityType<?> et = StoryDictionary.resolveEntityType(typeStr);
        if (et != null && !consumeTension(actor, 24)) {
            return false;
        }
        if (et != null) {
            BlockPos bp = entry.originPos();
            AuthorWorldLawManager.withAuthorSpawning(() -> {
                Entity reborn = et.create(level);
                if (reborn instanceof LivingEntity le) {
                    le.moveTo(bp.getX() + 0.5, bp.getY(), bp.getZ() + 0.5, 0.0f, 0.0f);
                    level.addFreshEntity(le);
                    level.sendParticles(ParticleTypes.SQUID_INK, le.getX(), le.getY() + 0.8, le.getZ(), 18, 0.4, 0.5, 0.4, 0.05);
                }
            });
            entry.setText(clean);
            return true;
        }
        return false;
    }

    private static boolean editTargetEntry(ServerLevel level, @Nullable ServerPlayer actor, RealityLogEntry entry, String clean) {
        if (entry.entityUuids().isEmpty() || !consumeTension(actor, 12)) {
            return false;
        }
        LivingEntity mobEnt = findLivingByUuids(level.getServer(), List.of(entry.entityUuids().get(0)));
        if (!(mobEnt instanceof Mob mob)) {
            return false;
        }
        if (clean.toLowerCase(Locale.ROOT).contains("allied") && actor != null) {
            mob.getPersistentData().putUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER, actor.getUUID());
            mob.setTarget(null);
            entry.meta().putString("inkDetail", "allied");
            entry.setText(clean);
            return true;
        }
        mob.setTarget(null);
        entry.meta().putString("inkDetail", "clear");
        entry.setText(clean);
        return true;
    }

    private static boolean redactTargetEntry(ServerLevel level, @Nullable ServerPlayer actor, RealityLogEntry entry) {
        if (entry.entityUuids().isEmpty() || !consumeTension(actor, 8)) {
            return false;
        }
        LivingEntity mobEnt = findLivingByUuids(level.getServer(), List.of(entry.entityUuids().get(0)));
        if (mobEnt instanceof Mob mob) {
            mob.setTarget(null);
            mob.setLastHurtByMob(null);
            return true;
        }
        return false;
    }

    private static boolean editItemEntry(MinecraftServer server, @Nullable ServerPlayer actor, RealityLogEntry entry, String clean) {
        int oldCount = Math.max(1, entry.meta().getInt("itemCount"));

        Item newItem = null;
        int newCount = oldCount;
        Matcher obtM = Pattern.compile("obtained\\s+(.+?)\\s*(?:x(\\d+))?$", Pattern.CASE_INSENSITIVE).matcher(clean);
        if (obtM.find()) {
            newItem = StoryDictionary.resolveItem(obtM.group(1).trim());
            if (obtM.group(2) != null) {
                newCount = Math.max(1, Math.min(64, safeParseInt(obtM.group(2), oldCount)));
            }
        }
        if (newItem == null) {
            for (String tok : clean.split("\\s+")) {
                Item cand = StoryDictionary.resolveItem(tok);
                if (cand != null) {
                    newItem = cand;
                    break;
                }
            }
            Matcher cm = COUNT_PATTERN.matcher(clean);
            if (cm.find()) {
                newCount = Math.max(1, Math.min(64, safeParseInt(cm.group(1), oldCount)));
            }
        }
        if (newItem == null) {
            return false;
        }
        ItemStack granted = new ItemStack(newItem, Math.min(newCount, newItem.getDefaultMaxStackSize()));
        if (granted.isEmpty() || AnomalyDepth.isMetaItem(granted) || newItem instanceof KindnessSwordItem) return false;
        int count = granted.getCount();
        CompoundTag sample = StackData.serializeNBT(granted.copyWithCount(1));
        if (!replaceLoggedItems(server, actor, entry, granted)) return false;
        entry.meta().putString("itemId", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(newItem).toString());
        entry.meta().putInt("itemCount", count);
        entry.meta().put("sample", sample);
        entry.setText(clean);
        return true;
    }

    private static boolean redactItemEntry(MinecraftServer server, @Nullable ServerPlayer actor, RealityLogEntry entry) {
        return replaceLoggedItems(server, actor, entry, ItemStack.EMPTY);
    }

    private static boolean replaceLoggedItems(MinecraftServer server, @Nullable ServerPlayer actor,
                                               RealityLogEntry entry, ItemStack replacement) {
        CompoundTag meta = entry.meta();
        Item old = StoryDictionary.resolveItem(meta.getString("itemId"));
        int count = meta.getInt("itemCount");
        if (old == null || count < 1 || entry.locked() || entry.redacted()) return false;
        // Old logs only had an id. They may touch plain stacks, never tagged replacements.
        ItemStack sample = meta.contains("sample", Tag.TAG_COMPOUND)
                ? StackData.load(meta.getCompound("sample")) : new ItemStack(old);
        if (sample.isEmpty() || !sample.is(old) || AnomalyDepth.isMetaItem(sample)) return false;
        int cost = replacement.isEmpty() ? 10 : 22;
        // Ground rows identify a specific drop. The recorder is not its inventory owner.
        if (meta.contains("groundItem")) {
            if (!meta.hasUUID("groundItem")) return false;
            ServerLevel level = resolveDim(server, entry.dimensionId());
            if (!level.dimension().location().toString().equals(entry.dimensionId())) return false;
            Entity entity = level.getEntity(meta.getUUID("groundItem"));
            if (!(entity instanceof ItemEntity drop) || !drop.isAlive() || drop.getItem().getCount() != count
                    || AnomalyDepth.isMetaItem(drop.getItem()) || !ItemStack.isSameItemSameComponents(sample, drop.getItem())
                    || !consumeTension(actor, cost)) return false;
            if (replacement.isEmpty()) drop.discard();
            else drop.setItem(replacement);
            return true;
        }
        // Validate the complete debit before taking any items or charging tension.
        if (entry.entityUuids().isEmpty()) return false;
        ServerPlayer owner = resolvePlayer(server, actor, entry.entityUuids().get(0));
        if (owner == null) return false;
        var inventory = owner.getInventory();
        var matches = new java.util.ArrayList<ItemStack>();
        int remaining = count;
        for (int i = 0; i < inventory.getContainerSize() && remaining > 0; i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.isEmpty() || AnomalyDepth.isMetaItem(stack) || !ItemStack.isSameItemSameComponents(sample, stack)) continue;
            matches.add(stack);
            remaining -= Math.min(remaining, stack.getCount());
        }
        if (remaining > 0 || !consumeTension(actor, cost)) return false;
        for (ItemStack stack : matches) {
            int take = Math.min(count, stack.getCount());
            stack.shrink(take);
            count -= take;
        }
        if (!replacement.isEmpty()) {
            inventory.add(replacement);
            if (!replacement.isEmpty()) owner.drop(replacement, false);
        }
        inventory.setChanged();
        owner.containerMenu.broadcastChanges();
        return true;
    }

    private static boolean editExplosionEntry(ServerLevel level, @Nullable ServerPlayer actor, RealityLogEntry entry, String clean) {
        String low = clean.toLowerCase(Locale.ROOT).trim();
        int keep=0;
        if (!low.contains("cancel") && !low.contains("撤销") && !low.contains("复原")) {
            Matcher n=Pattern.compile("^(?:保留|剩下|炸毁|留下|掀走)?\\s*([0-9]{1,4})(?:\\s*(?:格|个方块|blocks?))?$").matcher(low);
            if (!n.matches() && !low.matches(".*\\b0 blocks?\\b.*")) return false;
            if (n.matches()) keep=Integer.parseInt(n.group(1));
        }
        if (!restoreExplosionBlocks(level, actor, entry, keep)) return false;
        entry.setText(keep==0?"地貌已复原":"爆炸遗留 "+entry.meta().getInt("blockCount")+" 格缺口");
        if (keep==0) entry.setRedacted(true);
        return true;
    }

    private static boolean restoreExplosionBlocks(ServerLevel level, @Nullable ServerPlayer actor, RealityLogEntry entry) {
        return restoreExplosionBlocks(level, actor, entry, 0);
    }

    private static boolean restoreExplosionBlocks(ServerLevel level, @Nullable ServerPlayer actor, RealityLogEntry entry, int keep) {
        if (!entry.meta().contains("explosionBlocks", Tag.TAG_LIST)) return false;
        ListTag list=entry.meta().getList("explosionBlocks", Tag.TAG_COMPOUND);
        if (keep<0 || keep>=list.size() || !consumeTension(actor, 20)) return false;
        // Restore the rim first. Keep the still-missing states for the next edit or a final erasure.
        var blocks=new java.util.ArrayList<CompoundTag>();
        for (int i=0;i<list.size();i++) blocks.add(list.getCompound(i));
        if (keep>0) blocks.sort(java.util.Comparator.comparingDouble(bt ->
                entry.originPos().distSqr(new BlockPos(bt.getInt("x"),bt.getInt("y"),bt.getInt("z")))));
        var holderGetter = level.holderLookup(Registries.BLOCK);
        for (int i=keep;i<blocks.size();i++) {
            CompoundTag bt = blocks.get(i);
            BlockPos bp = new BlockPos(bt.getInt("x"), bt.getInt("y"), bt.getInt("z"));
            BlockState st = NbtUtils.readBlockState(holderGetter, bt.getCompound("state"));
            level.setBlock(bp, st, 3);
            if (bt.contains("be", Tag.TAG_COMPOUND)) {
                BlockEntity be = BlockEntity.loadStatic(bp, st, bt.getCompound("be"), com.abovethememe.port.Port.registries());
                if (be != null) {
                    level.setBlockEntity(be);
                }
            }
        }
        ListTag remaining=new ListTag();
        for (int i=0;i<keep;i++) remaining.add(blocks.get(i));
        entry.meta().put("explosionBlocks",remaining);
        entry.meta().putInt("blockCount",Math.max(0,entry.meta().getInt("blockCount")-(blocks.size()-keep)));
        BlockPos c = entry.originPos();
        if (actor == null || !BrushTraces.held(actor))
            level.sendParticles(ParticleTypes.SQUID_INK, c.getX() + 0.5, c.getY() + 1.0, c.getZ() + 0.5, 28, 2.0, 1.0, 2.0, 0.05);
        return true;
    }

    private static boolean editAnomalyEntry(ServerLevel level, @Nullable ServerPlayer actor, RealityLogEntry entry, String clean) {
        Matcher pm = Pattern.compile("(?<![\\d.-])(\\d{1,3})%").matcher(clean);
        if (AnomalyLog.isFlattening(entry) && (clean.equalsIgnoreCase("3d")
                || clean.contains("恢复三维") || clean.contains("is2d=false"))) {
            return redactAnomalyEntry(level, actor, entry);
        }
        if (!pm.find()) return false;
        int pct = safeParseInt(pm.group(1), -1);
        if (pct == 0) return redactAnomalyEntry(level, actor, entry);
        return pct > 0 && pct <= 100 && reviseAnomaly(level, actor, entry, pct);
    }

    private static boolean redactAnomalyEntry(ServerLevel level, @Nullable ServerPlayer actor, RealityLogEntry entry) {
        if (!reviseAnomaly(level, actor, entry, 0)) return false;
        entry.setRedacted(true);
        entry.setLocked(false);
        return true;
    }

    private static boolean reviseAnomaly(ServerLevel level, @Nullable ServerPlayer actor, RealityLogEntry entry, int pct) {
        LivingEntity victim = findLivingByUuids(level.getServer(), entry.entityUuids());
        if (victim == null && actor != null && entry.entityUuids().contains(actor.getUUID())) victim = actor;
        if (victim == null || !victim.isAlive() || !(victim.level() instanceof ServerLevel current)) return false;
        if (AnomalyLog.isFlattening(entry)) {
            return pct == 0 && com.abovethememe.capability.flat2d.Flat2dCapabilityProvider.get(victim)
                    .map(cap -> cap.is2d()).orElse(false) && consumeTension(actor, 22)
                    && com.abovethememe.core.dayun.DayunManager.restoreEntityTo3d(current, victim);
        }

        AnomalyLog kind = AnomalyLog.kind(entry);
        if (kind == null) return false;
        var state = kind.state(victim);
        if (state == null || (!state.isFullyTransformed() && state.getAlienationProgress() <= 0)) return false;
        // Revalidate the *specific* infection, including a final hit after the last log refresh.
        if (state.isFullyTransformed() && !AnomalyLog.canReviseFinalized()) {
            entry.setLocked(true);
            if (actor != null) actor.displayClientMessage(Component.translatable(
                    "message." + AboveTheMemeMod.MOD_ID + ".author_brush.locked_anomaly").withStyle(ChatFormatting.DARK_RED), true);
            return false;
        }
        if (!consumeTension(actor, pct == 0 ? 22 : 24)) return false;
        kind.revise(current, victim, state, pct);
        entry.meta().putInt("progress", pct);
        entry.meta().putInt("stage", state.getStage());
        entry.setLocked(state.isFullyTransformed());
        entry.setText(String.format(Locale.ROOT, "%s afflicted by %s stage=%d progress=%d%%",
                victim.getName().getString(), entry.meta().getString("memeName"), state.getStage(), pct));
        return true;
    }

    public static boolean isLockedAnomalyTarget(@Nullable LivingEntity victim) {
        if (victim == null) {
            return false;
        }
        return KindnessCapabilityProvider.get(victim).map(c -> c.isFullyTransformed()).orElse(false)
                || MadubiaoCapabilityProvider.get(victim).map(c -> c.isFullyTransformed()).orElse(false)
                || BitterMelancholyCapabilityProvider.get(victim).map(c -> c.isFullyTransformed()).orElse(false)
                || com.abovethememe.capability.mimicry.MimicryCapabilityProvider.get(victim).map(c -> c.isFullyTransformed()).orElse(false);
    }

    public static boolean tryRewriteOwnDeathAndRevive(ServerPlayer player) {
        return tryRewritePlayerDeathAndRevive(player, player);
    }

    public static boolean tryRewritePlayerDeathAndRevive(@Nullable ServerPlayer actor, ServerPlayer deadPlayer) {
        if (deadPlayer == null || !deadPlayer.isDeadOrDying() || !ServerConfig.AUTHOR_BRUSH_ENABLED.get()) {
            return false;
        }
        MinecraftServer server = deadPlayer.getServer();
        ServerPlayer operator = actor != null ? actor : deadPlayer;
        if (server == null || !hasPermission(server, operator)) {
            return false;
        }
        if (!AuthorBrushEvents.canRewriteDeath(operator)) {
            return false;
        }
        AuthorRealityWorldData data = AuthorRealityWorldData.get(server);
        AuthorRealityWorldData.PlayerNarrativeState st = data.getOrCreatePlayerState(operator.getUUID());
        ServerLevel ow = server.overworld();
        long now = ow != null ? ow.getGameTime() : operator.serverLevel().getGameTime();
        if (now < st.getDeathRewriteCooldownEndTick()) {
            return false;
        }
        if (!consumeTension(operator, 55)) {
            return false;
        }

        com.abovethememe.core.conceptknife.InPlaceReviveHelper.DeathOrigin origin =
                com.abovethememe.core.conceptknife.InPlaceReviveHelper.resolveDeathOrigin(deadPlayer);
        ServerLevel destLevel = origin.level();

        AuthorBrushEvents.setDeferRespawnBrushRestore(true);
        ServerPlayer revived;
        try {
            revived = com.abovethememe.core.conceptknife.InPlaceReviveHelper.respawnInPlace(deadPlayer, origin, true);
        } finally {
            AuthorBrushEvents.setDeferRespawnBrushRestore(false);
        }
        AuthorAnnotationManager.restoreSoulboundVault(revived);
        CompoundTag deadPd = deadPlayer.getPersistentData();
        CompoundTag revivedPd = revived.getPersistentData();
        AuthorBrushEvents.restoreSavedBrushes(revived, revivedPd);
        deadPd.remove(AuthorBrushEvents.TAG_KEEP_BRUSH_ON_RESPAWN);
        deadPd.remove(AuthorBrushEvents.TAG_SAVED_BRUSH_NBT);
        deadPd.remove(AuthorBrushEvents.TAG_SAVED_BRUSH_LIST);
        com.abovethememe.network.ModNetwork.sendToPlayer(revived,
                com.abovethememe.network.AuthorBrushSyncPacket.forDeathBrushState(false));
        revived.invulnerableTime = 80;
        revived.clearFire();
        revived.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 120, 0, false, false));
        revived.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 4, false, false));
        revived.setHealth(revived.getMaxHealth());
        st.setDeathRewriteCooldownEndTick(now + ServerConfig.AUTHOR_BRUSH_DEATH_REWRITE_COOLDOWN_SEC.get() * 20L);
        data.markStateDirty();

        // Mark latest player DEATH log entry as survived
        List<RealityLogEntry> entries = RealityLogLedger.getEntriesSnapshot();
        for (int i = entries.size() - 1; i >= 0; i--) {
            RealityLogEntry e = entries.get(i);
            if (e.category() == RealityLogEntry.Category.DEATH && e.entityUuids().contains(revived.getUUID())) {
                e.setText(revived.getName().getString() + " survived (rewritten by Author's Brush)");
                break;
            }
        }
        ExternalRealityLogWatcher.markDirty();

        destLevel.sendParticles(ParticleTypes.SQUID_INK, revived.getX(), revived.getY() + 1.0, revived.getZ(), 32, 0.5, 0.8, 0.5, 0.08);
        destLevel.playSound(null, revived.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0f, 1.1f);
        if (revived == operator || com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(revived)) {
            revived.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".author_brush.death_rewritten")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
        }
        if (operator != deadPlayer) {
            operator.displayClientMessage(Component.literal("✦ 已从现实日志改写死亡条目，复活「" + revived.getDisplayName().getString() + "」！")
                    .withStyle(ChatFormatting.GOLD), true);
        }
        return true;
    }

    private static String stripLogPrefix(String line) {
        if (line == null) {
            return "";
        }
        return line.replaceFirst("^\\[#\\d{4}]\\s*\\[[A-Z_]+]\\s*", "").trim();
    }

    private static ServerLevel resolveDim(MinecraftServer server, String dimId) {
        ResourceLocation rl = ResourceLocation.tryParse(dimId);
        if (rl != null) {
            ServerLevel sl = server.getLevel(ResourceKey.create(Registries.DIMENSION, rl));
            if (sl != null) return sl;
        }
        return server.overworld();
    }

    @Nullable
    public static LivingEntity findLivingByUuids(MinecraftServer server, List<UUID> uuids) {
        if (server == null || uuids == null) {
            return null;
        }
        for (UUID uid : uuids) {
            for (ServerLevel sl : server.getAllLevels()) {
                Entity e = sl.getEntity(uid);
                if (e instanceof LivingEntity le && le.isAlive()) {
                    return le;
                }
            }
            ServerPlayer online = server.getPlayerList().getPlayer(uid);
            if (online != null) {
                return online;
            }
        }
        return null;
    }

    @Nullable
    private static ServerPlayer resolvePlayer(MinecraftServer server, @Nullable ServerPlayer actor, UUID uuid) {
        if (uuid == null) {
            return null;
        }
        ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
        if (sp != null) return sp;
        if (actor != null && actor.getUUID().equals(uuid)) return actor;
        return null;
    }

    private static int safeParseInt(String s, int fallback) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static long safeParseLong(String s, long fallback) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static float safeParseFloat(String s, float fallback, float min, float max) {
        try {
            float v = Float.parseFloat(s);
            return Float.isFinite(v) ? net.minecraft.util.Mth.clamp(v, min, max) : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static boolean parseBool(String s, boolean fallback) {
        if (s == null || s.isEmpty()) return fallback;
        String low = s.trim().toLowerCase(Locale.ROOT);
        if ("false".equals(low) || "0".equals(low) || "no".equals(low) || "off".equals(low) || "否".equals(low) || "关闭".equals(low)) {
            return false;
        }
        if ("true".equals(low) || "1".equals(low) || "yes".equals(low) || "on".equals(low) || "是".equals(low) || "开启".equals(low)) {
            return true;
        }
        return fallback;
    }

    private static double parseDouble(String s, double fallback) {
        Matcher m = NUM_PATTERN.matcher(s);
        if (m.find()) {
            try {
                double v = Double.parseDouble(m.group(1));
                if (Double.isFinite(v)) {
                    return v;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return fallback;
    }
}

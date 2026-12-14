package com.abovethememe.world;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Persists MEME-005 Author's Brush global World Laws, Reality Zones, and per-player Narrative Tension.
 */
public class AuthorRealityWorldData extends SavedData {
    private static final String DATA_NAME = "abovethememe_author_reality";

    public enum TimeLock {
        NONE, DAY, NIGHT;

        public static TimeLock parse(String s) {
            if (s == null) return NONE;
            String up = s.trim().toUpperCase(Locale.ROOT);
            return switch (up) {
                case "DAY", "白昼", "白天", "正午", "清晨" -> DAY;
                case "NIGHT", "黑夜", "夜晚", "午夜" -> NIGHT;
                default -> NONE;
            };
        }
    }

    public enum WeatherLock {
        NONE, CLEAR, RAIN, THUNDER;

        public static WeatherLock parse(String s) {
            if (s == null) return NONE;
            String up = s.trim().toUpperCase(Locale.ROOT);
            return switch (up) {
                case "CLEAR", "SUN", "晴", "晴空", "朗日" -> CLEAR;
                case "RAIN", "雨", "下雨" -> RAIN;
                case "THUNDER", "STORM", "雷暴", "雷雨" -> THUNDER;
                default -> NONE;
            };
        }
    }

    public enum AiAggressionMode {
        NORMAL, PEACEFUL, CHAOS;

        public static AiAggressionMode parse(String s) {
            if (s == null) return NORMAL;
            String up = s.trim().toUpperCase(Locale.ROOT);
            return switch (up) {
                case "PEACEFUL", "和平", "停战" -> PEACEFUL;
                case "CHAOS", "混乱", "混战", "大乱斗" -> CHAOS;
                default -> NORMAL;
            };
        }
    }

    public record RealityZoneData(
            String id,
            String dimensionId,
            double x,
            double y,
            double z,
            double radius,
            String ruleType,
            String label,
            @Nullable UUID ownerUuid
    ) {
        public CompoundTag toTag() {
            CompoundTag t = new CompoundTag();
            t.putString("id", id);
            t.putString("dim", dimensionId);
            t.putDouble("x", x);
            t.putDouble("y", y);
            t.putDouble("z", z);
            t.putDouble("r", radius);
            t.putString("rule", ruleType);
            t.putString("label", label);
            if (ownerUuid != null) {
                t.putUUID("owner", ownerUuid);
            }
            return t;
        }

        public static RealityZoneData fromTag(CompoundTag t) {
            double x = t.getDouble("x"), y = t.getDouble("y"), z = t.getDouble("z");
            double r = t.contains("r") ? t.getDouble("r") : 24.0;
            return new RealityZoneData(
                    t.getString("id"),
                    t.getString("dim"),
                    Double.isFinite(x) ? x : 0.0,
                    Double.isFinite(y) ? y : 64.0,
                    Double.isFinite(z) ? z : 0.0,
                    Double.isFinite(r) ? Math.max(1.0, Math.min(512.0, r)) : 24.0,
                    t.getString("rule"),
                    t.getString("label"),
                    t.hasUUID("owner") ? t.getUUID("owner") : null
            );
        }
    }

    public static class PlayerNarrativeState {
        private int tension = 0;
        private long exhaustionEndTick = 0L;
        private long deathRewriteCooldownEndTick = 0L;

        public int getTension() {
            return tension;
        }

        public void setTension(int tension) {
            this.tension = Math.max(0, Math.min(100, tension));
        }

        public long getExhaustionEndTick() {
            return exhaustionEndTick;
        }

        public void setExhaustionEndTick(long exhaustionEndTick) {
            this.exhaustionEndTick = exhaustionEndTick;
        }

        public long getDeathRewriteCooldownEndTick() {
            return deathRewriteCooldownEndTick;
        }

        public void setDeathRewriteCooldownEndTick(long deathRewriteCooldownEndTick) {
            this.deathRewriteCooldownEndTick = deathRewriteCooldownEndTick;
        }
    }

    private TimeLock lockTime = TimeLock.NONE;
    private WeatherLock lockWeather = WeatherLock.NONE;
    private boolean modTerrainGriefDisabled = false;
    private boolean modInfectionSpreadDisabled = false;
    private double infectionSpreadRate = 1.0;
    private boolean modEvolutionLocked = false;
    private double globalDamageScale = 1.0;
    private double globalGravityScale = 1.0;
    private AiAggressionMode aiAggressionMode = AiAggressionMode.NORMAL;
    private final Set<String> blockedSpawnNamespaces = new LinkedHashSet<>();
    public final com.abovethememe.core.authorbrush.AuthoredLaws authoredLaws=new com.abovethememe.core.authorbrush.AuthoredLaws();
    private final List<RealityZoneData> zones = new ArrayList<>();
    private final Map<UUID, PlayerNarrativeState> playerStates = new LinkedHashMap<>();

    public static AuthorRealityWorldData get(@Nullable MinecraftServer server) {
        if (server == null) {
            return new AuthorRealityWorldData();
        }
        ServerLevel overworld = server.overworld();
        if (overworld == null) {
            overworld = server.getLevel(Level.OVERWORLD);
        }
        if (overworld == null) {
            return new AuthorRealityWorldData();
        }
        return overworld.getDataStorage().computeIfAbsent(new net.minecraft.world.level.saveddata.SavedData.Factory<>(AuthorRealityWorldData::new, (tag, provider) -> AuthorRealityWorldData.load(tag)), DATA_NAME
        );
    }

    public TimeLock getLockTime() {
        return lockTime;
    }

    public void setLockTime(TimeLock lockTime) {
        this.lockTime = lockTime == null ? TimeLock.NONE : lockTime;
        setDirty();
    }

    public WeatherLock getLockWeather() {
        return lockWeather;
    }

    public void setLockWeather(WeatherLock lockWeather) {
        this.lockWeather = lockWeather == null ? WeatherLock.NONE : lockWeather;
        setDirty();
    }

    public boolean isModTerrainGriefDisabled() {
        return modTerrainGriefDisabled;
    }

    public void setModTerrainGriefDisabled(boolean modTerrainGriefDisabled) {
        this.modTerrainGriefDisabled = modTerrainGriefDisabled;
        setDirty();
    }

    public boolean isModInfectionSpreadDisabled() {
        return modInfectionSpreadDisabled;
    }

    public void setModInfectionSpreadDisabled(boolean modInfectionSpreadDisabled) {
        this.modInfectionSpreadDisabled = modInfectionSpreadDisabled;
        setDirty();
    }

    public double getInfectionSpreadRate() {
        return infectionSpreadRate;
    }

    public void setInfectionSpreadRate(double infectionSpreadRate) {
        if (!Double.isFinite(infectionSpreadRate)) {
            return;
        }
        this.infectionSpreadRate = Math.max(0.0, Math.min(5.0, infectionSpreadRate));
        setDirty();
    }

    public boolean isModEvolutionLocked() {
        return modEvolutionLocked;
    }

    public void setModEvolutionLocked(boolean modEvolutionLocked) {
        this.modEvolutionLocked = modEvolutionLocked;
        setDirty();
    }

    public double getGlobalDamageScale() {
        return globalDamageScale;
    }

    public void setGlobalDamageScale(double globalDamageScale) {
        if (!Double.isFinite(globalDamageScale)) {
            return;
        }
        this.globalDamageScale = Math.max(0.0, Math.min(10.0, globalDamageScale));
        setDirty();
    }

    public double getGlobalGravityScale() {
        return globalGravityScale;
    }

    public void setGlobalGravityScale(double globalGravityScale) {
        if (!Double.isFinite(globalGravityScale)) {
            return;
        }
        this.globalGravityScale = Math.max(0.05, Math.min(4.0, globalGravityScale));
        setDirty();
    }

    public AiAggressionMode getAiAggressionMode() {
        return aiAggressionMode;
    }

    public void setAiAggressionMode(AiAggressionMode aiAggressionMode) {
        this.aiAggressionMode = aiAggressionMode == null ? AiAggressionMode.NORMAL : aiAggressionMode;
        setDirty();
    }

    public Set<String> getBlockedSpawnNamespaces() {
        return Collections.unmodifiableSet(blockedSpawnNamespaces);
    }

    public boolean isSpawnNamespaceBlocked(String ns) {
        if (ns == null || ns.isEmpty()) {
            return false;
        }
        return blockedSpawnNamespaces.contains(ns.toLowerCase(Locale.ROOT));
    }

    public void setSpawnNamespaceBlocked(String ns, boolean blocked) {
        if (ns == null || ns.isEmpty()) {
            return;
        }
        String norm = ns.toLowerCase(Locale.ROOT).trim();
        if (blocked) {
            blockedSpawnNamespaces.add(norm);
        } else {
            blockedSpawnNamespaces.remove(norm);
        }
        setDirty();
    }

    public List<RealityZoneData> getZones() {
        return zones;
    }

    public void addZone(RealityZoneData zone) {
        zones.add(zone);
        setDirty();
    }

    public boolean removeZone(String zoneId) {
        boolean removed = zones.removeIf(z -> z.id().equals(zoneId));
        if (removed) {
            setDirty();
        }
        return removed;
    }

    public PlayerNarrativeState getOrCreatePlayerState(UUID uuid) {
        return playerStates.computeIfAbsent(uuid, k -> new PlayerNarrativeState());
    }

    public void markStateDirty() {
        setDirty();
    }

    public void resetAllForDefaults() {
        authoredLaws.load(new ListTag());
        lockTime = TimeLock.NONE;
        lockWeather = WeatherLock.NONE;
        modTerrainGriefDisabled = false;
        modInfectionSpreadDisabled = false;
        infectionSpreadRate = 1.0;
        modEvolutionLocked = false;
        globalDamageScale = 1.0;
        globalGravityScale = 1.0;
        aiAggressionMode = AiAggressionMode.NORMAL;
        blockedSpawnNamespaces.clear();
        zones.clear();
        playerStates.clear();
        setDirty();
    }

    public Map<String, String> exportWorldLawMap() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("lock_time", lockTime.name());
        map.put("lock_weather", lockWeather.name());
        map.put("mod_terrain_grief", String.valueOf(!modTerrainGriefDisabled));
        map.put("mod_infection_spread", String.valueOf(!modInfectionSpreadDisabled));
        map.put("spread_rate", String.format(Locale.ROOT, "%.2f", infectionSpreadRate));
        map.put("mod_evolution_lock", String.valueOf(modEvolutionLocked));
        map.put("global_damage_scale", String.format(Locale.ROOT, "%.2f", globalDamageScale));
        map.put("global_gravity_scale", String.format(Locale.ROOT, "%.2f", globalGravityScale));
        map.put("mod_ai_aggression", aiAggressionMode.name());
        for (String ns : blockedSpawnNamespaces) {
            map.put("mod_spawn:" + ns, "false");
        }
        return map;
    }

    public static AuthorRealityWorldData load(CompoundTag tag) {
        AuthorRealityWorldData data = new AuthorRealityWorldData();
        data.restoreFromTag(tag);
        return data;
    }

    public void restoreFromTag(CompoundTag tag) {
        authoredLaws.load(tag.getList("AuthoredLaws", net.minecraft.nbt.Tag.TAG_COMPOUND));
        lockTime = TimeLock.parse(tag.getString("lockTime"));
        lockWeather = WeatherLock.parse(tag.getString("lockWeather"));
        modTerrainGriefDisabled = tag.getBoolean("modTerrainGriefDisabled");
        modInfectionSpreadDisabled = tag.getBoolean("modInfectionSpreadDisabled");
        double rawSpread = tag.contains("infectionSpreadRate") ? tag.getDouble("infectionSpreadRate") : 1.0;
        infectionSpreadRate = Double.isFinite(rawSpread) ? Math.max(0.0, Math.min(5.0, rawSpread)) : 1.0;
        modEvolutionLocked = tag.getBoolean("modEvolutionLocked");
        double rawDmg = tag.contains("globalDamageScale") ? tag.getDouble("globalDamageScale") : 1.0;
        globalDamageScale = Double.isFinite(rawDmg) ? Math.max(0.0, Math.min(10.0, rawDmg)) : 1.0;
        double rawGrav = tag.contains("globalGravityScale") ? tag.getDouble("globalGravityScale") : 1.0;
        globalGravityScale = Double.isFinite(rawGrav) ? Math.max(0.05, Math.min(4.0, rawGrav)) : 1.0;
        aiAggressionMode = AiAggressionMode.parse(tag.getString("aiAggressionMode"));
        blockedSpawnNamespaces.clear();
        if (tag.contains("blockedSpawnNamespaces", Tag.TAG_LIST)) {
            ListTag list = tag.getList("blockedSpawnNamespaces", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                blockedSpawnNamespaces.add(list.getString(i));
            }
        }
        zones.clear();
        if (tag.contains("zones", Tag.TAG_LIST)) {
            ListTag list = tag.getList("zones", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                zones.add(RealityZoneData.fromTag(list.getCompound(i)));
            }
        }
        playerStates.clear();
        if (tag.contains("playerStates", Tag.TAG_LIST)) {
            ListTag list = tag.getList("playerStates", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag p = list.getCompound(i);
                if (p.hasUUID("uuid")) {
                    PlayerNarrativeState st = getOrCreatePlayerState(p.getUUID("uuid"));
                    st.setTension(p.getInt("tension"));
                    st.setExhaustionEndTick(p.getLong("exhaustionEndTick"));
                    st.setDeathRewriteCooldownEndTick(p.getLong("deathRewriteCooldownEndTick"));
                }
            }
        }
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        tag.put("AuthoredLaws",authoredLaws.save());
        tag.putString("lockTime", lockTime.name());
        tag.putString("lockWeather", lockWeather.name());
        tag.putBoolean("modTerrainGriefDisabled", modTerrainGriefDisabled);
        tag.putBoolean("modInfectionSpreadDisabled", modInfectionSpreadDisabled);
        tag.putDouble("infectionSpreadRate", infectionSpreadRate);
        tag.putBoolean("modEvolutionLocked", modEvolutionLocked);
        tag.putDouble("globalDamageScale", globalDamageScale);
        tag.putDouble("globalGravityScale", globalGravityScale);
        tag.putString("aiAggressionMode", aiAggressionMode.name());
        ListTag nsList = new ListTag();
        for (String ns : blockedSpawnNamespaces) {
            nsList.add(StringTag.valueOf(ns));
        }
        tag.put("blockedSpawnNamespaces", nsList);
        ListTag zList = new ListTag();
        for (RealityZoneData z : zones) {
            zList.add(z.toTag());
        }
        tag.put("zones", zList);
        ListTag pList = new ListTag();
        for (var e : playerStates.entrySet()) {
            CompoundTag p = new CompoundTag();
            p.putUUID("uuid", e.getKey());
            p.putInt("tension", e.getValue().getTension());
            p.putLong("exhaustionEndTick", e.getValue().getExhaustionEndTick());
            p.putLong("deathRewriteCooldownEndTick", e.getValue().getDeathRewriteCooldownEndTick());
            pList.add(p);
        }
        tag.put("playerStates", pList);
        return tag;
    }
}

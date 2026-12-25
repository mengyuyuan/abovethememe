package com.abovethememe.capability.sever;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class SeveredCapabilityImpl implements ISeveredCapability {
    private int severedJsonMask;
    private double maxHealthCutFactor = 1.0;
    private int timeFreezeTicks;
    private int zoneFreezeTicks;
    private float delayedBurstDamage;
    private int noGravityOverrideTicks;
    private final Map<Integer, Integer> borrowedTraits = new HashMap<>();
    private String borrowedDisguiseEntityId = "";
    private CompoundTag borrowedDisguiseNbt = new CompoundTag();
    private final Set<String> severedKeys = new HashSet<>();
    // Goals hold references to the mob/world. Keep them on this instance only.
    // On reload the mob constructs new goals and enforcement detaches them again.
    private CompoundTag cutSources = new CompoundTag();
    // Exact borrowed specs, including frozen attacks. Display names and selection indices are not stable.
    private CompoundTag skillMultipliers = new CompoundTag();

    public double skillMultiplier(String spec) {
        return skillMultipliers.contains(spec, Tag.TAG_DOUBLE) ? skillMultipliers.getDouble(spec) : 1.0;
    }

    public void skillMultiplier(String spec, double factor) {
        if (factor == 1.0 || factor < 0 || !Double.isFinite(factor)) skillMultipliers.remove(spec);
        else skillMultipliers.putDouble(spec, factor);
    }

    public void trackSource(String slot, CompoundTag source) {
        if (source == null) cutSources.remove(slot);
        else cutSources.put(slot, source.copy());
    }

    public CompoundTag takeSource(String slot) {
        var source = cutSources.getCompound(slot);
        cutSources.remove(slot);
        return source;
    }

    private final Map<String, java.util.List<Runnable>> cutGoals = new HashMap<>();

    public void rememberCutGoal(String key, Runnable undo) {
        cutGoals.computeIfAbsent(key, ignored -> new java.util.ArrayList<>()).add(undo);
    }

    public void restoreCutGoals(String key) {
        var actions = cutGoals.remove(key);
        if (actions != null) actions.forEach(Runnable::run);
    }

    private String borrowedInfectionEffectId = "";
    private final Map<String, String> borrowedBlockSpecials = new LinkedHashMap<>();
    private CompoundTag borrowedContainerTag = new CompoundTag();
    private final Set<String> borrowedImmunityFlags = new HashSet<>();
    private String carriedBlockStateId = "";
    private String borrowedBlockId = "";
    private float borrowedBlockHardness = 1.5f;
    private float entityMineProgress = 0.0f;
    private int borrowedEnergyStored = 0;
    private int borrowedEnergyPerTick = 0;
    private final Map<String, Double> borrowedCustomAttributes = new LinkedHashMap<>();
    private final Map<String, Integer> borrowedPermanentEffects = new LinkedHashMap<>();
    private final List<String> borrowedSkillKeys = new ArrayList<>();
    private final List<String> borrowedNativeOnHitEntities = new ArrayList<>();
    private final List<String> borrowedActiveSkills = new ArrayList<>();
    private int activeSkillIndex;
    private final Set<String> borrowedBioPassives = new HashSet<>();
    private int evolutionPoints;
    private final Set<String> borrowedFactionNamespaces = new HashSet<>();
    private int phaseWalkTicks;
    private int pigment = -1;
    private int stainTicks;
    private int steamTicks;
    private boolean heavySteam;
    private int liquidSolidifyTicks;
    private long rebirthCooldownEndTick;
    private int halfDeadTicks;
    private long severDeathCooldownEndTick;
    private long rewindCooldownEndTick;
    private long bypassDamageCapUntilTick;
    private int resonanceHits;
    private boolean conceptOverrideActive;
    private int splitDepth;
    private int sliceHalfSign;
    private float sliceNormalX = 0.0f;
    private float sliceNormalY = 1.0f;
    private float sliceNormalZ = 0.0f;
    private int desktopWalkTicks;
    private float customScaleFactor = 1.0f;
    @javax.annotation.Nullable
    private java.util.UUID respawnAnchorEntityUuid;
    private String respawnAnchorDim = "";
    private double respawnAnchorLastX;
    private double respawnAnchorLastY;
    private double respawnAnchorLastZ;
    private String personalCloudMode = "";
    private String graftedSoundId = "";
    private CompoundTag borrowedVillagerOffers = new CompoundTag();
    private int starvationDrainTicks;
    private int drySuffocateTicks;
    private final Deque<PlayerSnapshot> snapshotHistory = new ArrayDeque<>(42);

    @Override
    public int getSeveredJsonMask() {
        return severedJsonMask;
    }

    @Override
    public void setSeveredJsonMask(int mask) {
        this.severedJsonMask = mask;
    }

    @Override
    public boolean hasSeveredTrait(int traitBit) {
        return (severedJsonMask & traitBit) != 0;
    }

    @Override
    public void addSeveredTrait(int traitBit) {
        this.severedJsonMask |= traitBit;
    }

    @Override
    public void removeSeveredTrait(int traitBit) {
        this.severedJsonMask &= ~traitBit;
    }

    @Override
    public double getMaxHealthCutFactor() {
        return maxHealthCutFactor;
    }

    @Override
    public void setMaxHealthCutFactor(double factor) {
        this.maxHealthCutFactor = Math.max(0.001, Math.min(1.0, factor));
    }

    @Override
    public int getTimeFreezeTicks() {
        return Math.max(timeFreezeTicks, zoneFreezeTicks);
    }

    @Override
    public void setZoneFreezeTicks(int ticks) {
        zoneFreezeTicks = Math.min(4, Math.max(0, ticks));
    }

    @Override
    public void extendTimeFreeze(int ticks) {
        timeFreezeTicks = Math.max(timeFreezeTicks, ticks);
    }

    @Override
    public int tickTimeFreeze() {
        if (timeFreezeTicks > 0) timeFreezeTicks--;
        if (zoneFreezeTicks > 0) zoneFreezeTicks--;
        return getTimeFreezeTicks();
    }

    @Override
    public void setTimeFreezeTicks(int ticks) {
        this.timeFreezeTicks = Math.max(0, ticks);
    }

    @Override
    public float getDelayedBurstDamage() {
        return delayedBurstDamage;
    }

    @Override
    public void setDelayedBurstDamage(float dmg) {
        this.delayedBurstDamage = Math.max(0.0f, dmg);
    }

    @Override
    public void addDelayedBurstDamage(float dmg) {
        this.delayedBurstDamage = Math.max(0.0f, this.delayedBurstDamage + dmg);
    }

    @Override
    public int getNoGravityOverrideTicks() {
        return noGravityOverrideTicks;
    }

    @Override
    public void setNoGravityOverrideTicks(int ticks) {
        this.noGravityOverrideTicks = Math.max(0, ticks);
    }

    @Override
    public Map<Integer, Integer> getBorrowedTraits() {
        return borrowedTraits;
    }

    @Override
    public void addBorrowedTrait(int traitBit, int durationTicks) {
        borrowedTraits.put(traitBit, durationTicks >= 1_000_000_000 ? PERMANENT_DURATION : Math.max(1, durationTicks));
    }

    @Override
    public void removeBorrowedTrait(int traitBit) {
        borrowedTraits.remove(traitBit);
        if (traitBit == TRAIT_MODEL_TEXTURE) {
            borrowedDisguiseEntityId = "";
            borrowedDisguiseNbt = new CompoundTag();
        } else if (traitBit == TRAIT_INFECTION_AURA) {
            borrowedInfectionEffectId = "";
        } else if (traitBit == TRAIT_BLOCK_SPECIAL) {
            borrowedBlockSpecials.clear();
            setSteam(0,false);
            liquidSolidifyTicks = 0;
        } else if (traitBit == TRAIT_IMMUNITIES) {
            borrowedImmunityFlags.clear();
        } else if (traitBit == TRAIT_ATTRIBUTES) {
            borrowedCustomAttributes.remove("core:atk");
            borrowedCustomAttributes.remove("core:armor");
            borrowedCustomAttributes.remove("core:speed");
        }
    }

    @Override
    public boolean hasBorrowedTrait(int traitBit) {
        return borrowedTraits.getOrDefault(traitBit, 0) > 0;
    }

    @Override
    public void tickBorrowedTraits() {
        if (borrowedTraits.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<Integer, Integer>> it = borrowedTraits.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Integer> entry = it.next();
            int cur = entry.getValue();
            if (cur >= 1_000_000_000) {
                continue;
            }
            int next = cur - 1;
            if (next <= 0) {
                it.remove();
                if (entry.getKey() == ISeveredCapability.TRAIT_MODEL_TEXTURE) {
                    borrowedDisguiseEntityId = "";
                    borrowedDisguiseNbt = new CompoundTag();
                } else if (entry.getKey() == ISeveredCapability.TRAIT_INFECTION_AURA) {
                    borrowedInfectionEffectId = "";
                } else if (entry.getKey() == ISeveredCapability.TRAIT_BLOCK_SPECIAL) {
                    borrowedBlockSpecials.clear();
                    setSteam(0,false);
                    liquidSolidifyTicks = 0;
                } else if (entry.getKey() == ISeveredCapability.TRAIT_IMMUNITIES) {
                    borrowedImmunityFlags.clear();
                } else if (entry.getKey() == ISeveredCapability.TRAIT_ATTRIBUTES) {
                    borrowedCustomAttributes.remove("core:atk");
                    borrowedCustomAttributes.remove("core:armor");
                    borrowedCustomAttributes.remove("core:speed");
                }
            } else {
                entry.setValue(next);
            }
        }
    }

    @Override
    public String getBorrowedDisguiseEntityId() {
        return borrowedDisguiseEntityId;
    }

    @Override
    public void setBorrowedDisguiseEntityId(String entityTypeId) {
        this.borrowedDisguiseEntityId = entityTypeId == null ? "" : entityTypeId;
    }

    @Override
    public CompoundTag getBorrowedDisguiseNbt() {
        return borrowedDisguiseNbt.copy();
    }

    @Override
    public void setBorrowedDisguiseNbt(CompoundTag nbt) {
        this.borrowedDisguiseNbt = nbt == null ? new CompoundTag() : nbt.copy();
    }

    @Override
    public Set<String> getSeveredKeys() {
        return severedKeys;
    }

    @Override
    public void addSeveredKey(String key) {
        if (key != null && !key.isEmpty()) {
            severedKeys.add(key);
        }
    }

    @Override
    public boolean hasSeveredKey(String key) {
        return key != null && severedKeys.contains(key);
    }

    @Override
    public String getBorrowedInfectionEffectId() {
        return borrowedInfectionEffectId;
    }

    @Override
    public void setBorrowedInfectionEffectId(String effectId) {
        this.borrowedInfectionEffectId = effectId == null ? "" : effectId;
    }

    @Override
    public String getBorrowedBlockSpecialKind() {
        return borrowedBlockSpecials.isEmpty() ? "" : borrowedBlockSpecials.keySet().iterator().next();
    }

    @Override
    public void setBorrowedBlockSpecialKind(String kind) {
        borrowedBlockSpecials.clear();
        if (kind != null && !kind.isEmpty()) {
            borrowedBlockSpecials.put(kind, "");
        } else {
            setSteam(0,false);
            liquidSolidifyTicks = 0;
        }
    }

    @Override
    public Map<String, String> getBorrowedBlockSpecials() {
        return borrowedBlockSpecials;
    }

    @Override
    public void addBorrowedBlockSpecial(String kind, String sourceBlockId) {
        if (kind != null && !kind.isEmpty()) {
            borrowedBlockSpecials.put(kind, sourceBlockId == null ? "" : sourceBlockId);
        }
    }

    @Override
    public void removeBorrowedBlockSpecial(String kind) {
        if (kind != null) {
            borrowedBlockSpecials.remove(kind);
            if ("fluid_flow_lava".equals(kind) || "fluid_flow_water".equals(kind)
                    || com.abovethememe.core.conceptknife.FluidBody.matches(kind)) {
                setSteam(0,false);
                liquidSolidifyTicks = 0;
            }
        }
    }

    @Override
    public boolean hasBorrowedBlockSpecial(String kind) {
        return kind != null && !kind.isEmpty() && borrowedBlockSpecials.containsKey(kind);
    }

    @Override
    public String getBorrowedBlockSpecialSourceId(String kind) {
        if (kind == null) {
            return "";
        }
        String src = borrowedBlockSpecials.get(kind);
        return (src == null || src.isEmpty()) ? borrowedBlockId : src;
    }

    @Override
    public CompoundTag getBorrowedContainerTag() {
        return borrowedContainerTag.copy();
    }

    @Override
    public void setBorrowedContainerTag(CompoundTag tag) {
        this.borrowedContainerTag = tag == null ? new CompoundTag() : tag.copy();
    }

    @Override
    public Set<String> getBorrowedImmunityFlags() {
        return borrowedImmunityFlags;
    }

    @Override
    public void addBorrowedImmunityFlag(String flag) {
        if (flag != null && !flag.isEmpty()) {
            borrowedImmunityFlags.add(flag);
        }
    }

    @Override
    public void clearBorrowedImmunityFlags() {
        borrowedImmunityFlags.clear();
    }

    @Override
    public String getCarriedBlockStateId() {
        return carriedBlockStateId;
    }

    @Override
    public void setCarriedBlockStateId(String blockId) {
        this.carriedBlockStateId = blockId == null ? "" : blockId;
    }

    @Override
    public Map<String, Double> getBorrowedCustomAttributes() {
        return borrowedCustomAttributes;
    }

    @Override
    public void putBorrowedCustomAttribute(String attrId, double val) {
        if (attrId != null && !attrId.isEmpty() && Double.isFinite(val)) {
            borrowedCustomAttributes.put(attrId, val);
        }
    }

    @Override
    public void removeBorrowedCustomAttribute(String attrId) {
        if (attrId != null) {
            borrowedCustomAttributes.remove(attrId);
        }
    }

    @Override
    public Map<String, Integer> getBorrowedPermanentEffects() {
        return borrowedPermanentEffects;
    }

    @Override
    public void putBorrowedPermanentEffect(String effectId, int amp) {
        if (effectId != null && !effectId.isEmpty()) {
            borrowedPermanentEffects.put(effectId, Math.max(0, amp));
        }
    }

    @Override
    public void removeBorrowedPermanentEffect(String effectId) {
        if (effectId != null) {
            borrowedPermanentEffects.remove(effectId);
        }
    }

    @Override
    public List<String> getBorrowedSkillKeys() {
        return borrowedSkillKeys;
    }

    @Override
    public void addBorrowedSkillKey(String skillKey) {
        if (skillKey != null && !skillKey.isEmpty() && !borrowedSkillKeys.contains(skillKey)) {
            borrowedSkillKeys.add(skillKey);
        }
    }

    @Override
    public void removeBorrowedSkillKey(String skillKey) {
        if (skillKey != null) {
            borrowedSkillKeys.remove(skillKey);
        }
    }

    @Override
    public long getRebirthCooldownEndTick() {
        return rebirthCooldownEndTick;
    }

    @Override
    public void setRebirthCooldownEndTick(long tick) {
        this.rebirthCooldownEndTick = tick;
    }

    @Override
    public int getHalfDeadTicks() {
        return halfDeadTicks;
    }

    @Override
    public void setHalfDeadTicks(int ticks) {
        this.halfDeadTicks = Math.max(0, ticks);
    }

    @Override
    public long getSeverDeathCooldownEndTick() {
        return severDeathCooldownEndTick;
    }

    @Override
    public void setSeverDeathCooldownEndTick(long tick) {
        this.severDeathCooldownEndTick = tick;
    }

    @Override
    public long getRewindCooldownEndTick() {
        return rewindCooldownEndTick;
    }

    @Override
    public void setRewindCooldownEndTick(long tick) {
        this.rewindCooldownEndTick = tick;
    }

    @Override
    public long getBypassDamageCapUntilTick() {
        return bypassDamageCapUntilTick;
    }

    @Override
    public void setBypassDamageCapUntilTick(long tick) {
        this.bypassDamageCapUntilTick = tick;
    }

    @Override
    public int getResonanceHits() {
        return resonanceHits;
    }

    @Override
    public void setResonanceHits(int hits) {
        this.resonanceHits = Math.max(0, hits);
    }

    @Override
    public boolean isConceptOverrideActive() {
        return conceptOverrideActive;
    }

    @Override
    public void setConceptOverrideActive(boolean active) {
        this.conceptOverrideActive = active;
    }

    @Override
    public int getSplitDepth() {
        return splitDepth;
    }

    @Override
    public void setSplitDepth(int depth) {
        this.splitDepth = Math.max(0, depth);
    }

    @Override
    public int getSliceHalfSign() {
        return sliceHalfSign;
    }

    @Override
    public void setSliceHalfSign(int sign) {
        this.sliceHalfSign = sign == 0 ? 0 : (sign > 0 ? 1 : -1);
    }

    @Override
    public float getSliceNormalX() {
        return sliceNormalX;
    }

    @Override
    public float getSliceNormalY() {
        return sliceNormalY;
    }

    @Override
    public float getSliceNormalZ() {
        return sliceNormalZ;
    }

    @Override
    public void setSliceNormal(float nx, float ny, float nz) {
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len > 1e-5f) {
            this.sliceNormalX = nx / len;
            this.sliceNormalY = ny / len;
            this.sliceNormalZ = nz / len;
        }
    }

    @Override
    public int getDesktopWalkTicks() {
        return desktopWalkTicks;
    }

    @Override
    public void setDesktopWalkTicks(int ticks) {
        this.desktopWalkTicks = Math.max(0, ticks);
    }

    @Override
    public Deque<PlayerSnapshot> getSnapshotHistory() {
        return snapshotHistory;
    }

    @Override
    public void pushSnapshot(PlayerSnapshot snapshot) {
        if (snapshotHistory.size() >= 40) {
            snapshotHistory.pollFirst();
        }
        snapshotHistory.addLast(snapshot);
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        if (!skillMultipliers.isEmpty()) tag.put("skillMultipliers", skillMultipliers.copy());
        if (!cutSources.isEmpty()) tag.put("cutSources", cutSources.copy());
        tag.putInt("severedJsonMask", severedJsonMask);
        tag.putDouble("maxHealthCutFactor", maxHealthCutFactor);
        tag.putInt("timeFreezeTicks", timeFreezeTicks);
        tag.putInt("zoneFreezeTicks", zoneFreezeTicks);
        tag.putFloat("delayedBurstDamage", delayedBurstDamage);
        tag.putInt("noGravityOverrideTicks", noGravityOverrideTicks);
        tag.putInt("halfDeadTicks", halfDeadTicks);
        tag.putLong("severDeathCooldownEndTick", severDeathCooldownEndTick);
        tag.putLong("rewindCooldownEndTick", rewindCooldownEndTick);
        tag.putLong("bypassDamageCapUntilTick", bypassDamageCapUntilTick);
        tag.putInt("resonanceHits", resonanceHits);
        tag.putBoolean("conceptOverrideActive", conceptOverrideActive);
        tag.putInt("splitDepth", splitDepth);
        tag.putInt("sliceHalfSign", sliceHalfSign);
        tag.putFloat("sliceNormalX", sliceNormalX);
        tag.putFloat("sliceNormalY", sliceNormalY);
        tag.putFloat("sliceNormalZ", sliceNormalZ);
        tag.putInt("desktopWalkTicks", desktopWalkTicks);
        if (pigment >= 0) {
            tag.putInt("pigment", pigment);
            tag.putInt("stainTicks", stainTicks);
        }
        if (steamTicks != 0) {
            tag.putInt("steamTicks",steamTicks);
            if (heavySteam) tag.putBoolean("heavySteam",true);
        }
        tag.putInt("liquidSolidifyTicks", liquidSolidifyTicks);
        tag.putFloat("customScaleFactor", customScaleFactor);
        if (respawnAnchorEntityUuid != null) {
            tag.putUUID("respawnAnchorUuid", respawnAnchorEntityUuid);
            tag.putString("respawnAnchorDim", respawnAnchorDim);
            tag.putDouble("respawnAnchorX", respawnAnchorLastX);
            tag.putDouble("respawnAnchorY", respawnAnchorLastY);
            tag.putDouble("respawnAnchorZ", respawnAnchorLastZ);
        }
        if (!personalCloudMode.isEmpty()) {
            tag.putString("personalCloudMode", personalCloudMode);
        }
        if (!graftedSoundId.isEmpty()) {
            tag.putString("graftedSoundId", graftedSoundId);
        }
        if (!borrowedVillagerOffers.isEmpty()) {
            tag.put("borrowedVillagerOffers", borrowedVillagerOffers.copy());
        }
        tag.putInt("starvationDrainTicks", starvationDrainTicks);
        tag.putInt("drySuffocateTicks", drySuffocateTicks);

        CompoundTag borrowedTag = new CompoundTag();
        for (Map.Entry<Integer, Integer> e : borrowedTraits.entrySet()) {
            borrowedTag.putInt(String.valueOf(e.getKey()), e.getValue());
        }
        tag.put("borrowedTraits", borrowedTag);
        if (!borrowedDisguiseEntityId.isEmpty()) {
            tag.putString("borrowedDisguiseEntityId", borrowedDisguiseEntityId);
        }
        if (!borrowedDisguiseNbt.isEmpty()) {
            tag.put("borrowedDisguiseNbt", borrowedDisguiseNbt.copy());
        }
        if (!severedKeys.isEmpty()) {
            ListTag list = new ListTag();
            for (String k : severedKeys) {
                list.add(StringTag.valueOf(k));
            }
            tag.put("severedKeys", list);
        }
        if (!borrowedInfectionEffectId.isEmpty()) {
            tag.putString("borrowedInfectionEffectId", borrowedInfectionEffectId);
        }
        if (!borrowedBlockSpecials.isEmpty()) {
            CompoundTag spMap = new CompoundTag();
            for (Map.Entry<String, String> e : borrowedBlockSpecials.entrySet()) {
                spMap.putString(e.getKey(), e.getValue() == null ? "" : e.getValue());
            }
            tag.put("borrowedBlockSpecials", spMap);
            tag.putString("borrowedBlockSpecialKind", borrowedBlockSpecials.keySet().iterator().next());
        }
        if (!borrowedContainerTag.isEmpty()) {
            tag.put("borrowedContainerTag", borrowedContainerTag.copy());
        }
        if (!borrowedImmunityFlags.isEmpty()) {
            ListTag immList = new ListTag();
            for (String f : borrowedImmunityFlags) {
                immList.add(StringTag.valueOf(f));
            }
            tag.put("borrowedImmunityFlags", immList);
        }
        if (!carriedBlockStateId.isEmpty()) {
            tag.putString("carriedBlockStateId", carriedBlockStateId);
        }
        if (!borrowedBlockId.isEmpty()) {
            tag.putString("borrowedBlockId", borrowedBlockId);
        }
        tag.putFloat("borrowedBlockHardness", borrowedBlockHardness);
        tag.putFloat("entityMineProgress", entityMineProgress);
        tag.putInt("borrowedEnergyStored", borrowedEnergyStored);
        tag.putInt("borrowedEnergyPerTick", borrowedEnergyPerTick);
        if (!borrowedCustomAttributes.isEmpty()) {
            CompoundTag attrTag = new CompoundTag();
            for (Map.Entry<String, Double> e : borrowedCustomAttributes.entrySet()) {
                attrTag.putDouble(e.getKey(), e.getValue());
            }
            tag.put("borrowedCustomAttrs", attrTag);
        }
        if (!borrowedPermanentEffects.isEmpty()) {
            CompoundTag effTag = new CompoundTag();
            for (Map.Entry<String, Integer> e : borrowedPermanentEffects.entrySet()) {
                effTag.putInt(e.getKey(), e.getValue());
            }
            tag.put("borrowedPermEffects", effTag);
        }
        if (!borrowedSkillKeys.isEmpty()) {
            ListTag skills = new ListTag();
            for (String sk : borrowedSkillKeys) {
                skills.add(StringTag.valueOf(sk));
            }
            tag.put("borrowedSkills", skills);
        }
        tag.putLong("rebirthCooldownEndTick", rebirthCooldownEndTick);
        if (!borrowedNativeOnHitEntities.isEmpty()) {
            ListTag l = new ListTag();
            for (String s : borrowedNativeOnHitEntities) {
                l.add(StringTag.valueOf(s));
            }
            tag.put("borrowedNativeOnHit", l);
        }
        if (!borrowedActiveSkills.isEmpty()) {
            ListTag l = new ListTag();
            for (String s : borrowedActiveSkills) {
                l.add(StringTag.valueOf(s));
            }
            tag.put("borrowedActiveSkills", l);
        }
        tag.putInt("activeSkillIndex", activeSkillIndex);
        if (!borrowedBioPassives.isEmpty()) {
            ListTag l = new ListTag();
            for (String s : borrowedBioPassives) {
                l.add(StringTag.valueOf(s));
            }
            tag.put("borrowedBioPassives", l);
        }
        tag.putInt("evolutionPoints", evolutionPoints);
        if (!borrowedFactionNamespaces.isEmpty()) {
            ListTag l = new ListTag();
            for (String f : borrowedFactionNamespaces) {
                l.add(StringTag.valueOf(f));
            }
            tag.put("borrowedFactions", l);
        }
        tag.putInt("phaseWalkTicks", phaseWalkTicks);
        return tag;
    }

    @Override
    public List<String> getBorrowedNativeOnHitEntities() {
        return borrowedNativeOnHitEntities;
    }

    @Override
    public void addBorrowedNativeOnHitEntity(String entityTypeId) {
        if (entityTypeId != null && !entityTypeId.isEmpty() && !borrowedNativeOnHitEntities.contains(entityTypeId)) {
            if (borrowedNativeOnHitEntities.size() >= 6) {
                skillMultipliers.remove("native_hit:" + borrowedNativeOnHitEntities.remove(0));
            }
            borrowedNativeOnHitEntities.add(entityTypeId);
        }
    }

    @Override
    public void removeBorrowedNativeOnHitEntity(String entityTypeId) {
        if (entityTypeId != null) {
            skillMultipliers.remove("native_hit:" + entityTypeId);
            borrowedNativeOnHitEntities.remove(entityTypeId);
        }
    }

    @Override
    public List<String> getBorrowedActiveSkills() {
        return borrowedActiveSkills;
    }

    @Override
    public void addBorrowedActiveSkill(String skillSpec) {
        if (skillSpec != null && !skillSpec.isEmpty() && !borrowedActiveSkills.contains(skillSpec)) {
            borrowedActiveSkills.add(skillSpec);
        }
    }

    @Override
    public void removeBorrowedActiveSkill(String skillSpec) {
        if (skillSpec != null) {
            skillMultipliers.remove(skillSpec);
            borrowedActiveSkills.remove(skillSpec);
            if (activeSkillIndex >= borrowedActiveSkills.size()) {
                activeSkillIndex = 0;
            }
        }
    }

    @Override
    public int getActiveSkillIndex() {
        return activeSkillIndex;
    }

    @Override
    public void setActiveSkillIndex(int index) {
        this.activeSkillIndex = Math.max(0, index);
    }

    @Override
    public Set<String> getBorrowedBioPassives() {
        return borrowedBioPassives;
    }

    @Override
    public void addBorrowedBioPassive(String passive) {
        if (passive != null && !passive.isEmpty()) {
            borrowedBioPassives.add(passive);
        }
    }

    @Override
    public void removeBorrowedBioPassive(String passive) {
        if (passive != null) {
            borrowedBioPassives.remove(passive);
        }
    }

    @Override
    public int getEvolutionPoints() {
        return evolutionPoints;
    }

    @Override
    public void setEvolutionPoints(int pts) {
        this.evolutionPoints = Math.max(0, Math.min(1000, pts));
    }

    @Override
    public void addEvolutionPoints(int delta) {
        setEvolutionPoints(this.evolutionPoints + delta);
    }

    @Override
    public Set<String> getBorrowedFactionNamespaces() {
        return borrowedFactionNamespaces;
    }

    @Override
    public void addBorrowedFactionNamespace(String faction) {
        if (faction != null && !faction.isEmpty()) {
            borrowedFactionNamespaces.add(faction);
        }
    }

    @Override
    public void removeBorrowedFactionNamespace(String faction) {
        if (faction != null) {
            borrowedFactionNamespaces.remove(faction);
        }
    }

    @Override
    public int getPhaseWalkTicks() {
        return phaseWalkTicks;
    }

    @Override
    public void setPhaseWalkTicks(int ticks) {
        this.phaseWalkTicks = Math.max(0, ticks);
    }

    @Override
    public int getPigment() { return pigment; }

    @Override
    public int getStainTicks() { return stainTicks; }

    @Override
    public void setPigment(int rgb, int ticks) {
        pigment = rgb < 0 ? -1 : (rgb & 0xFFFFFF);
        stainTicks = pigment < 0 ? 0 : Math.max(0, Math.min(600, ticks));
    }

    @Override public int getSteamTicks() { return steamTicks; }
    @Override public boolean isHeavySteam() { return heavySteam; }
    @Override public void setSteam(int ticks, boolean heavy) {
        steamTicks = Math.max(-20,Math.min(99,ticks));
        heavySteam = steamTicks >= 20 && heavy;
    }

    @Override
    public int getLiquidSolidifyTicks() {
        return liquidSolidifyTicks;
    }

    @Override
    public void setLiquidSolidifyTicks(int ticks) {
        this.liquidSolidifyTicks = Math.max(0, ticks);
    }

    @Override
    public String getBorrowedBlockId() {
        return borrowedBlockId;
    }

    @Override
    public void setBorrowedBlockId(String blockId) {
        this.borrowedBlockId = blockId == null ? "" : blockId;
    }

    @Override
    public float getBorrowedBlockHardness() {
        return borrowedBlockHardness;
    }

    @Override
    public void setBorrowedBlockHardness(float hardness) {
        this.borrowedBlockHardness = hardness;
    }

    @Override
    public float getEntityMineProgress() {
        return entityMineProgress;
    }

    @Override
    public void setEntityMineProgress(float progress) {
        this.entityMineProgress = Math.max(0.0f, Math.min(1.0f, progress));
    }

    @Override
    public int getBorrowedEnergyStored() {
        return borrowedEnergyStored;
    }

    @Override
    public void setBorrowedEnergyStored(int energy) {
        this.borrowedEnergyStored = Math.max(0, Math.min(100_000, energy));
    }

    @Override
    public int getBorrowedEnergyPerTick() {
        return borrowedEnergyPerTick;
    }

    @Override
    public void setBorrowedEnergyPerTick(int rate) {
        this.borrowedEnergyPerTick = Math.max(0, rate);
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        skillMultipliers = tag.getCompound("skillMultipliers").copy();
        cutSources = tag.getCompound("cutSources").copy();
        severedJsonMask = tag.getInt("severedJsonMask");
        double rawCut = tag.contains("maxHealthCutFactor") ? tag.getDouble("maxHealthCutFactor") : 1.0;
        setMaxHealthCutFactor(Double.isFinite(rawCut) ? rawCut : 1.0);
        timeFreezeTicks = Math.max(0, tag.getInt("timeFreezeTicks"));
        setZoneFreezeTicks(tag.getInt("zoneFreezeTicks"));
        float rawBurst = tag.getFloat("delayedBurstDamage");
        delayedBurstDamage = (Float.isFinite(rawBurst) && rawBurst > 0.0f) ? rawBurst : 0.0f;
        noGravityOverrideTicks = Math.max(0, tag.getInt("noGravityOverrideTicks"));
        halfDeadTicks = Math.max(0, tag.getInt("halfDeadTicks"));
        severDeathCooldownEndTick = tag.getLong("severDeathCooldownEndTick");
        rewindCooldownEndTick = tag.getLong("rewindCooldownEndTick");
        bypassDamageCapUntilTick = tag.getLong("bypassDamageCapUntilTick");
        resonanceHits = Math.max(0, tag.getInt("resonanceHits"));
        conceptOverrideActive = tag.getBoolean("conceptOverrideActive");
        splitDepth = Math.max(0, tag.getInt("splitDepth"));
        sliceHalfSign = Math.max(-1, Math.min(1, tag.getInt("sliceHalfSign")));
        if (tag.contains("sliceNormalY")) {
            float nx = tag.getFloat("sliceNormalX");
            float ny = tag.getFloat("sliceNormalY");
            float nz = tag.getFloat("sliceNormalZ");
            if (Float.isFinite(nx) && Float.isFinite(ny) && Float.isFinite(nz)
                    && (nx * nx + ny * ny + nz * nz) > 1e-6f) {
                sliceNormalX = nx;
                sliceNormalY = ny;
                sliceNormalZ = nz;
            } else {
                sliceNormalX = 0.0f;
                sliceNormalY = 1.0f;
                sliceNormalZ = 0.0f;
            }
        } else {
            sliceNormalX = 0.0f;
            sliceNormalY = 1.0f;
            sliceNormalZ = 0.0f;
        }
        desktopWalkTicks = Math.max(0, tag.getInt("desktopWalkTicks"));
        setPigment(tag.contains("pigment") ? tag.getInt("pigment") : -1, tag.getInt("stainTicks"));
        setSteam(tag.getInt("steamTicks"),tag.getBoolean("heavySteam"));
        liquidSolidifyTicks = Math.max(0, tag.getInt("liquidSolidifyTicks"));

        borrowedTraits.clear();
        if (tag.contains("borrowedTraits")) {
            CompoundTag borrowedTag = tag.getCompound("borrowedTraits");
            for (String key : borrowedTag.getAllKeys()) {
                try {
                    borrowedTraits.put(Integer.parseInt(key), borrowedTag.getInt(key));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        borrowedDisguiseEntityId = tag.getString("borrowedDisguiseEntityId");
        borrowedDisguiseNbt = tag.contains("borrowedDisguiseNbt") ? tag.getCompound("borrowedDisguiseNbt").copy() : new CompoundTag();

        severedKeys.clear();
        if (tag.contains("severedKeys", Tag.TAG_LIST)) {
            ListTag list = tag.getList("severedKeys", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                severedKeys.add(list.getString(i));
            }
        }
        cutGoals.keySet().retainAll(severedKeys);
        borrowedInfectionEffectId = tag.getString("borrowedInfectionEffectId");
        borrowedBlockSpecials.clear();
        borrowedBlockId = tag.getString("borrowedBlockId");
        if (tag.contains("borrowedBlockSpecials", Tag.TAG_COMPOUND)) {
            CompoundTag spMap = tag.getCompound("borrowedBlockSpecials");
            for (String k : spMap.getAllKeys()) {
                borrowedBlockSpecials.put(k, spMap.getString(k));
            }
        } else {
            String legacyKind = tag.getString("borrowedBlockSpecialKind");
            if (!legacyKind.isEmpty()) {
                borrowedBlockSpecials.put(legacyKind, borrowedBlockId);
            }
        }
        borrowedContainerTag = tag.contains("borrowedContainerTag", Tag.TAG_COMPOUND)
                ? tag.getCompound("borrowedContainerTag").copy() : new CompoundTag();
        borrowedImmunityFlags.clear();
        if (tag.contains("borrowedImmunityFlags", Tag.TAG_LIST)) {
            ListTag immList = tag.getList("borrowedImmunityFlags", Tag.TAG_STRING);
            for (int i = 0; i < immList.size(); i++) {
                borrowedImmunityFlags.add(immList.getString(i));
            }
        }
        carriedBlockStateId = tag.getString("carriedBlockStateId");
        float rawHard = tag.contains("borrowedBlockHardness") ? tag.getFloat("borrowedBlockHardness") : 1.5f;
        borrowedBlockHardness = Float.isFinite(rawHard) ? rawHard : 1.5f;
        float rawMine = tag.getFloat("entityMineProgress");
        entityMineProgress = Float.isFinite(rawMine) ? Math.max(0.0f, Math.min(1.0f, rawMine)) : 0.0f;
        borrowedEnergyStored = Math.min(100_000, Math.max(0, tag.getInt("borrowedEnergyStored")));
        borrowedEnergyPerTick = Math.max(0, tag.getInt("borrowedEnergyPerTick"));

        borrowedCustomAttributes.clear();
        if (tag.contains("borrowedCustomAttrs", Tag.TAG_COMPOUND)) {
            CompoundTag attrTag = tag.getCompound("borrowedCustomAttrs");
            for (String k : attrTag.getAllKeys()) {
                double val = attrTag.getDouble(k);
                if (Double.isFinite(val)) {
                    borrowedCustomAttributes.put(k, val);
                }
            }
        }

        borrowedPermanentEffects.clear();
        if (tag.contains("borrowedPermEffects", Tag.TAG_COMPOUND)) {
            CompoundTag effTag = tag.getCompound("borrowedPermEffects");
            for (String k : effTag.getAllKeys()) {
                borrowedPermanentEffects.put(k, effTag.getInt(k));
            }
        }

        borrowedSkillKeys.clear();
        if (tag.contains("borrowedSkills", Tag.TAG_LIST)) {
            ListTag list = tag.getList("borrowedSkills", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                borrowedSkillKeys.add(list.getString(i));
            }
        }
        rebirthCooldownEndTick = tag.getLong("rebirthCooldownEndTick");

        borrowedNativeOnHitEntities.clear();
        if (tag.contains("borrowedNativeOnHit", Tag.TAG_LIST)) {
            ListTag l = tag.getList("borrowedNativeOnHit", Tag.TAG_STRING);
            for (int i = 0; i < l.size(); i++) {
                borrowedNativeOnHitEntities.add(l.getString(i));
            }
        }
        borrowedActiveSkills.clear();
        if (tag.contains("borrowedActiveSkills", Tag.TAG_LIST)) {
            ListTag l = tag.getList("borrowedActiveSkills", Tag.TAG_STRING);
            for (int i = 0; i < l.size(); i++) {
                borrowedActiveSkills.add(l.getString(i));
            }
        }
        activeSkillIndex = Math.max(0, tag.getInt("activeSkillIndex"));
        borrowedBioPassives.clear();
        if (tag.contains("borrowedBioPassives", Tag.TAG_LIST)) {
            ListTag l = tag.getList("borrowedBioPassives", Tag.TAG_STRING);
            for (int i = 0; i < l.size(); i++) {
                borrowedBioPassives.add(l.getString(i));
            }
        }
        evolutionPoints = Math.max(0, Math.min(1000, tag.getInt("evolutionPoints")));
        borrowedFactionNamespaces.clear();
        if (tag.contains("borrowedFactions", Tag.TAG_LIST)) {
            ListTag l = tag.getList("borrowedFactions", Tag.TAG_STRING);
            for (int i = 0; i < l.size(); i++) {
                borrowedFactionNamespaces.add(l.getString(i));
            }
        }
        phaseWalkTicks = Math.max(0, tag.getInt("phaseWalkTicks"));
        float rawScale = tag.contains("customScaleFactor") ? tag.getFloat("customScaleFactor") : 1.0f;
        setCustomScaleFactor(Float.isFinite(rawScale) ? rawScale : 1.0f);
        respawnAnchorEntityUuid = tag.hasUUID("respawnAnchorUuid") ? tag.getUUID("respawnAnchorUuid") : null;
        respawnAnchorDim = tag.getString("respawnAnchorDim");
        respawnAnchorLastX = tag.getDouble("respawnAnchorX");
        respawnAnchorLastY = tag.getDouble("respawnAnchorY");
        respawnAnchorLastZ = tag.getDouble("respawnAnchorZ");
        personalCloudMode = tag.getString("personalCloudMode");
        graftedSoundId = tag.getString("graftedSoundId");
        borrowedVillagerOffers = tag.contains("borrowedVillagerOffers", Tag.TAG_COMPOUND)
                ? tag.getCompound("borrowedVillagerOffers").copy() : new CompoundTag();
        starvationDrainTicks = Math.max(0, tag.getInt("starvationDrainTicks"));
        drySuffocateTicks = Math.max(0, tag.getInt("drySuffocateTicks"));
    }

    @Override
    public float getCustomScaleFactor() {
        return customScaleFactor;
    }

    @Override
    public void setCustomScaleFactor(float scale) {
        if (!Float.isFinite(scale) || scale <= 0.0f) {
            this.customScaleFactor = 1.0f;
        } else {
            this.customScaleFactor = Math.max(0.20f, Math.min(5.0f, scale));
        }
    }

    @Override
    @javax.annotation.Nullable
    public java.util.UUID getRespawnAnchorEntityUuid() {
        return respawnAnchorEntityUuid;
    }

    @Override
    public void setRespawnAnchorEntityUuid(@javax.annotation.Nullable java.util.UUID uuid) {
        this.respawnAnchorEntityUuid = uuid;
    }

    @Override
    public String getRespawnAnchorDim() {
        return respawnAnchorDim;
    }

    @Override
    public void setRespawnAnchorDim(String dim) {
        this.respawnAnchorDim = dim == null ? "" : dim;
    }

    @Override
    public double getRespawnAnchorLastX() {
        return respawnAnchorLastX;
    }

    @Override
    public double getRespawnAnchorLastY() {
        return respawnAnchorLastY;
    }

    @Override
    public double getRespawnAnchorLastZ() {
        return respawnAnchorLastZ;
    }

    @Override
    public void setRespawnAnchorLastPos(double x, double y, double z) {
        this.respawnAnchorLastX = Double.isFinite(x) ? x : 0.0;
        this.respawnAnchorLastY = Double.isFinite(y) ? y : 64.0;
        this.respawnAnchorLastZ = Double.isFinite(z) ? z : 0.0;
    }

    @Override
    public String getPersonalCloudMode() {
        return personalCloudMode;
    }

    @Override
    public void setPersonalCloudMode(String mode) {
        this.personalCloudMode = mode == null ? "" : mode;
    }

    @Override
    public String getGraftedSoundId() {
        return graftedSoundId;
    }

    @Override
    public void setGraftedSoundId(String soundId) {
        this.graftedSoundId = soundId == null ? "" : soundId;
    }

    @Override
    public CompoundTag getBorrowedVillagerOffers() {
        return borrowedVillagerOffers.copy();
    }

    @Override
    public void setBorrowedVillagerOffers(CompoundTag offersTag) {
        this.borrowedVillagerOffers = offersTag == null ? new CompoundTag() : offersTag.copy();
    }

    @Override
    public int getStarvationDrainTicks() {
        return starvationDrainTicks;
    }

    @Override
    public void setStarvationDrainTicks(int ticks) {
        this.starvationDrainTicks = Math.max(0, ticks);
    }

    @Override
    public int getDrySuffocateTicks() {
        return drySuffocateTicks;
    }

    @Override
    public void setDrySuffocateTicks(int ticks) {
        this.drySuffocateTicks = Math.max(0, ticks);
    }

    @Override
    public void copyFrom(ISeveredCapability other) {
        deserializeNBT(other.serializeNBT());
    }
}

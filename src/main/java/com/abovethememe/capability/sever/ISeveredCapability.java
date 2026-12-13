package com.abovethememe.capability.sever;

import net.minecraft.nbt.CompoundTag;

import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;

public interface ISeveredCapability {
    int PERMANENT_DURATION = Integer.MAX_VALUE;

    int TRAIT_IMMUNITIES = 1 << 0;
    int TRAIT_PHYSICS = 1 << 1;
    int TRAIT_ATTRIBUTES = 1 << 2;
    int TRAIT_LOOT_TABLE = 1 << 3;
    int TRAIT_MODEL_TEXTURE = 1 << 4;
    int TRAIT_AI_GOALS = 1 << 5;

    // Universal Mod-Mechanism Laws (Parasite / Fungal / Sculk / Titan / Boss)
    int TRAIT_DAMAGE_CAP = 1 << 6;
    int TRAIT_TRUE_DAMAGE = 1 << 7;
    int TRAIT_INFECTION_AURA = 1 << 8;
    int TRAIT_REBIRTH_SUMMON = 1 << 9;
    int TRAIT_REGEN_COLONY = 1 << 10;

    // Block Mechanics
    int TRAIT_BLOCK_HARDNESS = 1 << 11;
    int TRAIT_BLOCK_PHASE = 1 << 12;
    int TRAIT_BLOCK_LIGHT = 1 << 13;
    int TRAIT_BLOCK_BLAST = 1 << 14;
    int TRAIT_BLOCK_SPECIAL = 1 << 15;

    record PlayerSnapshot(double x, double y, double z, float health, int foodLevel, float yRot, float xRot, String dimension) {
        public PlayerSnapshot(double x, double y, double z, float health, int foodLevel, float yRot, float xRot) {
            this(x, y, z, health, foodLevel, yRot, xRot, "");
        }
    }

    int getSeveredJsonMask();
    void setSeveredJsonMask(int mask);
    boolean hasSeveredTrait(int traitBit);
    void addSeveredTrait(int traitBit);
    void removeSeveredTrait(int traitBit);

    double getMaxHealthCutFactor();
    void setMaxHealthCutFactor(double factor);

    int getTimeFreezeTicks();
    /** The visible countdown is the longer clock. Setting a personal freeze never cancels a zone. */
    void setTimeFreezeTicks(int ticks);
    void extendTimeFreeze(int ticks);
    void setZoneFreezeTicks(int ticks);
    int tickTimeFreeze();

    float getDelayedBurstDamage();
    void setDelayedBurstDamage(float dmg);
    void addDelayedBurstDamage(float dmg);

    int getNoGravityOverrideTicks();
    void setNoGravityOverrideTicks(int ticks);

    Map<Integer, Integer> getBorrowedTraits();
    void addBorrowedTrait(int traitBit, int durationTicks);
    void removeBorrowedTrait(int traitBit);
    boolean hasBorrowedTrait(int traitBit);
    void tickBorrowedTraits();

    String getBorrowedDisguiseEntityId();
    void setBorrowedDisguiseEntityId(String entityTypeId);

    CompoundTag getBorrowedDisguiseNbt();
    void setBorrowedDisguiseNbt(CompoundTag nbt);

    Set<String> getSeveredKeys();
    void addSeveredKey(String key);
    boolean hasSeveredKey(String key);

    String getBorrowedInfectionEffectId();
    void setBorrowedInfectionEffectId(String effectId);

    String getBorrowedBlockSpecialKind();
    void setBorrowedBlockSpecialKind(String kind);

    Map<String, String> getBorrowedBlockSpecials();
    void addBorrowedBlockSpecial(String kind, String sourceBlockId);
    void removeBorrowedBlockSpecial(String kind);
    boolean hasBorrowedBlockSpecial(String kind);
    String getBorrowedBlockSpecialSourceId(String kind);

    CompoundTag getBorrowedContainerTag();
    void setBorrowedContainerTag(CompoundTag tag);

    Set<String> getBorrowedImmunityFlags();
    void addBorrowedImmunityFlag(String flag);
    void clearBorrowedImmunityFlags();

    String getCarriedBlockStateId();
    void setCarriedBlockStateId(String blockId);

    String getBorrowedBlockId();
    void setBorrowedBlockId(String blockId);

    float getBorrowedBlockHardness();
    void setBorrowedBlockHardness(float hardness);

    float getEntityMineProgress();
    void setEntityMineProgress(float progress);

    int getBorrowedEnergyStored();
    void setBorrowedEnergyStored(int energy);

    int getBorrowedEnergyPerTick();
    void setBorrowedEnergyPerTick(int rate);

    Map<String, Double> getBorrowedCustomAttributes();
    void putBorrowedCustomAttribute(String attrId, double val);
    void removeBorrowedCustomAttribute(String attrId);

    Map<String, Integer> getBorrowedPermanentEffects();
    void putBorrowedPermanentEffect(String effectId, int amp);
    void removeBorrowedPermanentEffect(String effectId);

    List<String> getBorrowedSkillKeys();
    void addBorrowedSkillKey(String skillKey);
    void removeBorrowedSkillKey(String skillKey);

    long getRebirthCooldownEndTick();
    void setRebirthCooldownEndTick(long tick);

    List<String> getBorrowedNativeOnHitEntities();
    void addBorrowedNativeOnHitEntity(String entityTypeId);
    void removeBorrowedNativeOnHitEntity(String entityTypeId);

    List<String> getBorrowedActiveSkills();
    void addBorrowedActiveSkill(String skillSpec);
    void removeBorrowedActiveSkill(String skillSpec);

    int getActiveSkillIndex();
    void setActiveSkillIndex(int index);

    Set<String> getBorrowedBioPassives();
    void addBorrowedBioPassive(String passive);
    void removeBorrowedBioPassive(String passive);

    int getEvolutionPoints();
    void setEvolutionPoints(int pts);
    void addEvolutionPoints(int delta);

    Set<String> getBorrowedFactionNamespaces();
    void addBorrowedFactionNamespace(String faction);
    void removeBorrowedFactionNamespace(String faction);

    int getPhaseWalkTicks();
    void setPhaseWalkTicks(int ticks);

    /** 24-bit RGB, -1 for clean. Temporary transferred pigment is never a source of new paper. */
    int getPigment();
    int getStainTicks();
    void setPigment(int rgb, int ticks);

    int getSteamTicks();
    boolean isHeavySteam();
    void setSteam(int ticks, boolean heavy);

    int getLiquidSolidifyTicks();
    void setLiquidSolidifyTicks(int ticks);

    int getHalfDeadTicks();
    void setHalfDeadTicks(int ticks);

    long getSeverDeathCooldownEndTick();
    void setSeverDeathCooldownEndTick(long tick);

    long getRewindCooldownEndTick();
    void setRewindCooldownEndTick(long tick);

    long getBypassDamageCapUntilTick();
    void setBypassDamageCapUntilTick(long tick);

    int getResonanceHits();
    void setResonanceHits(int hits);

    boolean isConceptOverrideActive();
    void setConceptOverrideActive(boolean active);

    int getSplitDepth();
    void setSplitDepth(int depth);

    int getSliceHalfSign();
    void setSliceHalfSign(int sign);

    float getSliceNormalX();
    float getSliceNormalY();
    float getSliceNormalZ();
    void setSliceNormal(float nx, float ny, float nz);

    int getDesktopWalkTicks();
    void setDesktopWalkTicks(int ticks);

    float getCustomScaleFactor();
    void setCustomScaleFactor(float scale);

    @javax.annotation.Nullable
    java.util.UUID getRespawnAnchorEntityUuid();
    void setRespawnAnchorEntityUuid(@javax.annotation.Nullable java.util.UUID uuid);

    String getRespawnAnchorDim();
    void setRespawnAnchorDim(String dim);

    double getRespawnAnchorLastX();
    double getRespawnAnchorLastY();
    double getRespawnAnchorLastZ();
    void setRespawnAnchorLastPos(double x, double y, double z);

    String getPersonalCloudMode();
    void setPersonalCloudMode(String mode);

    String getGraftedSoundId();
    void setGraftedSoundId(String soundId);

    CompoundTag getBorrowedVillagerOffers();
    void setBorrowedVillagerOffers(CompoundTag offersTag);

    int getStarvationDrainTicks();
    void setStarvationDrainTicks(int ticks);

    int getDrySuffocateTicks();
    void setDrySuffocateTicks(int ticks);

    Deque<PlayerSnapshot> getSnapshotHistory();
    void pushSnapshot(PlayerSnapshot snapshot);

    CompoundTag serializeNBT();
    void deserializeNBT(CompoundTag tag);
    void copyFrom(ISeveredCapability other);
}

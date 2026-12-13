package com.abovethememe.core.authorbrush;

import com.abovethememe.capability.IAlienationCapability;
import com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider;
import com.abovethememe.capability.bitter.IBitterMelancholyCapability;
import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.capability.madubiao.IMadubiaoCapability;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.capability.mimicry.IMimicryCapability;
import com.abovethememe.capability.mimicry.MimicryCapabilityEvents;
import com.abovethememe.capability.mimicry.MimicryCapabilityProvider;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.bitter.BitterPotatoManager;
import com.abovethememe.core.kindness.KindnessManager;
import com.abovethememe.core.kindness.KindnessStageHandler;
import com.abovethememe.core.madubiao.MadubiaoManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;

/** The logged subject is independent of the editable text. An author may revise one infection at a time. */
enum AnomalyLog {
    KINDNESS("OOB-Kindness"), BADGE("OOB-Madubiao"), BITTER("OOB-BitterPotato"), MIMIC("MEME-007 OOB-伪人");

    final String nameInLog;
    AnomalyLog(String name) { nameInLog = name; }

    static boolean canReviseFinalized() {
        return ServerConfig.AUTHOR_BRUSH_CAN_REWRITE_FINALIZED.get();
    }

    @Nullable static AnomalyLog kind(RealityLogEntry row) {
        String name = row.meta().getString("memeName");
        if (name.contains("Kindness")) return KINDNESS;
        if (name.contains("Madubiao")) return BADGE;
        if (name.contains("Bitter")) return BITTER;
        if (name.contains("MEME-007") || name.contains("Impostor") || name.contains("伪人")) return MIMIC;
        return null;
    }

    static boolean isFlattening(RealityLogEntry row) {
        if (row.category() != RealityLogEntry.Category.ANOMALY) return false;
        String name = row.meta().getString("memeName");
        // Older flattening records have no metadata and were incorrectly marked permanent.
        return name.isEmpty() ? row.text().startsWith("[DAYUN_2D_FLATTEN]")
                : name.contains("Dayun") || name.contains("MEME-006") || name.contains("大运");
    }

    @Nullable IAlienationCapability state(LivingEntity who) {
        return switch (this) {
            case KINDNESS -> KindnessCapabilityProvider.get(who).orElse(null);
            case BADGE -> MadubiaoCapabilityProvider.get(who).orElse(null);
            case BITTER -> BitterMelancholyCapabilityProvider.get(who).orElse(null);
            case MIMIC -> MimicryCapabilityProvider.get(who).orElse(null);
        };
    }

    void revise(ServerLevel level, LivingEntity who, IAlienationCapability state, int pct) {
        state.setFullyTransformed(false);
        switch (this) {
            case KINDNESS -> {
                var cap = (IKindnessCapability) state;
                if (pct == 0) {
                    KindnessManager.cureKindness(level, who);
                } else {
                    if (pct < 100) {
                        KindnessStageHandler.clearAscensionState(who);
                        KindnessStageHandler.removeSpeedBoost(who);
                        cap.setAllowOverKindnessDeath(false);
                    }
                    cap.setInfected(true);
                    cap.setKindnessProgress(pct);
                    KindnessCapabilityProvider.syncToPersistentData(who, cap);
                    KindnessManager.syncEntity(who);
                }
            }
            case BADGE -> MadubiaoManager.reviseTransformation(level, who, (IMadubiaoCapability) state, pct);
            case BITTER -> {
                var cap = (IBitterMelancholyCapability) state;
                if (pct == 0) {
                    BitterPotatoManager.cureMelancholy(level, who);
                } else {
                    cap.setAfflicted(true);
                    cap.setProgress(pct);
                    if (pct < 100) cap.setDespairTicks(0);
                    BitterMelancholyCapabilityProvider.syncToPersistentData(who, cap);
                    BitterPotatoManager.syncEntity(who);
                }
                who.getPersistentData().remove("abovethememe:died_of_melancholy");
            }
            case MIMIC -> {
                var cap = (IMimicryCapability) state;
                if (pct == 0) cap.resetCurableProgress();
                else cap.setProgress(pct);
                who.getPersistentData().remove(MimicryCapabilityEvents.TAG_DIED_OF_ASSIMILATION);
                MimicryCapabilityEvents.syncToClient(who);
            }
        }
        who.refreshDimensions();
    }
}

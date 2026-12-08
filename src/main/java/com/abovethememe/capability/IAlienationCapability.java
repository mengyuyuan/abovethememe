package com.abovethememe.capability;

/**
 * Shared progression contract for all autonomous alienation/transformation anomalies.
 * Anomalies are curable/reversible prior to 100% completion, and strictly irreversible once fully transformed.
 */
public interface IAlienationCapability {
    boolean isFullyTransformed();

    void setFullyTransformed(boolean fullyTransformed);

    float getAlienationProgress();

    int getStage();

    default boolean isCurableBeforeCompletion() {
        return !isFullyTransformed();
    }
}

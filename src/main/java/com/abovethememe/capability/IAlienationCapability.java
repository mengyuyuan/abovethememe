package com.abovethememe.capability;

/**
 * Shared progression contract for all autonomous alienation/transformation anomalies.
 * Ordinary cures stop at 100%. The Author’s Brush may revise completed states under server policy.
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

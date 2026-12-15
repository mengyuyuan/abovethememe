package com.abovethememe.core.authorbrush;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

/** Drive the same writer used by an edited anomaly log. */
public final class FingerWriterGameTest {
    public static void bitter(ServerLevel level,LivingEntity host,int pct) {
        AnomalyLog.BITTER.revise(level,host,AnomalyLog.BITTER.state(host),pct);
    }
}

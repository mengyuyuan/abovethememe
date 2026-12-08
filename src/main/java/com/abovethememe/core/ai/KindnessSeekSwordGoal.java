package com.abovethememe.core.ai;

import com.abovethememe.capability.kindness.IKindnessCapability;
import com.abovethememe.capability.kindness.KindnessCapabilityProvider;
import com.abovethememe.entity.KindnessSwordEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.UUID;

public class KindnessSeekSwordGoal extends Goal {
    private final Mob mob;

    public KindnessSeekSwordGoal(Mob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return getTargetSword() != null;
    }

    @Override
    public boolean canContinueToUse() {
        return getTargetSword() != null;
    }

    @Override
    public void tick() {
        KindnessSwordEntity sword = getTargetSword();
        if (sword == null) {
            return;
        }
        mob.setTarget(null);
        mob.getLookControl().setLookAt(sword, 45.0f, 45.0f);
        mob.getNavigation().moveTo(sword, 1.35);
    }

    private KindnessSwordEntity getTargetSword() {
        if (!(mob.level() instanceof ServerLevel level)) {
            return null;
        }
        UUID swordId = KindnessCapabilityProvider.get(mob).map(IKindnessCapability::getAttractedToSwordUuid).orElse(null);
        if (swordId == null) {
            return null;
        }
        Entity e = level.getEntity(swordId);
        if (e instanceof KindnessSwordEntity sword && sword.isAlive()) {
            return sword;
        }
        return null;
    }
}

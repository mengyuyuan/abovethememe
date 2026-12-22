package com.abovethememe.mixin;

import com.abovethememe.core.authorbrush.InkGrudge;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.ai.village.ReputationEventType;
import net.minecraft.world.entity.npc.Villager;
import org.spongepowered.asm.mixin.Mixin;

/** Listen to the witnesses vanilla picks. A nearby villager is not necessarily a witness. */
@Mixin(Villager.class)
abstract class BrushGossipMixin {
    @WrapMethod(method="onReputationEventFrom")
    private void above$grievance(ReputationEventType event,Entity source,Operation<Void> original) {
        GossipType type=event==ReputationEventType.VILLAGER_HURT?GossipType.MINOR_NEGATIVE
                :event==ReputationEventType.VILLAGER_KILLED?GossipType.MAJOR_NEGATIVE:null;
        if (type==null || !(source instanceof ServerPlayer person)) {
            original.call(event,source);
            return;
        }
        var witness=(Villager)(Object)this;
        int before=InkGrudge.amount(witness,person.getUUID(),type);
        original.call(event,source);
        InkGrudge.heard(witness,person,type,before);
    }
}

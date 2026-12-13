package com.abovethememe.capability.madubiao;

import com.abovethememe.port.Attachments;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.attachment.AttachmentType;

public final class MadubiaoCapabilityProvider {
    public static final String TAG_MIRROR = "abovethememe:madubiao";
    public static final Supplier<AttachmentType<IMadubiaoCapability>> TYPE =
            Attachments.register("madubiao", TAG_MIRROR, MadubiaoCapabilityImpl::new,
                    IMadubiaoCapability::serializeNBT, IMadubiaoCapability::deserializeNBT);

    public static Optional<IMadubiaoCapability> get(LivingEntity entity) {
        return entity == null ? Optional.empty() : Optional.of(entity.getData(TYPE));
    }

    public static void syncToPersistentData(LivingEntity entity, IMadubiaoCapability value) {
        entity.getPersistentData().put(TAG_MIRROR, value.serializeNBT());
    }
}

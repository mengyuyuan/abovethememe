package com.abovethememe.capability.kindness;

import com.abovethememe.port.Attachments;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.attachment.AttachmentType;

public final class KindnessCapabilityProvider {
    public static final String TAG_MIRROR = "abovethememe:kindness";
    public static final Supplier<AttachmentType<IKindnessCapability>> TYPE =
            Attachments.register("kindness", TAG_MIRROR, KindnessCapabilityImpl::new,
                    IKindnessCapability::serializeNBT, IKindnessCapability::deserializeNBT);

    public static Optional<IKindnessCapability> get(LivingEntity entity) {
        return entity == null ? Optional.empty() : Optional.of(entity.getData(TYPE));
    }

    public static void syncToPersistentData(LivingEntity entity, IKindnessCapability value) {
        entity.getPersistentData().put(TAG_MIRROR, value.serializeNBT());
    }
}

package com.abovethememe.capability.bitter;

import com.abovethememe.port.Attachments;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.attachment.AttachmentType;

public final class BitterMelancholyCapabilityProvider {
    public static final String TAG_MIRROR = "abovethememe:bitter_melancholy";
    public static final Supplier<AttachmentType<IBitterMelancholyCapability>> TYPE =
            Attachments.register("bitter_melancholy", TAG_MIRROR, BitterMelancholyCapabilityImpl::new,
                    IBitterMelancholyCapability::serializeNBT, IBitterMelancholyCapability::deserializeNBT);

    public static Optional<IBitterMelancholyCapability> get(LivingEntity entity) {
        return entity == null ? Optional.empty() : Optional.of(entity.getData(TYPE));
    }

    public static void syncToPersistentData(LivingEntity entity, IBitterMelancholyCapability value) {
        entity.getPersistentData().put(TAG_MIRROR, value.serializeNBT());
    }
}

package com.abovethememe.capability.sever;

import com.abovethememe.port.Attachments;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.attachment.AttachmentType;

public final class SeveredCapabilityProvider {
    public static final String TAG_MIRROR = "abovethememe:severed";
    public static final Supplier<AttachmentType<ISeveredCapability>> TYPE =
            Attachments.register("severed", TAG_MIRROR, SeveredCapabilityImpl::new,
                    ISeveredCapability::serializeNBT, ISeveredCapability::deserializeNBT);

    public static Optional<ISeveredCapability> get(LivingEntity entity) {
        return entity == null ? Optional.empty() : Optional.of(entity.getData(TYPE));
    }
    public static ISeveredCapability existing(LivingEntity entity) {
        return entity.getExistingDataOrNull(TYPE);
    }

    public static void syncToPersistentData(LivingEntity entity, ISeveredCapability value) {
        entity.getPersistentData().put(TAG_MIRROR, value.serializeNBT());
    }
}

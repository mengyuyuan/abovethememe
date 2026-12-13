package com.abovethememe.capability.mimicry;

import com.abovethememe.port.Attachments;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.attachment.AttachmentType;

public final class MimicryCapabilityProvider {
    public static final String TAG_MIRROR = "abovethememe:mimicry_mirror";
    public static final Supplier<AttachmentType<IMimicryCapability>> TYPE =
            Attachments.register("mimicry", TAG_MIRROR, MimicryCapabilityImpl::new,
                    IMimicryCapability::serializeNBT, IMimicryCapability::deserializeNBT);

    public static Optional<IMimicryCapability> get(LivingEntity entity) {
        return entity == null ? Optional.empty() : Optional.of(entity.getData(TYPE));
    }

    public static void syncToPersistentData(LivingEntity entity, IMimicryCapability value) {
        entity.getPersistentData().put(TAG_MIRROR, value.serializeNBT());
    }
}

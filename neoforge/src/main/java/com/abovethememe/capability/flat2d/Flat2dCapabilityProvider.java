package com.abovethememe.capability.flat2d;

import com.abovethememe.port.Attachments;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.attachment.AttachmentType;

public final class Flat2dCapabilityProvider {
    public static final String TAG_MIRROR = "abovethememe:flat2d_mirror";
    public static final Supplier<AttachmentType<IFlat2dCapability>> TYPE =
            Attachments.register("flat2d", TAG_MIRROR, Flat2dCapabilityImpl::new,
                    IFlat2dCapability::serializeNBT, IFlat2dCapability::deserializeNBT);

    public static IFlat2dCapability existing(LivingEntity entity) {
        return entity.getExistingDataOrNull(TYPE);
    }

    public static Optional<IFlat2dCapability> get(LivingEntity entity) {
        return entity == null ? Optional.empty() : Optional.of(entity.getData(TYPE));
    }

    public static void syncToPersistentData(LivingEntity entity, IFlat2dCapability value) {
        entity.getPersistentData().put(TAG_MIRROR, value.serializeNBT());
    }
}

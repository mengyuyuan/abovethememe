package com.abovethememe.mixin.client;

import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Same head group and juvenile transform that vanilla renders before the body. */
@Mixin(AgeableListModel.class)
public interface AgeableHeadParts {
    @Invoker("headParts") Iterable<ModelPart> abovethememe$heads();
    @Accessor("scaleHead") boolean abovethememe$scaleHead();
    @Accessor("babyHeadScale") float abovethememe$babyHeadScale();
    @Accessor("babyYHeadOffset") float abovethememe$babyHeadY();
    @Accessor("babyZHeadOffset") float abovethememe$babyHeadZ();
}

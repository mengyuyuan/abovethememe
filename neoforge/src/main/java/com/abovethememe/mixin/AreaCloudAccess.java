package com.abovethememe.mixin;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** Read the extra ingredients separately from the potion's quarter-duration effects. */
@Mixin(AreaEffectCloud.class)
public interface AreaCloudAccess {
    @Accessor("potionContents") net.minecraft.world.item.alchemy.PotionContents abovethememe$contents();
    @Accessor("reapplicationDelay") int abovethememe$repeatDelay();
    @Accessor("reapplicationDelay") void abovethememe$setRepeatDelay(int ticks);
}

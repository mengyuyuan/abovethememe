package com.abovethememe.photo;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

public final class CameraItem extends Item {
    public CameraItem() { super(new Properties().stacksTo(1).rarity(Rarity.EPIC)); }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player actor,InteractionHand hand) {
        ItemStack camera=actor.getItemInHand(hand);
        if (PhotoCuts.camera(camera) && actor instanceof ServerPlayer p && Photos.current!=null && !actor.getCooldowns().isOnCooldown(this)) {
            actor.getCooldowns().addCooldown(this,12);
            PhotoActions.begin(p,camera,false,null);
        }
        return InteractionResultHolder.sidedSuccess(camera,level.isClientSide);
    }
}

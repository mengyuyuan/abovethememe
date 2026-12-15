package com.abovethememe.photo;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

public final class CameraItem extends Item {
    public CameraItem() { super(new Properties().stacksTo(1).rarity(Rarity.EPIC)); }
    public int getUseDuration(ItemStack item) { return 72000; }
    public int getUseDuration(ItemStack item,LivingEntity user) { return getUseDuration(item); }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player actor,InteractionHand hand) {
        ItemStack camera=actor.getItemInHand(hand);
        if (!PhotoCuts.camera(camera) || actor.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.pass(camera);
        actor.startUsingItem(hand);
        return InteractionResultHolder.consume(camera);
    }

    @Override public void releaseUsing(ItemStack item,Level level,LivingEntity user,int remaining) {
        if (user instanceof ServerPlayer p && Photos.current!=null && PhotoCuts.camera(item) && !p.getCooldowns().isOnCooldown(this)) {
            p.getCooldowns().addCooldown(this,12);
            PhotoActions.begin(p,item,false,null);
        }
    }
}

package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.BorrowedEquipment;
import com.abovethememe.core.conceptknife.MountArmor;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.HorseArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Horse.class)
public abstract class HorseArmorMixin {
    // Menu validation, quick moves and the native protection cast must agree. Keep the
    // original stack in both inventory[1] and CHEST for removal, saving and drops.
    @WrapOperation(method={"isArmor","setArmorEquipment"},at=@At(value="INVOKE",
            target="Lnet/minecraft/world/item/ItemStack;getItem()Lnet/minecraft/world/item/Item;"))
    private Item abovethememe$horseArmor(ItemStack stack,Operation<Item> original) {
        return original.call(MountArmor.effective(stack));
    }

    @WrapOperation(method="readAdditionalSaveData",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/animal/horse/Horse;isArmor(Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean abovethememe$keepHost(Horse horse,ItemStack stack,Operation<Boolean> original) {
        // Loading a world without the source mod must not eat the item already in the slot.
        return original.call(horse,stack) || MountArmor.has(stack) && MountArmor.effective(stack).isEmpty();
    }

    @WrapOperation(method="playGallopSound",at=@At(value="INVOKE",remap=false,
            target="Lnet/minecraft/world/item/ItemStack;onHorseArmorTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Mob;)V"))
    private void abovethememe$gallop(ItemStack host,Level level,Mob mount,Operation<Void> original) {
        var armor=MountArmor.effective(host);
        if (armor==host) {
            original.call(host,level,mount);
            return;
        }
        if (!(armor.getItem() instanceof HorseArmorItem)) return;
        try (var view=BorrowedEquipment.open(mount,BorrowedEquipment.index(mount,EquipmentSlot.CHEST),armor)) {
            original.call(armor,level,mount);
            if (!level.isClientSide) MountArmor.commit(host,view.result());
        }
        if (!level.isClientSide && mount instanceof Horse horse && !horse.isArmor(host)) {
            // A mod may consume its last durability point during the callback.
            var slot=horse.getSlot(401);
            if (slot.get()==host && slot.set(ItemStack.EMPTY)) horse.spawnAtLocation(host);
        }
    }
}

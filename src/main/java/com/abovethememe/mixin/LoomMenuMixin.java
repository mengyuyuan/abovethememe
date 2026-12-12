package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.LoomPattern;
import com.abovethememe.core.conceptknife.LoomSession;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.LoomMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BannerPattern;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(LoomMenu.class)
public abstract class LoomMenuMixin implements LoomSession.Access {
    @Unique private LoomSession abovethememe$patterns;
    @Override public LoomSession abovethememe$loom() { return abovethememe$patterns; }

    @Inject(method="<init>(ILnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/inventory/ContainerLevelAccess;)V",at=@At("RETURN"))
    private void abovethememe$init(int id,Inventory inventory,ContainerLevelAccess access,CallbackInfo ci) {
        abovethememe$patterns=new LoomSession(inventory.player,(LoomMenu)(Object)this);
    }

    @WrapOperation(method={"getSelectablePatterns(Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;","quickMoveStack"},
            at=@At(value="INVOKE",target="Lnet/minecraft/world/item/ItemStack;getItem()Lnet/minecraft/world/item/Item;"))
    private Item abovethememe$pattern(ItemStack stack,Operation<Item> original) {
        return LoomPattern.inLoom(stack,original.call(stack));
    }

    @ModifyReturnValue(method="getSelectablePatterns(Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;",at=@At("RETURN"))
    private List<Holder<BannerPattern>> abovethememe$options(List<Holder<BannerPattern>> base,ItemStack template) {
        return !template.isEmpty() || abovethememe$patterns==null ? base : abovethememe$patterns.options(base);
    }

    @Inject(method="clickMenuButton",at=@At("HEAD"),cancellable=true)
    private void abovethememe$beforeChoice(Player user,int index,CallbackInfoReturnable<Boolean> cir) {
        var loom=(LoomMenu)(Object)this;
        if (abovethememe$patterns.refresh() || LoomSession.full(loom.getBannerSlot().getItem())) cir.setReturnValue(false);
    }

    @Inject(method="quickMoveStack",at=@At("HEAD"))
    private void abovethememe$beforeMove(Player user,int index,CallbackInfoReturnable<ItemStack> cir) {
        abovethememe$patterns.refresh();
    }
}

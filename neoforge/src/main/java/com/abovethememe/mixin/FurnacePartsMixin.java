package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.CookingTime;
import com.abovethememe.core.conceptknife.FurnaceCycle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class FurnacePartsMixin implements FurnaceCycle.Host {
    @Shadow @Final protected ContainerData dataAccess;
    @Shadow @Final private RecipeManager.CachedCheck<net.minecraft.world.item.crafting.SingleRecipeInput, ? extends AbstractCookingRecipe> quickCheck;
    @Shadow protected NonNullList<ItemStack> items;
    @Shadow protected abstract int getBurnDuration(ItemStack fuel);
    @Shadow private static boolean burn(RegistryAccess registry, net.minecraft.world.item.crafting.RecipeHolder<?> recipe, NonNullList<ItemStack> inventory, int limit, AbstractFurnaceBlockEntity furnace) {
        throw new AssertionError();
    }

    @Unique private int abovethememe$parts;
    @Unique private CookingTime abovethememe$clock;

    @Inject(method="loadAdditional",at=@At("TAIL"))
    private void abovethememe$loadParts(CompoundTag data, net.minecraft.core.HolderLookup.Provider registries, CallbackInfo ci) {
        abovethememe$parts = FurnaceCycle.load(data);
        abovethememe$clock = CookingTime.load(data);
    }

    @Inject(method="saveAdditional",at=@At("TAIL"))
    private void abovethememe$saveParts(CompoundTag data, net.minecraft.core.HolderLookup.Provider registries, CallbackInfo ci) {
        if (abovethememe$parts!=0) FurnaceCycle.save(data,abovethememe$parts);
        if (abovethememe$clock!=null) CookingTime.save(data,abovethememe$clock);
    }

    @Override public CookingTime abovethememe$schedule() { return abovethememe$clock; }
    @Override public void abovethememe$schedule(CookingTime clock) { abovethememe$clock = clock; }
    @Override public int abovethememe$missing() { return abovethememe$parts; }
    @Override public void abovethememe$missing(int value) { abovethememe$parts = value; }
    @Override public ContainerData abovethememe$timer() { return dataAccess; }
    @Override public int abovethememe$burnTime(ItemStack fuel) { return getBurnDuration(fuel); }

    @Override public net.minecraft.world.item.crafting.RecipeHolder<? extends AbstractCookingRecipe> abovethememe$lookup(Level level) {
        return quickCheck.getRecipeFor(new net.minecraft.world.item.crafting.SingleRecipeInput(items.get(0)),level).orElse(null);
    }

    @Override public boolean abovethememe$finish(RegistryAccess registry, net.minecraft.world.item.crafting.RecipeHolder<? extends AbstractCookingRecipe> recipe) {
        return burn(registry,recipe,items,((AbstractFurnaceBlockEntity)(Object)this).getMaxStackSize(),(AbstractFurnaceBlockEntity)(Object)this);
    }

    @Inject(method="serverTick",at=@At("HEAD"),cancellable=true)
    private static void abovethememe$tickParts(Level level, BlockPos pos, BlockState state,
                                                AbstractFurnaceBlockEntity machine, CallbackInfo ci) {
        if (com.abovethememe.core.bitter.MachineCare.paused(machine)) {
            ci.cancel();
            return;
        }
        var host = (FurnaceCycle.Host)machine;
        int missing = host.abovethememe$missing();
        if ((missing == 0 && host.abovethememe$schedule()==null) || !(level instanceof ServerLevel server)) return;
        FurnaceCycle.tick(server,machine,host,missing);
        ci.cancel();
    }
}

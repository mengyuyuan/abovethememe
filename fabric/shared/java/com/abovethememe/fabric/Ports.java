package com.abovethememe.fabric;

import java.util.ArrayList;
import java.util.Optional;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Resolve each view on demand, including temporary block entities used to test a transplant. */
public final class Ports {
    private Ports() {}
    public interface Lookup<T> { T find(BlockEntity block,Direction face); }
    public static final Lookup<IEnergyStorage> ENERGY=IEnergyStorage::block;
    public static final Lookup<IItemHandler> ITEM_HANDLER=(be,face)-> {
        if (com.abovethememe.core.conceptknife.MachineAutomation.disabled(be)) return null;
        var level=be.getLevel();
        Storage<ItemVariant> found=level==null?null:ItemStorage.SIDED.find(level,be.getBlockPos(),be.getBlockState(),be,face);
        if (found==null && be instanceof Container inventory) found=InventoryStorage.of(inventory,face);
        return found==null?null:new Items(found);
    };
    public static final Lookup<IFluidHandler> FLUID_HANDLER=(be,face)-> {
        var level=be.getLevel();
        var found=level==null?null:FluidStorage.SIDED.find(level,be.getBlockPos(),be.getBlockState(),be,face);
        return found==null?null:new IFluidHandler(found);
    };
    public static <T> Optional<T> get(BlockEntity be,Lookup<T> lookup) { return get(be,lookup,null); }
    public static <T> Optional<T> get(BlockEntity be,Lookup<T> lookup,Direction side) {
        return be==null?Optional.empty():Optional.ofNullable(lookup.find(be,side));
    }
    public static Optional<IEnergyStorage> energy(ItemStack stack) { return Optional.ofNullable(IEnergyStorage.item(stack)); }
    private static final class Items implements IItemHandler {
        private final Storage<ItemVariant> storage;
        private final ArrayList<StorageView<ItemVariant>> views=new ArrayList<>();
        Items(Storage<ItemVariant> storage) { this.storage=storage; storage.forEach(views::add); }
        public int getSlots() { return views.size(); }
        public ItemStack getStackInSlot(int i) {
            var v=views.get(i);
            return v.getResource().toStack((int)Math.min(v.getAmount(),Integer.MAX_VALUE));
        }
        public ItemStack insertItem(int slot,ItemStack stack,boolean simulate) {
            if (stack.isEmpty()) return ItemStack.EMPTY;
            try (var tx=Transaction.openNested(Transaction.getCurrentUnsafe())) {
                var dest=storage instanceof SlottedStorage<ItemVariant> slots?slots.getSlot(slot):storage;
                long used=dest.insert(ItemVariant.of(stack),stack.getCount(),tx);
                if (!simulate) tx.commit();
                return used>=stack.getCount()?ItemStack.EMPTY:stack.copyWithCount(stack.getCount()-(int)used);
            }
        }
        public ItemStack extractItem(int i,int count,boolean simulate) {
            var view=views.get(i);
            var item=view.getResource();
            if (item.isBlank() || count<=0) return ItemStack.EMPTY;
            try (var tx=Transaction.openNested(Transaction.getCurrentUnsafe())) {
                long used=view.extract(item,count,tx);
                if (!simulate) tx.commit();
                return used==0?ItemStack.EMPTY:item.toStack((int)used);
            }
        }
    }
}

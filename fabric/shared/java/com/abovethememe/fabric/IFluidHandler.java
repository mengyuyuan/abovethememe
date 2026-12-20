package com.abovethememe.fabric;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import java.util.ArrayList;

public final class IFluidHandler {
    public enum FluidAction { SIMULATE, EXECUTE }
    private final Storage<FluidVariant> storage;
    private final ArrayList<StorageView<FluidVariant>> views=new ArrayList<>();
    IFluidHandler(Storage<FluidVariant> port) { storage=port; port.forEach(views::add); }
    public int getTanks() { return views.size(); }
    public int getTankCapacity(int i) {
        return new FluidStack(views.get(i).getResource(),views.get(i).getCapacity()).getAmount();
    }
    public FluidStack getFluidInTank(int i) {
        var view=views.get(i);
        return new FluidStack(view.getResource(),view.getAmount());
    }
    public int fill(FluidStack amount,FluidAction action) {
        if (amount.isEmpty()) return 0;
        try (var tx=Transaction.openNested(Transaction.getCurrentUnsafe())) {
            long n=storage.insert(amount.variant(),amount.droplets(),tx);
            if (action==FluidAction.EXECUTE && n==amount.droplets()) tx.commit();
            return new FluidStack(amount.variant(),n).getAmount();
        }
    }
    public FluidStack drain(FluidStack amount,FluidAction action) {
        if (amount.isEmpty()) return amount;
        try (var tx=Transaction.openNested(Transaction.getCurrentUnsafe())) {
            long n=storage.extract(amount.variant(),amount.droplets(),tx);
            if (action==FluidAction.EXECUTE) tx.commit();
            return new FluidStack(amount.variant(),n);
        }
    }
}

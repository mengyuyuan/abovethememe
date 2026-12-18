package com.abovethememe.fabric;

import java.lang.reflect.Method;
import net.fabricmc.fabric.api.lookup.v1.block.BlockApiLookup;
import net.fabricmc.fabric.api.lookup.v1.item.ItemApiLookup;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Optional Team Reborn Energy API. Vanilla and Fabric API have no global power unit. */
public final class IEnergyStorage {
    private static final String API="team.reborn.energy.api.EnergyStorage";
    private record Lookup(BlockApiLookup<?,Direction> block,ItemApiLookup<?,ContainerItemContext> item,
                          Method amount,Method capacity,Method extract,Method insert,Method sends,Method receives) {
        @SuppressWarnings("unchecked") static Lookup load() {
            try {
                Class<?> type=Class.forName(API);
                return new Lookup((BlockApiLookup<?,Direction>)type.getField("SIDED").get(null),
                    (ItemApiLookup<?,ContainerItemContext>)type.getField("ITEM").get(null),
                    type.getMethod("getAmount"),type.getMethod("getCapacity"),
                    type.getMethod("extract",long.class,TransactionContext.class),
                    type.getMethod("insert",long.class,TransactionContext.class),
                    type.getMethod("supportsExtraction"),type.getMethod("supportsInsertion"));
            } catch (ReflectiveOperationException | LinkageError absent) { return null; }
        }
    }
    private static final Lookup LOOKUP=Lookup.load();
    private final Object delegate;
    private final ItemStack item;
    private final ContainerItemContext context;
    private IEnergyStorage(Object delegate,ItemStack item,ContainerItemContext context) {
        this.delegate=delegate; this.item=item; this.context=context;
    }
    static IEnergyStorage block(BlockEntity be,Direction side) {
        if (LOOKUP==null || be.getLevel()==null) return null;
        var result=LOOKUP.block.find(be.getLevel(),be.getBlockPos(),be.getBlockState(),be,side);
        return result==null?null:new IEnergyStorage(result,null,null);
    }
    static IEnergyStorage item(ItemStack item) {
        if (LOOKUP==null || item.isEmpty()) return null;
        var inventory=new net.minecraft.world.SimpleContainer(item.copy());
        var slot=net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage.of(inventory,null).getSlot(0);
        var context=ContainerItemContext.ofSingleSlot(slot);
        var result=context.find(LOOKUP.item);
        return result==null?null:new IEnergyStorage(result,item,context);
    }
    private int number(Method m,Object... values) {
        try { return (int)Math.min(Integer.MAX_VALUE,((Number)m.invoke(delegate,values)).longValue()); }
        catch (ReflectiveOperationException invalid) { throw new IllegalStateException(invalid); }
    }
    private boolean supported(Method m) {
        try { return Boolean.TRUE.equals(m.invoke(delegate)); }
        catch (ReflectiveOperationException invalid) { return false; }
    }
    public boolean canExtract() { return supported(LOOKUP.sends); }
    public boolean canReceive() { return supported(LOOKUP.receives); }
    public int getMaxEnergyStored() { return number(LOOKUP.capacity); }
    public int getEnergyStored() { return number(LOOKUP.amount); }
    public int extractEnergy(int amount,boolean simulate) { return change(LOOKUP.extract,amount,simulate); }
    public int receiveEnergy(int amount,boolean simulate) { return change(LOOKUP.insert,amount,simulate); }
    private int change(Method method,int amount,boolean simulate) {
        try (var tx=Transaction.openNested(Transaction.getCurrentUnsafe())) {
            int actual=number(method,(long)amount,tx);
            if (actual<=0 || simulate) return actual;
            if (item!=null) {
                var next=context.getItemVariant().toStack((int)context.getAmount());
                if (next.getCount()!=item.getCount() || !next.is(item.getItem())) return 0;
                StackAccess.copy(item,next);
            }
            tx.commit();
            return actual;
        }
    }
}

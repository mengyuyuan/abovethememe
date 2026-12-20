package com.abovethememe.fabric;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.minecraft.world.level.material.Fluid;

/** Retain exact Fabric droplets for transactions. Only the screen displays millibuckets. */
public record FluidStack(FluidVariant variant,long droplets) {
    public FluidStack(Fluid fluid,int mb) { this(FluidVariant.of(fluid),mb*FluidConstants.BUCKET/1000); }
    public FluidStack(FluidStack sample,int mb) { this(sample.variant(),mb*FluidConstants.BUCKET/1000); }
    public static boolean matches(FluidStack a,FluidStack b) { return a.equals(b); }
    public FluidStack copyWithAmount(int mb) { return new FluidStack(this,mb); }
    public Fluid getFluid() { return variant.getFluid(); }
    public int getAmount() { return (int)Math.min(Integer.MAX_VALUE,droplets/(FluidConstants.BUCKET/1000)); }
    public boolean isEmpty() { return droplets==0 || variant.isBlank(); }
    public boolean isFluidStackIdentical(FluidStack other) { return equals(other); }
    public FluidStack copy() { return this; }
}

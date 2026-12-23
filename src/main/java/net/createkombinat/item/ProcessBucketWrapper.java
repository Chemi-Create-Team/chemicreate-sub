package net.createkombinat.item;

import net.createkombinat.registry.CEWorldFluids;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.wrappers.FluidBucketWrapper;

public final class ProcessBucketWrapper extends FluidBucketWrapper {
    public ProcessBucketWrapper(ItemStack container) { super(container); }

    // Only filled buckets use this wrapper. Empty shells provide their own handlers.
    @Override public boolean canFillFluidType(FluidStack fluid) { return false; }

    @Override public FluidStack getFluid() {
        return container.getItem() instanceof ProcessBucketItem bucket ? bucket.contents(container) : FluidStack.EMPTY;
    }

    @Override public FluidStack getFluidInTank(int tank) { return tank == 0 ? getFluid() : FluidStack.EMPTY; }
    @Override public int getTankCapacity(int tank) { return tank == 0 ? 1000 : 0; }
    @Override public boolean isFluidValid(int tank, FluidStack fluid) { return tank == 0 && canFillFluidType(fluid); }

    @Override protected void setFluid(FluidStack fluid) {
        if (fluid.isEmpty() && container.getItem() instanceof ProcessBucketItem bucket) container = bucket.emptyBucket(container);
        else if (fluid.isEmpty()) container = ItemStack.EMPTY;
        else container = CEWorldFluids.bucket(fluid);
    }
}

package net.createkombinat.item;

import com.simibubi.create.AllFluids;
import net.createkombinat.registry.CEFluidBottles;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;

/** A whole bottle at a time: an empty glass bottle fills with 250 mB and a fluid bottle drains all 250 mB back to a glass bottle. */
public final class FluidBottleHandler implements IFluidHandlerItem {
    public static final int CAPACITY=250;
    private ItemStack container;
    public FluidBottleHandler(ItemStack container) { this.container=container; }
    public static FluidStack contents(ItemStack stack) {
        var fluid=stack.get(CEFluidBottles.CONTENTS.get());return fluid==null ? FluidStack.EMPTY : fluid.copy();
    }
    /** Water, potions and tea already have their own bottles, which Create and vanilla fill; honey fills a honey bottle. */
    public static boolean bottles(FluidStack fluid) {
        return !fluid.isEmpty() && !fluid.getFluid().isSame(Fluids.WATER) && !fluid.getFluid().isSame(AllFluids.POTION.get()) && !fluid.getFluid().isSame(AllFluids.TEA.get());
    }
    public static boolean honey(FluidStack fluid) { return fluid.getFluid().isSame((net.minecraft.world.level.material.Fluid)AllFluids.HONEY.getSource()); }
    @Override public ItemStack getContainer() { return container; }
    @Override public int getTanks() { return 1; }
    @Override public FluidStack getFluidInTank(int tank) {
        return tank==0 ? contents(container) : FluidStack.EMPTY;
    }
    @Override public int getTankCapacity(int tank) { return tank==0 ? CAPACITY : 0; }
    @Override public boolean isFluidValid(int tank,FluidStack fluid) { return tank==0 && bottles(fluid); }
    @Override public int fill(FluidStack fluid,FluidAction action) {
        if(!container.is(Items.GLASS_BOTTLE) || fluid.getAmount()<CAPACITY || !bottles(fluid))return 0;
        if(action.execute()) {
            if(honey(fluid))container=new ItemStack(Items.HONEY_BOTTLE);
            else {container=new ItemStack(CEFluidBottles.FLUID_BOTTLE.get());container.set(CEFluidBottles.CONTENTS.get(),SimpleFluidContent.copyOf(fluid.copyWithAmount(CAPACITY)));}
        }
        return CAPACITY;
    }
    @Override public FluidStack drain(FluidStack fluid,FluidAction action) {
        var stored=getFluidInTank(0);
        return FluidStack.isSameFluidSameComponents(stored,fluid) ? drain(fluid.getAmount(),action) : FluidStack.EMPTY;
    }
    @Override public FluidStack drain(int amount,FluidAction action) {
        var stored=getFluidInTank(0);
        if(stored.isEmpty() || amount<CAPACITY)return FluidStack.EMPTY;
        if(action.execute())container=new ItemStack(Items.GLASS_BOTTLE);
        return stored;
    }
}

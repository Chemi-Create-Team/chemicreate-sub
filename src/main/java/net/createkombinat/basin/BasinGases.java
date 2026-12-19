package net.createkombinat.basin;

import net.createkombinat.thermal.FluidMaterials;
import net.neoforged.neoforge.fluids.FluidStack;

/** Gases require closed process equipment. */
public final class BasinGases {
    private BasinGases() { }

    public static boolean gas(FluidStack stack) { return !stack.isEmpty() && net.createkombinat.thermal.FluidState.gas(stack); }
}

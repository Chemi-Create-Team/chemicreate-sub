package net.createkombinat.api.capability;

import java.util.Map;
import net.createkombinat.api.fluid.FluidMixture;
import net.minecraft.resources.ResourceLocation;

/** A vessel, tank or pipe that takes part in the pressure network. */
public interface IPressureFluidNode {
    double getPressurePa();
    double getTemperatureKelvin();
    double getInternalVolumeM3();
    double getMaxDesignPressurePa();
    FluidMixture getMixture();
    /** Applies mole changes per species (positive adds) and moved enthalpy, and returns the mole changes actually applied. */
    Map<ResourceLocation,Double> applyMassAndEnthalpyFlow(Map<ResourceLocation,Double> deltaMoles,double deltaEnthalpyJ,boolean simulate);
}

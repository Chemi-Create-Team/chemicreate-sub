package net.createkombinat.chemistry;

import net.createkombinat.api.chemistry.ChemicalSpecies;
import net.createkombinat.api.fluid.ThermodynamicConstants;

/** The one place that converts between millibuckets and moles. A gas amount is an atmospheric-equivalent volume at 293.15 K and 1 atm. */
public final class Moles {
    /** mol per mB of gas: 1 mB = 1e-3 m³ at 1 atm and 293.15 K. */
    public static final double PER_GAS_MILLIBUCKET=ThermodynamicConstants.CUBIC_METRES_PER_MILLIBUCKET*ThermodynamicConstants.STANDARD_PRESSURE_PA
        /(ThermodynamicConstants.GAS_CONSTANT*ThermodynamicConstants.STANDARD_TEMPERATURE_K);
    private Moles() { }
    /** Moles in mB of gas, whatever the gas. */
    public static double gas(double millibuckets) { return millibuckets*PER_GAS_MILLIBUCKET; }
    /** Moles in mB of the liquid species. */
    public static double liquid(ChemicalSpecies species,double millibuckets) { return millibuckets*ThermodynamicConstants.CUBIC_METRES_PER_MILLIBUCKET*species.molesPerCubicMetreLiquid(); }
    public static double of(ChemicalSpecies species,boolean gas,double millibuckets) { return gas ? gas(millibuckets) : liquid(species,millibuckets); }
    /** The inverse of {@link #of}: the mB that hold the given moles. */
    public static double millibuckets(ChemicalSpecies species,boolean gas,double moles) { return moles/of(species,gas,1); }
}

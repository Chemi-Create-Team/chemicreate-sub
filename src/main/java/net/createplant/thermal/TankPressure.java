package net.createplant.thermal;

import net.createplant.api.fluid.ThermodynamicConstants;
import net.createplant.chemistry.Moles;
import net.neoforged.neoforge.fluids.FluidStack;

/** The pressure of gas sealed in a tank: nRT/V from how much is in it, and a liquid's vapour pressure from its temperature. */
public final class TankPressure {
    /** One mB of water vapour is one kilogram of water. */
    private static final double WATER_MOLES_PER_MB=1000/18.015;

    private TankPressure() { }

    /** mol in one mB of the gas: a litre at standard conditions, except water vapour, which is a kilogram. */
    public static double molesPerMb(FluidStack gas) { return Steam.is(gas) ? WATER_MOLES_PER_MB : Moles.PER_GAS_MILLIBUCKET; }
    public static double moles(FluidStack gas) { return gas.getAmount()*molesPerMb(gas); }

    public static double gasPascal(double moles,double kelvin,double volumeM3) {
        return volumeM3<=0 ? FluidState.ATMOSPHERIC_PA : moles*ThermodynamicConstants.GAS_CONSTANT*kelvin/volumeM3;
    }

    /** The moles that a volume holds at the pressure and temperature. */
    public static double molesAt(double pascal,double kelvin,double volumeM3) { return pascal*volumeM3/(ThermodynamicConstants.GAS_CONSTANT*kelvin); }

    /** The pressure at which the liquid boils at {@code kelvin}; 0 when it has no finite boiling point. */
    public static double saturationPascal(FluidStack liquid,double kelvin) {
        if(!FluidState.phaseSensitive(liquid) || !Double.isFinite(FluidState.boilingKelvin(liquid,FluidState.ATMOSPHERIC_PA)))return 0;
        double low=Math.log(1),high=Math.log(FluidState.MAX_PA);
        for(int step=0;step<60;step++) {
            double middle=(low+high)/2;
            if(FluidState.boilingKelvin(liquid,Math.exp(middle))<kelvin)low=middle;else high=middle;
        }
        return Math.exp(high);
    }
}

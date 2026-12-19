package net.createkombinat.api.chemistry;

import java.util.Map;
import net.createkombinat.api.fluid.ThermodynamicConstants;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** A reaction with Arrhenius kinetics, r = k(T) · Π [C_i]^order_i in mol/(m³·s). */
public record ContinuousReaction(ResourceLocation id,Map<ResourceLocation,Double> reactants,Map<ResourceLocation,Double> products,
                                 Map<ResourceLocation,Double> rateOrders,double preExponentialFactorA,double activationEnergyJPerMol,
                                 double reactionEnthalpyJPerMol,@Nullable ResourceLocation catalystTag,boolean reversible,
                                 double equilibriumPreExponential,double minOperatingTempK) {
    public ContinuousReaction {
        reactants=Map.copyOf(reactants);products=Map.copyOf(products);rateOrders=Map.copyOf(rateOrders);
    }

    public double rateConstant(double temperatureK) {
        return temperatureK<minOperatingTempK ? 0 : preExponentialFactorA*Math.exp(-activationEnergyJPerMol/(ThermodynamicConstants.GAS_CONSTANT*temperatureK));
    }

    /** Forward rate for concentrations in mol/m³. */
    public double rate(double temperatureK,Map<ResourceLocation,Double> concentrations) {
        double rate=rateConstant(temperatureK);
        for(var order:rateOrders.entrySet())rate*=Math.pow(Math.max(0,concentrations.getOrDefault(order.getKey(),0d)),order.getValue());
        return rate;
    }

    /** van 't Hoff: K(T) = K0 · exp(-ΔH/RT). Infinite for an irreversible reaction. */
    public double equilibriumConstant(double temperatureK) {
        return reversible ? equilibriumPreExponential*Math.exp(-reactionEnthalpyJPerMol/(ThermodynamicConstants.GAS_CONSTANT*temperatureK)) : Double.POSITIVE_INFINITY;
    }

    /** Arrhenius rate at T relative to the rate at T_ref: exp(Ea/R · (1/T_ref − 1/T)); the A cancels. */
    public static double arrheniusFactor(double activationEnergyJPerMol,double temperatureK,double referenceK) {
        return Math.exp(activationEnergyJPerMol/ThermodynamicConstants.GAS_CONSTANT*(1/referenceK-1/temperatureK));
    }

    /** Dimensionless K = exp(−ΔG/RT) from the standard ΔH and ΔS at 298.15 K and a mean ΔCp (J/(mol·K)) over the range; ΔG = ΔH + ΔCp(T−T0) − T(ΔS + ΔCp ln(T/T0)). */
    public static double equilibriumConstant(double enthalpyJPerMol,double entropyJPerMolK,double heatCapacityJPerMolK,double temperatureK) {
        double t0=298.15,gibbs=enthalpyJPerMol+heatCapacityJPerMolK*(temperatureK-t0)-temperatureK*(entropyJPerMolK+heatCapacityJPerMolK*Math.log(temperatureK/t0));
        return Math.exp(-gibbs/(ThermodynamicConstants.GAS_CONSTANT*temperatureK));
    }
}

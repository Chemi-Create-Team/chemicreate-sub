package net.createplant.api.chemistry;

import java.util.Map;
import net.createplant.api.fluid.ThermodynamicConstants;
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
}

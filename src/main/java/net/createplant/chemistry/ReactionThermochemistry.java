package net.createplant.chemistry;

import java.util.Map;
import net.createplant.api.chemistry.ContinuousReaction;

/**
 * Thermochemistry and kinetics of the fixed-batch recipes (docs/reaction-kinetics.md), keyed by {@link ProcessRecipe#id()}. Per mole of the key reactant:
 * standard reaction enthalpy and entropy at 298.15 K (NIST Chemistry WebBook / CRC tables of the gas-phase species), a mean heat-capacity change over
 * the working range, the activation energy and the temperature at which the recipe's own time is the rate. {@code nu} lists the gas-phase species
 * (reactants negative) and {@code feed} their moles in the stoichiometric feed; {@code designExtent} is the extent of that feed one batch represents.
 * A recipe that converts its feed completely counts as done at 98 % of the stoichiometric extent. A reaction without {@code nu} is irreversible: only its rate follows the temperature.
 * The reference temperature is the mean bed temperature of a fresh tower under the recipe's own heat, at the pressure and conversion it is designed for ({@code ReactionTowerBlockEntity.instruments}); a machine without beds uses the temperature of its feed.
 * ponytail: ideal gases and a stoichiometric feed; an excess of one reagent or a real-gas fugacity shifts the equilibrium by tens of percent.
 */
public record ReactionThermochemistry(double enthalpy,double entropy,double heatCapacity,double activation,double referenceKelvin,
                                      double designExtent,double[] feed,double[] nu) {
    /** The rate may rise this far above the recipe's own time. */
    public static final double MAX_RATE_FACTOR=16;
    private static final double STANDARD_BAR=1,COMPLETE=.98;
    private static final double[] NONE={};

    private static final Map<String,ReactionThermochemistry> TABLE=Map.ofEntries(
        // N2 + 3 H2 -> 2 NH3 (key N2); ΔfH(NH3) −45.9 kJ/mol, S 192.8/191.6/130.7 J/(mol·K); Ea ~70 kJ/mol on iron; one pass converts 20 % of the feed (1000 of 10000 mB contract)
        Map.entry("synthesize_ammonia",reversible(-91800,-198.1,-40,70000,702.74,.2,new double[] {1,3,0},new double[] {-1,-3,2})),
        // CO + 2 H2 -> CH3OH(g) (key CO); ΔfH −110.5 and −201.0 kJ/mol, S 197.7/130.7/239.9; Ea ~100 kJ/mol on Cu/ZnO
        Map.entry("synthesize_methanol",reversible(-90500,-219.2,-36.5,100000,673,COMPLETE,new double[] {1,2,0},new double[] {-1,-2,1})),
        // CO + H2O(g) -> CO2 + H2 (key CO); ΔfH −110.5, −241.8, −393.5 kJ/mol, S 197.7/188.8/213.8/130.7; Ea ~100 kJ/mol on Fe-Cr
        Map.entry("water_gas_shift",reversible(-41200,-42,5,100000,688,COMPLETE,new double[] {1,1,0,0},new double[] {-1,-1,1,1})),
        // SO2 + 1/2 O2 -> SO3(g) (key SO2); ΔfH −296.8 and −395.7 kJ/mol, S 248.2/205.2/256.8; Ea ~90 kJ/mol on V2O5
        Map.entry("oxidize_sulfur_dioxide",reversible(-98900,-94,0,90000,434.69,COMPLETE,new double[] {1,.5,0},new double[] {-1,-.5,1})),
        // NO + 1/2 O2 -> NO2 (key NO); ΔfH +91.3 and +33.2 kJ/mol, S 210.8/205.2/240.1; the apparent activation energy is about zero
        Map.entry("oxidize_nitric_oxide",reversible(-57100,-73.3,-5,0,293.15,COMPLETE,new double[] {1,.5,0},new double[] {-1,-.5,1})),
        // Irreversible at working temperature: only the rate follows the temperature.
        Map.entry("oxidize_carbon_monoxide",rate(-283000,-86.5,80000,565.57)),
        Map.entry("oxidize_ammonia",rate(-226300,44.7,60000,508.77)),
        Map.entry("oxidize_ethylene",rate(-105000,-79.5,65000,755.83)),
        Map.entry("iron_ft_synthesis",rate(-165000,-170,85000,749.54)),
        Map.entry("cobalt_ft_synthesis",rate(-165000,-170,100000,741.71)));

    private static ReactionThermochemistry reversible(double enthalpy,double entropy,double heatCapacity,double activation,double reference,double design,double[] feed,double[] nu) {
        return new ReactionThermochemistry(enthalpy,entropy,heatCapacity,activation,reference,design,feed,nu);
    }
    private static ReactionThermochemistry rate(double enthalpy,double entropy,double activation,double reference) {
        return new ReactionThermochemistry(enthalpy,entropy,0,activation,reference,1,NONE,NONE);
    }

    /** The thermochemistry of a recipe, or null when its time is fixed. */
    public static ReactionThermochemistry of(String recipe) { return TABLE.get(recipe); }
    public static Map<String,ReactionThermochemistry> all() { return TABLE; }

    public boolean reversible() { return nu.length>0; }
    /** Change in gas moles per mole of the key reactant. */
    public double deltaGasMoles() {
        double sum=0;
        for(double n:nu)sum+=n;
        return sum;
    }

    /** Factor on the speed of the recipe at temperature T: exp(Ea/R · (1/T_ref − 1/T)), at most {@link #MAX_RATE_FACTOR}; within 1 % of 1 it is 1, so a machine at its design point keeps the recipe's own time. */
    public double rateFactor(double kelvin) {
        double factor=ContinuousReaction.arrheniusFactor(activation,kelvin,referenceKelvin);
        return Math.abs(factor-1)<.01 ? 1 : Math.min(MAX_RATE_FACTOR,factor);
    }

    /** K(T) = exp(−(ΔH − TΔS)/RT) for the standard state of 1 bar. */
    public double equilibriumConstant(double kelvin) { return ContinuousReaction.equilibriumConstant(enthalpy,entropy,heatCapacity,kelvin); }

    /** Extent of the stoichiometric feed (mol per mol of key reactant) at which Kp = Π (p_i / 1 bar)^ν_i holds at the given total pressure. */
    public double equilibriumExtent(double kelvin,double bar) {
        double reactants=Double.POSITIVE_INFINITY;
        for(int i=0;i<nu.length;i++)if(nu[i]<0)reactants=Math.min(reactants,feed[i]/-nu[i]);
        double logK=Math.log(equilibriumConstant(kelvin));
        if(Double.isNaN(logK) || logK==Double.POSITIVE_INFINITY)return reactants;
        if(logK==Double.NEGATIVE_INFINITY)return 0;
        double low=0,high=reactants;
        for(int step=0;step<60;step++) {
            double mid=(low+high)/2;
            if(logQuotient(mid,bar)<logK)low=mid;else high=mid;
        }
        return low;
    }

    /** Share of a batch that reacts: the extent the recipe represents, limited to the equilibrium extent; 1 for an irreversible reaction. */
    public double conversion(double kelvin,double bar) {
        return reversible() ? Math.min(1,equilibriumExtent(kelvin,bar)/designExtent) : 1;
    }

    private double logQuotient(double extent,double bar) {
        double total=0;
        for(int i=0;i<nu.length;i++)total+=feed[i]+nu[i]*extent;
        double log=0;
        for(int i=0;i<nu.length;i++) {
            double moles=feed[i]+nu[i]*extent;
            if(moles<=0)return nu[i]<0 ? Double.POSITIVE_INFINITY : Double.NEGATIVE_INFINITY;
            log+=nu[i]*Math.log(moles/total*bar/STANDARD_BAR);
        }
        return log;
    }
}

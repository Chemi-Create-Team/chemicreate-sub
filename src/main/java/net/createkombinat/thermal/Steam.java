package net.createkombinat.thermal;

import net.createkombinat.chemistry.Moles;
import net.createkombinat.registry.CEThermal;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

/** Turbine work and wear per game mB of water vapour, rising smoothly with its pressure and superheat. Steam counts like every gas: a mB is a litre at the reference state, so a kilogram of water is {@link #MB_PER_KG} mB of steam. */
public final class Steam {
    /** kg of water in one mB of steam: {@link Moles#PER_GAS_MILLIBUCKET} mol of H2O. */
    public static final double KG_PER_MB=Moles.PER_GAS_MILLIBUCKET*.018015,MB_PER_KG=1/KG_PER_MB;
    /** mB of steam in a mass of water vapour, for amounts written in kilograms: whole condensing batches, {@code round(MB_PER_KG)} mB to the kilogram. */
    public static int mb(double kilograms) { return (int)Math.round(kilograms*Math.round(MB_PER_KG)); }
    /** Energies and wear below are per kilogram of steam, as the tables give them. */
    public static final double SATURATED_J=2258;
    private static final double EXHAUST_J=2008,LOW_PRESSURE_EXHAUST_J=1758,HIGH_PA=60e5,SUPERHEATED_K=1073.15;

    private Steam() { }

    public static boolean is(FluidStack stack) { return stack.is(Fluids.WATER) && FluidState.gas(stack); }
    public static boolean exhaust(FluidStack stack) { return stack.getOrDefault(CEThermal.EXPANDED_STEAM.get(),false); }
    /** Share of the way from atmospheric to high pressure, on a log scale. */
    private static double pressureShare(FluidStack stack) { return Math.clamp(Math.log(FluidState.pascal(stack)/FluidState.ATMOSPHERIC_PA)/Math.log(HIGH_PA/FluidState.ATMOSPHERIC_PA),0,1); }
    /** Share of the way from the boiling point to 800 °C at the stack's pressure. */
    private static double superheatShare(FluidStack stack) {
        double boiling=FluidState.boilingKelvin(stack,FluidState.pascal(stack)),span=SUPERHEATED_K-FluidState.boilingKelvin(stack,HIGH_PA);
        return Double.isFinite(boiling) && span>0 ? Math.clamp((FluidState.kelvin(stack)-boiling)/span,0,1) : 0;
    }
    /** Superheat only pays at high pressure: 2258 per kg saturated at 1 atm, 2508 at 60 bar, 3008 at 60 bar and 800 °C. */
    private static double joulesPerKilogram(FluidStack stack) {
        double pressure=pressureShare(stack);
        return exhaust(stack) ? EXHAUST_J : SATURATED_J+250*pressure+500*pressure*superheatShare(stack);
    }
    private static double workPerKilogram(FluidStack stack,boolean lowPressure) {
        double joules=joulesPerKilogram(stack);
        return !lowPressure ? joules-EXHAUST_J : exhaust(stack) ? joules-LOW_PRESSURE_EXHAUST_J : joules<=2508 ? 375+1.5*Math.max(0,joules-SATURATED_J) : joules-LOW_PRESSURE_EXHAUST_J;
    }
    public static double joulesPerMb(FluidStack stack) { return joulesPerKilogram(stack)*KG_PER_MB; }
    public static double workPerMb(FluidStack stack,boolean lowPressure) { return workPerKilogram(stack,lowPressure)*KG_PER_MB; }
    public static double condenserHeatPerMb(FluidStack stack) { return joulesPerMb(stack)-workPerMb(stack,true); }
    /** Wear per mB, so a kilogram wears as it always did. */
    public static double wearPerMb(FluidStack stack) { return (exhaust(stack) ? 1 : 1+pressureShare(stack)*(1+2*superheatShare(stack)))*KG_PER_MB; }
    public static FluidStack stack(double kelvin,double pascal,int amount) { return FluidState.with(new FluidStack(Fluids.WATER,amount),kelvin,pascal); }
    /** Saturated vapour: the first grid point at least 0.01 K above the boiling point (the least a tank keeps as gas), so its superheat is under 0.02 K, below 4e-5 of the high-pressure anchor. */
    public static FluidStack saturated(double pascal,int amount) { return stack(Math.ceil(FluidState.boilingKelvin(new FluidStack(Fluids.WATER,1),pascal)*100+1)/100,pascal,amount); }
    /** How many mB of saturated steam at {@code pascal} one mB of volume holds, as a tank of that rating stores it. */
    public static int storageRatio(double pascal) {
        return (int)Math.max(1,Math.floor(TankPressure.molesAt(pascal,FluidState.kelvin(saturated(pascal,1)),1e-3)/Moles.PER_GAS_MILLIBUCKET));
    }
    /** mB of steam that condense to one mB of water, as the generic phase change counts it. */
    public static int ratio() { return PhaseChange.ratio(new FluidStack(Fluids.WATER,1)); }
    /** The steam leaving a turbine: {@code amount} mB of it, or the water it condenses to, which is whole mB per {@link #ratio()} of steam. */
    public static FluidStack outlet(FluidStack input,int amount,boolean lowPressure) {
        var result=lowPressure ? new FluidStack(Fluids.WATER,amount/ratio()) : FluidForm.STEAM.stack(amount);
        if(result.isEmpty())return result;
        FluidThermal.processComponents(input,result);
        if(!lowPressure)result.set(CEThermal.EXPANDED_STEAM.get(),true);
        return result;
    }
}

package net.createplant.thermal;

import net.createplant.registry.CEThermal;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

/** Turbine work and wear per game mB of water vapour, rising smoothly with its pressure and superheat; one steam mB returns one water mB. */
public final class Steam {
    private static final double EXHAUST_J=2008,HIGH_PA=60e5,SUPERHEATED_K=1073.15;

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
    /** Superheat only pays at high pressure, as before: 2258 J saturated at 1 atm, 2508 J at 60 bar, 3008 J at 60 bar and 800 °C. */
    public static double joulesPerMb(FluidStack stack) {
        double pressure=pressureShare(stack);
        return exhaust(stack) ? EXHAUST_J : 2258+250*pressure+500*pressure*superheatShare(stack);
    }
    public static double workPerMb(FluidStack stack,boolean lowPressure) {
        double joules=joulesPerMb(stack);
        return !lowPressure ? joules-EXHAUST_J : exhaust(stack) ? joules-1758 : joules<=2508 ? 375+1.5*Math.max(0,joules-2258) : joules-1758;
    }
    public static double condenserHeatPerMb(FluidStack stack) { return joulesPerMb(stack)-workPerMb(stack,true); }
    public static double wearPerMb(FluidStack stack) { return exhaust(stack) ? 1 : 1+pressureShare(stack)*(1+2*superheatShare(stack)); }
    public static FluidStack stack(double kelvin,double pascal,int amount) { return FluidState.with(new FluidStack(Fluids.WATER,amount),kelvin,pascal); }
    /** Saturated vapour: the first grid point at least 0.01 K above the boiling point (the least a tank keeps as gas), so its superheat is under 0.02 K, below 4e-5 of the high-pressure anchor. */
    public static FluidStack saturated(double pascal,int amount) { return stack(Math.ceil(FluidState.boilingKelvin(new FluidStack(Fluids.WATER,1),pascal)*100+1)/100,pascal,amount); }
    public static FluidStack outlet(FluidStack input,int amount,boolean lowPressure) {
        var result=lowPressure ? new FluidStack(Fluids.WATER,amount) : FluidForm.STEAM.stack(amount);
        if(result.isEmpty())return result;
        FluidThermal.processComponents(input,result);
        if(!lowPressure)result.set(CEThermal.EXPANDED_STEAM.get(),true);
        return result;
    }
}

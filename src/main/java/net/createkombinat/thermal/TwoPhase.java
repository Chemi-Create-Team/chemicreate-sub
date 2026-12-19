package net.createkombinat.thermal;

import net.createkombinat.registry.CEThermal;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** A stream that is partly liquid and partly gas (docs/two-phase-flow.md). The phase mix is kept in 64ths (the component id still says eighths, its old unit). */
public final class TwoPhase {
    /** A stream's own phase is the stack's amount unit. {@code kelvin} is the boiling point the two parts leave at. */
    public record Split(FluidStack liquid,FluidStack gas,double kelvin) { }

    /** Resolution of the gas share: fine enough for the few percent of liquid an expander or JT valve makes. */
    public static final int STEPS=64;

    private TwoPhase() { }

    public static boolean is(FluidStack stack) { return !stack.isEmpty() && stack.has(CEThermal.VAPOUR.get()); }
    public static double share(FluidStack stack) { return stack.getOrDefault(CEThermal.VAPOUR.get(),0)/(double)STEPS; }
    static double shareOrPhase(FluidStack stack) { return is(stack) ? share(stack) : FluidState.gas(stack) ? 1 : 0; }

    public static FluidStack plain(FluidStack stack) {
        if(!is(stack))return stack;
        var result=stack.copy();
        result.remove(CEThermal.VAPOUR.get());
        return result;
    }

    /** Marks a stream that is still changing phase, with the nearest representable gas share. */
    public static FluidStack mark(FluidStack out,double quality) {
        if(out.isEmpty() || !(quality>0 && quality<1) || !FluidState.phaseSensitive(out))return out;
        int steps=Math.clamp((int)Math.round(quality*STEPS),1,STEPS-1);
        var result=out.copy();
        result.set(CEThermal.VAPOUR.get(),steps);
        return result;
    }

    /** Divides {@code units} of the stream into its liquid and gas. What does not convert in whole batches stays in the stream's own phase, so no matter is made. */
    public static Split split(FluidStack stream,int units) {
        var base=plain(stream);
        double pressure=FluidState.pascal(base);
        double boil=FluidState.boilingKelvin(base,pressure);
        if(!Double.isFinite(boil))boil=FluidState.kelvin(base);
        double liquidKelvin=HeatContent.inPhase(base,boil,false), gasKelvin=HeatContent.inPhase(base,boil,true);
        double gasShare=share(stream);
        if(!FluidState.gas(base)) {
            var change=PhaseChange.transfer(base,gasKelvin,pressure);
            int batches=change.batches((int)(units*gasShare));
            return new Split(FluidState.with(base,liquidKelvin,pressure).copyWithAmount(units-batches*change.consumed()),change.output(batches),boil);
        }
        var change=PhaseChange.transfer(base,liquidKelvin,pressure);
        int batches=change.batches((int)(units*(1-gasShare)));
        return new Split(change.output(batches),FluidState.with(base,gasKelvin,pressure).copyWithAmount(units-batches*change.consumed()),boil);
    }

    /**
     * Pours a two-phase stream into a liquid and a gas buffer: the liquid part into one, the gas part into the other, scaled down until both fit.
     * Returns the amount of the stream taken; nothing changes unless {@code action} executes.
     */
    public static int divide(FluidStack stream,ThermalFluidTank liquidTank,ThermalFluidTank gasTank,IFluidHandler.FluidAction action) {
        int units=stream.getAmount();
        for(int attempt=0;attempt<4 && units>0;attempt++){
            var split=split(stream,units);
            int fitLiquid=split.liquid().isEmpty() ? 0 : liquidTank.fillAt(split.liquid(),split.kelvin(),0,IFluidHandler.FluidAction.SIMULATE);
            int fitGas=split.gas().isEmpty() ? 0 : gasTank.fillAt(split.gas(),split.kelvin(),1,IFluidHandler.FluidAction.SIMULATE);
            if(fitLiquid==split.liquid().getAmount() && fitGas==split.gas().getAmount()){
                if(action.execute()){
                    if(!split.liquid().isEmpty())liquidTank.fillAt(split.liquid(),split.kelvin(),0,IFluidHandler.FluidAction.EXECUTE);
                    if(!split.gas().isEmpty())gasTank.fillAt(split.gas(),split.kelvin(),1,IFluidHandler.FluidAction.EXECUTE);
                }
                return units;
            }
            double scale=Math.min(split.liquid().isEmpty() ? 1 : (double)fitLiquid/split.liquid().getAmount(),split.gas().isEmpty() ? 1 : (double)fitGas/split.gas().getAmount());
            units=(int)(units*scale);
        }
        return 0;
    }
}

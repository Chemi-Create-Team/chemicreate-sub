package net.createkombinat.thermal;

import net.createkombinat.chemistry.ChemicalSpeciesRegistry;
import net.createkombinat.mixture.MixtureHelper;
import net.createkombinat.registry.CEFluids;
import net.neoforged.neoforge.fluids.FluidStack;

/** Isenthalpic (Joule-Thomson) throttling of a real gas, and the flash that condenses part of the stream when it falls below its boiling point. */
public final class Throttle {
    private static final double R=FluidMaterials.R;
    private static final int STEPS=20;
    /** K/Pa (2 K/bar): the real maximum of dense fluids; the van der Waals form diverges near its condensation line. */
    private static final double MAX_MU=2e-5;

    private Throttle() { }

    /** The outlet temperature of a van der Waals gas throttled from p1 to p2: dT/dp = (T (dV/dT)p - V)/cp (-> (2a/(R T) - b)/cp at low pressure), integrated in steps. */
    public static double outletKelvin(FluidStack gas,double kelvin,double p1,double p2) {
        if(!(p1>p2))return kelvin;
        if(MixtureHelper.isMixture(gas)) {
            // Ideal-gas mixing: each component drops as it would alone, weighted by its share of the volume.
            double drop=0;
            for(var part:MixtureHelper.components(gas))drop+=(kelvin-outletKelvin(part,kelvin,p1,p2))*part.getAmount();
            return FluidState.clampKelvin(kelvin-drop/gas.getAmount());
        }
        double tc,pc;
        if(gas.is(CEFluids.AIR_GAS.get())){tc=132.5;pc=3.77e6;}
        else {
            var species=ChemicalSpeciesRegistry.species(gas.getFluid());
            tc=species==null ? 1.6*FluidMaterials.boilingOrder(gas) : species.criticalTempK();
            pc=species==null ? 5e6 : species.criticalPressurePa();
            if(!(tc>0) || !(pc>0)){tc=1.6*FluidMaterials.boilingOrder(gas);pc=5e6;}
        }
        double a=27*R*R*tc*tc/(64*pc), b=R*tc/(8*pc);
        double cpMolar=FluidThermal.properties(gas).joulesPerKilogramKelvin()*FluidMaterials.molarMass(gas);
        double dp=(p1-p2)/STEPS, t=kelvin, p=p1, v;
        for(int i=0;i<STEPS;i++) {
            // gas root of p = RT/(V-b) - a/V^2 by Newton from the ideal volume, then mu = (T (dV/dT)p - V)/cp
            v=Math.max(R*t/p,1.5*b);
            for(int k=0;k<30;k++) {
                double f=R*t/(v-b)-a/(v*v)-p, df=-R*t/((v-b)*(v-b))+2*a/(v*v*v), next=v-f/df;
                v=next>b*1.05 ? next : (v+b*1.05)/2;
            }
            double slope=R*t/((v-b)*(v-b))-2*a/(v*v*v);
            double mu=slope>0 ? (t*R/(v-b)/slope-v)/cpMolar : (2*a/(R*t)-b)/cpMolar;
            t-=Math.clamp(mu,0,MAX_MU)*dp; // no heating branch: above the inversion temperature the gas just stays put
            p-=dp;
        }
        return FluidState.clampKelvin(t);
    }

    /** The share of the stream that is gas after it is cooled to {@code kelvin} at {@code pascal}: 1 above the boiling point, less below it. */
    public static double gasShare(FluidStack gas,double kelvin,double pascal) {
        if(PhaseChange.ofVapour(gas)==null)return 1;
        double boil=FluidState.boilingKelvin(gas,pascal);
        if(!(kelvin<boil))return 1;
        double cp=FluidThermal.properties(gas).joulesPerKilogramKelvin();
        double latent=FluidState.latentMolar(gas)/FluidMaterials.molarMass(gas);
        return 1-Math.clamp(cp*(boil-kelvin)/latent,0,1);
    }

    /** The outlet stream: plain gas above the boiling point; below it, the gas at the boiling point marked two-phase with the gas share left after the heat below it went into condensing (the amount stays in gas units, so mass is conserved). */
    public static FluidStack flash(FluidStack gas,double kelvin,double pascal,int amount) {
        // A mixture is not one pure fluid: it stays gas and keeps its composition.
        if(MixtureHelper.isMixture(gas))return MixtureHelper.portion(FluidState.with(gas,kelvin,pascal),amount);
        double share=gasShare(gas,kelvin,pascal);
        if(share>=1)return FluidState.with(gas,kelvin,pascal).copyWithAmount(amount);
        double boil=FluidState.boilingKelvin(gas,pascal);
        var out=FluidState.with(gas,FluidState.kelvinInPhase(gas,boil,pascal,true),pascal).copyWithAmount(amount);
        // The share is kept in TwoPhase.STEPS: under half a step of liquid leaves as saturated gas, so rounding never makes liquid from nothing.
        return share>=1-.5/TwoPhase.STEPS ? out : TwoPhase.mark(out,Math.max(share,0.01));
    }

    public static double quality(FluidStack out) { return TwoPhase.is(out) ? TwoPhase.share(out) : Double.NaN; }

    /** A one-for-one transfer for a gas leaving at {@code kelvin}; fluids that cannot condense keep the plain phase-change rule. */
    public static PhaseChange.Transfer transfer(FluidStack gas,double kelvin,double pascal) {
        return PhaseChange.ofVapour(gas)==null ? PhaseChange.transfer(gas,kelvin,pascal) : new PhaseChange.Transfer(flash(gas,kelvin,pascal,1),1,1);
    }

    /** Kelvin the stream of {@code transfer} is delivered at. */
    public static double kelvin(PhaseChange.Transfer transfer) { return FluidState.kelvin(transfer.prototype()); }
}

package net.createkombinat.thermal;

import java.util.Locale;
import net.createkombinat.CreateKombinat;
import net.createkombinat.api.fluid.ThermodynamicConstants;
import net.createkombinat.registry.CEThermal;
import net.createkombinat.transport.FluidHazards;
import net.createkombinat.mixture.MixtureHelper;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.fluids.FluidStack;

/** Continuous transport state in SI: kelvin and pascal on the stack. Unit conversion for players happens only in the texts below. */
public final class FluidState {
    public static final double AMBIENT_K=ThermodynamicConstants.STANDARD_TEMPERATURE_K, ATMOSPHERIC_PA=ThermodynamicConstants.STANDARD_PRESSURE_PA;
    /** The range the simulation keeps a fluid in. */
    public static final double MIN_K=4, MAX_K=3000, MIN_PA=1000, MAX_PA=1e9;
    private static final String TEXT = "fluid_state." + CreateKombinat.MOD_ID + ".";

    private FluidState() { }

    public static double clampKelvin(double kelvin) { return Double.isFinite(kelvin) ? Math.clamp(kelvin,MIN_K,MAX_K) : AMBIENT_K; }
    public static double clampPascal(double pascal) { return Double.isFinite(pascal) ? Math.clamp(pascal,MIN_PA,MAX_PA) : ATMOSPHERIC_PA; }

    public static double kelvin(FluidStack stack) {
        if(stack.isEmpty())return AMBIENT_K;
        Float kelvin=stack.get(CEThermal.KELVIN.get());
        return kelvin==null ? nominalKelvin(stack.getFluid()) : kelvin;
    }

    public static double pascal(FluidStack stack) {
        if(stack.isEmpty())return ATMOSPHERIC_PA;
        Float pascal=stack.get(CEThermal.PASCAL.get());
        return pascal==null ? nominalPascal(stack.getFluid()) : pascal;
    }

    public static double nominalKelvin(net.minecraft.world.level.material.Fluid fluid) { return clampKelvin(FluidHazards.nominal(fluid).kelvin()); }
    public static double nominalPascal(net.minecraft.world.level.material.Fluid fluid) { return clampPascal(FluidHazards.nominal(fluid).pascal()); }

    public static void setKelvin(FluidStack stack,double kelvin) { setKelvin(stack,stack.getFluid(),kelvin); }
    public static void setPascal(FluidStack stack,double pascal) { setPascal(stack,stack.getFluid(),pascal); }

    /**
     * A pure fluid at its substance's own state carries no state data, so other mods and plain transport see it unchanged.
     * Values are stored to 0.01 K and 1 Pa so repeated arithmetic does not split otherwise equal stacks.
     */
    static void setKelvin(FluidStack stack,net.minecraft.world.level.material.Fluid substance,double kelvin) {
        if(stack.isEmpty())return;
        double value=Math.round(clampKelvin(kelvin)*100)/100d;
        if(!MixtureHelper.isMixture(stack) && Math.abs(value-nominalKelvin(substance))<0.05)stack.remove(CEThermal.KELVIN.get());
        else stack.set(CEThermal.KELVIN.get(),(float)value);
    }

    static void setPascal(FluidStack stack,net.minecraft.world.level.material.Fluid substance,double pascal) {
        if(stack.isEmpty())return;
        double value=Math.round(clampPascal(pascal)),nominal=nominalPascal(substance);
        if(!MixtureHelper.isMixture(stack) && Math.abs(value-nominal)<nominal*1e-3)stack.remove(CEThermal.PASCAL.get());
        else stack.set(CEThermal.PASCAL.get(),(float)value);
    }

    public static FluidStack with(FluidStack stack,double kelvin,double pascal) {
        if(stack.isEmpty())return FluidStack.EMPTY;
        var result=stack.copy();
        setKelvin(result,kelvin);
        setPascal(result,pascal);
        return result;
    }

    /** Rewrites the discrete state of an old save as kelvin and pascal. */
    public static void migrateLegacy(FluidStack stack) {
        if(stack.isEmpty())return;
        Integer grade=stack.get(CEThermal.HEAT_GRADE.get()),temperature=stack.get(CEThermal.LEGACY_TEMPERATURE.get()),pressure=stack.get(CEThermal.LEGACY_PRESSURE.get());
        if(grade==null && temperature==null && pressure==null)return;
        stack.remove(CEThermal.HEAT_GRADE.get());stack.remove(CEThermal.LEGACY_TEMPERATURE.get());stack.remove(CEThermal.LEGACY_PRESSURE.get());
        if(!stack.has(CEThermal.KELVIN.get()) && (temperature!=null || grade!=null))setKelvin(stack,LegacyFluidLevels.kelvin(temperature!=null ? temperature : grade*4));
        if(!stack.has(CEThermal.PASCAL.get()) && pressure!=null)setPascal(stack,LegacyFluidLevels.pascal(pressure));
    }

    /** Clausius-Clapeyron from the normal boiling point. */
    public static double boilingKelvin(FluidStack stack,double pascal) {
        double normal=FluidMaterials.boilingOrder(stack);
        var data=net.createkombinat.chemistry.FluidChemicalRegistry.base(stack.getFluid());
        double latent=data==null ? 0 : data.vaporizationHeat();
        if(!Double.isFinite(latent) || latent<=0)latent=88*normal;
        double inverse=1/normal-FluidMaterials.R*Math.log(clampPascal(pascal)/ATMOSPHERIC_PA)/latent;
        return inverse<=0 ? Double.POSITIVE_INFINITY : 1/inverse;
    }

    /** Whether the stack changes between liquid and gas as its temperature changes; a mixture or an unlisted fluid never does. */
    public static boolean phaseSensitive(FluidStack stack) {
        return !stack.isEmpty() && !MixtureHelper.isMixture(stack) && (FluidMaterials.known(stack.getFluid()) || FluidIdentity.controlled(stack.getFluid()));
    }

    /** Latent heat of vaporisation in J/mol. */
    public static double latentMolar(FluidStack stack) {
        var data=net.createkombinat.chemistry.FluidChemicalRegistry.base(stack.getFluid());
        double latent=data==null ? 0 : data.vaporizationHeat();
        return Double.isFinite(latent) && latent>0 ? latent : 88*FluidMaterials.boilingOrder(stack);
    }

    /** The temperature, moved just past the boiling point when needed, at which the stack is in the wanted phase. */
    public static double kelvinInPhase(FluidStack stack,double kelvin,double pascal,boolean wantGas) {
        if(!phaseSensitive(stack) || gas(stack,kelvin,pascal)==wantGas)return clampKelvin(kelvin);
        double boiling=boilingKelvin(stack,pascal);
        return clampKelvin(wantGas ? boiling+0.5 : boiling-0.5);
    }

    public static boolean liquidWater(FluidStack stack) {
        return stack.is(net.minecraft.world.level.material.Fluids.WATER) && !gas(stack);
    }

    public static boolean gas(FluidStack stack) { return gas(stack,kelvin(stack),pascal(stack)); }

    public static boolean gas(FluidStack stack,double kelvin,double pascal) {
        if(stack.isEmpty())return false;
        if(MixtureHelper.isMixture(stack))return MixtureHelper.gas(stack);
        if(!FluidMaterials.known(stack.getFluid()) && !FluidIdentity.controlled(stack.getFluid()))return FluidHazards.nominal(stack).gas() || stack.getFluidType().isLighterThanAir();
        return kelvin>boilingKelvin(stack,pascal);
    }

    public static double average(double a,int amountA,double b,int amountB) {
        long total=(long)amountA+amountB;
        return total<=0 ? a : (a*amountA+b*amountB)/total;
    }

    public static Component describe(FluidStack stack) {
        return Component.translatable(TEXT+"conditions",temperatureText(kelvin(stack)),pressureText(pascal(stack)),phaseName(stack));
    }

    public static Component phaseName(FluidStack stack) {
        if(TwoPhase.is(stack))return Component.translatable(TEXT+"two_phase",Math.round(TwoPhase.share(stack)*100));
        return Component.translatable(TEXT+(gas(stack) ? "gas" : "liquid"));
    }

    /** Degrees Celsius, whole degrees. */
    public static Component temperatureText(double kelvin) {
        return Component.translatable(TEXT+"celsius",String.format(Locale.ROOT,"%.0f",kelvin-ThermodynamicConstants.CELSIUS_OFFSET_K));
    }

    /** Absolute pressure in kPa below 1 MPa, otherwise MPa, with three significant digits (whole kPa from 100 kPa). */
    public static Component pressureText(double pascal) {
        boolean mega=pascal>=1e6;
        double value=mega ? pascal/1e6 : pascal/1e3;
        return Component.translatable(TEXT+(mega ? "mpa" : "kpa"),String.format(Locale.ROOT,value>=100 ? "%.0f" : value>=10 ? "%.1f" : value>=1 ? "%.2f" : "%.3f",value));
    }
}

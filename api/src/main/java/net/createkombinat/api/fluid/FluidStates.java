package net.createkombinat.api.fluid;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/**
 * The real temperature (K) and pressure (Pa) of a fluid stack, and the rules for mixing and phase. The mod installs the provider while it
 * loads, so call this only after that; before it every method throws {@link IllegalStateException}.
 */
public final class FluidStates {
    /** A named state of a substance, such as {@code warm_water} or {@code liquid_helium}. */
    public interface Preset {
        Fluid fluid();
        double kelvin();
        double pascal();
        /** {@code amount} mB of the substance at this state's own temperature and pressure. */
        FluidStack stack(int amount);
        /** Whether the stack is this substance in this state. */
        boolean matches(FluidStack stack);
        /** Lowercase name, as passed to {@link #preset}. */
        String name();
    }

    /** How a fluid attacks pipes and tanks; decides which transport classes may carry it. */
    public enum Corrosion { NONE, ACID, HOT_ACID, FLUORIDE, HALOGEN, BASE }

    public interface Provider {
        double kelvin(FluidStack stack);
        double pascal(FluidStack stack);
        boolean gas(FluidStack stack);
        PhaseState phase(FluidStack stack);
        double boilingKelvin(FluidStack stack,double pascal);
        double nominalKelvin(Fluid fluid);
        double nominalPascal(Fluid fluid);
        FluidStack with(FluidStack stack,double kelvin,double pascal);
        void setKelvin(FluidStack stack,double kelvin);
        void setPascal(FluidStack stack,double pascal);
        boolean valid(FluidStack stack);
        boolean mixable(FluidStack stored,FluidStack incoming);
        FluidStack mix(FluidStack stored,FluidStack incoming,int amount);
        void carryState(FluidStack product,FluidStack source);
        int phaseRatio(FluidStack liquid);
        Component describe(FluidStack stack);
        @Nullable Preset preset(String name);
        void registerThermal(Fluid fluid,double initialKelvin,double kilogramsPerLitre,double joulesPerKilogramKelvin);
        void registerTransport(Fluid fluid,Corrosion corrosion,boolean gas);
        @Nullable Preset liquidOf(Fluid fluid);
    }

    private static volatile Provider provider;

    private FluidStates() { }

    /** Called once by the mod. */
    public static synchronized void install(Provider p) {
        if(provider!=null)throw new IllegalStateException("FluidStates provider already installed");
        provider=java.util.Objects.requireNonNull(p);
    }

    private static Provider get() {
        var p=provider;
        if(p==null)throw new IllegalStateException("Create: Kombinat not loaded");
        return p;
    }

    /** Real temperature in K; a stack without state data is at its fluid's nominal temperature, an empty one at 293.15 K. */
    public static double kelvin(FluidStack stack) { return get().kelvin(stack); }
    /** Real pressure in Pa; a stack without state data is at its fluid's nominal pressure, an empty one at 101325 Pa. */
    public static double pascal(FluidStack stack) { return get().pascal(stack); }
    /** Whether the stack is a gas at its own temperature and pressure. */
    public static boolean gas(FluidStack stack) { return get().gas(stack); }
    /** {@code TWO_PHASE} for a stream that is partly vapour, otherwise {@code GAS} or {@code LIQUID}; never {@code SUPERCRITICAL}. */
    public static PhaseState phase(FluidStack stack) { return get().phase(stack); }
    /** Boiling point in K at {@code pascal}; {@code Double.POSITIVE_INFINITY} when it never boils at that pressure. */
    public static double boilingKelvin(FluidStack stack,double pascal) { return get().boilingKelvin(stack,pascal); }
    public static double nominalKelvin(Fluid fluid) { return get().nominalKelvin(fluid); }
    public static double nominalPascal(Fluid fluid) { return get().nominalPascal(fluid); }
    /** A copy with the given state, clamped to 4–3000 K and 1 kPa–1 GPa; empty stays empty. */
    public static FluidStack with(FluidStack stack,double kelvin,double pascal) { return get().with(stack,kelvin,pascal); }
    public static void setKelvin(FluidStack stack,double kelvin) { get().setKelvin(stack,kelvin); }
    public static void setPascal(FluidStack stack,double pascal) { get().setPascal(stack,pascal); }
    public static boolean valid(FluidStack stack) { return get().valid(stack); }
    /** Whether the two stacks may share a tank, ignoring their temperature and pressure. */
    public static boolean mixable(FluidStack stored,FluidStack incoming) { return get().mixable(stored,incoming); }
    /** {@code stored} plus {@code amount} mB of {@code incoming}, with the amount-weighted temperature and pressure. */
    public static FluidStack mix(FluidStack stored,FluidStack incoming,int amount) { return get().mix(stored,incoming,amount); }
    /** Gives {@code product} the state data of {@code source}, keeping a temperature or pressure the product already carries. */
    public static void carryState(FluidStack product,FluidStack source) { get().carryState(product,source); }
    /** mB of vapour for 1 mB of this liquid, or 0 when the stack is not a liquid preset that has a vapour. */
    public static int phaseRatio(FluidStack liquid) { return get().phaseRatio(liquid); }
    /** The temperature, pressure and phase as the player sees them. */
    public static Component describe(FluidStack stack) { return get().describe(stack); }
    /** The preset with this lowercase name, or {@code null}. */
    @Nullable public static Preset preset(String name) { return get().preset(name); }
    /** The liquid preset of a gas that can be liquefied, or {@code null}. */
    @Nullable public static Preset liquidOf(Fluid fluid) { return get().liquidOf(fluid); }
    /** Registers a fluid's initial temperature (K), density (kg/L) and specific heat (J/(kg K)). Call during mod setup, before the fluid is first used; a second registration throws. */
    public static void registerThermal(Fluid fluid,double initialKelvin,double kilogramsPerLitre,double joulesPerKilogramKelvin) { get().registerThermal(fluid,initialKelvin,kilogramsPerLitre,joulesPerKilogramKelvin); }
    /** Classifies a fluid for transport at 293.15 K and 101325 Pa. */
    public static void registerTransport(Fluid fluid,Corrosion corrosion,boolean gas) { get().registerTransport(fluid,corrosion,gas); }
}

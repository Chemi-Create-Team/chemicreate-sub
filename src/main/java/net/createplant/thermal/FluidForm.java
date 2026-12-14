package net.createplant.thermal;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.createplant.CreatePlant;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * A named state of a substance, such as steam or liquid nitrogen. There is one fluid for each substance (water, nitrogen gas, ...) and
 * its temperature and pressure are data on the stack (docs/fluid-states.md); a form is only the name a recipe or a machine gives to a
 * range of those states. It is not registered, so it has no bucket, block or item of its own.
 */
public enum FluidForm {
    WARM_WATER("minecraft:water",366.9,101325,Condition.LIQUID),
    STEAM("minecraft:water",573.15,101325,Condition.STEAM),
    HIGH_PRESSURE_STEAM("minecraft:water",573.15,6e6,Condition.STEAM),
    SUPERHEATED_STEAM("minecraft:water",1073.15,6e6,Condition.STEAM),
    PRESSURISED_WATER("minecraft:water",435.65,8e5,Condition.PRESSURED_LIQUID),
    HOT_REACTOR_COOLANT("minecraft:water",504.4,6e6,Condition.HOT_LIQUID),
    LIQUID_NITROGEN("nitrogen_gas",58.79,101325,Condition.LIQUID),
    LIQUID_OXYGEN("oxygen_gas",58.79,101325,Condition.LIQUID),
    LIQUID_AIR("air_gas",75,101325,Condition.LIQUID),
    LIQUID_HELIUM("helium_gas",4,101325,Condition.LIQUID),
    LIQUID_AMMONIA("ammonia_gas",223.15,101325,Condition.LIQUID),
    LIQUID_CHLORINE("chlorine",223.15,101325,Condition.LIQUID),
    LIQUID_SULFUR_DIOXIDE("sulfur_dioxide",260.65,101325,Condition.LIQUID),
    LIQUID_VINYL_CHLORIDE("vinyl_chloride",241.9,101325,Condition.LIQUID),
    LIQUID_PROPYLENE("propylene",223.15,101325,Condition.LIQUID),
    COMPRESSED_AIR("air_gas",293.15,8e5,Condition.PRESSURE),
    PRESSURISED_HYDROGEN("hydrogen_gas",293.15,8e5,Condition.PRESSURE),
    COMPRESSED_HYDROGEN("hydrogen_gas",293.15,6.4e6,Condition.PRESSURE),
    PRESSURISED_CARBON_MONOXIDE("carbon_monoxide",293.15,8e5,Condition.PRESSURE),
    PRESSURISED_NITROGEN("nitrogen_gas",293.15,8e5,Condition.PRESSURE),
    COMPRESSED_SYNTHESIS_FEED("synthesis_gas",293.15,8e5,Condition.PRESSURE),
    HOT_SYNTHESIS_MIXTURE("cold_synthesis_mixture",573.15,8e5,Condition.HOT),
    HOT_AMMONIA("ammonia_gas",573.15,8e5,Condition.HOT),
    HOT_NITRIC_OXIDE_MIXTURE("cold_nitric_oxide_mixture",573.15,101325,Condition.HOT),
    HOT_OLEFINS("cooled_olefins",573.15,101325,Condition.HOT),
    HOT_HYDROTREATER_EFFLUENT("cooled_hydrotreater_effluent",573.15,8e5,Condition.HOT),
    HOT_HYDROCRACKER_EFFLUENT("cooled_hydrocracker_effluent",573.15,8e5,Condition.HOT),
    WARM_SLIME_COOLANT("slime_coolant",366.9,101325,Condition.HOT),
    PREHEATED_CRUDE_OIL("createdieselgenerators:crude_oil",573.15,101325,Condition.HOT);

    private enum Condition { LIQUID, STEAM, HOT, PRESSURE, HOT_LIQUID, PRESSURED_LIQUID }

    private final ResourceLocation substance;
    private final double kelvin, pascal;
    private final Condition condition;

    FluidForm(String substance,double kelvin,double pascal,Condition condition) {
        this.substance=substance.contains(":") ? ResourceLocation.parse(substance) : CreatePlant.location(substance);
        this.kelvin=kelvin;
        this.pascal=pascal;
        this.condition=condition;
    }

    /** The name of the state, which also names its rows in the material tables (for example {@code liquid_nitrogen}). */
    public String id() { return name().toLowerCase(Locale.ROOT); }

    /** The one fluid of the substance. */
    public Fluid fluid() { return BuiltInRegistries.FLUID.get(substance); }

    public double kelvin() { return kelvin; }
    public double pascal() { return pascal; }

    /** {@code amount} mB of the substance at this state's own temperature and pressure. */
    public FluidStack stack(int amount) {
        var stack=new FluidStack(fluid(),amount);
        FluidState.setKelvin(stack,stack.getFluid(),kelvin);
        FluidState.setPascal(stack,stack.getFluid(),pascal);
        return stack;
    }

    public FluidRequirement requirement() {
        double maxK=FluidState.MAX_K,maxPa=FluidState.MAX_PA;
        return switch(condition) {
            case LIQUID -> new FluidRequirement(kelvin<293.15 ? 0 : kelvin,maxK,0,maxPa,FluidRequirement.Phase.LIQUID);
            case STEAM -> new FluidRequirement(kelvin>=1073.15 ? 1072.65 : 0,maxK,pascal==101325 ? 0 : pascal,pascal==101325 ? 4.76e5 : maxPa,FluidRequirement.Phase.GAS);
            case HOT -> new FluidRequirement(kelvin,maxK,0,maxPa,FluidRequirement.Phase.ANY);
            case PRESSURE -> new FluidRequirement(0,maxK,pascal,maxPa,FluidRequirement.Phase.GAS);
            case HOT_LIQUID, PRESSURED_LIQUID -> new FluidRequirement(kelvin,maxK,pascal,maxPa,FluidRequirement.Phase.LIQUID);
        };
    }

    /** Whether the stack is this substance in this state. */
    public boolean matches(FluidStack stack) {
        return !stack.isEmpty() && stack.getFluid()==fluid() && requirement().matches(stack);
    }

    /** Every form of a substance, in declaration order. */
    public static List<FluidForm> of(Fluid substance) {
        var forms=new ArrayList<FluidForm>();
        for(var form:values())if(form.fluid()==substance)forms.add(form);
        return forms;
    }

    /** The liquid form of a gas that can be liquefied, or {@code null}. */
    public static FluidForm liquidOf(Fluid substance) {
        for(var form:values())if(form.condition==Condition.LIQUID && form.name().startsWith("LIQUID_") && form.fluid()==substance)return form;
        return null;
    }

    /** Whether the fluid is a substance that has named forms, so its state is data on the stack. */
    public static boolean isSubstance(Fluid fluid) {
        for(var form:values())if(form.fluid()==fluid)return true;
        return false;
    }
}

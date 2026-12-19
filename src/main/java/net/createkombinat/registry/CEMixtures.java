package net.createkombinat.registry;

import net.createkombinat.CreateKombinat;
import net.createkombinat.mixture.MixtureContents;
import net.createkombinat.mixture.MixtureFluid;
import net.createkombinat.mixture.MixtureData;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.*;

/** A transport-only carrier; its components, rather than placed source blocks, own its contents. */
public final class CEMixtures {
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, CreateKombinat.MOD_ID);
    private static final DeferredRegister<FluidType> TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, CreateKombinat.MOD_ID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, CreateKombinat.MOD_ID);
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<MixtureContents>> MIXTURE_CONTENTS = COMPONENTS.register("mixture_contents",
        () -> DataComponentType.<MixtureContents>builder().persistent(MixtureContents.CODEC).networkSynchronized(MixtureContents.STREAM_CODEC).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<MixtureData>> MIXTURE_DATA = COMPONENTS.register("mixture_component_data",
        () -> DataComponentType.<MixtureData>builder().persistent(MixtureData.CODEC).networkSynchronized(MixtureData.STREAM_CODEC).build());
    public static final DeferredHolder<FluidType, FluidType> TYPE = TYPES.register("chemical_mixture", () -> new FluidType(FluidType.Properties.create()
        .descriptionId("fluid." + CreateKombinat.MOD_ID + ".chemical_mixture").density(1000).viscosity(1000).canConvertToSource(false)) { });
    public static final DeferredHolder<Fluid, MixtureFluid.Source> CHEMICAL_MIXTURE = FLUIDS.register("chemical_mixture", () -> new MixtureFluid.Source(properties()));
    public static final DeferredHolder<Fluid, MixtureFluid.Flowing> FLOWING_MIXTURE = FLUIDS.register("flowing_chemical_mixture", () -> new MixtureFluid.Flowing(properties()));
    /** The gas counterpart: lighter than air, so it is stored and carried as a gas. */
    public static final DeferredHolder<FluidType, FluidType> GAS_TYPE = TYPES.register("gas_mixture", () -> new FluidType(FluidType.Properties.create()
        .descriptionId("fluid." + CreateKombinat.MOD_ID + ".gas_mixture").density(-1).viscosity(200).canConvertToSource(false)) { });
    public static final DeferredHolder<Fluid, MixtureFluid.Source> GAS_MIXTURE = FLUIDS.register("gas_mixture", () -> new MixtureFluid.Source(gasProperties()));
    public static final DeferredHolder<Fluid, MixtureFluid.Flowing> FLOWING_GAS_MIXTURE = FLUIDS.register("flowing_gas_mixture", () -> new MixtureFluid.Flowing(gasProperties()));
    /** Air's trace gases taken as one: argon, carbon dioxide and the rest, a component of air rather than a product of anything. */
    public static final DeferredHolder<FluidType, FluidType> OTHER_GASES_TYPE = TYPES.register("other_gases", () -> new FluidType(FluidType.Properties.create()
        .descriptionId("fluid." + CreateKombinat.MOD_ID + ".other_gases").density(-1).viscosity(200).canConvertToSource(false)) { });
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Source> OTHER_GASES = FLUIDS.register("other_gases", () -> new BaseFlowingFluid.Source(otherProperties()));
    public static final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> FLOWING_OTHER_GASES = FLUIDS.register("flowing_other_gases", () -> new BaseFlowingFluid.Flowing(otherProperties()));
    private CEMixtures() { }
    private static BaseFlowingFluid.Properties properties() { return new BaseFlowingFluid.Properties(TYPE, CHEMICAL_MIXTURE, FLOWING_MIXTURE); }
    private static BaseFlowingFluid.Properties otherProperties() { return new BaseFlowingFluid.Properties(OTHER_GASES_TYPE, OTHER_GASES, FLOWING_OTHER_GASES); }
    private static BaseFlowingFluid.Properties gasProperties() { return new BaseFlowingFluid.Properties(GAS_TYPE, GAS_MIXTURE, FLOWING_GAS_MIXTURE); }
    public static void register(IEventBus bus) { COMPONENTS.register(bus);TYPES.register(bus);FLUIDS.register(bus); }
}

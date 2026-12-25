package net.createkombinat.registry;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import net.createkombinat.CreateKombinat;
import net.createkombinat.transport.FluidHazards;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** A fluid type with its source and flowing forms, drawn with the tinted water textures. */
public final class PlantFluid {
    /** Internal process streams: they have no bucket item, so neither fluid type nor flowing fluid names one. */
    public static final java.util.Set<String> NO_BUCKET = java.util.Set.of("contaminated_gas", "lead_exhaust", "cold_nitric_oxide_mixture",
        "cooled_titanium_chloride_stream", "cooled_hydrocracker_effluent", "cooled_hydrotreater_effluent", "cooled_olefins");
    private static final List<PlantFluid> ALL = new ArrayList<>();
    final DeferredHolder<FluidType, FluidType> type;
    public final DeferredHolder<Fluid, BaseFlowingFluid.Source> source;
    private final DeferredHolder<Fluid, BaseFlowingFluid.Flowing> flowing;
    private final int color;
    private final CEWorldFluids.Entry world;
    private final Supplier<? extends net.minecraft.world.item.Item> bucket;

    public PlantFluid(DeferredRegister<FluidType> types, DeferredRegister<Fluid> fluids, String name, int color,
        Supplier<FluidType.Properties> typeProperties, UnaryOperator<BaseFlowingFluid.Properties> fluidProperties) {
        this.color = color;
        type = types.register(name, () -> new FluidType(typeProperties.get().descriptionId("fluid." + CreateKombinat.MOD_ID + "." + name).canConvertToSource(false)) {
            @Override public ItemStack getBucket(FluidStack stack) {
                if (bucket == null) return ItemStack.EMPTY;
                if (world != null) return CEWorldFluids.bucket(stack);
                var result = new ItemStack(bucket.get());
                result.set(CEWorldFluids.BUCKET_CONTENTS.get(), net.createkombinat.item.BucketFluidContents.of(stack));
                return result;
            }
        });
        source = fluids.register(name, () -> new BaseFlowingFluid.Source(configure(fluidProperties)));
        flowing = fluids.register("flowing_" + name,
            () -> new BaseFlowingFluid.Flowing(configure(fluidProperties)));
        boolean noBucket = NO_BUCKET.contains(name);
        world = FluidHazards.named(name).gas() ? null : CEWorldFluids.define(name, color, source, noBucket);
        bucket = noBucket ? null : world == null ? CEGasBuckets.define(name, source) : world.bucket();
        ALL.add(this);
    }

    /** The colour a plant fluid is drawn with, or -1 for any other fluid. */
    public static int color(Fluid fluid) {
        for (var plant : ALL) if (plant.source.get().isSame(fluid)) return plant.color;
        return -1;
    }

    private BaseFlowingFluid.Properties configure(UnaryOperator<BaseFlowingFluid.Properties> configure) {
        BaseFlowingFluid.Properties properties = configure.apply(properties());
        if (bucket != null) properties.bucket(bucket);
        if (world != null) properties.block(world.block());
        return properties;
    }

    private BaseFlowingFluid.Properties properties() {
        return new BaseFlowingFluid.Properties(type, source, flowing);
    }

    @EventBusSubscriber(modid = CreateKombinat.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class ClientExtensions {
        @SubscribeEvent
        public static void register(RegisterClientExtensionsEvent event) {
            for (PlantFluid fluid : ALL) {
                event.registerFluidType(new IClientFluidTypeExtensions() {
                    @Override public ResourceLocation getStillTexture() {
                        return CEWetProcessing.slurry(fluid.source.get()) ? CreateKombinat.location("block/wet_processing/slurry_still") : ResourceLocation.withDefaultNamespace("block/water_still");
                    }
                    @Override public ResourceLocation getFlowingTexture() {
                        return CEWetProcessing.slurry(fluid.source.get()) ? CreateKombinat.location("block/wet_processing/slurry_flow") : ResourceLocation.withDefaultNamespace("block/water_flow");
                    }
                    @Override public int getTintColor() { return fluid.color; }
                    @Override public int getTintColor(FluidStack stack) { return net.createkombinat.client.FluidStateVisuals.tint(stack,fluid.color); }
                    @Override public ResourceLocation getStillTexture(FluidStack stack) { return net.createkombinat.client.FluidStateVisuals.texture(stack,getStillTexture()); }
                    @Override public ResourceLocation getFlowingTexture(FluidStack stack) { return net.createkombinat.client.FluidStateVisuals.texture(stack,getFlowingTexture()); }
                }, fluid.type);
            }
        }
    }
}

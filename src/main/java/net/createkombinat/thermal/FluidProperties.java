package net.createkombinat.thermal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.createkombinat.CreateKombinat;
import net.createkombinat.transport.FluidHazards;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

/** Data-map override of fluid physical properties; each group is optional and falls back to the built-in tables. */
@EventBusSubscriber(modid = CreateKombinat.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public record FluidProperties(Optional<Thermal> thermal, Optional<Material> material, Optional<Hazard> hazard) {
    private static final Codec<Double> POSITIVE = Codec.doubleRange(Double.MIN_NORMAL, Double.MAX_VALUE);
    /** density in kg/L, heat capacity in J/(kg K), optional nominal temperature in K. */
    public record Thermal(double density, double heatCapacity, Optional<Double> nominalKelvin) {
        static final Codec<Thermal> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.doubleRange(Double.MIN_NORMAL, 100).fieldOf("density").forGetter(Thermal::density),
            Codec.doubleRange(Double.MIN_NORMAL, 100000).fieldOf("heat_capacity").forGetter(Thermal::heatCapacity),
            POSITIVE.optionalFieldOf("nominal_kelvin").forGetter(Thermal::nominalKelvin)).apply(i, Thermal::new));
    }
    /** molar mass in g/mol, boiling point in K. */
    public record Material(double molarMass, double boilingKelvin) {
        static final Codec<Material> CODEC = RecordCodecBuilder.create(i -> i.group(
            POSITIVE.fieldOf("molar_mass").forGetter(Material::molarMass),
            POSITIVE.fieldOf("boiling_kelvin").forGetter(Material::boilingKelvin)).apply(i, Material::new));
    }
    /** nominal temperature (K), nominal pressure (bar), corrosion class and gas flag; the stored value is a ready FluidHazards.Properties. */
    public record Hazard(FluidHazards.Properties properties) {
        private static final Codec<FluidHazards.Corrosion> CORROSION = Codec.STRING.comapFlatMap(s -> {
            try { return DataResult.success(FluidHazards.Corrosion.valueOf(s.toUpperCase(java.util.Locale.ROOT))); }
            catch (IllegalArgumentException e) { return DataResult.error(() -> "Unknown corrosion: " + s); }
        }, c -> c.name().toLowerCase(java.util.Locale.ROOT));
        static final Codec<Hazard> CODEC = RecordCodecBuilder.create(i -> i.group(
            POSITIVE.fieldOf("kelvin").forGetter(h -> h.properties.kelvin()),
            POSITIVE.fieldOf("bar").forGetter(h -> h.properties.pascal()/1e5),
            CORROSION.optionalFieldOf("corrosion", FluidHazards.Corrosion.NONE).forGetter(h -> h.properties.corrosion()),
            Codec.BOOL.optionalFieldOf("gas", false).forGetter(h -> h.properties.gas()))
            .apply(i, (k, b, c, g) -> new Hazard(new FluidHazards.Properties(k, b*1e5, c, g))));
    }
    public static final Codec<FluidProperties> CODEC = RecordCodecBuilder.create(i -> i.group(
        Thermal.CODEC.optionalFieldOf("thermal").forGetter(FluidProperties::thermal),
        Material.CODEC.optionalFieldOf("material").forGetter(FluidProperties::material),
        Hazard.CODEC.optionalFieldOf("hazard").forGetter(FluidProperties::hazard)).apply(i, FluidProperties::new));
    public static final DataMapType<Fluid, FluidProperties> TYPE = DataMapType.builder(CreateKombinat.location("fluid_properties"), Registries.FLUID, CODEC).synced(CODEC, true).build();

    @SubscribeEvent
    static void register(RegisterDataMapTypesEvent event) { event.register(TYPE); }

    /** Entry of the fluid (its source for flowing variants), or null. */
    public static FluidProperties of(Fluid fluid) {
        if (fluid instanceof FlowingFluid ff) fluid = ff.getSource();
        return BuiltInRegistries.FLUID.wrapAsHolder(fluid).getData(TYPE);
    }

    @EventBusSubscriber(modid = CreateKombinat.MOD_ID)
    static final class Reload {
        @SubscribeEvent
        static void updated(DataMapsUpdatedEvent event) { FluidThermal.clearDataCaches(); }
    }
}

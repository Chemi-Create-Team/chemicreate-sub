package net.createkombinat.thermal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.createkombinat.CreateKombinat;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

@EventBusSubscriber(modid = CreateKombinat.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public record FuelValues(double joulesPerMb) {
    public static final Codec<FuelValues> CODEC = RecordCodecBuilder.create(i -> i.group(
        Codec.doubleRange(Double.MIN_NORMAL, Double.MAX_VALUE).fieldOf("joules_per_mb").forGetter(FuelValues::joulesPerMb)).apply(i, FuelValues::new));
    public static final DataMapType<Fluid, FuelValues> TYPE = DataMapType.builder(CreateKombinat.location("fuel_value"), Registries.FLUID, CODEC).synced(CODEC, true).build();

    @SubscribeEvent
    static void register(RegisterDataMapTypesEvent event) { event.register(TYPE); }

    public static double of(Fluid fluid) {
        var value = BuiltInRegistries.FLUID.wrapAsHolder(fluid).getData(TYPE);
        return value == null ? 0 : value.joulesPerMb;
    }
}

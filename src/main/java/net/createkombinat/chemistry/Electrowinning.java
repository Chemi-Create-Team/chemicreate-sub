package net.createkombinat.chemistry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.createkombinat.CreateKombinat;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.datamaps.DataMapType;
import net.neoforged.neoforge.registries.datamaps.RegisterDataMapTypesEvent;

/** Fluid data map of the electrowinning feeds: what a cell gives from one batch of the keyed fluid. */
@EventBusSubscriber(modid = CreateKombinat.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public record Electrowinning(int feedAmount, ItemStack result, Optional<FluidStack> recovered, double work) {
    public static final Codec<Electrowinning> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("feed_amount", 1000).forGetter(Electrowinning::feedAmount),
        ItemStack.CODEC.fieldOf("result").forGetter(Electrowinning::result),
        FluidStack.CODEC.optionalFieldOf("recovered").forGetter(Electrowinning::recovered),
        Codec.doubleRange(0, Double.MAX_VALUE).optionalFieldOf("work", 20000.0).forGetter(Electrowinning::work)).apply(instance, Electrowinning::new));
    public static final DataMapType<Fluid, Electrowinning> TYPE = DataMapType.builder(CreateKombinat.location("electrowinning"), Registries.FLUID, CODEC).synced(CODEC, true).build();

    @SubscribeEvent
    public static void register(RegisterDataMapTypesEvent event) { event.register(TYPE); }
}

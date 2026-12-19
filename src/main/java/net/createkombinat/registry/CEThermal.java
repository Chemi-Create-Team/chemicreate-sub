package net.createkombinat.registry;

import com.mojang.serialization.Codec;
import net.createkombinat.CreateKombinat;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.function.Supplier;

public final class CEThermal {
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS=DeferredRegister.create(Registries.DATA_COMPONENT_TYPE,CreateKombinat.MOD_ID);
    public static final net.neoforged.neoforge.registries.DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> HEAT_GRADE=COMPONENTS.register("heat_grade",()->DataComponentType.<Integer>builder()
        .persistent(Codec.intRange(0,4)).networkSynchronized(ByteBufCodecs.VAR_INT).build());
    /** Retired 0..16 levels: registered only so old saves decode; FluidState.migrateLegacy turns them into kelvin and pascal. */
    public static final Supplier<DataComponentType<Integer>> LEGACY_TEMPERATURE=COMPONENTS.register("temperature_level",()->DataComponentType.<Integer>builder()
        .persistent(Codec.intRange(0,16)).networkSynchronized(ByteBufCodecs.VAR_INT).build());
    public static final Supplier<DataComponentType<Integer>> LEGACY_PRESSURE=COMPONENTS.register("pressure_level",()->DataComponentType.<Integer>builder()
        .persistent(Codec.intRange(0,16)).networkSynchronized(ByteBufCodecs.VAR_INT).build());
    public static final Supplier<DataComponentType<Float>> KELVIN=COMPONENTS.register("temperature_k",()->DataComponentType.<Float>builder()
        .persistent(Codec.floatRange(0,1e5f)).networkSynchronized(ByteBufCodecs.FLOAT).build());
    public static final Supplier<DataComponentType<Float>> PASCAL=COMPONENTS.register("pressure_pa",()->DataComponentType.<Float>builder()
        .persistent(Codec.floatRange(0,1e10f)).networkSynchronized(ByteBufCodecs.FLOAT).build());
    public static final Supplier<DataComponentType<Boolean>> EXPANDED_STEAM=COMPONENTS.register("expanded_steam",()->DataComponentType.<Boolean>builder()
        .persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL).build());
    public static final Supplier<DataComponentType<Integer>> SUSPENDED_IMPURITY=COMPONENTS.register("suspended_impurity",()->DataComponentType.<Integer>builder()
        .persistent(Codec.intRange(0,1000)).networkSynchronized(ByteBufCodecs.VAR_INT).build());
    public static final Supplier<DataComponentType<Boolean>> CONDENSATE=COMPONENTS.register("condensate",()->DataComponentType.<Boolean>builder()
        .persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL).build());
    /** The gas share of a stream that is both liquid and gas, in eighths. Absent means a single phase; a gas-liquid separator splits it. */
    public static final Supplier<DataComponentType<Integer>> VAPOUR=COMPONENTS.register("vapour_eighths",()->DataComponentType.<Integer>builder()
        .persistent(Codec.intRange(1,63)).networkSynchronized(ByteBufCodecs.VAR_INT).build());
    /** How concentrated a boiled-down solution is, in thousandths of its normal strength (1000 is the fluid as made). */
    public static final Supplier<DataComponentType<Integer>> CONCENTRATION=COMPONENTS.register("concentration",()->DataComponentType.<Integer>builder()
        .persistent(Codec.intRange(1000,4000)).networkSynchronized(ByteBufCodecs.VAR_INT).build());
    public static final Supplier<DataComponentType<net.createkombinat.thermal.AirImpurities.Content>> AIR_IMPURITIES=COMPONENTS.register("air_impurities",()->DataComponentType.<net.createkombinat.thermal.AirImpurities.Content>builder()
        .persistent(net.createkombinat.thermal.AirImpurities.Content.CODEC).networkSynchronized(net.createkombinat.thermal.AirImpurities.Content.STREAM_CODEC).build());
    private CEThermal() { }
    public static void register(IEventBus bus) { COMPONENTS.register(bus); }
}

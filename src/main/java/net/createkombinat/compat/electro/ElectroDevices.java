package net.createkombinat.compat.electro;

import com.george_vi.electroenergetics.CEERegistries;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.device.SimpleNonTickingElectricalDevice;
import net.createkombinat.CreateKombinat;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Devices of this mod in the Electro Energetics circuit. */
public final class ElectroDevices {
    private static final DeferredRegister<SimulatedDeviceType<?>> DEVICES = DeferredRegister.create(CEERegistries.SIMULATED_DEVICE_TYPE, CreateKombinat.MOD_ID);
    public static final DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<FurnaceBusbarDevice>> FURNACE = DEVICES.register("electrolysis_furnace",
        () -> new SimulatedDeviceType<>(CreateKombinat.location("electrolysis_furnace"), (type, level, pos, data) -> new FurnaceBusbarDevice(level, pos, data, type)));
    public static final DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<ElectrolysisCellDevice>> ELECTROLYZER = DEVICES.register("electrolysis_electrode_head",
        () -> new SimulatedDeviceType<>(CreateKombinat.location("electrolysis_electrode_head"), (type, level, pos, data) -> new ElectrolysisCellDevice(level, pos, data, type)));
    public static final DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<FuelCellDevice>> FUEL_CELL = DEVICES.register("fuel_cell",
        () -> new SimulatedDeviceType<>(CreateKombinat.location("fuel_cell"), (type, level, pos, data) -> new FuelCellDevice(level, pos, data, type)));
    public static final DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<BatteryDevice>> BATTERY = DEVICES.register("battery",
        () -> new SimulatedDeviceType<>(CreateKombinat.location("battery"), (type, level, pos, data) -> new BatteryDevice(level, pos, data, type)));
    public static final DeferredHolder<SimulatedDeviceType<?>, SimulatedDeviceType<SimpleNonTickingElectricalDevice>> TRANSMISSION_TOWER =
        DEVICES.register("transmission_tower", () -> new SimulatedDeviceType<>(CreateKombinat.location("transmission_tower"),
            (type, level, pos, data) -> new SimpleNonTickingElectricalDevice(level, pos, data, type)));
    private ElectroDevices() { }
    public static void register(IEventBus bus) { DEVICES.register(bus); }
}

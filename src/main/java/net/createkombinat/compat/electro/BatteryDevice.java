package net.createkombinat.compat.electro;

import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.device.SimpleElectricalDevice;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import net.createkombinat.block.entity.BatteryTerminalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** A battery bank as a voltage source behind its resistance between the positive (node 0) and negative (node 1) terminals; current can flow either way. */
public class BatteryDevice extends SimpleElectricalDevice {
    private final boolean[] sourced = new boolean[2];
    public BatteryDevice(Level level, BlockPos pos, DevicesSavedData data, SimulatedDeviceType<?> type) { super(level, pos, data, type); }
    private BatteryTerminalBlockEntity bank() {
        return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof BatteryTerminalBlockEntity bank ? bank : null;
    }
    @Override public void preTick(BridgeCollector collector) {
        var bank = bank();
        var builder = collector.builder(pos);
        if (!(level instanceof net.minecraft.server.level.ServerLevel server)) return;
        var wiring = InfrastructureSavedData.load(server);
        for (int i = 0; i < sourced.length; i++) {
            sourced[i] = bank != null && bank.ready(i, level.getGameTime())
                && !wiring.getConnections(new InWorldNode(2 * i, pos)).isEmpty()
                && !wiring.getConnections(new InWorldNode(2 * i + 1, pos)).isEmpty();
            if (sourced[i]) builder.voltageSourceWithResistance(2 * i + 1, 2 * i, bank.ohms(i), bank.emf(i));
        }
    }
    @Override public void postTick(SimulationResults results) {
        var bank = bank();
        if (bank != null) {
            for (int i = 0; i < bank.cellCount(); i++) {
                var positive = new InWorldNode(2 * i, pos);
                var negative = new InWorldNode(2 * i + 1, pos);
                boolean measured = sourced[i] && results.getNodeID(positive, -1) >= 0 && results.getNodeID(negative, -1) >= 0;
                bank.supplied(i, measured ? results.getVoltageAt(positive, negative) : 0, measured, level.getGameTime());
            }
        }
    }
}

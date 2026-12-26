package net.createkombinat.compat.electro;

import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.device.SimpleElectricalDevice;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.BridgeCollector;
import com.george_vi.electroenergetics.simulation.SimulationResults;
import net.createkombinat.block.entity.ElectrolysisControllerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Each electrode head measures its own circuit power. */
public class ElectrolysisCellDevice extends SimpleElectricalDevice {
    private double resistance;
    public ElectrolysisCellDevice(Level level, BlockPos pos, DevicesSavedData data, SimulatedDeviceType<?> type) { super(level, pos, data, type); }
    private ElectrolysisControllerBlockEntity owner() {
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof ElectrolysisControllerBlockEntity part
            ? part : null;
    }
    @Override public void preTick(BridgeCollector collector) {
        var owner = owner();
        resistance = owner == null ? 0 : owner.resistance();
        if (resistance > 0) collector.builder(pos).resistor(0, 1, resistance);
    }
    @Override public void postTick(SimulationResults results) {
        var owner = owner();
        if (owner == null) return;
        // Read open-circuit voltage before lowering, without drawing process current.
        var a = new InWorldNode(0, pos);
        var b = new InWorldNode(1, pos);
        double voltage = results.getNodeID(a, -1) >= 0 && results.getNodeID(b, -1) >= 0 ? results.getVoltageAt(a, b) : 0;
        owner.polarity(voltage);
        owner.supply(level.getGameTime(), resistance, resistance > 0 ? results.getVoltageAtSqr(pos, 0, 1) : voltage * voltage);
    }
}

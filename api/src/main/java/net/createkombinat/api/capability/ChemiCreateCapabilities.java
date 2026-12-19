package net.createkombinat.api.capability;

import net.createkombinat.api.ChemiCreateAPI;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.capabilities.BlockCapability;
import org.jetbrains.annotations.Nullable;

public final class ChemiCreateCapabilities {
    public static final BlockCapability<IThermalNode,@Nullable Direction> THERMAL_NODE=BlockCapability.createSided(ChemiCreateAPI.id("thermal_node"),IThermalNode.class);
    public static final BlockCapability<IPressureFluidNode,@Nullable Direction> PRESSURE_FLUID_NODE=BlockCapability.createSided(ChemiCreateAPI.id("pressure_fluid_node"),IPressureFluidNode.class);
    public static final BlockCapability<IControlElement,@Nullable Direction> CONTROL_ELEMENT=BlockCapability.createSided(ChemiCreateAPI.id("control_element"),IControlElement.class);
    public static final BlockCapability<IProcessSensor,@Nullable Direction> PROCESS_SENSOR=BlockCapability.createSided(ChemiCreateAPI.id("process_sensor"),IProcessSensor.class);

    private ChemiCreateCapabilities() { }
}

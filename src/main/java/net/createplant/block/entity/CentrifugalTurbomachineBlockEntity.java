package net.createplant.block.entity;

import java.util.List;
import java.util.Locale;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.createplant.block.CentrifugalTurbomachineBlock;
import net.createplant.registry.CETurbomachine;
import net.createplant.thermal.Compression;
import net.createplant.thermal.FluidState;
import net.createplant.thermal.FluidThermal;
import net.createplant.thermal.ThermalFluidTank;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** The controller of a centrifugal turbomachine: the turning eye drives it, gas entering the other eye leaves one pressure step higher at the outlet. */
public class CentrifugalTurbomachineBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public static final int MIN_RPM = 16, INLET_VOLUME = 1000, OUTLET_VOLUME = 250;
    public static final double EFFICIENCY = .68, FLOW_PER_RPM = .5, WATTS_PER_RPM = 96;
    private final ThermalFluidTank inlet = new ThermalFluidTank(INLET_VOLUME, f -> changed()), outlet = new ThermalFluidTank(OUTLET_VOLUME, f -> changed());
    private final IFluidHandler[] intake = {intakePort(0), intakePort(1)};
    private final IFluidHandler discharge = dischargePort();
    private String status = "speed";
    private int flow, pressureCredit;
    private double work, load;
    private boolean dirty, suppressDrop;
    private long lastSync = -20;

    public CentrifugalTurbomachineBlockEntity(BlockPos pos, BlockState state) { super(CETurbomachine.CONTROLLER_ENTITY.get(), pos, state); }

    public ThermalFluidTank inlet() { return inlet; }

    public ThermalFluidTank outlet() { return outlet; }

    public String status() { return status; }

    public int flow() { return flow; }

    public double work() { return work; }

    /** The gas inlet seen from the eye {0 front, 1 back}; it takes gas only while that eye is not the one turning. */
    public IFluidHandler intake(int eye) { return intake[eye]; }

    public IFluidHandler discharge() { return discharge; }

    public void suppressDrop() { suppressDrop = true; }

    public ItemStack droppedItem() { return suppressDrop ? ItemStack.EMPTY : CETurbomachine.item(); }

    private void changed() {
        dirty = true;
        setChanged();
    }

    private CentrifugalTurbomachineEyeBlockEntity eye(int index) {
        BlockPos pos = CentrifugalTurbomachineBlock.cell(worldPosition, getBlockState().getValue(CentrifugalTurbomachineBlock.FACING), 0, 0, index == 0 ? -1 : 1);
        return level != null && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof CentrifugalTurbomachineEyeBlockEntity eye ? eye : null;
    }

    /** The speed of whichever eye turns, for the running sound. */
    public float rpm() {
        var front = eye(0);
        var back = eye(1);
        return Math.abs(front != null && front.getSpeed() != 0 ? front.getSpeed() : back != null ? back.getSpeed() : 0);
    }

    private IFluidHandler intakePort(int which) {
        return LiveMachinePorts.fluid(this, new IFluidHandler() {
            private boolean open(FluidStack stack) {
                var side = eye(which);
                return side != null && side.getSpeed() == 0 && FluidState.gas(stack);
            }
            @Override public int getTanks() { return 1; }
            @Override public FluidStack getFluidInTank(int index) { return inlet.getFluid(); }
            @Override public int getTankCapacity(int index) { return inlet.getCapacity(); }
            @Override public boolean isFluidValid(int index, FluidStack stack) { return open(stack); }
            @Override public int fill(FluidStack stack, FluidAction action) { return open(stack) ? inlet.fill(stack, action) : 0; }
            @Override public FluidStack drain(FluidStack stack, FluidAction action) { return FluidStack.EMPTY; }
            @Override public FluidStack drain(int amount, FluidAction action) { return FluidStack.EMPTY; }
        });
    }

    private IFluidHandler dischargePort() {
        return LiveMachinePorts.fluid(this, new IFluidHandler() {
            @Override public int getTanks() { return 1; }
            @Override public FluidStack getFluidInTank(int index) { return outlet.getFluid(); }
            @Override public int getTankCapacity(int index) { return outlet.getCapacity(); }
            @Override public boolean isFluidValid(int index, FluidStack stack) { return false; }
            @Override public int fill(FluidStack stack, FluidAction action) { return 0; }
            @Override public FluidStack drain(FluidStack stack, FluidAction action) { return outlet.drain(stack, action); }
            @Override public FluidStack drain(int amount, FluidAction action) { return outlet.drain(amount, action); }
        });
    }

    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) { }

    @Override public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        String before = status;
        step();
        if (!before.equals(status)) dirty = true;
        if (dirty && level.getGameTime() - lastSync >= 20) {
            sendData();
            lastSync = level.getGameTime();
            dirty = false;
        }
    }

    private void idle(String reason, CentrifugalTurbomachineEyeBlockEntity drive) {
        status = reason;
        ProductionMonitor.limitedBy(this, reason);
        load = 0;
        if (drive != null) drive.setLoad(0);
    }

    private void step() {
        work = 0;
        flow = 0;
        var front = eye(0);
        var back = eye(1);
        var drive = front != null && front.getSpeed() != 0 ? front : back != null && back.getSpeed() != 0 ? back : null;
        if (front != null && front != drive) front.setLoad(0);
        if (back != null && back != drive) back.setLoad(0);
        if (drive == null) {
            pressureCredit = 0;
            idle("speed", null);
            return;
        }
        compress(drive);
    }

    private static int capacityAt(double rpm, double work) {
        return Math.min(Math.max(1, (int) (rpm * FLOW_PER_RPM)), (int) (rpm * WATTS_PER_RPM / 20 / work));
    }

    private void compress(CentrifugalTurbomachineEyeBlockEntity drive) {
        double rpm = Math.abs(drive.getSpeed());
        if (inlet.isEmpty()) { pressureCredit = 0; idle(rpm < MIN_RPM ? "speed" : "feed", drive); return; }
        var change = Compression.change(inlet.getFluid(), true);
        if (change == null) { idle("feed", drive); return; }
        var converted = change.prototype();
        double perMb = Math.max(1, 1 + Math.log10(net.createplant.transport.FluidHazards.of(converted).pascal() / FluidState.ATMOSPHERIC_PA)) / EFFICIENCY;
        double maxRpm = com.simibubi.create.infrastructure.config.AllConfigs.server().kinetics.maxRotationSpeed.get();
        int maximum = capacityAt(maxRpm, perMb);
        ProductionMonitor.plan(this, maximum * 20d, 0, 0);
        if (rpm < MIN_RPM) { idle("speed", drive); return; }
        int capacity = capacityAt(rpm, perMb);
        pressureCredit = (int) Math.min(capacity + (long) change.consumed() - 1, pressureCredit + (long) capacity);
        int feed = Math.min(inlet.getFluidAmount(), pressureCredit);
        int available = change.batches(feed);
        if (available == 0) { idle("feed", drive); return; }
        int batches = change.fitting(available, outlet);
        int n = batches * change.consumed();
        if (n <= 0) { idle("output", drive); return; }
        load = n * perMb * 20 / Math.max(1, rpm);
        drive.setLoad((float) load);
        if (drive.isOverStressed()) { status = "power"; ProductionMonitor.limitedBy(this, status); return; }
        pressureCredit -= n;
        // Compression changes the pressure level only: the gas leaves at the real temperature it came in at.
        double kelvin = inlet.kelvin();
        inlet.drain(n, IFluidHandler.FluidAction.EXECUTE);
        ProductionMonitor.produced(this, outlet.fillAt(change.output(batches), kelvin, IFluidHandler.FluidAction.EXECUTE), 0, 0);
        ProductionMonitor.limitedBy(this, n < feed ? "output" : feed < capacity ? "feed" : capacity < maximum ? "speed" : "rated");
        flow = n;
        work = n * perMb;
        status = "running";
    }

    /** Gas still inside escapes when the machine is broken. */
    public void release() {
        if (level instanceof ServerLevel server && (!inlet.isEmpty() || !outlet.isEmpty()))
            server.sendParticles(ParticleTypes.CLOUD, worldPosition.getX() + .5, worldPosition.getY() + .5, worldPosition.getZ() + .5, 24, .8, .8, .8, .02);
        net.createplant.safety.ToxicGas.release(level, worldPosition, inlet.getFluid().copy());
        net.createplant.safety.ToxicGas.release(level, worldPosition, outlet.getFluid().copy());
        inlet.setFluid(FluidStack.EMPTY);
        outlet.setFluid(FluidStack.EMPTY);
    }

    @Override public boolean addToGoggleTooltip(List<Component> text, boolean sneaking) {
        String key = "turbomachine.create_refinery_n_reactors.";
        text.add(Component.translatable(key + status));
        if (!outlet.isEmpty()) text.add(FluidThermal.readout(outlet.getFluid()));
        text.add(Component.translatable(key + "contents", inlet.getFluidAmount(), outlet.getFluidAmount(), outlet.isEmpty() ? Component.translatable(key + "empty") : outlet.getFluid().getHoverName()));
        if (Compression.isAir(outlet.getFluid())) text.add(Compression.airVolumeLabel(outlet.getFluid()));
        else if (Compression.isAir(inlet.getFluid())) text.add(Compression.airVolumeLabel(inlet.getFluid()));
        text.add(Component.translatable("gas_compression.create_refinery_n_reactors.flow", flow, String.format(Locale.ROOT, "%.2f", work * 20)));
        return true;
    }

    @Override protected void write(CompoundTag tag, HolderLookup.Provider lookup, boolean clientPacket) {
        super.write(tag, lookup, clientPacket);
        tag.put("Inlet", inlet.writeToNBT(lookup, new CompoundTag()));
        tag.put("Outlet", outlet.writeToNBT(lookup, new CompoundTag()));
        if (!clientPacket) return;
        tag.putString("Status", status);
        tag.putInt("Flow", flow);
        tag.putDouble("Work", work);
    }

    @Override protected void read(CompoundTag tag, HolderLookup.Provider lookup, boolean clientPacket) {
        super.read(tag, lookup, clientPacket);
        inlet.readFromNBT(lookup, tag.getCompound("Inlet"));
        outlet.readFromNBT(lookup, tag.getCompound("Outlet"));
        if (!clientPacket) return;
        status = tag.getString("Status");
        flow = tag.getInt("Flow");
        work = tag.getDouble("Work");
    }
}

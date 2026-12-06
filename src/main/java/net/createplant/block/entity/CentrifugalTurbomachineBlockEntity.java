package net.createplant.block.entity;

import java.util.List;
import java.util.Locale;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.createplant.block.CentrifugalTurbomachineBlock;
import net.createplant.registry.CETurbomachine;
import net.createplant.thermal.Compression;
import net.createplant.thermal.FluidMaterials;
import net.createplant.thermal.FluidState;
import net.createplant.thermal.FluidThermal;
import net.createplant.thermal.PhaseChange;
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

/** The controller of a centrifugal turbomachine: the turning eye drives it. Gas entering the other eye leaves one pressure step higher at the discharge (compressor); gas entering the discharge leaves one step lower and colder at that eye, and the shaft gets work back (expansion turbine). */
public class CentrifugalTurbomachineBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public static final int MIN_RPM = 16, INLET_VOLUME = 1000, OUTLET_VOLUME = 250;
    public static final double EFFICIENCY = .68, ISENTROPIC = .8, FLOW_PER_RPM = .5, WATTS_PER_RPM = 96;
    /** The eye-side tank is {@code inlet}: the compressor's feed or the expander's product. The discharge-side tank is {@code outlet}: the compressor's product or the expander's feed. */
    private final ThermalFluidTank inlet = new ThermalFluidTank(INLET_VOLUME, f -> changed()), outlet = new ThermalFluidTank(OUTLET_VOLUME, f -> changed());
    private final IFluidHandler[] intake = {intakePort(0), intakePort(1)};
    private final IFluidHandler discharge = dischargePort();
    private String status = "speed";
    private int flow, pressureCredit;
    private double work, load;
    private boolean dirty, suppressDrop, expand;
    private long lastSync = -20;

    public CentrifugalTurbomachineBlockEntity(BlockPos pos, BlockState state) { super(CETurbomachine.CONTROLLER_ENTITY.get(), pos, state); }

    public ThermalFluidTank inlet() { return inlet; }

    public ThermalFluidTank outlet() { return outlet; }

    public String status() { return status; }

    public int flow() { return flow; }

    public double work() { return work; }

    /** The mode latch: gas entering a discharge makes the machine an expansion turbine, gas entering an eye a compressor. */
    public boolean expanding() { return expand; }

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

    /** A fill that would switch the mode waits until the tank holding the current mode's product is empty. */
    private void latch(boolean next) {
        if (expand == next) return;
        expand = next;
        pressureCredit = 0;
        changed();
    }

    private IFluidHandler intakePort(int which) {
        return LiveMachinePorts.fluid(this, new IFluidHandler() {
            private boolean idleEye() {
                var side = eye(which);
                return side != null && side.getSpeed() == 0;
            }
            private boolean open(FluidStack stack) { return idleEye() && FluidState.gas(stack) && !(expand && !inlet.isEmpty()); }
            @Override public int getTanks() { return 1; }
            @Override public FluidStack getFluidInTank(int index) { return inlet.getFluid(); }
            @Override public int getTankCapacity(int index) { return inlet.getCapacity(); }
            @Override public boolean isFluidValid(int index, FluidStack stack) { return open(stack); }
            @Override public int fill(FluidStack stack, FluidAction action) {
                if (!open(stack)) return 0;
                int filled = inlet.fill(stack, action);
                if (filled > 0 && action.execute()) latch(false);
                return filled;
            }
            @Override public FluidStack drain(FluidStack stack, FluidAction action) { return expand && idleEye() ? inlet.drain(stack, action) : FluidStack.EMPTY; }
            @Override public FluidStack drain(int amount, FluidAction action) { return expand && idleEye() ? inlet.drain(amount, action) : FluidStack.EMPTY; }
        });
    }

    private IFluidHandler dischargePort() {
        return LiveMachinePorts.fluid(this, new IFluidHandler() {
            private boolean open(FluidStack stack) { return FluidState.gas(stack) && (expand || outlet.isEmpty()); }
            @Override public int getTanks() { return 1; }
            @Override public FluidStack getFluidInTank(int index) { return outlet.getFluid(); }
            @Override public int getTankCapacity(int index) { return outlet.getCapacity(); }
            @Override public boolean isFluidValid(int index, FluidStack stack) { return open(stack); }
            @Override public int fill(FluidStack stack, FluidAction action) {
                if (!open(stack)) return 0;
                int filled = outlet.fill(stack, action);
                if (filled > 0 && action.execute()) latch(true);
                return filled;
            }
            @Override public FluidStack drain(FluidStack stack, FluidAction action) { return expand ? FluidStack.EMPTY : outlet.drain(stack, action); }
            @Override public FluidStack drain(int amount, FluidAction action) { return expand ? FluidStack.EMPTY : outlet.drain(amount, action); }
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
        pass(drive, !expand);
    }

    private static int capacityAt(double rpm, double work) {
        return Math.min(Math.max(1, (int) (rpm * FLOW_PER_RPM)), (int) (rpm * WATTS_PER_RPM / 20 / work));
    }

    private static double perMb(FluidStack high) {
        return Math.max(1, 1 + Math.log10(net.createplant.transport.FluidHazards.of(high).pascal() / FluidState.ATMOSPHERIC_PA)) / EFFICIENCY;
    }

    /** Isentropic expansion with the adiabatic exponent g = cp / (cp - R/M) of the gas: T2 = T1 (1 - eta (1 - r^-((g-1)/g))). */
    private static double expandedKelvin(FluidStack gas, double kelvin, double ratio) {
        double cp = FluidThermal.properties(gas).joulesPerKilogramKelvin();
        double gamma = Math.clamp(cp / (cp - FluidMaterials.R / FluidMaterials.molarMass(gas)), 1.05, 1.67);
        return FluidState.clampKelvin(kelvin * (1 - ISENTROPIC * (1 - Math.pow(ratio, -(gamma - 1) / gamma))));
    }

    /** One pressure step up (eye tank to discharge tank) or down (discharge tank to eye tank, which cools the gas and returns shaft work). */
    private void pass(CentrifugalTurbomachineEyeBlockEntity drive, boolean compress) {
        var feedTank = compress ? inlet : outlet;
        var product = compress ? outlet : inlet;
        double rpm = Math.abs(drive.getSpeed());
        if (feedTank.isEmpty()) { pressureCredit = 0; idle(rpm < MIN_RPM ? "speed" : "feed", drive); return; }
        var step = Compression.change(feedTank.getFluid(), compress);
        if (step == null) { idle("feed", drive); return; }
        // Compression changes the pressure level only: the gas leaves at the real temperature it came in at. Expansion leaves at the isentropic temperature, which may condense it.
        double kelvin = feedTank.kelvin();
        var change = step;
        if (!compress) {
            kelvin = expandedKelvin(feedTank.getFluid(), kelvin, FluidState.pascal(feedTank.getFluid()) / FluidState.pascal(step.prototype()));
            change = PhaseChange.transfer(feedTank.getFluid(), kelvin, FluidState.pascal(step.prototype()));
        }
        double perMb = perMb(compress ? step.prototype() : feedTank.getFluid());
        double maxRpm = com.simibubi.create.infrastructure.config.AllConfigs.server().kinetics.maxRotationSpeed.get();
        int maximum = capacityAt(maxRpm, perMb);
        ProductionMonitor.plan(this, maximum * 20d, 0, 0);
        if (rpm < MIN_RPM) { idle("speed", drive); return; }
        int capacity = capacityAt(rpm, perMb);
        pressureCredit = (int) Math.min(capacity + (long) change.consumed() - 1, pressureCredit + (long) capacity);
        int feed = Math.min(feedTank.getFluidAmount(), pressureCredit);
        int available = change.batches(feed);
        if (available == 0) { idle("feed", drive); return; }
        int batches = change.fitting(available, product, kelvin, Double.NaN);
        int n = batches * change.consumed();
        if (n <= 0) { idle("output", drive); return; }
        // The expander gives back the isentropic share of the ideal work as a negative stress impact: Create only counts capacity from speed sources.
        double shaft = compress ? n * perMb : n * perMb * EFFICIENCY * ISENTROPIC;
        load = (compress ? shaft : -shaft) * 20 / Math.max(1, rpm);
        drive.setLoad((float) load);
        if (compress && drive.isOverStressed()) { status = "power"; ProductionMonitor.limitedBy(this, status); return; }
        pressureCredit -= n;
        feedTank.drain(n, IFluidHandler.FluidAction.EXECUTE);
        ProductionMonitor.produced(this, product.fillAt(change.output(batches), kelvin, IFluidHandler.FluidAction.EXECUTE), 0, 0);
        ProductionMonitor.limitedBy(this, n < feed ? "output" : feed < capacity ? "feed" : capacity < maximum ? "speed" : "rated");
        flow = n;
        work = shaft;
        status = compress ? "running" : "expanding";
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
        var feedTank = expand ? outlet : inlet;
        var product = expand ? inlet : outlet;
        text.add(Component.translatable(key + (expand ? "mode.expand" : "mode.compress")));
        text.add(Component.translatable(key + status));
        if (!product.isEmpty()) text.add(FluidThermal.readout(product.getFluid()));
        text.add(Component.translatable(key + "contents", feedTank.getFluidAmount(), product.getFluidAmount(), product.isEmpty() ? Component.translatable(key + "empty") : product.getFluid().getHoverName()));
        if (Compression.isAir(product.getFluid())) text.add(Compression.airVolumeLabel(product.getFluid()));
        else if (Compression.isAir(feedTank.getFluid())) text.add(Compression.airVolumeLabel(feedTank.getFluid()));
        if (expand) text.add(Component.translatable(key + "recovered", String.format(Locale.ROOT, "%.2f", work * 20 / 1000)));
        else text.add(Component.translatable("gas_compression.create_refinery_n_reactors.flow", flow, String.format(Locale.ROOT, "%.2f", work * 20)));
        return true;
    }

    @Override protected void write(CompoundTag tag, HolderLookup.Provider lookup, boolean clientPacket) {
        super.write(tag, lookup, clientPacket);
        tag.put("Inlet", inlet.writeToNBT(lookup, new CompoundTag()));
        tag.put("Outlet", outlet.writeToNBT(lookup, new CompoundTag()));
        tag.putBoolean("Expand", expand);
        if (!clientPacket) return;
        tag.putString("Status", status);
        tag.putInt("Flow", flow);
        tag.putDouble("Work", work);
    }

    @Override protected void read(CompoundTag tag, HolderLookup.Provider lookup, boolean clientPacket) {
        super.read(tag, lookup, clientPacket);
        inlet.readFromNBT(lookup, tag.getCompound("Inlet"));
        outlet.readFromNBT(lookup, tag.getCompound("Outlet"));
        expand = tag.getBoolean("Expand");
        if (!clientPacket) return;
        status = tag.getString("Status");
        flow = tag.getInt("Flow");
        work = tag.getDouble("Work");
    }
}

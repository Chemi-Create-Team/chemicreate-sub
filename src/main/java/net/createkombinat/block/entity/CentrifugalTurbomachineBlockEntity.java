package net.createkombinat.block.entity;

import java.util.List;
import java.util.Locale;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import net.createkombinat.block.CentrifugalTurbomachineBlock;
import net.createkombinat.client.GoggleSpec;
import net.createkombinat.chemistry.Moles;
import net.createkombinat.registry.CETurbomachine;
import net.createkombinat.thermal.Compression;
import net.createkombinat.thermal.FluidMaterials;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.FluidThermal;
import net.createkombinat.thermal.PhaseChange;
import net.createkombinat.thermal.Throttle;
import net.createkombinat.thermal.ThermalFluidTank;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** The controller of a reversible centrifugal gas compressor, in the middle of its 3x3x1 cells: the Create shaft on its back face drives it. The compressor takes gas at its eye and nozzle and delivers it at the discharge at a pressure ratio set by the rotor speed; the turbine takes gas at its inlet and lets it out one step lower at the exhaust, cooled by the work the shaft network takes, and gives the shaft that work back. */
public class CentrifugalTurbomachineBlockEntity extends GeneratingKineticBlockEntity implements IHaveGoggleInformation, GoggleSpec.Source {
    public static final int MIN_RPM = 16, INLET_VOLUME = 1000, OUTLET_VOLUME = 250;
    public static final double FLOW_PER_RPM = .05, WATTS_PER_SU = LargeFlywheelBlockEntity.WATTS_PER_SU;
    public static final double MAX_RATIO = 16, MIN_RATIO = 1.05, SLIP = .9, ETA_C = .8, ETA_MAX = .85, V_OPT = .7;
    // ponytail: Create speeds are about 50 times slower than real turbomachines, so the effective rotor tip radius is game-scaled; 128 RPM then compresses air about eight-fold.
    public static final double ROTOR_RADIUS = 43;
    /** The eye-side tank is {@code inlet}: the compressor's feed or the expander's product; it is a suction header, so gases entering at the eye and the nozzle beside it join as one mixture. The discharge-side tank is {@code outlet}: the compressor's product or the expander's feed. */
    private final ThermalFluidTank inlet = new ThermalFluidTank(INLET_VOLUME, f -> changed()) { @Override protected boolean mixesGases() { return true; } }, outlet = new ThermalFluidTank(OUTLET_VOLUME, f -> changed());
    private final IFluidHandler intake = intakePort();
    private final IFluidHandler discharge = dischargePort();
    private boolean expand, legacyInventory;
    private String status = "speed";
    private int flow, pressureCredit;
    private float load, generatedSpeed, generatedCapacity;
    private double work, ratio, efficiency, available;
    private boolean dirty, suppressDrop;
    private long lastSync = -20, startAfter;

    public CentrifugalTurbomachineBlockEntity(BlockPos pos, BlockState state) {
        super(CETurbomachine.CONTROLLER_ENTITY.get(), pos, state);
    }

    public ThermalFluidTank inlet() { return inlet; }

    public ThermalFluidTank outlet() { return outlet; }

    public String status() { return status; }

    public int flow() { return flow; }

    /** The shaft power in watts: what the compressor takes, or what the expander's shaft network takes from it. */
    public double work() { return work; }

    /** The pressure ratio of the last compression pass. */
    public double ratio() { return ratio; }

    /** The rotor efficiency of the last expansion pass, and the power in watts it could give the shaft. */
    public double efficiency() { return efficiency; }

    public double available() { return available; }

    /** Whether the current inventory is moving in the expansion direction. */
    public boolean expanding() { return expand; }

    /** The eye side: the compressor's suction or the turbine's exhaust. */
    public IFluidHandler intake() { return intake; }

    public IFluidHandler discharge() { return discharge; }

    public void suppressDrop() { suppressDrop = true; }

    public ItemStack droppedItem() { return suppressDrop ? ItemStack.EMPTY : new ItemStack(getBlockState().getBlock()); }

    private void changed() {
        dirty = true;
        setChanged();
    }

    /** The speed of the shaft, for the running sound. */
    public float rpm() { return Math.abs(getSpeed()); }

    /** The eye's fluid port on the front face. */
    public IFluidHandler eye(Direction side) { return side == getBlockState().getValue(CentrifugalTurbomachineBlock.FACING) ? intake : null; }

    public void setLoad(float next) {
        if (next == load) return;
        load = next;
        if (hasNetwork()) getOrCreateNetwork().updateStressFor(this, calculateStressApplied());
    }

    /** The shaft power in stress units that the rest of this shaft's network draws, so the machine's own load never feeds back. */
    public double demand() {
        if (!hasNetwork()) return 0;
        var network = getOrCreateNetwork();
        double total = 0;
        for (var member : network.members.keySet()) if (member != this) total += network.getActualStressOf(member);
        return Math.max(0, total);
    }

    /** Share the load between expanders offering power on this shaft. Other
     * sources can meet the remaining demand, as in the externally driven case. */
    private double expansionDemand(double offered) {
        if (!hasNetwork() || offered <= 0) return 0;
        var network = getOrCreateNetwork();
        double otherCapacity = 0, otherExpansion = 0;
        for (var source : network.sources.keySet()) {
            if (source == this) continue;
            double power = network.getActualCapacityOf(source) * WATTS_PER_SU;
            otherCapacity += power;
            if (source instanceof CentrifugalTurbomachineBlockEntity) otherExpansion += power;
        }
        double requested = demand() * WATTS_PER_SU;
        if (requested > offered + otherCapacity) return 0; // overloaded shaft does no work
        return requested * offered / (offered + otherExpansion);
    }

    @Override public float getGeneratedSpeed() { return generatedSpeed; }

    @Override public float calculateAddedStressCapacity() { return lastCapacityProvided = generatedCapacity; }

    /** Publish only the capacity of the gas processed in this tick. Keep Create's
     * source and network bookkeeping in sync even when the shaft speed is unchanged. */
    private void generate(float speed, float capacity) {
        if (generatedSpeed == speed && generatedCapacity == capacity) return;
        if (speed == 0 && hasNetwork()) {
            var network = getOrCreateNetwork();
            network.updateCapacityFor(this, 0);
            network.sources.remove(this);
        }
        boolean speedChanged = generatedSpeed != speed;
        generatedSpeed = speed;
        generatedCapacity = capacity;
        if (speedChanged && (speed != 0 || !hasSource())) updateGeneratedRotation();
        else if (hasNetwork() && speed != 0) notifyStressCapacityChange(calculateAddedStressCapacity());
        if (speed == 0) lastCapacityProvided = 0;
        changed();
    }

    /** The compressor draws positive stress; the expander supplies capacity. */
    @Override public float calculateStressApplied() { return lastStressApplied = load; }

    private boolean empty() { return inlet.isEmpty() && outlet.isEmpty(); }

    private boolean accepts(FluidStack stack, boolean reverse) {
        return FluidState.gas(stack) && (!reverse || (FluidState.pascal(stack) > FluidState.ATMOSPHERIC_PA && Compression.change(stack, false) != null))
            && (!legacyInventory || empty()) && (empty() || expand == reverse);
    }

    private int feed(ThermalFluidTank tank, FluidStack stack, IFluidHandler.FluidAction action, boolean reverse) {
        if (!accepts(stack, reverse)) return 0;
        int accepted = tank.fill(stack, action);
        if (action.execute() && accepted > 0 && (expand != reverse || legacyInventory)) {
            expand = reverse;
            if (reverse && level != null) startAfter = level.getGameTime() + 2;
            legacyInventory = false;
            pressureCredit = 0;
            setLoad(0);
            generate(0, 0);
            changed();
        }
        return accepted;
    }

    private IFluidHandler intakePort() {
        return LiveMachinePorts.fluid(this, new IFluidHandler() {
            private boolean open(FluidStack stack) { return accepts(stack, false); }
            @Override public int getTanks() { return 1; }
            @Override public FluidStack getFluidInTank(int index) { return inlet.getFluid(); }
            @Override public int getTankCapacity(int index) { return inlet.getCapacity(); }
            @Override public boolean isFluidValid(int index, FluidStack stack) { return open(stack); }
            @Override public int fill(FluidStack stack, FluidAction action) { return feed(inlet, stack, action, false); }
            @Override public FluidStack drain(FluidStack stack, FluidAction action) { return (expand || legacyInventory) ? inlet.drain(stack, action) : FluidStack.EMPTY; }
            @Override public FluidStack drain(int amount, FluidAction action) { return (expand || legacyInventory) ? inlet.drain(amount, action) : FluidStack.EMPTY; }
        });
    }

    private IFluidHandler dischargePort() {
        return LiveMachinePorts.fluid(this, new IFluidHandler() {
            private boolean open(FluidStack stack) { return accepts(stack, true); }
            @Override public int getTanks() { return 1; }
            @Override public FluidStack getFluidInTank(int index) { return outlet.getFluid(); }
            @Override public int getTankCapacity(int index) { return outlet.getCapacity(); }
            @Override public boolean isFluidValid(int index, FluidStack stack) { return open(stack); }
            @Override public int fill(FluidStack stack, FluidAction action) { return feed(outlet, stack, action, true); }
            @Override public FluidStack drain(FluidStack stack, FluidAction action) { return (!expand || legacyInventory) ? outlet.drain(stack, action) : FluidStack.EMPTY; }
            @Override public FluidStack drain(int amount, FluidAction action) { return (!expand || legacyInventory) ? outlet.drain(amount, action) : FluidStack.EMPTY; }
        });
    }

    /** Old 3x3x3 machines drop the cells in front of and behind their centre layer when they load. */
    @Override public void initialize() {
        super.initialize();
        if (level instanceof ServerLevel server) {
            var facing = getBlockState().getValue(CentrifugalTurbomachineBlock.FACING);
            CentrifugalTurbomachineBlock.removeLegacy(server, worldPosition, facing);
            // Saved rotation identifies the old source for Create's unloaded-capacity
            // accounting. Revoke it until a new gas batch has actually been processed.
            generate(0, 0);
        }
    }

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

    private void idle(String reason) {
        status = reason;
        ProductionMonitor.limitedBy(this, reason);
        setLoad(0);
        generate(0, 0);
    }

    private void step() {
        work = 0;
        available = 0;
        flow = 0;
        if (legacyInventory) {
            if (!empty()) { idle("output"); return; }
            legacyInventory = false;
            changed();
        }
        if (empty()) {
            pressureCredit = 0;
            idle("feed");
            return;
        }
        if ((!expand && getSpeed() == 0) || (expand && getTheoreticalSpeed() == 0 && level.getGameTime() < startAfter)) {
            pressureCredit = 0;
            idle("speed");
            return;
        }
        pass(!expand);
    }

    private static int capacityAt(double rpm) { return Math.max(1, (int) (rpm * FLOW_PER_RPM)); }

    /** The adiabatic exponent g = cp / (cp - R/M) of the gas. */
    private static double gamma(FluidStack gas, double cp) {
        return Math.clamp(cp / (cp - FluidMaterials.R / FluidMaterials.molarMass(gas)), 1.05, 1.67);
    }

    /** The gas leaves the expander colder by the work the shaft takes per kilogram; the work the shaft does not take is throttled away. */
    private static double cooled(double kelvin, double cp, double perKilogram, double demand, double massFlow) {
        return FluidState.clampKelvin(kelvin - Math.min(perKilogram, demand / massFlow) / cp);
    }

    /** One pressure step up (eye tank to discharge tank, the ratio set by the rotor tip speed) or down (discharge tank to eye tank, which cools the gas by the work the shaft takes). */
    private void pass(boolean compress) {
        var feedTank = compress ? inlet : outlet;
        var product = compress ? outlet : inlet;
        double rpm = Math.abs(compress ? getSpeed() : getTheoreticalSpeed());
        if (feedTank.isEmpty()) { pressureCredit = 0; idle(rpm < MIN_RPM ? "speed" : "feed"); return; }
        var gas = feedTank.getFluid();
        var step = Compression.change(gas, compress);
        if (step == null || (!compress && FluidState.pascal(gas) <= FluidState.ATMOSPHERIC_PA)) { idle("feed"); return; }
        double maxRpm = com.simibubi.create.infrastructure.config.AllConfigs.server().kinetics.maxRotationSpeed.get();
        int maximum = capacityAt(maxRpm);
        ProductionMonitor.plan(this, maximum * 20d, 0, 0);
        if (compress && rpm < MIN_RPM) { idle("speed"); return; }
        double kelvin = feedTank.kelvin(), p1 = FluidState.pascal(gas);
        double cp = FluidThermal.properties(gas).joulesPerKilogramKelvin();
        double exponent = 1 - 1 / gamma(gas, cp);
        double tip = 2 * Math.PI * ROTOR_RADIUS * rpm / 60;
        double massPerMb = Moles.PER_GAS_MILLIBUCKET * FluidMaterials.molarMass(gas) * 20;
        double pressureRatio = 1, specific = 0, drop = 0, demand = 0, eta = 0, wet = 0;
        var change = step;
        if (compress) {
            // Compression changes the pressure level only: the gas leaves at the real temperature it came in at, the heat of compression being taken away by the casing.
            pressureRatio = Math.clamp(Math.pow(1 + ETA_C * SLIP * tip * tip / (cp * kelvin), 1 / exponent), 1, MAX_RATIO);
            if (pressureRatio < MIN_RATIO) { pressureCredit = 0; idle("speed"); return; }
            specific = cp * kelvin * (Math.pow(pressureRatio, exponent) - 1) / ETA_C;
            change = PhaseChange.transfer(gas, kelvin, FluidState.clampPascal(p1 * pressureRatio));
        } else {
            // Expansion leaves at the temperature the work taken by the shaft network allows, which may condense the gas.
            drop = cp * kelvin * (1 - Math.pow(FluidState.pascal(step.prototype()) / p1, exponent));
            if (!(drop > 0)) { idle("feed"); return; }
            // A free rotor starts at its best-efficiency speed. A coupled rotor
            // follows the existing shaft direction and speed.
            if (rpm == 0) {
                rpm = Math.min(maxRpm, Math.max(MIN_RPM, Math.round(Math.sqrt(2 * drop) * V_OPT * 60 / (2 * Math.PI * ROTOR_RADIUS))));
                tip = 2 * Math.PI * ROTOR_RADIUS * rpm / 60;
            }
            if (rpm < MIN_RPM) { idle("speed"); return; }
            eta = ETA_MAX * Math.max(0, 1 - Math.pow(tip / Math.sqrt(2 * drop) / V_OPT - 1, 2));
        }
        int capacity = capacityAt(rpm);
        pressureCredit = (int) Math.min(capacity + (long) change.consumed() - 1, pressureCredit + (long) capacity);
        int feed = Math.min(feedTank.getFluidAmount(), pressureCredit);
        if (!compress) {
            // Establish the shaft topology before measuring its load. The initial
            // source advertises zero capacity until the batch has been accepted.
            if (generatedSpeed == 0 && eta > 0 && feed >= change.consumed()
                && change.fitting(change.batches(feed), product, kelvin, Double.NaN) > 0) {
                float signed = getTheoreticalSpeed() == 0 ? (float) rpm : getTheoreticalSpeed();
                generate(signed, 0);
            }
            demand = expansionDemand(feed * massPerMb * eta * drop);
            // A two-phase feed brings its liquid along: its latent heat is cold the outlet keeps, so the outlet's liquid share counts it on top of the shaft work.
            wet = net.createkombinat.thermal.TwoPhase.is(feedTank.getFluidInTank(0)) ? (1 - net.createkombinat.thermal.TwoPhase.share(feedTank.getFluidInTank(0))) * FluidState.latentMolar(gas) / FluidMaterials.molarMass(gas) / cp : 0;
            kelvin = cooled(kelvin - wet, cp, eta * drop, demand, feed * massPerMb);
            change = Throttle.transfer(gas, kelvin, FluidState.pascal(step.prototype()));
        }
        int available = change.batches(feed);
        if (available == 0) { idle("feed"); return; }
        if (!compress) kelvin = Throttle.kelvin(change);
        double quality = compress ? Double.NaN : Throttle.quality(change.prototype());
        int batches = change.fitting(available, product, kelvin, quality);
        int n = batches * change.consumed();
        if (n <= 0) { idle("output"); return; }
        int requested = feed;
        if (!compress) {
            // A smaller accepted stream can cool further, changing its phase and
            // transfer ratio. Recheck the exact quantity and destination before draining.
            while (n < feed) {
                feed = n;
                demand = expansionDemand(n * massPerMb * eta * drop);
                change = Throttle.transfer(gas, cooled(feedTank.kelvin() - wet, cp, eta * drop, demand, n * massPerMb), FluidState.pascal(step.prototype()));
                kelvin = Throttle.kelvin(change);
                quality = Throttle.quality(change.prototype());
                batches = change.fitting(change.batches(feed), product, kelvin, quality);
                n = batches * change.consumed();
                if (n <= 0) { idle("output"); return; }
            }
        }
        double massFlow = n * massPerMb;
        if (compress) work = massFlow * specific;
        else {
            this.available = massFlow * eta * drop;
            work = Math.min(this.available, demand);
        }
        setLoad(compress ? (float) (work / WATTS_PER_SU / rpm) : 0);
        if (!compress && this.available > 0) {
            float signed = getTheoreticalSpeed() == 0 ? (float) rpm : getTheoreticalSpeed();
            generate(signed, (float) (this.available / WATTS_PER_SU / rpm));
        } else if (!compress) generate(0, 0);
        if (compress && isOverStressed()) { work = 0; status = "power"; ProductionMonitor.limitedBy(this, status); return; }
        ratio = pressureRatio;
        efficiency = eta;
        pressureCredit -= n;
        feedTank.drain(n, IFluidHandler.FluidAction.EXECUTE);
        ProductionMonitor.produced(this, product.fillAt(change.output(batches), kelvin, quality, IFluidHandler.FluidAction.EXECUTE), 0, 0);
        ProductionMonitor.limitedBy(this, n < requested ? "output" : requested < capacity ? "feed" : capacity < maximum ? "speed" : "rated");
        flow = n;
        status = compress ? "running" : "expanding";
    }

    @Override public void onChunkUnloaded() {
        // An unloaded rotor cannot process gas. Withdraw its contribution from
        // any still-loaded part of the shaft network before Create marks it unloaded.
        if (level != null && !level.isClientSide) generate(0, 0);
        super.onChunkUnloaded();
    }

    /** Gas still inside escapes when the machine is broken. */
    public void release() {
        generate(0, 0);
        if (level instanceof ServerLevel server && (!inlet.isEmpty() || !outlet.isEmpty()))
            server.sendParticles(ParticleTypes.CLOUD, worldPosition.getX() + .5, worldPosition.getY() + .5, worldPosition.getZ() + .5, 24, .8, .8, .8, .02);
        net.createkombinat.safety.ToxicGas.release(level, worldPosition, inlet.getFluid().copy());
        net.createkombinat.safety.ToxicGas.release(level, worldPosition, outlet.getFluid().copy());
        inlet.setFluid(FluidStack.EMPTY);
        outlet.setFluid(FluidStack.EMPTY);
    }

    @Override public boolean addToGoggleTooltip(List<Component> text, boolean sneaking) { return true; }

    @Override public GoggleSpec.Readout readout() {
        var feedTank = expand ? outlet : inlet;
        var product = expand ? inlet : outlet;
        boolean running = status.equals("running") || status.equals("expanding");
        var shown = product.isEmpty() ? feedTank.getFluid() : product.getFluid();
        var tanks = List.of(GoggleSpec.slot("inlet", feedTank.getFluid(), feedTank.getCapacity()), GoggleSpec.slot("outlet", product.getFluid(), product.getCapacity()));
        var equipment = GoggleSpec.joined(GoggleSpec.text("drive", Math.round(rpm())), expand ? GoggleSpec.text("efficiency", Math.round(efficiency * 100)) : GoggleSpec.text("ratio", String.format(Locale.ROOT, "%.2f", ratio)));
        return GoggleSpec.readout(running, status, GoggleSpec.why(status, "turbomachine.create_kombinat."), running ? Component.translatable("turbomachine.create_kombinat." + status) : null, -1, tanks,
            GoggleSpec.kelvinOf(shown), GoggleSpec.pascalOf(shown), equipment, this).shown(GoggleSpec.text("rate.power", String.format(Locale.ROOT, "%.2f", work / 1000), String.format(Locale.ROOT, "%.2f", available / 1000)), null);
    }

    @Override protected void write(CompoundTag tag, HolderLookup.Provider lookup, boolean clientPacket) {
        super.write(tag, lookup, clientPacket);
        tag.put("Inlet", inlet.writeToNBT(lookup, new CompoundTag()));
        tag.put("Outlet", outlet.writeToNBT(lookup, new CompoundTag()));
        tag.putBoolean("Expand", expand);
        tag.putFloat("GeneratedSpeed", generatedSpeed);
        tag.putBoolean("LegacyInventory", legacyInventory);
        if (!clientPacket) return;
        tag.putFloat("GeneratedCapacity", generatedCapacity);
        tag.putString("Status", status);
        tag.putInt("Flow", flow);
        tag.putDouble("Work", work);
        tag.putDouble("Ratio", ratio);
        tag.putDouble("Efficiency", efficiency);
        tag.putDouble("Available", available);
    }

    @Override protected void read(CompoundTag tag, HolderLookup.Provider lookup, boolean clientPacket) {
        super.read(tag, lookup, clientPacket);
        inlet.readFromNBT(lookup, tag.getCompound("Inlet"));
        outlet.readFromNBT(lookup, tag.getCompound("Outlet"));
        expand = tag.getBoolean("Expand");
        generatedSpeed = tag.getFloat("GeneratedSpeed");
        if (!clientPacket) {
            generatedCapacity = 0;
            load = 0;
            work = available = 0;
            flow = pressureCredit = 0;
        }
        // Split-era saves had no mode flag. Preserve both physical inventories and
        // let pipes evacuate them before accepting a new direction.
        legacyInventory = needsLegacyDrain(tag, !empty());
        if (!clientPacket) return;
        generatedCapacity = tag.getFloat("GeneratedCapacity");
        status = tag.getString("Status");
        flow = tag.getInt("Flow");
        work = tag.getDouble("Work");
        ratio = tag.getDouble("Ratio");
        efficiency = tag.getDouble("Efficiency");
        available = tag.getDouble("Available");
    }

    static boolean needsLegacyDrain(CompoundTag tag, boolean hasInventory) {
        return tag.getBoolean("LegacyInventory") || (!tag.contains("Expand") && hasInventory);
    }
}

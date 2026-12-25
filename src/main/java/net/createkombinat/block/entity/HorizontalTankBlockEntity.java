package net.createkombinat.block.entity;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.boiler.BoilerHeater;
import com.simibubi.create.content.fluids.tank.FluidTankBlock;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import java.util.List;
import net.createmod.catnip.animation.LerpedFloat;
import net.createkombinat.registry.CETransport;
import net.createkombinat.block.HorizontalFluidTankBlock;
import net.createkombinat.block.TankCells;
import net.createkombinat.registry.CEProcessFluids;
import net.createkombinat.thermal.FluidThermal;
import net.createkombinat.thermal.Steam;
import net.createkombinat.thermal.ThermalFluidTank;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

/**
 * Create's tank logic for a tank lying along X or Z: the length runs along the block's axis, the section is width x width, and the boiler
 * counts burners under the whole lowest layer. Create's own tank code assumes a vertical column, so every place that walks the cells is replaced.
 * Without a steam engine, the last cell of each bottom row boils its share of water using the burners under that row.
 */
public class HorizontalTankBlockEntity extends FluidTankBlockEntity {
    public record BoilerReading(String status, int steamAmount, int steamCapacity, double heatWatts, FluidStack steamSample) { }

    /** The volume of one end cell's steam space in mB; it holds {@link #steamCapacity()} mB of the 60 bar steam it boils. */
    public static final int STEAM_CAPACITY = 16_000;
    private static final double HIGH_PRESSURE_PA = 60e5;
    private static final double MAX_STORED_HEAT = 400_000;
    private static final IFluidHandler UNAVAILABLE = new FluidTank(0);
    private final ThermalFluidTank steam = new ThermalFluidTank(STEAM_CAPACITY, stack -> setChanged()) { @Override protected double ratingPascal() { return level == null ? HIGH_PRESSURE_PA : boilerPascal(); } };
    private final LerpedFloat tubeGauge = LerpedFloat.linear().startWithValue(0);
    private final IFluidHandler steamOutlet = new IFluidHandler() {
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int tank) { return tank == 0 ? steam.getFluid().copy() : FluidStack.EMPTY; }
        @Override public int getTankCapacity(int tank) { return tank == 0 ? steamCapacity() : 0; }
        @Override public boolean isFluidValid(int tank, FluidStack stack) { return false; }
        @Override public int fill(FluidStack stack, FluidAction action) { return 0; }
        @Override public FluidStack drain(int amount, FluidAction action) { return isRemoved() ? FluidStack.EMPTY : steam.drain(amount, action); }
        @Override public FluidStack drain(FluidStack request, FluidAction action) { return FluidThermal.compatible(steam.getFluid(), request) ? drain(request.getAmount(), action) : FluidStack.EMPTY; }
    };
    private final IFluidHandler engineFeed;
    private boolean tubeMode;
    private int tubeGaugePercent;
    private HorizontalBoilerData tubeTooltip;
    private double heatJoules, heatWatts;
    private int paidSteam, steamMade;
    /** The pressure a smart boiler controller holds the boiler at, kept by the controller ticking; it lapses back to the rated 6 MPa without one.
     * ponytail: the steam space stays sized for 6 MPa steam at any setting; size it by the held pressure if low settings need less room. */
    private double heldPascal;
    private long heldUntil = -1;
    private String status = "heat";

    public static HorizontalTankBlockEntity stainless(BlockPos pos, BlockState state) { return new HorizontalTankBlockEntity(CETransport.STAINLESS_BOILER_ENTITY.get(), pos, state); }

    protected HorizontalTankBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        boiler = new HorizontalBoilerData();
        engineFeed = boiler.createHandler();
    }

    @Override protected com.simibubi.create.foundation.fluid.SmartFluidTank createInventory() {
        return new net.createkombinat.thermal.GradeFluidTank(getCapacityMultiplier(),this::onFluidStackChanged,this);
    }

    /** The state a part takes once the tank around it has formed again, beyond the marks for the tank's two ends. */
    protected BlockState shaped(BlockState state) { return state; }
    @Override public Direction.Axis getMainConnectionAxis() {
        BlockState state = getBlockState();
        return HorizontalFluidTankBlock.axisOf(state);
    }

    @Override public int getMaxLength(Direction.Axis axis, int width) { return axis == getMainConnectionAxis() ? getMaxHeight() : getMaxWidth(); }

    @Override public void notifyMultiUpdated() {
        BlockState state = getBlockState();
        if (state.getBlock() instanceof HorizontalFluidTankBlock) {
            Direction.Axis axis = getMainConnectionAxis();
            int mine = axis.choose(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ());
            int start = axis.choose(getController().getX(), getController().getY(), getController().getZ());
            level.setBlock(worldPosition, shaped(state.setValue(FluidTankBlock.BOTTOM, start == mine).setValue(FluidTankBlock.TOP, start + height - 1 == mine)), Block.UPDATE_CLIENTS | Block.UPDATE_INVISIBLE);
        }
        if (isController()) setWindows(false);
        onFluidStackChanged(tankInventory.getFluid());
        updateBoilerState();
        setChanged();
    }

    /** Horizontal tanks have no windows, so the shape stays plain and the boiler needs no window update. */
    @Override public void setWindows(boolean on) { window = false; }

    @Override public void toggleWindows() { }

    @Override public void updateBoilerState() {
        if (!isController()) return;
        boolean wasActive = boiler.isActive();
        boolean changed = boiler.evaluate(this);
        if (wasActive != boiler.isActive() || changed) notifyUpdate();
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CETransport.STAINLESS_BOILER_ENTITY.get(), (be, side) -> be.tankPort(side));
    }

    public ThermalFluidTank steam() { return steam; }
    public double heatWatts() { return heatWatts; }
    public String status() { return status; }
    public int steamMade() { return steamMade; }

    protected final HorizontalTankBlockEntity owner() {
        if (isRemoved() || level == null || !level.hasChunkAt(getController())) return null;
        return getControllerBE() instanceof HorizontalTankBlockEntity root && root.isController() && !root.isRemoved() ? root : null;
    }

    protected boolean allowsTankFill() { return true; }

    private BlockPos rowEnd(int across) {
        return getMainConnectionAxis() == Direction.Axis.X ? TankCells.at(this, height - 1, 0, across) : TankCells.at(this, height - 1, across, 0);
    }

    private HorizontalTankBlockEntity endCell(BlockPos end) {
        return level.hasChunkAt(end) && level.getBlockEntity(end) instanceof HorizontalTankBlockEntity part
            && worldPosition.equals(part.getController()) ? part : null;
    }

    private float heatBelow(BlockPos part) {
        BlockPos under = part.below();
        return level.hasChunkAt(under) ? BoilerHeater.findHeat(level, under, level.getBlockState(under)) : 0;
    }

    private boolean tubeBoiler() {
        if (level.isClientSide) return tubeMode;
        if (!getBlockState().is(CETransport.STAINLESS_BOILER.get())) return false;
        var feed = getTankInventory().getFluid();
        boolean canBoil = boiler.attachedEngines == 0 && (feed.isEmpty() || boils(feed));
        for (int across = 0; across < width; across++) {
            var end = rowEnd(across);
            var part = endCell(end);
            if (part != null && (!part.steam.isEmpty() || canBoil && hasTubeHeater(end.below()))) return true;
        }
        return false;
    }

    private boolean hasTubeHeater(BlockPos under) {
        if (!level.hasChunkAt(under)) return false;
        var state = level.getBlockState(under);
        return AllBlocks.BLAZE_BURNER.has(state) || BoilerHeater.findHeat(level, under, state) > 0;
    }

    private boolean outletFace(HorizontalTankBlockEntity root, Direction side) {
        if (side == Direction.UP) return worldPosition.getY() == root.worldPosition.getY() + root.width - 1;
        if (side == null || side.getAxis() != root.getMainConnectionAxis()) return false;
        int along = root.getMainConnectionAxis().choose(getBlockPos().getX() - root.worldPosition.getX(), 0, getBlockPos().getZ() - root.worldPosition.getZ());
        return along == (side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? root.height - 1 : 0);
    }

    public boolean isSteamOutlet(Direction side) {
        var root = owner();
        return root != null && outletFace(root, side) && (root.tubeBoiler() || !steam.isEmpty());
    }

    private IFluidHandler outlet(HorizontalTankBlockEntity root) {
        if (!steam.isEmpty()) return steamOutlet;
        int across = root.getMainConnectionAxis() == Direction.Axis.X ? worldPosition.getZ() - root.worldPosition.getZ()
            : worldPosition.getX() - root.worldPosition.getX();
        var end = root.endCell(root.rowEnd(across));
        return end == null ? UNAVAILABLE : end.steamOutlet;
    }

    /** Keep cached Create pipe connections attached to the current controller and mode. */
    protected final IFluidHandler tankPort(Direction side) {
        return new IFluidHandler() {
            private IFluidHandler held(boolean extracting, boolean inserting) {
                var root = owner();
                if (root == null || inserting && !root.allowsTankFill()) return UNAVAILABLE;
                boolean tubes = root.tubeBoiler();
                if (outletFace(root, side) && (tubes || !steam.isEmpty())) return outlet(root);
                if (root.boiler.attachedEngines > 0) return root.engineFeed;
                if (tubes && extracting && side != Direction.DOWN) return UNAVAILABLE;
                return root.getTankInventory();
            }
            @Override public int getTanks() { return 1; }
            @Override public FluidStack getFluidInTank(int tank) { var port = held(true, false); return tank == 0 && port instanceof net.createkombinat.thermal.GradeFluidTank storage ? storage.layer(side) : port.getFluidInTank(tank); }
            @Override public int getTankCapacity(int tank) { return held(false, false).getTankCapacity(tank); }
            @Override public boolean isFluidValid(int tank, FluidStack stack) { var port = held(false, true); return port != UNAVAILABLE && port.isFluidValid(tank, stack); }
            @Override public int fill(FluidStack stack, FluidAction action) { return held(false, true).fill(stack, action); }
            @Override public FluidStack drain(int amount, FluidAction action) {
                var port = held(true, false);
                return port instanceof net.createkombinat.thermal.GradeFluidTank storage ? storage.drainLayer(side, FluidStack.EMPTY, amount, action) : port.drain(amount, action);
            }
            @Override public FluidStack drain(FluidStack request, FluidAction action) {
                var port = held(true, false);
                return port instanceof net.createkombinat.thermal.GradeFluidTank storage ? storage.drainLayer(side, request, request.getAmount(), action) : port.drain(request, action);
            }
        };
    }

    private static boolean boils(FluidStack fluid) { return net.createkombinat.thermal.FluidState.liquidWater(fluid); }

    @Override public void tick() {
        super.tick();
        if (level == null) return;
        if (level.isClientSide) {
            if (isController()) tubeGauge.tickChaser();
            return;
        }
        String previous = status;
        int amount = steam.getFluidAmount();
        generateSteam();
        if (isController()) {
            reportProduction();
            updateTubeGauge();
        }
        if (!previous.equals(status) || amount != steam.getFluidAmount()) notifyUpdate();
    }

    private void updateTubeGauge() {
        boolean active = tubeBoiler();
        if (active == tubeMode && (!active || level.getGameTime() % 5 != 0)) return;
        int steamAmount = 0;
        if (active) for (int across = 0; across < width; across++) {
            var end = endCell(rowEnd(across));
            if (end != null) steamAmount += end.steam.getFluidAmount();
        }
        int percent = Math.round(100f * steamAmount / (width * steamCapacity()));
        if (tubeMode != active || percent != tubeGaugePercent) {
            tubeMode = active;
            tubeGaugePercent = percent;
            notifyUpdate();
        }
    }

    public boolean hasBoilerGauge() { return tubeMode || boiler.isActive(); }

    public float boilerGauge(float partialTicks) {
        return boiler.isActive() ? boiler.gauge.getValue(partialTicks) : tubeGauge.getValue(partialTicks);
    }

    private void planProduction() {
        ProductionMonitor.plan(this, getWidth() * getHeight() * ratedSteamPerHeatLevel() * 2, 0, 0);
    }

    private static int steamStorageRatio() { return Steam.storageRatio(HIGH_PRESSURE_PA); }

    public static int steamCapacity() { return STEAM_CAPACITY * steamStorageRatio(); }

    /** mB per second of steam one heat level boils. */
    private double ratedSteamPerHeatLevel() { return net.createkombinat.thermal.TankHeating.LIT_WATTS / Steam.joulesPerMb(steamSample()); }

    /**
     * Heat that turns the feed, at its own temperature, into one mB of saturated steam at boiler pressure: the sensible heat up to the
     * boiling point plus the latent heat, on the same HeatContent basis a condenser gives back, so a boiler-condenser loop neither makes nor loses energy.
     */
    public static double boilJoulesPerMb(FluidStack water, FluidStack steam) {
        var liquid = net.createkombinat.thermal.FluidState.with(new FluidStack(water.getFluid(), 1), net.createkombinat.thermal.FluidState.kelvin(water), HIGH_PRESSURE_PA);
        double boiling = net.createkombinat.thermal.FluidState.boilingKelvin(liquid, HIGH_PRESSURE_PA), feed = net.createkombinat.thermal.FluidState.kelvin(water);
        double sensible = Double.isFinite(boiling) && feed < boiling - .01 ? net.createkombinat.thermal.HeatContent.heatBetween(liquid, feed, boiling - .01) : 0;
        return (sensible + net.createkombinat.thermal.HeatContent.latent(liquid)) / Steam.ratio();
    }

    private FluidStack steamSample() { return Steam.saturated(boilerPascal(), 1); }

    public static final double RATED_PA = HIGH_PRESSURE_PA;

    private BlockPos reliefPos;
    private long lastSetting = -1;

    /** Use the lowest set point when several valves share a vessel. */
    public void holdPressure(BoilerSafetyValveBlockEntity valve) {
        long now = level.getGameTime();
        if (lastSetting == now && valve.targetPascal() >= heldPascal) return;
        lastSetting = now;
        heldPascal = valve.targetPascal();
        reliefPos = valve.getBlockPos();
        heldUntil = now + 2;
    }

    private boolean ventSurplus() {
        return reliefPos != null && level.getGameTime() <= heldUntil && level.hasChunkAt(reliefPos)
            && level.getBlockEntity(reliefPos) instanceof BoilerSafetyValveBlockEntity valve
            && valve.boiler() == this && valve.vent();
    }

    /** The pressure this boiler boils at: its controller's setting, or the rated 6 MPa. */
    public double boilerPascal() {
        var root = owner();
        return root != null && level != null && level.getGameTime() <= root.heldUntil ? root.heldPascal : HIGH_PRESSURE_PA;
    }

    /** Steam from every row's end cell, for aggregate readings (call on the controller cell). */
    public FluidStack drainSteam(int amount, IFluidHandler.FluidAction action) {
        FluidStack taken = FluidStack.EMPTY;
        for (int across = 0; across < width && amount > 0; across++) {
            var end = endCell(rowEnd(across));
            if (end == null || end.steam.isEmpty() || !taken.isEmpty() && !FluidThermal.compatible(taken, end.steam.getFluid())) continue;
            var part = end.steamOutlet.drain(amount, action);
            if (part.isEmpty()) continue;
            amount -= part.getAmount();
            taken = taken.isEmpty() ? part : taken.copyWithAmount(taken.getAmount() + part.getAmount());
        }
        return taken;
    }

    private void reportProduction() {
        var meter = ProductionMonitor.of(this);
        if (meter == null) return;
        var feed = getTankInventory().getFluid();
        var rates = meter.read(ProductionMonitor.Output.FLUID);
        if (!boils(feed) && rates == null) return;
        planProduction();
        double maximum = meter.read(ProductionMonitor.Output.FLUID).maximum() / getWidth();
        String limit = !boils(feed) ? "water" : boiler.attachedEngines > 0 ? "engines" : "rated";
        double joulesPerMb = Steam.joulesPerMb(steamSample());
        if (limit.equals("rated")) for (int across = 0; across < getWidth(); across++) {
            var cell = endCell(rowEnd(across));
            if (cell == null || cell.status.equals("structure")) { limit = "structure"; break; }
            if (cell.status.equals("output")) limit = "output";
            else if (limit.equals("rated") && cell.heatWatts / joulesPerMb + .001 < maximum) limit = "heat";
        }
        ProductionMonitor.limitedBy(this, limit);
    }

    public void generateSteam() {
        heatWatts = 0;
        steamMade = 0;
        var root = owner();
        if (root == null) { status = "structure"; return; }
        int along = getMainConnectionAxis().choose(worldPosition.getX() - root.getBlockPos().getX(), 0, worldPosition.getZ() - root.getBlockPos().getZ());
        if (worldPosition.getY() != root.getBlockPos().getY() || along != root.getHeight() - 1) { status = "heat"; return; }
        // A lower setting can put the existing reserve above the new pressure limit.
        if (!steam.isEmpty()) {
            int excess = steam.getFluidAmount() - steam.gasCapacity();
            if (excess > 0 && root.ventSurplus()) steam.drain(excess, IFluidHandler.FluidAction.EXECUTE);
        }
        var feed = root.getTankInventory();
        var water = feed.getFluid();
        if (!boils(water)) { status = "water"; return; }
        if (root.boiler.attachedEngines > 0) { status = "engines"; return; }
        if (!(heatBelow(worldPosition) > 0)) { status = "heat"; return; }
        var sample = steamSample();
        double joulesPerBurnerTick = net.createkombinat.thermal.TankHeating.LIT_WATTS / 20;
        double joulesPerMb = boilJoulesPerMb(water, sample);
        FluidThermal.processComponents(water, sample);
        double provided = 0;
        for (int section = 0; section <= along; section++) {
            var burner = getMainConnectionAxis() == Direction.Axis.X ? worldPosition.offset(section - along, -1, 0) : worldPosition.offset(0, -1, section - along);
            if (!level.hasChunkAt(burner)) { status = "structure"; return; }
            float available = BoilerHeater.findHeat(level, burner, level.getBlockState(burner));
            if (available <= 0) continue;
            provided += joulesPerBurnerTick * Math.min(available, 2);
        }
        // The heat is kept, up to the cap, while the buffer is full, so the boiler slows to what is drawn and boils the rest as soon as there is room.
        heatJoules = Math.min(MAX_STORED_HEAT, heatJoules + provided);
        heatWatts = provided * 20;

        int ratio = Steam.ratio();
        double boiling = net.createkombinat.thermal.FluidState.boilingKelvin(sample, net.createkombinat.thermal.FluidState.pascal(sample));
        double kelvin = Double.isFinite(boiling) ? boiling : net.createkombinat.thermal.FluidState.kelvin(sample);
        // Steam is made in mB every tick; the feed gives up a whole mB of water once the steam already made has used up the last one.
        int boilable = (int) Math.min(heatJoules / joulesPerMb, (long) feed.getFluidAmount() * ratio + paidSteam);
        int amount = Math.min(boilable, steam.fillAt(sample.copyWithAmount(boilable), kelvin, IFluidHandler.FluidAction.SIMULATE));
        // Account for the water and heat used by discharged steam, without draining the stored reserve.
        boolean limited = amount < boilable && !steam.isEmpty() && steam.getFluidAmount() + amount >= steam.gasCapacity();
        int vented = limited && root.ventSurplus() ? boilable - amount : 0;
        if (amount <= 0 && vented == 0) {
            status = limited ? "output" : "working";
            setChanged();
            return;
        }
        root.planProduction();
        int stored = amount == 0 ? 0 : steam.fillAt(sample.copyWithAmount(amount), kelvin, IFluidHandler.FluidAction.EXECUTE);
        int made = stored + vented;
        int drained = Math.max(0, Math.ceilDiv(made - paidSteam, ratio));
        feed.drain(drained, IFluidHandler.FluidAction.EXECUTE);
        paidSteam += drained * ratio - made;
        steamMade = made;
        ProductionMonitor.produced(root, made, 0, 0);
        heatJoules -= made * joulesPerMb;
        status = "running";
        setChanged();
    }

    public BoilerReading boilerReading() {
        var root = owner();
        if (root == null || root.boiler.attachedEngines > 0 || !root.tubeBoiler()) return null;
        int held = 0;
        double watts = 0;
        FluidStack sample = FluidStack.EMPTY;
        String state = "heat";
        for (int across = 0; across < root.getWidth(); across++) {
            var cell = root.endCell(root.rowEnd(across));
            String rowState = cell == null ? "structure" : cell.status;
            if (statusPriority(rowState) > statusPriority(state)) state = rowState;
            if (cell == null) continue;
            held += cell.steam.getFluidAmount();
            watts += cell.heatWatts;
            if (sample.isEmpty() && !cell.steam.isEmpty()) sample = cell.steam.getFluid().copy();
        }
        return new BoilerReading(state, held, root.getWidth() * steamCapacity(), watts, sample);
    }

    private static int statusPriority(String state) {
        return switch (state) {
            case "running" -> 5;
            case "working" -> 4;
            case "structure" -> 3;
            case "output" -> 2;
            case "water" -> 1;
            default -> 0;
        };
    }

    @Override public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        var root = owner();
        if (root == null || !root.hasBoilerGauge() || root.boilerReading() != null) return super.addToGoggleTooltip(tooltip, sneaking);
        var view = root.boiler;
        Component flow;
        if (view.isActive()) {
            flow = Component.translatable("tubular_boiler.water_flow", formatFlow(view.waterSupply * 20));
        } else {
            if (root.tubeTooltip == null) root.tubeTooltip = new HorizontalBoilerData() {
                @Override public boolean isActive() { return true; }
                @Override public int getMaxHeatLevelForBoilerSize(int size) {
                    return Math.min(18, root.getWidth() * root.getHeight() * 2);
                }
            };
            view = root.tubeTooltip;
            view.updateTemperature(root);
            var meter = ProductionMonitor.of(root);
            var rate = meter == null ? null : meter.read(ProductionMonitor.Output.FLUID);
            double currentRate = rate == null ? 0 : rate.current();
            view.waterSupply = currentRate <= 0 ? 0 : (float) Math.max(10, 10 * currentRate / ratedSteamPerHeatLevel());
            var current = rate == null || rate.current() < 0 ? Component.translatable("production.create_kombinat.measuring") : Component.literal(formatFlow(rate.current()));
            flow = Component.translatable("tubular_boiler.steam_flow", current, formatFlow(rate == null ? root.width * root.height * ratedSteamPerHeatLevel() * 2 : rate.maximum()));
        }
        view.addToGoggleTooltip(tooltip, false, root.getTotalTankSize());
        if (!tooltip.isEmpty()) tooltip.set(tooltip.size() - 1, tooltip.getLast().copy().append("  ·  ").append(flow));
        return true;
    }

    private static String formatFlow(double amount) { return String.format(java.util.Locale.ROOT, "%,.2f", amount); }

    @Override public void write(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.write(tag, lookup, packet);
        tag.put("TubeSteam", steam.writeToNBT(lookup, new CompoundTag()));
        tag.putDouble("TubeHeat", heatJoules);
        tag.putDouble("TubeWatts", heatWatts);
        tag.putInt("TubePaid", paidSteam);
        tag.putString("TubeStatus", status);
        if (packet && isController()) {
            tag.putBoolean("TubeMode", tubeMode);
            tag.putInt("TubeGauge", tubeGaugePercent);
        }
    }

    @Override protected void read(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.read(tag, lookup, packet);
        steam.readFromNBT(lookup, tag.getCompound("TubeSteam"));
        heatJoules = Double.isFinite(tag.getDouble("TubeHeat")) ? Math.clamp(tag.getDouble("TubeHeat"), 0, MAX_STORED_HEAT) : 0;
        heatWatts = Math.max(0, tag.getDouble("TubeWatts"));
        paidSteam = Math.max(0, tag.getInt("TubePaid"));
        status = tag.contains("TubeStatus") ? tag.getString("TubeStatus") : "heat";
        if (packet || isVirtual()) {
            tubeMode = tag.getBoolean("TubeMode");
            tubeGauge.chase(tag.getInt("TubeGauge") / 100f, .25f, LerpedFloat.Chaser.EXP);
        }
    }

    /** Lava and other light sources light the cells the fluid reaches, counted from the lowest row of the section. */
    @Override protected void onFluidStackChanged(FluidStack fluid) {
        if (!hasLevel()) return;
        var type = fluid.getFluid().getFluidType();
        int light = (int) (type.getLightLevel(fluid) / 1.2f);
        boolean lighter = type.isLighterThanAir();
        int rows = (int) (getFillState() * width + 1);
        TankCells.forEach(this, cell -> {
            if (!(level.getBlockEntity(cell) instanceof HorizontalTankBlockEntity part)) return;
            level.updateNeighbourForOutputSignal(cell, getBlockState().getBlock());
            int row = cell.getY() - worldPosition.getY();
            boolean lit = lighter ? width - row <= rows : row < rows;
            part.setLuminosity(lit ? light : light > 0 ? 1 : 0);
        });
        if (!level.isClientSide) {
            setChanged();
            sendData();
        }
        if (isVirtual() && getFluidLevel() == null) setFluidLevel(LerpedFloat.linear().startWithValue(getFillState()));
        if (getFluidLevel() != null) getFluidLevel().chase(getFillState(), .5, LerpedFloat.Chaser.EXP);
    }

    @Override protected AABB createRenderBoundingBox() {
        if (!isController()) return super.createRenderBoundingBox();
        BlockPos far = TankCells.at(this, height - 1, width - 1, width - 1);
        return new AABB(worldPosition).minmax(new AABB(far));
    }
}

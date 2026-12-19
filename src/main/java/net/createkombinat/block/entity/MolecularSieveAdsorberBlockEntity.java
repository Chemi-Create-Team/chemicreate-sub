package net.createkombinat.block.entity;

import java.util.List;
import java.util.Locale;
import com.simibubi.create.api.boiler.BoilerHeater;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.createkombinat.block.MolecularSieveAdsorberBlock;
import net.createkombinat.client.GoggleSpec;
import net.createkombinat.registry.CEAirSeparation;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.thermal.AirImpurities;
import net.createkombinat.thermal.Compression;
import net.createkombinat.thermal.FluidState;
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

/** The controller of a molecular sieve adsorber (temperature swing adsorption): two beds, one adsorbs water and CO2 from the feed air while the other is regenerated hot, cooled and held in standby. */
public class MolecularSieveAdsorberBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation, GoggleSpec.Source {
    public enum Bed { ADSORBING, HEATING, COOLING, STANDBY }

    public static final int TANK_VOLUME = 8000, FEED_RATE = 64, REGEN_RATE = 16, COOLING_TICKS = 200;
    public static final double CAPACITY = 600, SWITCH_AT = .9, STRIP_PER_MB = .5, HOT_KELVIN = 423, CO2_WEIGHT = 25;
    /** Share of the stripped load that is water (ambient air: 11500 ppm water against 25 x 420 ppm weighted CO2). */
    private static final double WATER_SHARE = 11500 / (11500 + CO2_WEIGHT * 420);
    private final ThermalFluidTank feed = tank(), dry = tank(), regen = mixingTank(), vent = mixingTank();
    private final IFluidHandler feedPort = port(feed, true), dryPort = port(dry, false), regenPort = port(regen, true), ventPort = port(vent, false);
    private final Bed[] beds = {Bed.ADSORBING, Bed.STANDBY};
    private final double[] load = new double[2];
    private int active, coolingLeft, feedFlow, regenFlow;
    private String status = "no_feed";
    private boolean suppressDrop, regenMissing;

    public MolecularSieveAdsorberBlockEntity(BlockPos pos, BlockState state) { super(CEAirSeparation.CONTROLLER_ENTITY.get(), pos, state); }

    private ThermalFluidTank tank() { return new ThermalFluidTank(TANK_VOLUME, f -> setChanged()); }
    /** Cooldown air and the later nitrogen-rich waste share the regeneration side as one dry gas mixture. */
    private ThermalFluidTank mixingTank() { return new ThermalFluidTank(TANK_VOLUME, f -> setChanged()) { @Override protected boolean mixesGases() { return true; } }; }

    private IFluidHandler port(ThermalFluidTank tank, boolean intake) {
        return LiveMachinePorts.fluid(this, new IFluidHandler() {
            @Override public int getTanks() { return 1; }
            @Override public FluidStack getFluidInTank(int index) { return tank.getFluid(); }
            @Override public int getTankCapacity(int index) { return tank.getCapacity(); }
            @Override public boolean isFluidValid(int index, FluidStack stack) { return intake && FluidState.gas(stack); }
            @Override public int fill(FluidStack stack, FluidAction action) { return isFluidValid(0, stack) ? tank.fill(stack, action) : 0; }
            @Override public FluidStack drain(FluidStack stack, FluidAction action) { return intake ? FluidStack.EMPTY : tank.drain(stack, action); }
            @Override public FluidStack drain(int amount, FluidAction action) { return intake ? FluidStack.EMPTY : tank.drain(amount, action); }
        });
    }

    /** The controller cell only has the regeneration gas inlet, on its back face. */
    public IFluidHandler port(Direction side) { return side == getBlockState().getValue(MolecularSieveAdsorberBlock.FACING).getOpposite() ? regenPort : null; }
    public IFluidHandler feedPort() { return feedPort; }
    public IFluidHandler dryPort() { return dryPort; }
    public IFluidHandler ventPort() { return ventPort; }

    public ThermalFluidTank feedTank() { return feed; }
    public ThermalFluidTank dryTank() { return dry; }
    public ThermalFluidTank regenTank() { return regen; }
    public ThermalFluidTank ventTank() { return vent; }
    public String status() { return status; }
    public int activeBed() { return active; }
    public Bed bed(int index) { return beds[index]; }
    public double load(int index) { return load[index]; }
    public int feedFlow() { return feedFlow; }
    public int regenFlow() { return regenFlow; }
    public void suppressDrop() { suppressDrop = true; }
    public ItemStack droppedItem() { return suppressDrop ? ItemStack.EMPTY : new ItemStack(CEAirSeparation.ITEM.get()); }

    /** Forces a bed's state and load (tests and tools); the bed that is set to ADSORBING becomes the active one. */
    public void setBed(int index, Bed state, double bedLoad) {
        beds[index] = state;
        load[index] = Math.clamp(bedLoad, 0, CAPACITY);
        if (state == Bed.ADSORBING) active = index;
        if (state == Bed.COOLING) coolingLeft = COOLING_TICKS;
    }

    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) { }

    @Override public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        String before = status;
        step();
        if (!before.equals(status) || level.getGameTime() % 20 == 0 && (feedFlow > 0 || regenFlow > 0)) sendData();
    }

    private void step() {
        int other = 1 - active;
        if (beds[active] == Bed.ADSORBING && load[active] >= SWITCH_AT * CAPACITY && beds[other] == Bed.STANDBY) {
            beds[active] = Bed.HEATING;
            active = other;
            beds[active] = Bed.ADSORBING;
            other = 1 - active;
        }
        regenFlow = regenerate(other);
        feedFlow = feed();
        if (regenMissing && status.equals("running")) status = "no_regeneration_gas";
    }

    private boolean regenGasUsable() {
        var gas = regen.getFluid();
        if (net.createkombinat.mixture.MixtureHelper.isMixture(gas)) return net.createkombinat.mixture.MixtureHelper.components(gas).stream().allMatch(part ->
            part.is(CEFluids.NITROGEN_GAS.get()) || part.is(CEFluids.OXYGEN_GAS.get()) || part.is(net.createkombinat.registry.CEMixtures.OTHER_GASES.get()));
        return !gas.isEmpty() && AirImpurities.dry(gas) && (gas.is(CEFluids.NITROGEN_GAS.get()) || Compression.isAir(gas));
    }

    private float burnerHeat() {
        BlockPos under = worldPosition.below(2);
        return level.hasChunkAt(under) ? BoilerHeater.findHeat(level, under, level.getBlockState(under)) : 0;
    }

    /** Runs the regeneration gas through the resting bed; returns the flow. */
    private int regenerate(int bed) {
        regenMissing = false;
        Bed state = beds[bed];
        if (state != Bed.HEATING && state != Bed.COOLING) return 0;
        double kelvin = regen.kelvin();
        boolean usable = regenGasUsable();
        if (state == Bed.HEATING) {
            if (usable && kelvin < HOT_KELVIN && burnerHeat() > 0) kelvin = HOT_KELVIN;
            usable &= kelvin >= HOT_KELVIN;
        }
        int n = usable ? Math.min(REGEN_RATE, regen.getFluidAmount()) : 0;
        if (state == Bed.HEATING) n = Math.min(n, (int) Math.ceil(load[bed] / STRIP_PER_MB));
        FluidStack used = n > 0 ? regen.drain(n, IFluidHandler.FluidAction.EXECUTE) : FluidStack.EMPTY;
        if (used.isEmpty()) { regenMissing = true; return 0; }
        n = used.getAmount();
        if (state == Bed.HEATING) {
            double removed = Math.min(load[bed], n * STRIP_PER_MB);
            load[bed] -= removed;
            if (Compression.isAir(used)) {
                int water = (int) Math.min(1e6, removed * WATER_SHARE * 1e6 / n), co2 = (int) Math.min(1e6, removed * (1 - WATER_SHARE) / CO2_WEIGHT * 1e6 / n);
                used = AirImpurities.with(used, new AirImpurities.Content(water, co2));
            }
            if (load[bed] < 1e-9) { load[bed] = 0; beds[bed] = Bed.COOLING; coolingLeft = COOLING_TICKS; }
        } else if (--coolingLeft <= 0) beds[bed] = Bed.STANDBY;
        vent.fillAt(used, kelvin, IFluidHandler.FluidAction.EXECUTE);  // what does not fit leaves through the silencer
        return n;
    }

    /** Moves the feed gas to the dry-gas tank, taking the impurities out of air while the active bed can still hold them; returns the flow. */
    private int feed() {
        var offered = feed.drain(Math.min(FEED_RATE, feed.getFluidAmount()), IFluidHandler.FluidAction.SIMULATE);
        if (offered.isEmpty()) { status = "no_feed"; return 0; }
        boolean air = Compression.isAir(offered);
        boolean adsorbs = air && beds[active] == Bed.ADSORBING && load[active] < CAPACITY;
        double kelvin = feed.kelvin();
        int fit = dry.fillAt(adsorbs ? AirImpurities.with(offered, AirImpurities.NONE) : offered, kelvin, IFluidHandler.FluidAction.SIMULATE);
        if (fit <= 0) { status = "output_full"; return 0; }
        var taken = feed.drain(fit, IFluidHandler.FluidAction.EXECUTE);
        var content = AirImpurities.of(taken);
        if (adsorbs) {
            load[active] = Math.min(CAPACITY, load[active] + taken.getAmount() * (content.waterPpm() + CO2_WEIGHT * content.co2Ppm()) / 1e6);
            taken = AirImpurities.with(taken, AirImpurities.NONE);
        }
        dry.fillAt(taken, kelvin, IFluidHandler.FluidAction.EXECUTE);
        status = air && !adsorbs && !AirImpurities.dry(taken) ? "breakthrough" : "running";
        return fit;
    }

    /** Gas still inside escapes when the machine is broken. */
    public void release() {
        if (level instanceof ServerLevel server && !(feed.isEmpty() && dry.isEmpty() && regen.isEmpty() && vent.isEmpty()))
            server.sendParticles(ParticleTypes.CLOUD, worldPosition.getX() + .5, worldPosition.getY() + .5, worldPosition.getZ() + .5, 24, .8, .8, .8, .02);
        for (var tank : new ThermalFluidTank[] {feed, dry, regen, vent}) {
            net.createkombinat.safety.ToxicGas.release(level, worldPosition, tank.getFluid().copy());
            tank.setFluid(FluidStack.EMPTY);
        }
    }

    @Override public boolean addToGoggleTooltip(List<Component> text, boolean sneaking) { return true; }

    @Override public GoggleSpec.Readout readout() {
        String key = "molecular_sieve_adsorber.create_kombinat.";
        boolean running = status.equals("running");
        var tanks = List.of(GoggleSpec.slot("feed", feed.getFluid(), feed.getCapacity()), GoggleSpec.slot("dry", dry.getFluid(), dry.getCapacity()),
            GoggleSpec.slot("regen", regen.getFluid(), regen.getCapacity()), GoggleSpec.slot("vent", vent.getFluid(), vent.getCapacity()));
        var shown = feed.isEmpty() ? dry.getFluid() : feed.getFluid();
        var beds = Component.empty();
        for (int i = 0; i < 2; i++) beds.append(i == 0 ? Component.empty() : Component.literal(" · ")).append(Component.translatable(key + "bed", i == 0 ? "A" : "B",
            Component.translatable(key + "state." + this.beds[i].name().toLowerCase(Locale.ROOT)), String.format(Locale.ROOT, "%.0f", load[i] / CAPACITY * 100)));
        return GoggleSpec.readout(running, status, GoggleSpec.why(status, key), running ? Component.translatable(key + "adsorbing", active == 0 ? "A" : "B") : null, -1, tanks,
            GoggleSpec.kelvinOf(shown), GoggleSpec.pascalOf(shown), beds, null).shown(GoggleSpec.text("rate.sieve", feedFlow, regenFlow), null);
    }

    @Override protected void write(CompoundTag tag, HolderLookup.Provider lookup, boolean clientPacket) {
        super.write(tag, lookup, clientPacket);
        tag.put("Feed", feed.writeToNBT(lookup, new CompoundTag()));
        tag.put("Dry", dry.writeToNBT(lookup, new CompoundTag()));
        tag.put("Regen", regen.writeToNBT(lookup, new CompoundTag()));
        tag.put("Vent", vent.writeToNBT(lookup, new CompoundTag()));
        tag.putIntArray("Beds", new int[] {beds[0].ordinal(), beds[1].ordinal()});
        tag.putDouble("LoadA", load[0]);
        tag.putDouble("LoadB", load[1]);
        tag.putInt("Active", active);
        tag.putInt("CoolingLeft", coolingLeft);
        tag.putInt("FeedFlow", feedFlow);
        tag.putInt("RegenFlow", regenFlow);
        tag.putString("Status", status);
    }

    @Override protected void read(CompoundTag tag, HolderLookup.Provider lookup, boolean clientPacket) {
        super.read(tag, lookup, clientPacket);
        feed.readFromNBT(lookup, tag.getCompound("Feed"));
        dry.readFromNBT(lookup, tag.getCompound("Dry"));
        regen.readFromNBT(lookup, tag.getCompound("Regen"));
        vent.readFromNBT(lookup, tag.getCompound("Vent"));
        int[] saved = tag.getIntArray("Beds");
        if (saved.length == 2) for (int i = 0; i < 2; i++) beds[i] = Bed.values()[Math.clamp(saved[i], 0, 3)];
        load[0] = tag.getDouble("LoadA");
        load[1] = tag.getDouble("LoadB");
        active = tag.getInt("Active") & 1;
        coolingLeft = tag.getInt("CoolingLeft");
        feedFlow = tag.getInt("FeedFlow");
        regenFlow = tag.getInt("RegenFlow");
        status = tag.contains("Status") ? tag.getString("Status") : "no_feed";
    }
}

package net.createkombinat.block.entity;

import java.util.List;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.createkombinat.block.PlateFinHeatExchangerBlock;
import net.createkombinat.block.PlateFinHeatExchangerBlock.Section;
import net.createkombinat.chemistry.ChemicalSpeciesRegistry;
import net.createkombinat.client.GoggleSpec;
import net.createkombinat.registry.CEAirSeparation;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.thermal.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

/**
 * Brazed stainless steel plate-fin main heat exchanger: the top cell's entity owns six tanks (warm feed in/out, cold returns A and B in/out).
 * Per tick it is a counterflow multi-stream exchanger, energy conserving: capacity rate C = mB * kg/mB * cp for the feed (h) and each
 * flowing return (i); C_c = sum C_i, T_c = sum(C_i T_i)/C_c. The returns can be heated at most to T_h - APPROACH, the feed cooled at
 * most to T_c + APPROACH (or, below the boiling point of a subcritical feed, down to full condensation), so Q = min of both limits.
 * All returns leave at T_c + Q/C_c; the feed leaves as Throttle.flash(T_h - Q/C_h), i.e. two-phase once past its dew point. Moisture and CO2 of
 * air freeze out below 273.15 K / the CO2 frost point into a frost counter that throttles the flow and derimes when nothing cold flows.
 */
public class PlateFinHeatExchangerBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation, GoggleSpec.Source {
    public static final int TANK = 16000, RATED = 48, FROST_LIMIT = 200;
    public static final double APPROACH = 2;
    private enum Status { NO_STRUCTURE, NO_FEED, NO_RETURN, RUNNING, OUTPUT_FULL, FROZEN }
    private boolean dirty;
    private Status status = Status.NO_STRUCTURE;
    private int flowFeed, flowA, flowB;
    private double frost, duty, liquid, feedOutK, aOutK, bOutK;
    private final ThermalFluidTank feedIn = gasTank(), feedOut = gasTank(), aIn = gasTank(), aOut = gasTank(), bIn = gasTank(), bOut = gasTank();

    public PlateFinHeatExchangerBlockEntity(BlockPos pos, BlockState state) { super(CEAirSeparation.PLATE_FIN_ENTITY.get(), pos, state); }
    @Override public void addBehaviours(List<BlockEntityBehaviour> list) { }
    private BlockState state() { return level.getBlockState(worldPosition); }
    private void mark() { dirty = true; setChanged(); }
    private ThermalFluidTank gasTank() { return new ThermalFluidTank(TANK, s -> mark()) { @Override protected boolean mixesGases() { return true; } }; }
    public double frost() { return frost; }
    /** Liquid share of the last feed outlet (0..1), for tests and displays. */
    public double liquid() { return liquid; }

    private boolean same(BlockState other, BlockState state) { return other.is(state.getBlock()) && other.getValue(PlateFinHeatExchangerBlock.FACING) == state.getValue(PlateFinHeatExchangerBlock.FACING); }

    private PlateFinHeatExchangerBlockEntity controller() {
        var state = state(); var top = worldPosition;
        while (same(level.getBlockState(top.above()), state)) top = top.above();
        return level.getBlockState(top).getValue(PlateFinHeatExchangerBlock.SECTION) == Section.TOP && level.getBlockEntity(top) instanceof PlateFinHeatExchangerBlockEntity be ? be : null;
    }

    /** Height of the stack below and including this top cell. */
    private int height() {
        var state = state(); int n = 1;
        while (same(level.getBlockState(worldPosition.below(n)), state)) n++;
        return n;
    }

    public IFluidHandler port(Direction side) {
        if (level == null || side == null) return null;
        var state = state(); var facing = state.getValue(PlateFinHeatExchangerBlock.FACING);
        var section = state.getValue(PlateFinHeatExchangerBlock.SECTION);
        if (section == Section.MIDDLE || side.getAxis() == Direction.Axis.Y) return null;
        var top = controller();
        if (top == null) return null;
        boolean topCell = section == Section.TOP;
        if (side == facing) return topCell ? top.handler(top.feedIn, true) : top.handler(top.feedOut, false);
        if (side == facing.getClockWise()) return topCell ? top.handler(top.aOut, false) : top.handler(top.aIn, true);
        if (side == facing.getCounterClockWise()) return topCell ? top.handler(top.bOut, false) : top.handler(top.bIn, true);
        return null;
    }

    private IFluidHandler handler(ThermalFluidTank tank, boolean fill) {
        return new IFluidHandler() {
            public int getTanks() { return 1; }
            public FluidStack getFluidInTank(int i) { return tank.getFluidInTank(i); }
            public int getTankCapacity(int i) { return tank.getCapacity(); }
            public boolean isFluidValid(int i, FluidStack s) { return fill && FluidState.gas(s); }
            public int fill(FluidStack s, FluidAction a) { return fill && FluidState.gas(s) ? tank.fill(s, a) : 0; }
            public FluidStack drain(int n, FluidAction a) { return fill ? FluidStack.EMPTY : tank.drain(n, a); }
            public FluidStack drain(FluidStack s, FluidAction a) { return fill ? FluidStack.EMPTY : tank.drain(s, a); }
        };
    }

    @Override public void tick() {
        super.tick();
        if (level == null || level.isClientSide || state().getValue(PlateFinHeatExchangerBlock.SECTION) != Section.TOP) return;
        var before = status; int before_flow = flowFeed;
        run();
        if ((dirty || status != before || flowFeed != before_flow) && level.getGameTime() % 10 == 0) { dirty = false; sendData(); }
    }

    private static double criticalPascal(FluidStack gas) {
        if (gas.is(CEFluids.AIR_GAS.get())) return 3.77e6;
        var species = ChemicalSpeciesRegistry.species(gas.getFluid());
        return species == null || !(species.criticalPressurePa() > 0) ? 5e6 : species.criticalPressurePa();
    }

    private static int room(ThermalFluidTank tank, FluidStack gas, int n) { return Math.min(n, tank.fillAt(gas.copyWithAmount(n), tank.isEmpty() ? FluidState.kelvin(gas) : tank.kelvin(), SIMULATE)); }

    private void run() {
        flowFeed = flowA = flowB = 0; duty = 0;
        int h = height();
        if (h < 3) { status = Status.NO_STRUCTURE; return; }
        var feed = feedIn.getFluid();
        if (feed.isEmpty()) { derime(); status = Status.NO_FEED; return; }
        if (frost >= FROST_LIMIT) { derime(); if (frost >= FROST_LIMIT) { status = Status.FROZEN; return; } }
        int cap = (int) (RATED * h * (1 - frost / FROST_LIMIT));
        var fa = aIn.getFluid(); var fb = bIn.getFluid();
        int na = fa.isEmpty() ? 0 : room(aOut, fa, Math.min(cap, fa.getAmount())), nb = fb.isEmpty() ? 0 : room(bOut, fb, Math.min(cap, fb.getAmount()));
        int nh = room(feedOut, feed, Math.min(cap, feed.getAmount()));
        if (na + nb == 0 || nh == 0) {
            // With only one side flowing the passages still pass gas, just with no duty, once that side's header is half full:
            // a plant starting up is never blocked by its own exchanger, while a stream arriving in pump bursts waits for its partner.
            // The feed passes from a quarter full: a column that holds its first products back as reflux must still be fed.
            if (feedIn.getFluidAmount() < TANK / 4) nh = 0;
            if (aIn.getFluidAmount() < TANK / 2) na = 0;
            if (bIn.getFluidAmount() < TANK / 2) nb = 0;
            if (nh > 0) { var through = feed.copyWithAmount(nh); feedOut.fillAt(through, feedIn.kelvin(), EXECUTE); feedIn.drain(nh, EXECUTE); flowFeed = nh * 20; feedOutK = feedIn.kelvin(); liquid = 0; }
            if (na > 0) { aOut.fillAt(fa.copyWithAmount(na), aIn.kelvin(), EXECUTE); aIn.drain(na, EXECUTE); flowA = na * 20; }
            if (nb > 0) { bOut.fillAt(fb.copyWithAmount(nb), bIn.kelvin(), EXECUTE); bIn.drain(nb, EXECUTE); flowB = nb * 20; }
            status = fa.isEmpty() && fb.isEmpty() ? Status.NO_RETURN : Status.OUTPUT_FULL;
            derime(); return;
        }
        // The return headers hold the cold streams: per tick no more return gas passes than feed (mole for mole, gas mB),
        // so returns arriving in pump bursts are spread over the steady feed instead of rushing through unwarmed.
        if (na + nb > nh) { int a = (int) Math.round((double) na * nh / (na + nb)); nb = Math.min(nb, nh - a); na = a; }
        double th = feedIn.kelvin(), p = FluidState.pascal(feed);
        double ch = nh * FluidMaterials.gasDensity(feed.getFluid()) * FluidThermal.properties(feed).joulesPerKilogramKelvin();
        double ca = na > 0 ? na * FluidMaterials.gasDensity(fa.getFluid()) * FluidThermal.properties(fa).joulesPerKilogramKelvin() : 0;
        double cb = nb > 0 ? nb * FluidMaterials.gasDensity(fb.getFluid()) * FluidThermal.properties(fb).joulesPerKilogramKelvin() : 0;
        double cc = ca + cb, tc = (ca * (na > 0 ? aIn.kelvin() : 0) + cb * (nb > 0 ? bIn.kelvin() : 0)) / cc;
        double qCold = Math.max(0, cc * (th - APPROACH - tc)), qHot;
        double tb = PhaseChange.ofVapour(feed) != null && p < criticalPascal(feed) ? FluidState.boilingKelvin(feed, p) : Double.NaN;
        if (Double.isFinite(tb) && tb >= tc + APPROACH && tb < th) {
            // subcritical feed: sensible heat down to the dew point, then all the latent heat until fully condensed
            double latent = FluidState.latentMolar(feed) / FluidMaterials.molarMass(feed);
            qHot = ch * (th - tb) + nh * FluidMaterials.gasDensity(feed.getFluid()) * latent;
        } else qHot = Math.max(0, ch * (th - (tc + APPROACH)));
        double q = Math.min(qCold, qHot), tFeed = th - q / ch, tRet = tc + q / cc;
        var hot = feed.copyWithAmount(nh);
        if (Compression.isAir(feed)) {
            // water freezes out below 273.15 K (down to the ice saturation), CO2 below its frost point; the rest leaves with the air
            var in = AirImpurities.of(feed); double tOut = Double.isFinite(tb) && tFeed < tb ? tb : tFeed;
            int water = tOut < 273.15 ? Math.min(in.waterPpm(), AirImpurities.saturationWaterPpm(tOut, p)) : in.waterPpm();
            int co2 = in.co2Ppm() > 0 && tOut < ThermalEquipment.co2FrostKelvin(in.co2Ppm(), p) ? 0 : in.co2Ppm();
            frost += nh * ((in.waterPpm() - water) + (in.co2Ppm() - co2)) / 1e6;
            hot = AirImpurities.with(hot, new AirImpurities.Content(water, co2));
        }
        // a supercritical feed has no dew point: it just cools (dense fluid), flash would invent a boiling plateau
        var outHot = p < criticalPascal(feed) ? Throttle.flash(hot, tFeed, p, nh) : FluidState.with(hot, tFeed, p);
        var outA = na > 0 ? FluidState.with(fa.copyWithAmount(na), tRet, FluidState.pascal(fa)) : FluidStack.EMPTY;
        var outB = nb > 0 ? FluidState.with(fb.copyWithAmount(nb), tRet, FluidState.pascal(fb)) : FluidStack.EMPTY;
        if (feedOut.fill(outHot, SIMULATE) < nh || na > 0 && aOut.fillAt(outA, tRet, SIMULATE) < na || nb > 0 && bOut.fillAt(outB, tRet, SIMULATE) < nb) { status = Status.OUTPUT_FULL; return; }
        feedIn.drain(nh, EXECUTE); feedOut.fill(outHot, EXECUTE);
        if (na > 0) { aIn.drain(na, EXECUTE); aOut.fillAt(outA, tRet, EXECUTE); }
        if (nb > 0) { bIn.drain(nb, EXECUTE); bOut.fillAt(outB, tRet, EXECUTE); }
        if (tFeed >= 273.15 && tc >= 273.15) frost = Math.max(0, frost - 1);
        frost = Math.min(frost, FROST_LIMIT);
        status = Status.RUNNING; duty = q * 20; flowFeed = nh * 20; flowA = na * 20; flowB = nb * 20;
        feedOutK = TwoPhase.is(outHot) ? FluidState.kelvin(outHot) : tFeed; aOutK = tRet; bOutK = tRet;
        liquid = TwoPhase.is(outHot) ? 1 - TwoPhase.share(outHot) : 0;
    }

    /** Idle ticks (nothing cold flowing) melt the frost away. */
    private void derime() {
        var a = aIn.getFluid(); var b = bIn.getFluid();
        boolean cold = !feedIn.isEmpty() && feedIn.kelvin() < 273.15 || !a.isEmpty() && aIn.kelvin() < 273.15 || !b.isEmpty() && bIn.kelvin() < 273.15;
        if (!cold) frost = Math.max(0, frost - 1);
    }

    @Override protected void write(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.write(tag, lookup, packet);
        tag.put("FeedIn", feedIn.writeToNBT(lookup, new CompoundTag())); tag.put("FeedOut", feedOut.writeToNBT(lookup, new CompoundTag()));
        tag.put("AIn", aIn.writeToNBT(lookup, new CompoundTag())); tag.put("AOut", aOut.writeToNBT(lookup, new CompoundTag()));
        tag.put("BIn", bIn.writeToNBT(lookup, new CompoundTag())); tag.put("BOut", bOut.writeToNBT(lookup, new CompoundTag()));
        tag.putInt("Status", status.ordinal()); tag.putInt("FlowFeed", flowFeed); tag.putInt("FlowA", flowA); tag.putInt("FlowB", flowB);
        tag.putDouble("Frost", frost); tag.putDouble("Duty", duty); tag.putDouble("Liquid", liquid);
        tag.putDouble("FeedOutK", feedOutK); tag.putDouble("AOutK", aOutK); tag.putDouble("BOutK", bOutK);
    }
    @Override protected void read(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.read(tag, lookup, packet);
        feedIn.readFromNBT(lookup, tag.getCompound("FeedIn")); feedOut.readFromNBT(lookup, tag.getCompound("FeedOut"));
        aIn.readFromNBT(lookup, tag.getCompound("AIn")); aOut.readFromNBT(lookup, tag.getCompound("AOut"));
        bIn.readFromNBT(lookup, tag.getCompound("BIn")); bOut.readFromNBT(lookup, tag.getCompound("BOut"));
        status = Status.values()[Math.clamp(tag.getInt("Status"), 0, Status.values().length - 1)];
        flowFeed = tag.getInt("FlowFeed"); flowA = tag.getInt("FlowA"); flowB = tag.getInt("FlowB");
        frost = tag.getDouble("Frost"); duty = tag.getDouble("Duty"); liquid = tag.getDouble("Liquid");
        feedOutK = tag.getDouble("FeedOutK"); aOutK = tag.getDouble("AOutK"); bOutK = tag.getDouble("BOutK");
    }

    private static Component temp(ThermalFluidTank tank) { return tank.isEmpty() ? Component.literal("—") : FluidState.temperatureText(tank.kelvin()); }
    private static Component outTemp(double kelvin) { return kelvin > 0 ? FluidState.temperatureText(kelvin) : Component.literal("—"); }
    private static Component line(String key, Object... args) { return Component.translatable("plate_fin_heat_exchanger.create_kombinat." + key, args); }

    @Override public boolean addToGoggleTooltip(List<Component> text, boolean sneaking) { return true; }

    @Override public GoggleSpec.Readout readout() {
        var top = level == null ? null : controller();
        if (top == null) return GoggleSpec.unformed();
        boolean running = top.status == Status.RUNNING;
        var name = top.status.name().toLowerCase(java.util.Locale.ROOT);
        var tanks = List.of(GoggleSpec.slot("feed_in", top.feedIn.getFluid(), TANK), GoggleSpec.slot("feed_out", top.feedOut.getFluid(), TANK),
            GoggleSpec.slot("return_a_in", top.aIn.getFluid(), TANK), GoggleSpec.slot("return_a_out", top.aOut.getFluid(), TANK),
            GoggleSpec.slot("return_b_in", top.bIn.getFluid(), TANK), GoggleSpec.slot("return_b_out", top.bOut.getFluid(), TANK));
        var shown = top.feedOut.isEmpty() ? top.feedIn.getFluid() : top.feedOut.getFluid();
        return GoggleSpec.readout(running, top.status == Status.OUTPUT_FULL ? "output" : top.status == Status.FROZEN ? "frozen" : name, line(name), running ? GoggleSpec.text("job.exchanging", temp(top.feedIn), outTemp(top.feedOutK)) : null, -1, tanks,
            GoggleSpec.kelvinOf(shown), GoggleSpec.pascalOf(shown), GoggleSpec.text("frost", Math.round(top.frost / FROST_LIMIT * 100)), null)
            .shown(GoggleSpec.text("rate.exchanger", top.flowFeed, top.flowA, top.flowB, Math.round(top.duty / 1000)), null);
    }

    public static void registerCapabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, CEAirSeparation.PLATE_FIN_ENTITY.get(), (be, side) -> be.port(side));
    }
}

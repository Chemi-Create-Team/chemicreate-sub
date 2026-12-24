package net.createkombinat.block.entity;

import java.util.List;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.createkombinat.block.DirectContactCoolerBlock;
import net.createkombinat.block.DirectContactCoolerBlock.Section;
import net.createkombinat.chemistry.Moles;
import net.createkombinat.client.GoggleSpec;
import net.createkombinat.registry.CEProcessBlocks;
import net.createkombinat.thermal.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

/** Direct contact aftercooler: the top cell's entity owns the tanks; gas rises through cooling water and leaves saturated near the water's temperature. */
public class DirectContactCoolerBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation, GoggleSpec.Source {
    private static final int TANK = 8000, RATED = 40;
    private static final double APPROACH = 3, WATER_MARGIN = 5, WATER_J_PER_G = 4.18, WATER_G_PER_MOL = 18.015;
    private enum Status { NO_STRUCTURE, NO_GAS, NO_WATER, RUNNING, FULL }
    private boolean dirty;
    private Status status = Status.NO_STRUCTURE;
    private int flow;

    public boolean cooling() { return state().getValue(DirectContactCoolerBlock.SECTION) == Section.TOP && flow > 0; }
    private double carry;
    private final ThermalFluidTank gasIn = gasTank(), gasOut = gasTank();
    private final ThermalFluidTank waterIn = new ThermalFluidTank(TANK, s -> mark()), waterOut = new ThermalFluidTank(TANK, s -> mark());

    public DirectContactCoolerBlockEntity(BlockPos pos, BlockState state) { super(CEProcessBlocks.DIRECT_CONTACT_COOLER_ENTITY.get(), pos, state); }
    @Override public void addBehaviours(List<BlockEntityBehaviour> list) { }
    /** The live state: a section change during placement can leave the cached one stale. */
    private BlockState state() { return level.getBlockState(worldPosition); }
    private void mark() { dirty = true; setChanged(); }
    private ThermalFluidTank gasTank() { return new ThermalFluidTank(TANK, s -> mark()) { @Override protected boolean mixesGases() { return true; } }; }

    /** The top cell's entity of the stack this cell belongs to, or null. */
    private DirectContactCoolerBlockEntity controller() {
        var state = state(); var top = worldPosition;
        while (level.getBlockState(top.above()).is(state.getBlock()) && level.getBlockState(top.above()).getValue(DirectContactCoolerBlock.FACING) == state.getValue(DirectContactCoolerBlock.FACING)) top = top.above();
        return level.getBlockState(top).getValue(DirectContactCoolerBlock.SECTION) == Section.TOP && level.getBlockEntity(top) instanceof DirectContactCoolerBlockEntity be ? be : null;
    }

    /** Middle cells below this top cell, 0 when the stack is incomplete. */
    private int middles() {
        var face = state().getValue(DirectContactCoolerBlock.FACING); int n = 1;
        while (level.getBlockState(worldPosition.below(n)).is(state().getBlock()) && level.getBlockState(worldPosition.below(n)).getValue(DirectContactCoolerBlock.FACING) == face) n++;
        return Math.max(0, n - 3);
    }

    public IFluidHandler port(Direction side) {
        if (level == null || side == null) return null;
        var state = state(); var facing = state.getValue(DirectContactCoolerBlock.FACING);
        var section = state.getValue(DirectContactCoolerBlock.SECTION);
        boolean front = side == facing;
        var top = controller();
        if (top == null) return null;
        if (section == Section.INLET && front) return top.handler(top.gasIn, true);
        if (section == Section.TOP && front) return top.handler(top.waterIn, true);
        if (section == Section.TOP && side == Direction.UP) return top.handler(top.gasOut, false);
        if (section == Section.BOTTOM && front) return top.handler(top.waterOut, false);
        return null;
    }

    private IFluidHandler handler(ThermalFluidTank tank, boolean fill) {
        return new IFluidHandler() {
            public int getTanks() { return 1; }
            public FluidStack getFluidInTank(int i) { return tank.getFluidInTank(i); }
            public int getTankCapacity(int i) { return tank.getCapacity(); }
            public boolean isFluidValid(int i, FluidStack s) { return fill && accepts(tank, s); }
            public int fill(FluidStack s, FluidAction a) { return fill && accepts(tank, s) ? tank.fill(s, a) : 0; }
            public FluidStack drain(int n, FluidAction a) { return fill ? FluidStack.EMPTY : tank.drain(n, a); }
            public FluidStack drain(FluidStack s, FluidAction a) { return fill ? FluidStack.EMPTY : tank.drain(s, a); }
        };
    }
    private boolean accepts(ThermalFluidTank tank, FluidStack s) { return tank == gasIn ? FluidState.gas(s) : FluidState.liquidWater(s); }

    @Override public void initialize() {
        super.initialize();
        if (level != null && !level.isClientSide && state().getBlock() instanceof DirectContactCoolerBlock cooler)
            cooler.refreshShellAround(level, worldPosition, state().getValue(DirectContactCoolerBlock.FACING));
    }

    @Override public void tick() {
        super.tick();
        if (level == null || level.isClientSide || state().getValue(DirectContactCoolerBlock.SECTION) != Section.TOP) return;
        var before = status; int before_flow = flow;
        run();
        if ((dirty || status != before || flow != before_flow) && level.getGameTime() % 10 == 0) { dirty = false; sendData(); }
    }

    private void run() {
        flow = 0;
        int middles = middles();
        if (middles == 0) { status = Status.NO_STRUCTURE; return; }
        var gas = gasIn.getFluid();
        if (gas.isEmpty()) { status = Status.NO_GAS; return; }
        if (waterIn.isEmpty()) { status = Status.NO_WATER; return; }
        double tGas = gasIn.kelvin(), tWater = waterIn.kelvin(), pascal = FluidState.pascal(gas);
        double tOut = Math.min(tWater + APPROACH, tGas), dtMax = tGas - WATER_MARGIN - tWater;
        double kgPerMb = FluidMaterials.gasDensity(gas.getFluid()), cp = FluidThermal.properties(gas).joulesPerKilogramKelvin();
        double joulesPerMb = kgPerMb * cp * (tGas - tOut);
        int n = Math.min(Math.min(RATED * middles, gas.getAmount()), gasOut.getSpace());
        // the water limit: Q = n * joulesPerMb must fit in water rising at most dtMax; at least 1 mB water per 10 mB gas
        if (joulesPerMb > 0 && dtMax <= 0) n = 0;
        else if (joulesPerMb > 0) n = Math.min(n, (int) (waterIn.getFluidAmount() * WATER_J_PER_G * dtMax / joulesPerMb));
        n = Math.min(n, waterIn.getFluidAmount() * 10);
        if (n <= 0) { status = gasOut.getSpace() <= 0 ? Status.FULL : Status.NO_WATER; return; }
        double q = n * joulesPerMb;
        int water = Math.max((n + 9) / 10, joulesPerMb > 0 ? (int) Math.ceil(q / (WATER_J_PER_G * dtMax)) : 0);
        water = Math.min(water, waterIn.getFluidAmount());
        double tWaterOut = tWater + q / (water * WATER_J_PER_G);
        var out = FluidState.with(gas.copyWithAmount(n), tOut, pascal);
        double delta = 0;
        if (Compression.isAir(gas)) {
            var air = AirImpurities.of(gas); int ppm = AirImpurities.saturationWaterPpm(tOut, pascal);
            out = AirImpurities.with(out, new AirImpurities.Content(ppm, air.co2Ppm()));
            delta = n * Moles.PER_GAS_MILLIBUCKET * (air.waterPpm() - ppm) / 1e6 * WATER_G_PER_MOL;
        }
        double total = water + delta + carry; int back = Math.max(0, (int) Math.floor(total));
        if (gasOut.fillAt(out, tOut, SIMULATE) < n || waterOut.fillAt(new FluidStack(Fluids.WATER, Math.max(1, back)), tWaterOut, SIMULATE) < back) { status = Status.FULL; return; }
        carry = total - back;
        gasIn.drain(n, EXECUTE); waterIn.drain(water, EXECUTE);
        gasOut.fillAt(out, tOut, EXECUTE);
        if (back > 0) waterOut.fillAt(new FluidStack(Fluids.WATER, back), tWaterOut, EXECUTE);
        status = Status.RUNNING; flow = n * 20;
    }

    @Override protected void write(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.write(tag, lookup, packet);
        tag.put("GasIn", gasIn.writeToNBT(lookup, new CompoundTag())); tag.put("GasOut", gasOut.writeToNBT(lookup, new CompoundTag()));
        tag.put("WaterIn", waterIn.writeToNBT(lookup, new CompoundTag())); tag.put("WaterOut", waterOut.writeToNBT(lookup, new CompoundTag()));
        tag.putInt("Status", status.ordinal()); tag.putInt("Flow", flow); tag.putDouble("Carry", carry);
    }
    @Override protected void read(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.read(tag, lookup, packet);
        gasIn.readFromNBT(lookup, tag.getCompound("GasIn")); gasOut.readFromNBT(lookup, tag.getCompound("GasOut"));
        waterIn.readFromNBT(lookup, tag.getCompound("WaterIn")); waterOut.readFromNBT(lookup, tag.getCompound("WaterOut"));
        status = Status.values()[Math.clamp(tag.getInt("Status"), 0, Status.values().length - 1)]; flow = tag.getInt("Flow"); carry = tag.getDouble("Carry");
    }

    private static Component temp(ThermalFluidTank tank) { return tank.isEmpty() ? Component.literal("—") : FluidState.temperatureText(tank.kelvin()); }
    private static Component line(String key, Object... args) { return Component.translatable("direct_contact_cooler.create_kombinat." + key, args); }

    @Override public boolean addToGoggleTooltip(List<Component> text, boolean sneaking) { return true; }

    @Override public GoggleSpec.Readout readout() {
        var top = level == null ? null : controller();
        if (top == null) return GoggleSpec.unformed();
        boolean running = top.status == Status.RUNNING;
        var name = top.status.name().toLowerCase(java.util.Locale.ROOT);
        var tanks = List.of(GoggleSpec.slot("gas_in", top.gasIn.getFluid(), TANK), GoggleSpec.slot("gas_out", top.gasOut.getFluid(), TANK),
            GoggleSpec.slot("water_in", top.waterIn.getFluid(), TANK), GoggleSpec.slot("water_out", top.waterOut.getFluid(), TANK));
        var shown = top.gasOut.isEmpty() ? top.gasIn.getFluid() : top.gasOut.getFluid();
        return GoggleSpec.readout(running, top.status == Status.FULL ? "output" : name, line(name), running ? GoggleSpec.text("job.cooling", temp(top.gasIn), temp(top.gasOut)) : null, -1, tanks,
            GoggleSpec.kelvinOf(shown), GoggleSpec.pascalOf(shown), null, null).shown(GoggleSpec.text("rate.gas", top.flow), null);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CEProcessBlocks.DIRECT_CONTACT_COOLER_ENTITY.get(), (be, side) -> be.port(side));
    }
}

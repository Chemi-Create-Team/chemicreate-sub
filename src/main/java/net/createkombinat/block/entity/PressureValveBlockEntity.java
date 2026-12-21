package net.createkombinat.block.entity;

import java.util.List;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.createkombinat.block.PressureValveBlock;
import net.createkombinat.client.GoggleSpec;
import net.createkombinat.registry.CEPressure;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.PressureNetwork;
import net.createkombinat.thermal.TankPressure;
import net.createkombinat.thermal.VesselNode;
import com.simibubi.create.foundation.blockEntity.behaviour.CenteredSideValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBoard;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsFormatter;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.createkombinat.thermal.PhaseChange;
import net.createkombinat.thermal.Throttle;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

public class PressureValveBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation, GoggleSpec.Source {
    /** Takes any fluid; one its body is not rated for wears it through (see ContainmentWear). */
    private final FluidTank input = new FluidTank(4000);
    private final FluidTank output = new FluidTank(4000);
    /** Set when the outlet took nothing; any port transfer clears it. */
    private boolean waiting;

    public PressureValveBlockEntity(BlockPos pos, BlockState state) { super(CEPressure.VALVE_ENTITY.get(), pos, state); }
    private static final String KEY = "pressure.create_kombinat.reducer.";
    private static final int MAX_KPA = (int)(FluidState.MAX_PA / 1000);
    private final PressureNetwork.Outlet outlet = new PressureNetwork.Outlet();
    private ScrollValueBehaviour setting;
    private double lastSent = Double.NaN;
    private double measured = Double.NaN;
    private boolean holding;
    private int motion;
    private float previous, lift, lastScrew, screw;

    public int targetKPa() { return Math.clamp(setting.getValue(), 0, MAX_KPA); }
    public void setTargetKPa(int pressure) { setting.setValue(Math.clamp(pressure, 0, MAX_KPA)); }
    public double measuredPa() { return measured; }
    public boolean holding() { return holding; }
    public float lift(float partial) { return previous + partial * (lift - previous); }
    public float screw(float partial) { return lastScrew + partial * (screw - lastScrew); }

    private static String label(int kPa) { return kPa == 0 ? Component.translatable(KEY + "bypass").getString() : kPa + " kPa"; }

    @Override public void addBehaviours(List<BlockEntityBehaviour> list) {
        setting = new ScrollValueBehaviour(Component.translatable(KEY + "target"), this,
            new CenteredSideValueBoxTransform((state, face) -> face == Direction.UP) {
                @Override protected net.minecraft.world.phys.Vec3 getSouthLocation() {
                    return new net.minecraft.world.phys.Vec3(.5, .5, 22d / 16);
                }
            }) {
            // Edit a pair of digits at a time, keeping 1 kPa resolution across the whole simulation range.
            private int proposed(ValueSettings choice) {
                int unit = switch (choice.row()) { case 1 -> 100; case 2 -> 10000; default -> 1; };
                int base = targetKPa() == MAX_KPA ? 0 : targetKPa();
                return Math.clamp(base + (Math.clamp(choice.value(), 0, 100) - base / unit % 100) * unit, 0, MAX_KPA);
            }
            @Override public ValueSettingsBoard createBoard(Player player, BlockHitResult hit) {
                return new ValueSettingsBoard(label, 100, 10, List.of(Component.literal("1 kPa"), Component.literal("100 kPa"),
                    Component.literal("10 MPa")), new ValueSettingsFormatter(v -> Component.literal(PressureValveBlockEntity.label(proposed(v)))));
            }
            @Override public ValueSettings getValueSettings() {
                return targetKPa() == MAX_KPA ? new ValueSettings(2, 100) : new ValueSettings(0, targetKPa() % 100);
            }
            @Override public void setValueSettings(Player player, ValueSettings choice, boolean ctrl) {
                setTargetKPa(proposed(choice));
            }
        }.between(0, MAX_KPA).withFormatter(PressureValveBlockEntity::label).withCallback(v -> {
            waiting = holding = false;
            measured = Double.NaN;
            var gas = output.getFluid();
            double pa = v * 1000d;
            if (v > 0 && !gas.isEmpty() && FluidState.gas(gas) && FluidState.pascal(gas) > pa) {
                double k = FluidState.kelvin(gas);
                output.setFluid(Throttle.flash(FluidState.with(gas.copy(), k, pa),
                    Throttle.outletKelvin(gas, k, FluidState.pascal(gas), pa), pa, gas.getAmount()));
            }
        });
        list.add(setting);
    }

    /** Feedback limits extraction as well as admission, so even a full outlet cannot feed a satisfied tank. */
    private int allowance(FluidStack gas, int requested) {
        if (targetKPa() == 0 || !FluidState.gas(gas) || !(level instanceof ServerLevel server)) return requested;
        var node = outlet.sample(server, worldPosition, getBlockState().getValue(PressureValveBlock.FACING));
        if (node == null) return requested;
        double actual = pressure(node);
        double margin = Math.min(targetKPa() * 1000d, FluidState.pascal(gas)) - actual;
        if (margin <= 0) return 0;
        double room = TankPressure.molesAt(margin, FluidState.kelvin(gas), node.getInternalVolumeM3()) / TankPressure.molesPerMb(gas);
        return Math.min(requested, (int)Math.max(0, Math.floor(room)));
    }

    private static double pressure(net.createkombinat.api.capability.IPressureFluidNode node) {
        return node instanceof VesselNode vessel && vessel.tank().isEmpty() ? 0 : node.getPressurePa();
    }

    public FluidStack inlet() { return input.getFluid(); }

    public IFluidHandler port(Direction side) {
        Direction facing = getBlockState().getValue(PressureValveBlock.FACING);
        if (side != null && side.getAxis() != facing.getAxis()) return null;
        boolean inlet = side == facing.getOpposite();
        return new IFluidHandler() {
            private FluidTank tank() { return inlet ? input : output; }
            public int getTanks() { return 1; }
            public FluidStack getFluidInTank(int index) { return tank().getFluid(); }
            public int getTankCapacity(int index) { return tank().getCapacity(); }
            public boolean isFluidValid(int index, FluidStack stack) { return inlet && input.isFluidValid(stack); }
            public int fill(FluidStack stack, FluidAction action) {
                int n = inlet ? input.fill(stack, action) : 0;
                if (action.execute() && n > 0) changed();
                return n;
            }
            public FluidStack drain(int amount, FluidAction action) {
                if (inlet || output.isEmpty()) return FluidStack.EMPTY;
                int allowed = allowance(output.getFluid(), amount);
                if (allowed <= 0) return FluidStack.EMPTY;
                var stack = output.drain(allowed, action);
                if (action.execute() && !stack.isEmpty()) changed();
                return stack;
            }
            public FluidStack drain(FluidStack stack, FluidAction action) {
                return !inlet && net.createkombinat.mixture.MixtureTransfer.matches(output.getFluid(), stack) ? drain(stack.getAmount(), action) : FluidStack.EMPTY;
            }
        };
    }

    private void changed() {
        waiting = false;
        setChanged();
        if (level != null && !level.isClientSide) sendData();
    }

    @Override public void tick() {
        super.tick();
        if (level == null) return;
        if (level.isClientSide) {
            previous = lift;
            lastScrew = screw;
            screw += ((float)(Math.log1p(targetKPa()) / Math.log1p(MAX_KPA)) - screw) * .22f;
            lift += ((motion > 0 ? 1 : 0) - lift) * .28f;
            return;
        }
        if (motion > 0 && --motion == 0) sendData();
        var fluid = input.getFluid();
        var sample = fluid.isEmpty() ? output.getFluid() : fluid;
        int target = targetKPa();
        boolean regulating = target > 0 && (sample.isEmpty() || FluidState.gas(sample));
        boolean wasHolding = holding;

        var node = regulating ? outlet.sample((ServerLevel)level, worldPosition, getBlockState().getValue(PressureValveBlock.FACING)) : null;
        measured = node == null ? Double.NaN : pressure(node);
        holding = measured >= (sample.isEmpty() ? target * 1000d : Math.min(target * 1000d, FluidState.pascal(sample)));
        if (holding != wasHolding || (level.getGameTime() % 10 == 0 && Double.compare(lastSent, measured) != 0)) { lastSent = measured; sendData(); }
        if (holding || waiting || fluid.isEmpty()) return;
        double supply = FluidState.pascal(fluid);
        var change = new PhaseChange.Transfer(fluid.copy(), 1, 1);
        if (regulating && supply > target * 1000d) {
            change = PhaseChange.transfer(fluid, FluidState.kelvin(fluid), target * 1000d);
            // A real gas cools as it is throttled; below its boiling point part of the stream condenses.
            double p2=FluidState.pascal(change.prototype());
            var out=Throttle.flash(change.prototype(),Throttle.outletKelvin(fluid,FluidState.kelvin(fluid),FluidState.pascal(fluid),p2),p2,fluid.getAmount());
            change=new PhaseChange.Transfer(out,change.consumed(),change.produced());
        }
        int batches=change.fitting(change.batches(input.getFluidAmount()),output);
        if(batches<=0){waiting=true;return;}
        input.drain(batches*change.consumed(),EXECUTE);
        output.fill(change.output(batches),EXECUTE);
        motion = 5;
        changed();
    }

    public boolean waiting() { return waiting; }

    @Override protected void write(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.write(tag, lookup, packet);
        if (packet) {
            tag.putDouble("DownstreamPa", measured);
            tag.putBoolean("Holding", holding);
            tag.putBoolean("Waiting", waiting);
            tag.putInt("Motion", motion);
        }
        tag.put("Input", input.writeToNBT(lookup, new CompoundTag()));
        tag.put("Output", output.writeToNBT(lookup, new CompoundTag()));
    }
    @Override protected void read(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.read(tag, lookup, packet);
        measured = packet ? tag.getDouble("DownstreamPa") : Double.NaN;
        holding = packet && tag.getBoolean("Holding");
        waiting = packet && tag.getBoolean("Waiting");
        motion = packet ? tag.getInt("Motion") : 0;
        input.readFromNBT(lookup, tag.getCompound("Input"));
        output.readFromNBT(lookup, tag.getCompound("Output"));
    }

    @Override public boolean addToGoggleTooltip(List<Component> text, boolean sneaking) { return true; }

    @Override public GoggleSpec.Readout readout() {
        boolean moving = !holding && !waiting && (motion > 0 || !input.isEmpty());
        var shown = output.isEmpty() ? input.getFluid() : output.getFluid();
        var tanks = List.of(GoggleSpec.slot("inlet", input.getFluid(), input.getCapacity()), GoggleSpec.slot("outlet", output.getFluid(), output.getCapacity()));
        var info = Component.translatable(KEY + "setting", label(targetKPa()));
        if (Double.isFinite(measured)) info.append(Component.translatable(KEY + "actual", FluidState.pressureText(measured)));
        return GoggleSpec.readout(moving, holding ? "standby" : waiting ? "output" : moving ? "running" : "standby", holding ? Component.translatable(KEY + "holding") : null, moving ? GoggleSpec.text("job.reducing") : null, -1, tanks, GoggleSpec.kelvinOf(shown), GoggleSpec.pascalOf(shown), info, null);
    }
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CEPressure.VALVE_ENTITY.get(), (be, side) -> be.port(side));
    }
}

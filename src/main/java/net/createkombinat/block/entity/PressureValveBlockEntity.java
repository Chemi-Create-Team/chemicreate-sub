package net.createkombinat.block.entity;

import java.util.List;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import net.createkombinat.block.PressureValveBlock;
import net.createkombinat.client.GoggleSpec;
import net.createkombinat.registry.CEPressure;
import net.createkombinat.thermal.Compression;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.FluidThermal;
import net.createkombinat.thermal.PhaseChange;
import net.createkombinat.thermal.Throttle;
import net.createkombinat.transport.FluidHazards;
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
    @Override public void addBehaviours(List<BlockEntityBehaviour> list) { }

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
                var stack = inlet ? FluidStack.EMPTY : output.drain(amount, action);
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
        if (level == null || level.isClientSide || waiting || input.isEmpty()) return;
        var fluid=input.getFluid();
        var change=Compression.change(fluid,false);
        if(change==null)change=PhaseChange.transfer(fluid,FluidState.kelvin(fluid),FluidState.pascal(fluid));
        else if(FluidState.gas(fluid)) {
            // A real gas cools as it is throttled; below its boiling point part of the stream condenses.
            double p2=FluidState.pascal(change.prototype());
            var out=Throttle.flash(change.prototype(),Throttle.outletKelvin(fluid,FluidState.kelvin(fluid),FluidState.pascal(fluid),p2),p2,fluid.getAmount());
            change=new PhaseChange.Transfer(out,change.consumed(),change.produced());
        }
        int batches=change.fitting(change.batches(input.getFluidAmount()),output);
        if(batches<=0){waiting=true;return;}
        input.drain(batches*change.consumed(),EXECUTE);
        output.fill(change.output(batches),EXECUTE);
        changed();
    }

    public boolean waiting() { return waiting; }

    @Override protected void write(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.write(tag, lookup, packet);
        tag.put("Input", input.writeToNBT(lookup, new CompoundTag()));
        tag.put("Output", output.writeToNBT(lookup, new CompoundTag()));
    }
    @Override protected void read(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.read(tag, lookup, packet);
        input.readFromNBT(lookup, tag.getCompound("Input"));
        output.readFromNBT(lookup, tag.getCompound("Output"));
    }

    @Override public boolean addToGoggleTooltip(List<Component> text, boolean sneaking) { return true; }

    @Override public GoggleSpec.Readout readout() {
        boolean moving = !waiting && !(input.isEmpty() && output.isEmpty());
        var shown = output.isEmpty() ? input.getFluid() : output.getFluid();
        var tanks = List.of(GoggleSpec.slot("inlet", input.getFluid(), input.getCapacity()), GoggleSpec.slot("outlet", output.getFluid(), output.getCapacity()));
        return GoggleSpec.readout(moving, waiting ? "output" : moving ? "running" : "standby", null, moving ? GoggleSpec.text("job.reducing") : null, -1, tanks, GoggleSpec.kelvinOf(shown), GoggleSpec.pascalOf(shown), null, null);
    }
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CEPressure.VALVE_ENTITY.get(), (be, side) -> be.port(side));
    }
}

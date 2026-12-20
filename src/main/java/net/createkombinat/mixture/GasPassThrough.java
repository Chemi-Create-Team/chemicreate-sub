package net.createkombinat.mixture;

import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BehaviourType;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/** The gases a machine let through unchanged: the components of a mixed feed it does not use, waiting at its gas outlet. */
public final class GasPassThrough extends BlockEntityBehaviour {
    public static final BehaviourType<GasPassThrough> TYPE = new BehaviourType<>();
    public static final int CAPACITY = 64000;
    private FluidStack gas = FluidStack.EMPTY;

    GasPassThrough(SmartBlockEntity machine) { super(machine); }

    public static GasPassThrough of(BlockEntity machine) { return machine == null ? null : get(machine, TYPE); }

    private static final java.util.List<java.util.function.Supplier<net.minecraft.world.level.block.entity.BlockEntityType<? extends SmartBlockEntity>>> ADDON = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Addon machines that take a mixed gas feed. */
    public static void register(java.util.function.Supplier<? extends net.minecraft.world.level.block.entity.BlockEntityType<? extends SmartBlockEntity>> type) { ADDON.add(type::get); }

    /** Every machine that takes a mixed gas feed and has a gas outlet for what it does not use, on the block that owns the process. */
    public static void attach(com.simibubi.create.api.event.BlockEntityBehaviourEvent event) {
        for (var type : java.util.stream.Stream.concat(java.util.stream.Stream.<net.minecraft.world.level.block.entity.BlockEntityType<? extends SmartBlockEntity>>of(
                net.createkombinat.registry.CEReactor.ENTITY.get(), net.createkombinat.registry.CEReactor.ABSORPTION_ENTITY.get(),
                net.createkombinat.registry.CETransport.STIRRED_TANK_ENTITY.get(), net.createkombinat.registry.CETransport.COVERED_STIRRED_TANK_ENTITY.get(), net.createkombinat.registry.CETransport.REACTION_TOWER_ENTITY.get(),
                net.createkombinat.registry.CETransport.AMMONIA_SEPARATOR_ENTITY.get(), net.createkombinat.registry.CEDistillation.COLUMN_ENTITY.get(),
                net.createkombinat.registry.CEElectrolysis.CONTROLLER_ENTITY.get(),
                net.createkombinat.registry.CEFuelCell.FUEL_CELL_ENTITY.get(), net.createkombinat.registry.CECompressor.RELIEF_SCRUBBER_ENTITY.get(),
                net.createkombinat.registry.CEProcessBlocks.COOLER_RADIATOR_DRIVE.get(),
                net.createkombinat.registry.CEGasifier.PART.get(),net.createkombinat.registry.CEWetProcessing.DRIVE_ENTITY.get()),
                ADDON.stream().map(java.util.function.Supplier::get)).toList())
            event.forType(type, machine -> event.attach(new GasPassThrough(machine)));
    }

    @Override public BehaviourType<?> getType() { return TYPE; }
    public FluidStack gas() { return gas; }
    public int room() {
        int room = Math.max(0, CAPACITY - gas.getAmount());
        return blockEntity instanceof net.createkombinat.block.entity.ReactorMachineBlockEntity machine ? Math.min(room, machine.gasRoom()) : room;
    }

    void add(FluidStack component) {
        if (component.isEmpty()) return;
        var part = MixtureHelper.gasPart(component);
        if (blockEntity instanceof net.createkombinat.block.entity.ReactionTowerBlockEntity tower)
            tower.conditionPassThrough(part);
        gas = gas.isEmpty() ? part : MixtureHelper.merge(gas, part, true);
        changed();
    }

    public FluidStack take(int amount, FluidAction action) {
        int taken = Math.min(Math.max(0, amount), gas.getAmount());
        if (taken == 0) return FluidStack.EMPTY;
        var result = MixtureHelper.portion(gas, taken);
        if (action.execute()) { gas = MixtureHelper.remainder(gas, taken);changed(); }
        return result;
    }

    private boolean sharesLayers() { return blockEntity instanceof net.createkombinat.block.entity.StirredTankBlockEntity; }
    private void changed() {
        if (blockEntity instanceof net.createkombinat.block.entity.StirredTankBlockEntity vessel) vessel.thermalChanged();
        else blockEntity.setChanged();
    }

    /** Breaking the machine lets the waiting gas out. */
    @Override public void destroy() { vent(); }

    public void vent() {
        if (gas.isEmpty()) return;
        if (!gas.isEmpty() && getWorld() != null && !getWorld().isClientSide()) net.createkombinat.safety.ToxicGas.release(getWorld(), getPos(), gas);
        gas = FluidStack.EMPTY;
        changed();
    }

    @Override public void write(CompoundTag tag, HolderLookup.Provider lookup, boolean clientPacket) {
        if ((!clientPacket || sharesLayers()) && !gas.isEmpty()) tag.put("PassThroughGas", gas.save(lookup));
    }

    @Override public void read(CompoundTag tag, HolderLookup.Provider lookup, boolean clientPacket) {
        if (!clientPacket || sharesLayers()) gas = tag.contains("PassThroughGas") ? FluidStack.parseOptional(lookup, tag.getCompound("PassThroughGas")) : FluidStack.EMPTY;
    }
}

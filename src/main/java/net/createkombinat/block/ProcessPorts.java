package net.createkombinat.block;

import com.simibubi.create.content.fluids.pipes.FluidPipeBlockEntity;
import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import com.simibubi.create.content.kinetics.base.IRotate;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.AbsorptionTowerBlockEntity;
import net.createkombinat.block.entity.ColumnRingBlockEntity;
import net.createkombinat.block.entity.ElectrodeHeadBlockEntity;
import net.createkombinat.block.entity.FractionatingColumnBlockEntity;
import net.createkombinat.block.entity.GasifierBlockEntity;
import net.createkombinat.block.entity.HorizontalTankBlockEntity;
import net.createkombinat.block.entity.StirredTankBlockEntity;
import net.createkombinat.block.entity.ReactionTowerBlockEntity;
import net.createkombinat.block.entity.TankCasingBlockEntity;
import net.createkombinat.block.entity.WetProcessPartBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

public final class ProcessPorts {
    public enum Kind { INLET, OUTLET, SHAFT, HATCH, DRAIN }

    private record Port(Class<?> type, java.util.function.BiFunction<BlockEntity, Direction, Kind> kind) { }
    private static final java.util.List<Port> PORTS = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final java.util.List<Class<?>> TOP_HATCHES = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final java.util.List<Class<?>> ITEM_PORTS = new java.util.concurrent.CopyOnWriteArrayList<>();

    private ProcessPorts() { }

    /** Addon block entities with their own port rules; the function's answer (null included) is final. */
    public static <T extends BlockEntity> void register(Class<T> type, java.util.function.BiFunction<T, Direction, Kind> kind) {
        PORTS.add(new Port(type, (be, face) -> kind.apply(type.cast(be), face)));
    }

    /** Block entities whose top face is a service hatch. */
    public static void registerTopHatch(Class<? extends BlockEntity> type) { TOP_HATCHES.add(type); }

    /** Block entities that expose an item handler on their ports. */
    public static void registerItemPorts(Class<? extends BlockEntity> type) { ITEM_PORTS.add(type); }

    public static boolean plant(BlockEntity be) {
        return !be.isRemoved() && BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).getNamespace().equals(CreateKombinat.MOD_ID);
    }

    public static Kind at(BlockEntity be, Direction face) {
        return at(be, face, false);
    }

    /** Port declarations only. Never guess the direction from the contents of a tank. */
    public static Kind fixed(BlockEntity be, Direction face) {
        return at(be, face, true);
    }

    private static Kind at(BlockEntity be, Direction face, boolean fixed) {
        var state = be.getBlockState();
        var level = be.getLevel();
        if (level == null || !plant(be) || face == null) return null;
        var pos = be.getBlockPos();
        if (state.getBlock() instanceof IRotate rotation && !(be instanceof GeneratingKineticBlockEntity)
            && rotation.hasShaftTowards(level, pos, state, face)) return Kind.SHAFT;
        if (be instanceof FluidPipeBlockEntity) return null;
        if (be instanceof net.createkombinat.block.entity.ForcedDraftCoolerPortBlockEntity cooler) return cooler.role(face);
        if (be instanceof HorizontalTankBlockEntity tank && tank.isSteamOutlet(face)) return Kind.OUTLET;
        if (be instanceof ReactionTowerBlockEntity tower) {
            if (face == Direction.UP && tower.hasServiceHatch()) return Kind.HATCH;
            if (fluid(be, face) == null) return null;
            if (face == Direction.DOWN) return Kind.DRAIN;
            var owner = tower.owner();
            if (owner == null) return null;
            return owner.getBlockPos().getY() == pos.getY() ? Kind.INLET : Kind.OUTLET;
        }
        if (be instanceof StirredTankBlockEntity vessel) {
            var owner = vessel.getControllerBE();
            if (owner == null) return null;
            if (face == Direction.UP && state.getValue(StirredTankBlock.HATCH) != StirredTankBlock.Hatch.NONE) return Kind.HATCH;
            if (face == Direction.DOWN && state.getValue(StirredTankBlock.BOTTOM) && fluid(be, face) != null) return Kind.DRAIN;
        }
        if (be instanceof ColumnRingBlockEntity && face.getAxis().isHorizontal() && fluid(be, face) != null) {
            var centre = ColumnRingBlock.centre(level, pos, state);
            if (centre != null && level.getBlockEntity(centre) instanceof AbsorptionTowerBlockEntity storey && !storey.bottom()) return Kind.OUTLET;
        }
        if (be instanceof FractionatingColumnBlockEntity) {
            if (face == Direction.EAST && state.getValue(FractionatingColumnBlock.INLET) > 0) return Kind.INLET;
            if (face == Direction.NORTH && state.getValue(FractionatingColumnBlock.CUT) > 0) return Kind.OUTLET;
            return null;
        }
        if (be instanceof WetProcessPartBlockEntity && state.getBlock() instanceof WetProcessPartBlock part) {
            if (items(be, face) != null) return Kind.HATCH;
            if (fluid(be, face) == null) return null;
            return part.role == WetProcessPartBlock.Role.FEED ? Kind.INLET : Kind.DRAIN;
        }
        if (be instanceof TankCasingBlockEntity casing && casing.clarifier() != null) {
            if (casing.itemPort(face) != null) return Kind.HATCH;
            if (casing.fluidPort(face) == null) return null;
            return casing.clarifier().rimPort(pos) == WetProcessStructure.RimPort.SLURRY_INLET ? Kind.INLET : Kind.OUTLET;
        }
        for (var addon : PORTS) if (addon.type.isInstance(be)) return addon.kind.apply(be, face);
        for (var type : TOP_HATCHES) if (type.isInstance(be) && face == Direction.UP) return Kind.HATCH;
        if (be instanceof ElectrodeHeadBlockEntity && face == Direction.UP)
            return Kind.HATCH;
        if (items(be, face) != null) return Kind.HATCH;
        var fluid = fluid(be, face);
        if (fluid == null) return null;
        if (be instanceof GasifierBlockEntity) return face == Direction.UP ? Kind.OUTLET : Kind.INLET;
        if (fixed) return null;
        if (face != Direction.DOWN) for (int slot = 0; slot < fluid.getTanks(); slot++) {
            var content = fluid.getFluidInTank(slot);
            if (!content.isEmpty() && !fluid.isFluidValid(slot, content)
                && !fluid.drain(content.copyWithAmount(1), IFluidHandler.FluidAction.SIMULATE).isEmpty()) return Kind.OUTLET;
        }
        return face == Direction.DOWN ? Kind.OUTLET : Kind.INLET;
    }

    public static IFluidHandler fluid(BlockEntity be, Direction face) {
        return be.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, be.getBlockPos(), face);
    }

    public static IItemHandler items(BlockEntity be, Direction face) {
        if (be instanceof TankCasingBlockEntity casing && casing.clarifier() != null) return casing.itemPort(face);
        if (be instanceof GasifierBlockEntity || be instanceof WetProcessPartBlockEntity
            || ITEM_PORTS.stream().anyMatch(type -> type.isInstance(be)))
            return be.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, be.getBlockPos(), face);
        return null;
    }

    public static ItemStack shownItem(BlockEntity be, Direction face) {
        if (be instanceof ReactionTowerBlockEntity part && part.hasServiceHatch()) return part.owner().topCatalyst();
        if (be instanceof ElectrodeHeadBlockEntity head && face == Direction.UP)
            return head.electrodes.getStackInSlot(head.electrodes.getStackInSlot(0).isEmpty() ? 1 : 0);
        var handler = items(be, face);
        if (handler != null) for (int slot = 0; slot < handler.getSlots(); slot++) {
            var stack = handler.getStackInSlot(slot);
            if (!stack.isEmpty()) return stack;
        }
        return ItemStack.EMPTY;
    }
}

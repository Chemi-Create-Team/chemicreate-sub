package net.createplant.block.entity;

import com.simibubi.create.foundation.fluid.SmartFluidTank;
import java.util.ArrayList;
import java.util.List;
import net.createplant.block.GasTankContainerBlock;
import net.createplant.block.TankCells;
import net.createplant.registry.CETransport;
import net.createplant.thermal.GasTankDrain;
import net.createplant.thermal.ThermalFluidTank;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Create's horizontal tank held to the container sizes: gases only, rated like the gas receiver, and open to pipes only once the
 * blocks form a tank of a container size. Any other run keeps what it holds until it is completed again.
 */
public class GasTankContainerBlockEntity extends HorizontalTankBlockEntity {
    private final GasTankDrain sump = new GasTankDrain(() -> {
        setChanged();
        if (level != null && !level.isClientSide) sendData();
    });

    public GasTankContainerBlockEntity(BlockPos pos, BlockState state) { this(CETransport.GAS_TANK_CONTAINER_ENTITY.get(), pos, state); }

    protected GasTankContainerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    @Override public int getMaxWidth() { return 5; }


    @Override protected SmartFluidTank createInventory() {
        SmartFluidTank tank = new net.createplant.thermal.GradeFluidTank(getCapacityMultiplier(), this::onFluidStackChanged, this);
        tank.setValidator(CETransport::gas);
        return tank;
    }

    /**
     * Whether this block is part of a finished container tank. Read from the world: a block placed into a tank is reshaped while it is
     * still being placed, and the state this block entity keeps is then the placed one.
     */
    public boolean complete() {
        BlockState state = level == null ? getBlockState() : level.getBlockState(worldPosition);
        return state.hasProperty(GasTankContainerBlock.SIZE) && state.getValue(GasTankContainerBlock.SIZE) > 0;
    }

    /**
     * Each part carries its tank's width and its place across it, in the model's coordinates: the run along local Z, across along X (a) and Y (b).
     * The block state turns the model: axis Z as is, axis X by y 270, axis Y by x 90.
     */
    @Override protected BlockState shaped(BlockState state) {
        BlockPos c = getController(), p = worldPosition;
        int a, b;
        switch (getMainConnectionAxis()) {
            case Z -> { a = p.getX() - c.getX(); b = p.getY() - c.getY(); }
            case X -> { a = c.getZ() + width - 1 - p.getZ(); b = p.getY() - c.getY(); }
            default -> { a = p.getX() - c.getX(); b = c.getZ() + width - 1 - p.getZ(); }
        }
        return state.setValue(GasTankContainerBlock.SIZE, width).setValue(GasTankContainerBlock.CELL, a + width * b);
    }

    @Override public void notifyMultiUpdated() {
        super.notifyMultiUpdated();
        level.invalidateCapabilities(worldPosition);
    }

    @Override public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        if (!complete()) incompleteLine(tooltip);
        boolean shown=super.addToGoggleTooltip(tooltip,sneaking);
        addDrainReadout(tooltip,false);
        return shown || !complete();
    }

    /** What the goggles say of a run that is not yet a tank; a gas tank is always one. */
    protected void incompleteLine(List<Component> tooltip) { }

    public void addDrainReadout(List<Component> tooltip, boolean composition) {
        var owner=drainOwner();
        if (owner!=null) owner.sump.addReadout(tooltip,composition);
    }

    private GasTankContainerBlockEntity drainOwner() {
        return complete() && !isRemoved() && getControllerBE() instanceof GasTankContainerBlockEntity owner ? owner : null;
    }

    @Override public void tick() {
        super.tick();
        // Create forms no multiblock around a lone block, so it shapes itself: a 1 x 1 x 1 run is a tank of size 1.
        if (level!=null && !level.isClientSide && isController() && width==1 && height==1 && getBlockState().hasProperty(GasTankContainerBlock.SIZE) && !complete()) notifyMultiUpdated();
        if (level!=null && !level.isClientSide && isController() && complete() && Math.floorMod(level.getGameTime()+worldPosition.asLong(),20)==0)
            sump.collect((ThermalFluidTank)getTankInventory());
    }

    @Override public void write(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.write(tag,lookup,packet);sump.write(tag,lookup);
    }

    @Override protected void read(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.read(tag,lookup,packet);sump.read(tag,lookup);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CETransport.GAS_TANK_CONTAINER_ENTITY.get(), (be, side) -> {
            var root=be.drainOwner();
            if (root==null) return null;
            boolean bottom=side==Direction.DOWN && be.worldPosition.getY()==root.worldPosition.getY();
            return GasTankDrain.port(be.fluidCapability,bottom,()->{var owner=be.drainOwner();return owner==null ? null : owner.sump;});
        });
    }
}

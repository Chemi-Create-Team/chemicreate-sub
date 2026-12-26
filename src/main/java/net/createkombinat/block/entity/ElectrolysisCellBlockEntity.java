package net.createkombinat.block.entity;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import net.createkombinat.block.ElectrolysisCellBlock;
import net.createkombinat.chemistry.ElectrolysisProcess;
import net.createkombinat.registry.CEChlorAlkali;
import net.createkombinat.registry.CEElectrolysis;
import net.createkombinat.thermal.ThermalFluidTank;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Each physical cell retains its fluids through assembly, splitting and item placement; the electrodes hang from the head above. */
public class ElectrolysisCellBlockEntity extends SmartBlockEntity implements IHaveGoggleInformation {
    public static final int CAPACITY = 4000;
    private BlockPos controller;
    private boolean dirty;
    public final List<ThermalFluidTank> tanks = java.util.stream.IntStream.range(0, 4).<ThermalFluidTank>mapToObj(index -> new ThermalFluidTank(CAPACITY, fluid -> changed()) {
        @Override protected double ratingPascal() { return net.createkombinat.thermal.FluidState.ATMOSPHERIC_PA; }
    }).toList();
    public ElectrolysisCellBlockEntity(BlockPos pos, BlockState state) { super(CEElectrolysis.CELL_ENTITY.get(), pos, state); }
    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) { }

    private void changed() { dirty = true;setChanged(); }
    public void bind(BlockPos owner) {
        if (owner.equals(controller)) return;
        controller = owner;
        if (level != null) level.invalidateCapabilities(worldPosition);
        changed();
        sendData();
    }
    public ElectrolysisControllerBlockEntity controller() {
        return controller != null && level != null && level.hasChunkAt(controller)
            && level.getBlockEntity(controller) instanceof ElectrolysisControllerBlockEntity owner && owner.formed() ? owner : null;
    }
    public void invalidateMachine() { var owner = controller();if (owner != null) owner.invalidateMachine(); }

    @Override public void tick() {
        super.tick();
        if (level != null && !level.isClientSide && dirty && level.getGameTime() % 10 == 0) { dirty = false;sendData(); }
    }

    public ItemInteractionResult use(ItemStack stack, Player player, InteractionHand hand, Direction side) {
        if (FluidUtil.getFluidContained(stack).isEmpty() && !stack.is(Items.BUCKET)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        return level.isClientSide || FluidUtil.interactWithFluidHandler(player, hand, level, worldPosition, side)
            ? ItemInteractionResult.sidedSuccess(level.isClientSide) : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override public void initialize() {
        super.initialize();
        if (level == null || level.isClientSide) return;
        var state = getBlockState();
        for (var side : Direction.Plane.HORIZONTAL)
            state = state.setValue(ElectrolysisCellBlock.JOIN.get(side.ordinal()), false);
        if (state != getBlockState()) level.setBlockAndUpdate(worldPosition, state);
    }

    public int gasChannel(Direction side, int corner) {
        if (side == null || !side.getAxis().isHorizontal() || (corner & 2) == 0) return 3;
        var owner = controller();
        if (owner == null) return -1;
        var head = (net.createkombinat.block.ElectrodeHeadBlock) owner.getBlockState().getBlock();
        var node = head.getNodePosition(level, owner.getBlockPos(), owner.getBlockState(), 0);
        boolean x = getBlockState().getValue(ElectrolysisCellBlock.AXIS) == Direction.Axis.Z;
        boolean high = (x ? node.x : node.z) > .5;
        boolean nearZero = ((corner & (x ? 1 : 4)) != 0) == high;
        return nearZero == owner.positiveAtZero() ? 2 : 1;
    }

    public Component outletTooltip(Direction side, int corner) {
        if (side == null) return null;
        int channel = gasChannel(side, corner);
        if (channel < 0) return null;
        var owner = controller();
        var feed = owner == null ? tanks.getFirst().getFluid() : owner.fluid(0);
        var recipe = ElectrolysisProcess.of(feed);
        var stored = owner == null ? tanks.get(channel).getFluid() : owner.fluid(channel);
        Component product;
        if (!stored.isEmpty()) product = stored.getHoverName();
        else if (recipe == null) product = Component.translatable("electrolysis.port.awaiting_feed");
        else {
            var fluid = switch (channel) {
                case 1 -> recipe.cathode();
                case 2 -> recipe.anode();
                default -> recipe.soda() > 0 ? CEChlorAlkali.SALINE_SODA.get() : recipe.recovered();
            };
            product = fluid == Fluids.EMPTY ? Component.translatable("electrolysis.port.no_product") : fluid.getFluidType().getDescription();
        }
        return Component.translatable(switch (channel) {
            case 0 -> "electrolysis.port.feed";
            case 1 -> "electrolysis.port.cathode";
            case 2 -> "electrolysis.port.anode";
            default -> "electrolysis.port.liquid";
        }, product);
    }

    public IFluidHandler port(Direction side) { return narrowPort(side, 0); }

    public IFluidHandler narrowPort(Direction side, int corner) {
        return LiveMachinePorts.fluid(this, new IFluidHandler() {
            private int outlet() { return gasChannel(side, corner); }
            @Override public int getTanks() { return outlet() < 0 ? 1 : 2; }
            @Override public FluidStack getFluidInTank(int tank) {
                if (tank < 0 || tank >= getTanks()) return FluidStack.EMPTY;
                return tanks.get(tank == 0 ? 0 : outlet()).getFluid().copy();
            }
            @Override public int getTankCapacity(int tank) { return tank >= 0 && tank < getTanks() ? CAPACITY : 0; }
            @Override public boolean isFluidValid(int tank, FluidStack fluid) {
                return tank == 0 && ElectrolysisProcess.of(fluid) != null;
            }
            @Override public int fill(FluidStack resource, FluidAction action) {
                return isFluidValid(0, resource) ? tanks.getFirst().fill(resource, action) : 0;
            }
            @Override public FluidStack drain(FluidStack resource, FluidAction action) {
                int channel = outlet();
                return channel < 0 ? FluidStack.EMPTY : tanks.get(channel).drain(resource, action);
            }
            @Override public FluidStack drain(int maximum, FluidAction action) {
                int channel = outlet();
                return channel < 0 ? FluidStack.EMPTY : tanks.get(channel).drain(maximum, action);
            }
        });
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, CEElectrolysis.CELL_ENTITY.get(), ElectrolysisCellBlockEntity::port);
    }

    public void writeContents(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putString("id", "create_kombinat:stainless_steel_basin");
        for (int index = 0; index < tanks.size(); index++) tag.put("Tank" + index, tanks.get(index).writeToNBT(lookup, new CompoundTag()));
    }
    @Override protected void write(CompoundTag tag, HolderLookup.Provider lookup, boolean clientPacket) {
        super.write(tag, lookup, clientPacket);writeContents(tag, lookup);
        if (controller != null) tag.putLong("Controller", controller.asLong());
    }
    @Override protected void read(CompoundTag tag, HolderLookup.Provider lookup, boolean clientPacket) {
        super.read(tag, lookup, clientPacket);
        for (int index = 0; index < tanks.size(); index++) {
            tanks.get(index).readFromNBT(lookup, tag.getCompound("Tank" + index));
            if (tanks.get(index).getFluidAmount() > CAPACITY) tanks.get(index).setFluid(tanks.get(index).getFluid().copyWithAmount(CAPACITY));
        }
        controller = worldPosition.above(2);
    }
    @Override public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        if (controller() == null) tooltip.add(Component.translatable("electrolysis.status.structure"));
        return true;
    }
}

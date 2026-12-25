package net.createkombinat.block.entity;

import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.List;
import net.createkombinat.block.ReductionFurnaceBlock;
import net.createkombinat.registry.CEChlorAlkali;
import net.createkombinat.registry.CEMetals;
import net.createkombinat.registry.CEProcessFluids;
import net.createkombinat.registry.CEReduction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

import static net.createkombinat.block.ReductionFurnaceBlock.*;

public final class ReductionFurnaceBlockEntity extends SmartBlockEntity {
    public static final String RECOVERED_SALT = "create_kombinat:recovered_salt";
    public static final int DURATION = 200;
    private final Input chloride = new Input(CEProcessFluids.TITANIUM_TETRACHLORIDE.get(), 250);
    private final Input sodium = new Input(CEProcessFluids.MOLTEN_SODIUM.get(), 500);
    private final ItemStackHandler products = new ItemStackHandler(2) {
        @Override public boolean isItemValid(int slot, ItemStack stack) { return false; }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return open() ? super.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
        }
        @Override protected void onContentsChanged(int slot) { setChanged(); }
    };
    private int progress;
    private boolean skipKitDrop;

    public ReductionFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(CEReduction.ENTITY.get(), pos, state);
    }

    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) { }

    public boolean complete() {
        if (level == null || isRemoved() || level.getBlockEntity(worldPosition) != this) return false;
        var facing = getBlockState().getValue(FACING);
        for (int i = 1; i <= 2; i++) {
            var at = worldPosition.relative(facing.getOpposite(), i);
            if (!level.hasChunkAt(at) || level.getBlockState(at) != ReductionFurnaceBlock.part(facing, i)) return false;
        }
        return true;
    }

    private boolean open() { return getBlockState().getValue(OPEN) && complete(); }
    public IItemHandler output(Direction side) {
        return side == getBlockState().getValue(FACING) && open() ? products : null;
    }

    public IFluidHandler input(int index) { return index == 1 ? chloride : sodium; }
    public void suppressKitDrop() { skipKitDrop = true; }
    public boolean skipKitDrop() { return skipKitDrop; }

    @Override public void tick() {
        super.tick();
        if (level.isClientSide) return;
        boolean ready = !products.getStackInSlot(0).isEmpty() || !products.getStackInSlot(1).isEmpty();
        boolean heating = !ready && !getBlockState().getValue(OPEN) && chloride.full() && sodium.full() && complete() && heated();
        boolean lit = heating || ready && !getBlockState().getValue(OPEN);
        if (getBlockState().getValue(LIT) != lit) level.setBlockAndUpdate(worldPosition, getBlockState().setValue(LIT, lit));
        if (!heating) return;
        if (++progress == DURATION) {
            progress = 0;
            chloride.tank.setFluid(FluidStack.EMPTY);
            sodium.tank.setFluid(FluidStack.EMPTY);
            products.setStackInSlot(0, CEMetals.SPONGE_TITANIUM.toStack());
            products.setStackInSlot(1, recoveredSalt());
        }
        setChanged();
    }

    public static ItemStack recoveredSalt() {
        var salt = CEChlorAlkali.SALT.toStack(4);
        CustomData.update(DataComponents.CUSTOM_DATA, salt, tag -> tag.putBoolean(RECOVERED_SALT, true));
        return salt;
    }

    private boolean heated() {
        var burner = worldPosition.relative(getBlockState().getValue(FACING).getOpposite()).below();
        return BasinBlockEntity.getHeatLevelOf(level.getBlockState(burner)).isAtLeast(HeatLevel.KINDLED);
    }

    public void saveKit(ItemStack stack) {
        if (chloride.tank.isEmpty() && sodium.tank.isEmpty()) return;
        var tag = new CompoundTag();
        writeCharge(tag, level.registryAccess());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public void loadKit(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data != null) readCharge(data.copyTag(), level.registryAccess());
    }

    public void dropOutput() {
        for (int slot = 0; slot < products.getSlots(); slot++) {
            var stack = products.getStackInSlot(slot);
            products.setStackInSlot(slot, ItemStack.EMPTY);
            Block.popResource(level, worldPosition, stack);
        }
    }

    @Override protected void write(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.write(tag, lookup, packet);
        writeCharge(tag, lookup);
        tag.put("Products", products.serializeNBT(lookup));
    }

    private void writeCharge(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.put("Chloride", chloride.tank.writeToNBT(lookup, new CompoundTag()));
        tag.put("Sodium", sodium.tank.writeToNBT(lookup, new CompoundTag()));
        tag.putInt("Progress", progress);
    }

    @Override protected void read(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.read(tag, lookup, packet);
        readCharge(tag, lookup);
        products.deserializeNBT(lookup, tag.getCompound("Products"));
    }

    private void readCharge(CompoundTag tag, HolderLookup.Provider lookup) {
        chloride.tank.readFromNBT(lookup, tag.getCompound("Chloride"));
        sodium.tank.readFromNBT(lookup, tag.getCompound("Sodium"));
        progress = Math.clamp(tag.getInt("Progress"), 0, DURATION - 1);
    }

    private final class Input implements IFluidHandler {
        private final FluidTank tank;
        Input(Fluid fluid, int capacity) { tank = new FluidTank(capacity, stack -> stack.is(fluid)); }
        boolean full() { return tank.getFluidAmount() == tank.getCapacity() && tank.isFluidValid(tank.getFluid()); }
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int index) { return tank.getFluid().copy(); }
        @Override public int getTankCapacity(int index) { return tank.getCapacity(); }
        @Override public boolean isFluidValid(int index, FluidStack stack) { return tank.isFluidValid(stack); }
        @Override public int fill(FluidStack stack, FluidAction action) {
            if (!complete()) return 0;
            int amount = tank.fill(stack, action);
            if (amount > 0 && action.execute()) setChanged();
            return amount;
        }
        @Override public FluidStack drain(FluidStack stack, FluidAction action) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(int amount, FluidAction action) { return FluidStack.EMPTY; }
    }
}

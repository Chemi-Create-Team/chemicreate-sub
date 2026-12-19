package net.createkombinat.block.entity;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.createkombinat.block.ForcedDraftCoolerPartBlock;
import net.createkombinat.block.ForcedDraftCoolerPartBlock.Column;
import net.createkombinat.client.GoggleSpec;
import net.createkombinat.registry.CEForcedDraftCooler;
import net.createkombinat.thermal.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import static net.createkombinat.block.ForcedDraftCoolerBlock.*;

public final class ForcedDraftCoolerBlockEntity extends KineticBlockEntity implements GoggleSpec.Source {
    static final String KEY = "cooler.create_kombinat.";
    private final ThermalFluidTank hot = new ThermalFluidTank(4000, stack -> setChanged());
    private final ThermalFluidTank cold = new ThermalFluidTank(4000, stack -> setChanged());

    // Stock belongs to its physical slice, even when the bank is extended, split, or broken into kits.
    private List<ForcedDraftCoolerBlockEntity> members = List.of();
    private int index, length, flow, epoch, credit;
    private float peakRpm;
    private int activeFans;
    private boolean recheck = true, signalDirty, skipDrop;
    private String status = "incomplete";

    public ForcedDraftCoolerBlockEntity(BlockPos pos, BlockState state) {
        super(CEForcedDraftCooler.ENTITY.get(), pos, state);
        setLazyTickRate(80);
    }

    public int index() { return index; }
    public int length() { return length; }
    public boolean hasFan() { return isValidLength(length) && index % BAY_LENGTH == BAY_LENGTH / 2; }
    public int lastFlow() { return flow; }
    public Component statusText() { return Component.translatable(KEY + status); }
    public ThermalFluidTank hotTank() { return hot; }
    public ThermalFluidTank coldTank() { return cold; }
    private Direction facing() { return getBlockState().getValue(FACING); }
    public float peakFanSpeed() { return peakRpm; }
    public int activeFans() { return activeFans; }
    public ForcedDraftCoolerBlockEntity owner() {
        if (level == null || !isValidLength(length) || isRemoved()) return null;
        if (index == 0) return this;
        BlockPos pos = worldPosition.relative(facing(), index);
        return level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof ForcedDraftCoolerBlockEntity root ? root : null;
    }

    @Override public float calculateStressApplied() {
        return lastStressApplied = getBlockState().getValue(FAN_SHAFT) ? CoolingFanBlockEntity.STRESS_PER_RPM : 0;
    }
    @Override protected AABB createRenderBoundingBox() { return new AABB(worldPosition).inflate(1.25, 1, 1.25); }

    private int neighbours(Direction direction) {
        for (int n = 1; n <= MAX_LENGTH; n++) {
            BlockPos next = worldPosition.relative(direction, n);
            if (!level.hasChunkAt(next)) return n - 1;
            var state = level.getBlockState(next);
            if (!state.is(CEForcedDraftCooler.COOLER.get()) || state.getValue(FACING) != facing()) return n - 1;
        }
        return MAX_LENGTH;
    }

    private boolean complete() {
        for (var column : Column.values()) for (int y = 0; y < 4; y++) {
            if (column == Column.CENTER && y == 0) continue;
            BlockPos pos = worldPosition.relative(facing().getClockWise(), column.offset()).above(y);
            if (!level.hasChunkAt(pos) || !ForcedDraftCoolerPartBlock.matches(level.getBlockState(pos), facing(), column, y)) return false;
        }
        return true;
    }

    public void requestRefresh() { recheck = true; }

    public void refresh() {
        if (level == null || level.isClientSide || isRemoved()) return;
        recheck = false;
        var forward = facing();
        int before = neighbours(forward), after = neighbours(forward.getOpposite());
        int total = before + 1 + after;
        List<ForcedDraftCoolerBlockEntity> found = new ArrayList<>();
        for (int n = before; n >= -after; n--) {
            BlockPos pos = worldPosition.relative(forward, n);
            if (level.getBlockEntity(pos) instanceof ForcedDraftCoolerBlockEntity slice) found.add(slice);
        }
        if (!isValidLength(total) || total != found.size()
            || !level.hasChunkAt(worldPosition.relative(forward, before + 1))
            || !level.hasChunkAt(worldPosition.relative(forward.getOpposite(), after + 1))
            || !found.stream().allMatch(ForcedDraftCoolerBlockEntity::complete)) {
            for (var slice : found) {
                slice.invalidateBank();
                if (slice.getBlockState().getValue(SECTION) != Section.SINGLE) slice.paint(Section.SINGLE, false, true);
            }
            return;
        }
        var root = found.getFirst();
        if (!root.members.equals(found)) {
            for (var slice : found) slice.invalidateBank();
            var bank = List.copyOf(found);
            for (int i = 0; i < total; i++) {
                var slice = found.get(i);
                slice.recheck = false;
                slice.members = bank;
                slice.index = i;
                slice.length = total;
                slice.epoch++;
            }
            // Install the whole topology before adjacent Create pipes query their endpoints.
            for (var slice : found) {
                slice.paint(slice.index == 0 ? Section.FRONT : slice.index == total-1 ? Section.REAR : Section.MIDDLE, false, true);
                slice.setChanged();
                slice.sendData();
            }
            root.signalDirty = true;
        }
        if (root.signalDirty) root.updateLouvers();
    }

    public void invalidateBank() {
        var previous = members;
        for (var slice : previous) {
            slice.members = List.of();
            slice.length = slice.index = slice.credit = slice.flow = 0;
            slice.epoch++;
            slice.recheck = true;
            slice.peakRpm = 0;
            slice.activeFans = 0;
            slice.status = "incomplete";
            if (slice.isRemoved() || !slice.level.hasChunkAt(slice.worldPosition)) continue;
            slice.paint(Section.SINGLE, false, true);
            slice.setChanged();
            slice.sendData();
        }
    }

    private void paint(Section section, boolean closed, boolean topologyChanged) {
        if (!level.getBlockState(worldPosition).is(CEForcedDraftCooler.COOLER.get())) return;
        var direction = facing();
        for (var column : Column.values()) for (int y = 0; y < 4; y++) {
            BlockPos pos = worldPosition.relative(direction.getClockWise(), column.offset()).above(y);
            if (!level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            boolean base = column == Column.CENTER && y == 0;
            if (!base && !ForcedDraftCoolerPartBlock.matches(state, direction, column, y)) continue;
            var next = state.setValue(SECTION, section).setValue(CLOSED, closed);
            if (base) next = next.setValue(FAN_SHAFT, hasFan());
            if (next != state) {
                if (base && state.getValue(FAN_SHAFT) != next.getValue(FAN_SHAFT)) KineticBlockEntity.switchToBlockState(level, pos, next);
                else level.setBlock(pos, next, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
            if (y == 2 && column == Column.CENTER && topologyChanged
                && (section == Section.FRONT || section == Section.REAR || state.getValue(SECTION) == Section.FRONT || state.getValue(SECTION) == Section.REAR)) {
                level.invalidateCapabilities(pos);
                // A pipe already running past this face may need to add or remove its side branch.
                next.updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
                level.updateNeighborsAt(pos, next.getBlock());
            }
        }
    }

    public void queueSignalCheck() {
        var root = owner();
        if (root != null) root.signalDirty = true;
    }
    private boolean roofPowered() {
        for (var column : Column.values())
            if (level.hasNeighborSignal(worldPosition.above(3).relative(facing().getClockWise(), column.offset()))) return true;
        return false;
    }
    private void updateLouvers() {
        signalDirty = false;
        boolean closed = members.stream().anyMatch(ForcedDraftCoolerBlockEntity::roofPowered);
        if (getBlockState().getValue(CLOSED) != closed) for (var slice : members) slice.paint(slice.getBlockState().getValue(SECTION), closed, false);
    }

    @Override public void lazyTick() {
        super.lazyTick();
        if (!level.isClientSide && (members.isEmpty() || index == 0)) refresh();
    }
    @Override public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        if (recheck) refresh();
        if (index != 0 || members.isEmpty()) return;
        if (signalDirty) updateLouvers();
        if (level.getGameTime() % 5 == 0) process();
    }
    private boolean live() {
        if (members.isEmpty() || members.size() != length || index != 0) return false;
        Direction right = facing().getClockWise();
        for (var slice : members)
            if (slice.isRemoved() || !level.hasChunkAt(slice.worldPosition) || !level.hasChunkAt(slice.worldPosition.relative(right))
                || !level.hasChunkAt(slice.worldPosition.relative(right.getOpposite()))) return false;
        return true;
    }

    public void process() {
        if (!live()) return;
        var previousStatus = status;
        int previousCredit = credit;
        int previousFlow = flow;
        float previousPeak = peakRpm;
        int previousActive = activeFans;
        flow = 0;
        peakRpm = 0;
        activeFans = 0;
        float totalRpm = 0;
        for (int i = BAY_LENGTH / 2; i < length; i += BAY_LENGTH) {
            float speed = Math.abs(members.get(i).getSpeed());
            if (speed == 0) continue;
            activeFans++;
            peakRpm = Math.max(peakRpm, speed);
            totalRpm += speed;
        }
        if (getBlockState().getValue(CLOSED)) status = "closed";
        else if (activeFans == 0) status = "no_speed";
        else {
            int budget = Math.max(1, (int)(100d * totalRpm / 64 * SeasonalThermal.cooling(level)));
            int available = budget + credit;
            int unconverted = 0;
            status = "no_feed";
            for (var slice : members) {
                var fluid = slice.hot.getFluid();
                if (fluid.isEmpty() || available <= 0) continue;
                var pass = RadiatorBlockEntity.cooling(slice.hot.getFluidInTank(0), slice.hot.kelvin());
                var change = PhaseChange.transfer(fluid, pass.kelvin(), FluidState.pascal(fluid));
                int possible = change.batches(Math.min(available, fluid.getAmount()));
                int batches = change.fitting(possible, slice.cold, pass.shift().kelvin(), pass.shift().quality());
                if (batches == 0) {
                    if (possible > 0 && flow == 0) status = "output_full";
                    if (available < change.consumed() && fluid.getAmount() >= change.consumed())
                        unconverted = Math.max(unconverted, available);
                    continue;
                }
                int taken = batches * change.consumed();
                slice.cold.fillAt(change.output(batches), pass.shift().kelvin(), pass.shift().quality(), FluidAction.EXECUTE);
                slice.hot.drain(taken, FluidAction.EXECUTE);
                flow += taken;
                available -= taken;
                if (available < change.consumed() && slice.hot.getFluidAmount() >= change.consumed())
                    unconverted = Math.max(unconverted, available);
                status = "running";
            }
            credit = Math.min(unconverted, available);
        }
        if (activeFans == 0 || getBlockState().getValue(CLOSED)) credit = 0;
        if (credit != previousCredit) setChanged();
        if (!previousStatus.equals(status) || previousPeak != peakRpm || previousActive != activeFans || previousFlow != flow || flow > 0 && level.getGameTime() % 20 == 0) sendData();
    }

    /** Every slice's hot and cold tank, from the bank's front slice only, so a link reads the whole bank as one machine. */
    public List<ThermalFluidTank> bankTanks() {
        if (owner() != this || !live()) return List.of();
        return members.stream().flatMap(slice -> java.util.stream.Stream.of(slice.hot, slice.cold)).toList();
    }

    public IFluidHandler port(boolean inlet) {
        var root = owner();
        if (root == null || (inlet ? index != 0 : index != length-1) || !root.live()) return null;
        int version = epoch;
        return new IFluidHandler() {
            private boolean valid() { return epoch == version && root.live(); }
            private ThermalFluidTank tank(int i) {
                if (!valid() || i < 0 || i >= length) return null;
                var slice = root.members.get(i);
                return inlet ? slice.hot : slice.cold;
            }
            @Override public int getTanks() { return valid() ? length : 0; }
            @Override public FluidStack getFluidInTank(int i) {
                var tank = tank(i); return tank == null ? FluidStack.EMPTY : tank.getFluidInTank(0).copy();
            }
            @Override public int getTankCapacity(int i) { var tank = tank(i); return tank == null ? 0 : tank.getCapacity(); }
            @Override public boolean isFluidValid(int i, FluidStack stack) {
                var tank = tank(i); return inlet && tank != null && tank.isFluidValid(0, stack);
            }
            @Override public int fill(FluidStack stack, FluidAction action) {
                if (!inlet || !valid()) return 0;
                int accepted = 0;
                for (var slice : root.members) {
                    var portion = net.createkombinat.mixture.MixtureHelper.remainder(stack, accepted);
                    accepted += slice.hot.fill(portion, action);
                    if (accepted == stack.getAmount()) break;
                }
                return accepted;
            }
            @Override public FluidStack drain(FluidStack stack, FluidAction action) {
                if (!inlet && valid()) for (var slice : root.members) {
                    var drained = slice.cold.drain(stack, action);
                    if (!drained.isEmpty()) return drained;
                }
                return FluidStack.EMPTY;
            }
            @Override public FluidStack drain(int max, FluidAction action) {
                if (!inlet && valid()) for (var slice : root.members) {
                    var drained = slice.cold.drain(max, action);
                    if (!drained.isEmpty()) return drained;
                }
                return FluidStack.EMPTY;
            }
        };
    }

    @Override public boolean addToGoggleTooltip(List<Component> lines, boolean shift) { return true; }

    @Override public GoggleSpec.Readout readout() {
        var root = owner();
        if (root == null) return GoggleSpec.unformed();
        boolean running = root.status.equals("running");
        var shown = root.cold.isEmpty() ? root.hot.getFluid() : root.cold.getFluid();
        var tanks = List.of(GoggleSpec.slot("hot", root.hot.getFluid(), root.hot.getCapacity()), GoggleSpec.slot("cold", root.cold.getFluid(), root.cold.getCapacity()));
        return GoggleSpec.readout(running, root.status, GoggleSpec.why(root.status, KEY), running ? GoggleSpec.text("job.air_cooling") : null, -1, tanks, GoggleSpec.kelvinOf(shown), GoggleSpec.pascalOf(shown),
            GoggleSpec.text("fans", root.activeFans, root.length / BAY_LENGTH, Math.round(root.peakRpm)), null).shown(GoggleSpec.text("rate.cooler", String.format(Locale.ROOT, "%.1f", root.flow / 5d)), null);
    }
    public void suppressDrop() { skipDrop = true; }
    public ItemStack droppedKit() {
        if (skipDrop) return ItemStack.EMPTY;
        var stack = CEForcedDraftCooler.COOLER.toStack();
        if (!hot.isEmpty() || !cold.isEmpty()) {
            CompoundTag buffers = new CompoundTag();
            writeBuffers(buffers, level.registryAccess());
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(buffers));
        }
        return stack;
    }
    public void loadFromItem(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data != null) readBuffers(data.copyTag(), level.registryAccess());
    }
    private void writeBuffers(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.put("Hot", hot.writeToNBT(lookup, new CompoundTag()));
        tag.put("Cold", cold.writeToNBT(lookup, new CompoundTag()));
    }
    private void readBuffers(CompoundTag tag, HolderLookup.Provider lookup) {
        hot.readFromNBT(lookup, tag.getCompound("Hot"));
        cold.readFromNBT(lookup, tag.getCompound("Cold"));
    }
    @Override protected void write(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.write(tag, lookup, packet);
        if (packet) {
            tag.putInt("Index", index); tag.putInt("Length", length); tag.putFloat("PeakRPM", peakRpm); tag.putInt("ActiveFans", activeFans);
            tag.putString("Status", status); tag.putInt("Flow", flow);
        } else {
            writeBuffers(tag, lookup);
            tag.putInt("Credit", credit);
        }
    }
    @Override protected void read(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.read(tag, lookup, packet);
        if (packet) {
            index = tag.getInt("Index"); length = tag.getInt("Length"); peakRpm = tag.getFloat("PeakRPM"); activeFans = tag.getInt("ActiveFans");
            status = tag.getString("Status"); flow = tag.getInt("Flow");
        } else {
            readBuffers(tag, lookup);
            credit = Math.max(0, tag.getInt("Credit"));
            recheck = true;
        }
    }
}

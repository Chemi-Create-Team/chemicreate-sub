package net.createkombinat.narrow;

import java.util.List;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

public class NarrowBE extends KineticBlockEntity {
    private final int[] masks = new int[8];
    private final int[] corners = new int[8];
    private final int[] autoStraight = new int[8];
    private final boolean[] pumps = new boolean[8];
    private final boolean[] reversals = new boolean[8];
    public final FluidTank[] tanks = new FluidTank[8];
    // Short-lived client hints. A suction pass can fill and empty a cell in the same tick.
    private final FluidStack[] moving = new FluidStack[8];
    private final long[] flowUntil = new long[8];
    private final long[] outletUntil = new long[8];
    private final int[] outlets = new int[8];
    private boolean fluidChanged;
    private boolean loading;
    final NarrowBlock.ShapeCache shapes = new NarrowBlock.ShapeCache();

    public NarrowBE(BlockPos pos, BlockState state) {
        super(NarrowRegistry.ENTITY.get(), pos, state);
        for (int i = 0; i < tanks.length; i++) {
            groups[i] = i;
            int slot = i;
            tanks[i] = new FluidTank(250) {
                @Override public int fill(FluidStack resource, FluidAction action) {
                    int accepted = super.fill(resource, action);
                    if (accepted > 0 && action.execute() && !loading && level != null && !level.isClientSide) {
                        moving[slot] = getFluid().copyWithAmount(1);
                        flowUntil[slot] = level.getGameTime() + 8;
                    }
                    return accepted;
                }

                @Override protected void onContentsChanged() {
                    if (loading) return;
                    fluidChanged = true;
                    setChanged();
                }

                @Override public void setFluid(FluidStack stack) {
                    if (FluidStack.matches(getFluid(), stack)) return;
                    super.setFluid(stack);
                    onContentsChanged();
                }
            };
        }
    }

    static final int CELLS = 8;
    private final boolean[] legacy = new boolean[CELLS];
    private final int[] groups = new int[CELLS];
    public int group(int slot) { return groups[slot]; }

    boolean cycleGroups() {
        var patterns = new java.util.ArrayList<int[]>();
        partitions(0, new int[CELLS], patterns);
        for (int i = 0; i < patterns.size(); i++) {
            if (!java.util.Arrays.equals(groups, patterns.get(i))) continue;
            if (patterns.size() == 1) return false;
            System.arraycopy(patterns.get((i+1)%patterns.size()),0,groups,0,CELLS);
            topologyChanged();
            return true;
        }
        return false;
    }

    private void partitions(int slot, int[] pattern, List<int[]> result) {
        if (slot == CELLS) {
            result.add(pattern.clone());
            return;
        }
        pattern[slot] = slot;
        partitions(slot+1,pattern,result);
        if (!occupied(slot) || pump(slot)) return;
        for (int i = 0; i < slot; i++) {
            if (!occupied(i) || pump(i) || pattern[i] != i) continue;
            pattern[slot] = i;
            partitions(slot+1,pattern,result);
        }
    }

    private void disconnect(int i) {
        int old = groups[i], root = -1;
        groups[i] = i;
        for (int j = 0; j < CELLS; j++) {
            if (j == i || groups[j] != old) continue;
            if (root < 0) root = j;
            groups[j] = root;
        }
    }

    public boolean driven() {
        for (int i = 0; i < CELLS; i++) if (occupied(i) && pump(i)) return true;
        return false;
    }

    public boolean occupied(int i) { return masks[i] != 0; }
    public boolean pump(int i) { return pumps[i]; }
    public boolean reversed(int i) { return reversals[i]; }
    public int mask(int i) { return masks[i]; }
    public int corner(int i) { return corners[i]; }

    public static int bit(Direction face) { return 1 << face.ordinal(); }

    public static int straight(Direction.Axis axis) {
        return bit(Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE))
            | bit(Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE));
    }

    public static int axisBit(Direction.Axis axis) {
        return switch (axis) {
            case X -> 1;
            case Y -> 2;
            case Z -> 4;
        };
    }

    public static boolean matches(int first, int second, Direction face) {
        return ((first ^ second) & (7 ^ axisBit(face.getAxis()))) == 0;
    }

    public static boolean outer(int corner, Direction face) {
        return ((corner & axisBit(face.getAxis())) != 0) == (face.getAxisDirection() == Direction.AxisDirection.POSITIVE);
    }

    public boolean boundary(int slot, Direction face) {
        return (mask(slot) & bit(face)) != 0 && (pump(slot) || legacy[slot] || outer(corner(slot),face));
    }

    public int length(int slot, Direction face) {
        return boundary(slot,face) && !outer(corner(slot),face) ? 12 : 4;
    }

    private static int cells(int corner, int mask, boolean full) {
        int occupied = 1 << corner;
        if (full) for (Direction face : Direction.values())
            if ((mask & bit(face)) != 0 && !outer(corner,face))
                occupied |= 1 << (corner ^ axisBit(face.getAxis()));
        return occupied;
    }

    public int cells(int slot) {
        return occupied(slot) ? cells(corner(slot),mask(slot),pump(slot) || legacy[slot]) : 0;
    }

    private boolean valid(int i, int corner, int mask, boolean pump) {
        if (i < 0 || i >= masks.length || corner < 0 || corner > 7 || mask <= 0 || mask >= 64) return false;
        if (pump && mask != straight(Direction.Axis.X) && mask != straight(Direction.Axis.Y) && mask != straight(Direction.Axis.Z)) return false;
        int cells = cells(corner,mask,pump || legacy[i]);
        for (int j = 0; j < masks.length; j++) {
            if (j == i || !occupied(j)) continue;
            if ((cells & cells(j)) == 0) continue;
            if (!legacy[i] || !(legacy[j] || pump(j))) return false;
            // Historic overlapping runs retain their original face-port exclusivity.
            for (Direction face : Direction.values())
                if ((mask & mask(j) & bit(face)) != 0 && matches(corner,corner(j),face)) return false;
        }
        return true;
    }

    public boolean canInstall(int i, int corner, int mask, boolean pump) {
        return i >= 0 && i < masks.length && !occupied(i) && valid(i, corner, mask, pump);
    }

    public boolean install(int i, int corner, int mask, boolean pump) {
        return install(i,corner,mask,pump,null);
    }

    boolean install(int i, int corner, int mask, boolean pump, Direction preferred) {
        if (!canInstall(i, corner, mask, pump)) return false;
        corners[i] = corner;
        masks[i] = mask;
        pumps[i] = pump;
        autoStraight[i] = !pump && isStraight(mask) ? mask : 0;
        if (preferred!=null && autoStraight[i]!=0 && level!=null && !level.isClientSide)
            masks[i] = automaticMask(i,bit(preferred));
        reversals[i] = false;
        topologyChanged();
        return true;
    }

    public void cycle(int i) {
        if (i < 0 || i >= masks.length || !occupied(i)) return;
        if (pump(i)) {
            reversals[i] = !reversals[i];
            topologyChanged();
            return;
        }
        int next = masks[i];
        do {
            next = next % 63 + 1;
        } while (next != masks[i] && !valid(i, corners[i], next, false));
        if (next != masks[i]) {
            masks[i] = next;
            autoStraight[i] = 0;
            topologyChanged();
        }
    }

    public ItemStack laneItem(int i, boolean contents) {
        if (!occupied(i)) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(pump(i) ? NarrowRegistry.PUMP.get() : NarrowRegistry.PIPE.get());
        if (contents && !tanks[i].isEmpty() && level != null) {
            CompoundTag tag = new CompoundTag();
            tag.put("NarrowFluid", tanks[i].getFluid().save(level.registryAccess()));
            CustomData.set(DataComponents.CUSTOM_DATA, stack, tag);
        }
        return stack;
    }

    public void restoreContents(int i, ItemStack stack) {
        if (level == null) return;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return;
        FluidStack fluid = FluidStack.parseOptional(level.registryAccess(), data.copyTag().getCompound("NarrowFluid"));
        if (!fluid.isEmpty()) tanks[i].fill(fluid, net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
    }

    public ItemStack removeLane(int i) {
        ItemStack stack = laneItem(i, true);
        if (stack.isEmpty()) return stack;
        disconnect(i);
        moving[i] = null;
        outlets[i] = 0;
        masks[i] = 0;
        autoStraight[i] = 0;
        corners[i] = 0;
        pumps[i] = false;
        legacy[i] = false;
        reversals[i] = false;
        tanks[i].setFluid(FluidStack.EMPTY);
        topologyChanged();
        return stack;
    }

    private static boolean isStraight(int mask) {
        for (Direction.Axis axis : Direction.Axis.values())
            if (mask == straight(axis)) return true;
        return false;
    }

    private boolean reciprocal(int slot, Direction face, boolean straightOnly) {
        if (outer(corner(slot),face)) {
            BlockPos pos = worldPosition.relative(face);
            if (!level.hasChunkAt(pos)) return false;
            if (!(level.getBlockEntity(pos) instanceof NarrowBE other)) return false;
            int peer = NarrowFlow.peer(other,corner(slot),face);
            return peer>=0 && (!straightOnly || other.straightPort(peer,face.getOpposite()));
        }
        int adjacent = corner(slot) ^ axisBit(face.getAxis());
        for (int j=0;j<CELLS;j++)
            if (occupied(j) && corner(j)==adjacent && !boundary(j,face.getOpposite())
                && NarrowFlow.open(this,j,face.getOpposite())
                && (!straightOnly || straightPort(j,face.getOpposite()))) return true;
        return false;
    }

    private boolean straightPort(int slot, Direction face) {
        return (autoStraight[slot]!=0 ? autoStraight[slot] : mask(slot)) == straight(face.getAxis());
    }

    private boolean connectedLeg(int slot, Direction face) {
        if (reciprocal(slot,face,false)) return true;
        if (!outer(corner(slot),face)) return false;
        BlockPos pos = worldPosition.relative(face);
        if (!level.hasChunkAt(pos) || level.getBlockEntity(pos) instanceof NarrowBE) return false;
        if (level.getBlockEntity(pos) instanceof net.createkombinat.block.entity.ElectrolysisCellBlockEntity) return true;
        for (int j=0;j<CELLS;j++)
            if (j!=slot && occupied(j) && boundary(j,face)) return false;
        return level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK,pos,face.getOpposite())!=null;
    }

    private int automaticMask(int slot, int preferred) {
        int base = autoStraight[slot];
        int legs = 0, side = 0, outside = 0;
        for (Direction face : Direction.values()) {
            int bit = bit(face);
            if ((base & bit)!=0) {
                if (connectedLeg(slot,face)) legs |= bit;
                if (outer(corner(slot),face)) outside = bit;
            } else if (reciprocal(slot,face,true)) {
                side |= bit;
            }
        }
        if (side==0) return base;
        if (legs!=0) return legs | side;
        int retained = masks[slot] & base;
        if (Integer.bitCount(retained)==1) return retained | side;
        return side | (preferred!=0 ? preferred : outside);
    }

    private long packedMasks() {
        long packed = 0;
        for (int mask : masks) packed = (packed << 6) | mask;
        return packed;
    }

    private boolean refreshAutomaticMasks() {
        long before = packedMasks();
        for (int pass=0;pass<CELLS;pass++) {
            boolean updated = false;
            for (int i=0;i<CELLS;i++) {
                if (autoStraight[i]==0 || pump(i) || legacy[i]) continue;
                int next = automaticMask(i,0);
                if (next==masks[i]) continue;
                masks[i] = next;
                updated = true;
            }
            if (!updated) break;
        }
        return before != packedMasks();
    }

    void neighborTopologyChanged() {
        if (level!=null && !level.isClientSide && refreshAutomaticMasks()) publishTopology();
    }

    private void topologyChanged() {
        setChanged();
        if (level == null || level.isClientSide) return;
        refreshAutomaticMasks();
        publishTopology();
    }

    private void publishTopology() {
        setChanged();
        NarrowDrive.refresh(level,worldPosition);
        level.invalidateCapabilities(worldPosition);
        level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        sendData();
    }

    @Override public void initialize() {
        super.initialize();
        if (driven()) NarrowDrive.refresh(level,worldPosition);
    }

    @Override public void tick() {
        super.tick();
        if (level == null) return;
        if (level.isClientSide) {
            NarrowRenderer.particles(this);
            return;
        }
        NarrowFlow.tick(this);
        if (fluidChanged) {
            fluidChanged = false;
            sendData();
        }
    }

    void pressurize(int slot, Direction face, long time) {
        if (time >= outletUntil[slot]) outlets[slot] = 0;
        if ((outlets[slot] & bit(face)) == 0 || time + 4 >= outletUntil[slot]) {
            outlets[slot] |= bit(face);
            outletUntil[slot] = time + 16;
            fluidChanged = true;
        }
    }

    FluidStack flowing(int slot) {
        return moving[slot] != null && level.getGameTime() < flowUntil[slot] ? moving[slot] : FluidStack.EMPTY;
    }

    int outlets(int slot) {
        return level.getGameTime() < outletUntil[slot] ? outlets[slot] & mask(slot) : 0;
    }

    boolean describeLane(int slot, List<Component> lines, boolean shift) {
        if (slot < 0 || !occupied(slot)) return false;
        var fluid = tanks[slot].isEmpty() ? flowing(slot) : tanks[slot].getFluid();
        if (fluid.isEmpty()) return false;
        net.createkombinat.transport.PipeMaterial.STAINLESS.describe(lines,fluid,shift);
        return true;
    }

    @Override public boolean addToGoggleTooltip(List<Component> lines, boolean shift) {
        return level != null && level.isClientSide && describeLane(NarrowRenderer.selected(this),lines,shift);
    }

    @Override protected void write(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.write(tag, lookup, packet);
        tag.putIntArray("CellGroups",groups.clone());
        tag.putBoolean("HalfCells",true);
        for (int i = 0; i < masks.length; i++) {
            if (!occupied(i)) continue;
            CompoundTag lane = new CompoundTag();
            lane.putInt("Mask", masks[i]);
            lane.putInt("Corner", corners[i]);
            lane.putInt("AutoStraight", autoStraight[i]);
            lane.putBoolean("Pump", pumps[i]);
            lane.putBoolean("Legacy",legacy[i]);
            lane.putBoolean("Reversed", reversals[i]);
            lane.put("Tank", tanks[i].writeToNBT(lookup, new CompoundTag()));
            if (packet && level != null) {
                if (!flowing(i).isEmpty()) {
                    lane.putBoolean("Flow",true);
                    if (tanks[i].isEmpty()) lane.put("Transit",moving[i].save(lookup));
                }
                if (outlets(i) != 0) lane.putInt("Outlets",outlets(i));
            }
            tag.put("Lane" + i, lane);
        }
    }

    @Override protected void read(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.read(tag, lookup, packet);
        loading = true;
        for (int i = 0; i < masks.length; i++) {
            CompoundTag lane = tag.getCompound("Lane" + i);
            masks[i] = lane.getInt("Mask") & 63;
            corners[i] = lane.getInt("Corner") & 7;
            pumps[i] = lane.getBoolean("Pump");
            legacy[i] = lane.getBoolean("Legacy");
            int base = lane.contains("AutoStraight") ? lane.getInt("AutoStraight") : masks[i];
            autoStraight[i] = !pumps[i] && !legacy[i] && isStraight(base) ? base : 0;
            groups[i] = i;
            reversals[i] = lane.getBoolean("Reversed");
            tanks[i].setFluid(FluidStack.EMPTY);
            if (occupied(i)) tanks[i].readFromNBT(lookup, lane.getCompound("Tank"));
            moving[i] = null;
            outlets[i] = 0;
            if (packet && level != null && occupied(i)) {
                long now = level.getGameTime();
                if (lane.getBoolean("Flow")) {
                    moving[i] = tanks[i].isEmpty() ? FluidStack.parseOptional(lookup,lane.getCompound("Transit"))
                        : tanks[i].getFluid().copyWithAmount(1);
                    flowUntil[i] = now + 8;
                }
                outlets[i] = lane.getInt("Outlets");
                outletUntil[i] = now + 16;
            }
        }
        if (tag.getBoolean("HalfCells")) {
            int[] saved = tag.getIntArray("CellGroups");
            if (saved.length == CELLS) {
                boolean valid = true;
                for (int i=0;i<CELLS;i++) {
                    int root = saved[i];
                    if (root == i) continue;
                    if (root < 0 || root > i || saved[root] != root || !occupied(i)
                        || !occupied(root) || pump(i) || pump(root)) valid = false;
                }
                if (valid) System.arraycopy(saved,0,groups,0,CELLS);
            }
        } else {
            java.util.Arrays.fill(autoStraight,0);
            migrate(tag);
        }
        loading = false;
        fluidChanged = false;
    }

    private void migrate(CompoundTag tag) {
        int oldGroups = tag.contains("Groups") ? tag.getInt("Groups") : 0xe4;
        int[] footprints = new int[4];
        for (int i = 0; i < 4; i++) {
            if (!occupied(i)) continue;
            footprints[i] = cells(corner(i),mask(i),true);
            int root = oldGroups >> (2*i) & 3;
            if (root <= i && occupied(root) && !pump(i) && !pump(root) && (oldGroups >> (2*root) & 3) == root)
                groups[i] = root;
        }
        // Old arms could pass through another lane's cell. Preserve those layouts in place.
        int original = 0;
        for (int i=0;i<4;i++) if (occupied(i)) original |= 1<<i;
        for (int i = 0; i < 4; i++) {
            if ((original & 1<<i)==0 || pump(i)) continue;
            for (int j=0;j<4;j++)
                if (j != i && (footprints[i] & footprints[j]) != 0) legacy[i] = true;
            if (legacy[i]) continue;
            for (Direction face : Direction.values()) {
                if ((mask(i) & bit(face)) == 0 || outer(corner(i),face)) continue;
                int j = 0;
                while (occupied(j)) j++;
                corners[j] = corner(i) ^ axisBit(face.getAxis());
                masks[j] = bit(face) | bit(face.getOpposite());
                // Keep the original buffer on the original cell, preserving its full capacity.
            }
        }
    }
}

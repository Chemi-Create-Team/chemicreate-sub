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
    private final int[] masks = new int[4];
    private final int[] corners = new int[4];
    private final boolean[] pumps = new boolean[4];
    private final boolean[] reversals = new boolean[4];
    public final FluidTank[] tanks = new FluidTank[4];
    private boolean fluidChanged;
    private boolean loading;

    public NarrowBE(BlockPos pos, BlockState state) {
        super(NarrowRegistry.ENTITY.get(), pos, state);
        for (int i = 0; i < tanks.length; i++) {
            tanks[i] = new FluidTank(250) {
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

    // Two bits per slot store the lowest slot number in its connected group.
    static final int SEPARATE = 0xe4;
    private int groups = SEPARATE;
    private static int group(int pattern, int slot) { return pattern >> (slot*2) & 3; }
    public int group(int slot) { return group(groups,slot); }

    private boolean legal(int pattern) {
        for (int i=0;i<4;i++) {
            int root=group(pattern,i);
            if (root==i) continue;
            if (root>i || group(pattern,root)!=root || !occupied(i) || !occupied(root) || pump(i) || pump(root)) return false;
        }
        return true;
    }

    boolean cycleGroups() {
        int next = groups;
        do { next = (next+1)&255; } while (!legal(next));
        if (next==groups) return false;
        groups=next;
        topologyChanged();
        return true;
    }

    private void disconnect(int i) {
        int old=groups;
        int root=-1;
        for (int j=0;j<4;j++) if (group(old,j)==group(old,i)) {
            if (i!=j && root<0) root=j;
            groups=(groups & ~(3<<(2*j))) | ((i==j?i:root)<<(2*j));
        }
    }

    public boolean driven() {
        for (int i = 0; i < 4; i++) if (occupied(i) && pump(i)) return true;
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

    private boolean valid(int i, int corner, int mask, boolean pump) {
        if (i < 0 || i >= masks.length || corner < 0 || corner > 7 || mask <= 0 || mask >= 64) return false;
        if (pump && mask == straight(getBlockState().getValue(NarrowBlock.AXIS))) return false;
        if (pump && mask != straight(Direction.Axis.X) && mask != straight(Direction.Axis.Y) && mask != straight(Direction.Axis.Z)) return false;
        for (int j = 0; j < masks.length; j++) {
            if (j == i || !occupied(j)) continue;
            if (corners[j] == corner) return false;
            for (Direction face : Direction.values()) {
                if ((mask & masks[j] & bit(face)) != 0 && matches(corner, corners[j], face)) return false;
            }
        }
        return true;
    }

    public boolean canInstall(int i, int corner, int mask, boolean pump) {
        return i >= 0 && i < masks.length && !occupied(i) && valid(i, corner, mask, pump);
    }

    public boolean install(int i, int corner, int mask, boolean pump) {
        if (!canInstall(i, corner, mask, pump)) return false;
        corners[i] = corner;
        masks[i] = mask;
        boolean attach = pump && !driven();
        pumps[i] = pump;
        if (attach && level != null && !level.isClientSide) attachKinetics();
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
        } while (!valid(i, corners[i], next, false));
        if (next != masks[i]) {
            masks[i] = next;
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
        if (pump(i) && level != null && !level.isClientSide) {
            boolean last = true;
            for (int j=0;j<4;j++) if (j!=i && pump(j)) last=false;
            if (last) detachKinetics();
        }
        disconnect(i);
        masks[i] = 0;
        corners[i] = 0;
        pumps[i] = false;
        reversals[i] = false;
        tanks[i].setFluid(FluidStack.EMPTY);
        topologyChanged();
        return stack;
    }

    private void topologyChanged() {
        setChanged();
        if (level == null || level.isClientSide) return;
        level.invalidateCapabilities(worldPosition);
        level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        sendData();
    }

    @Override public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        NarrowFlow.tick(this);
        if (fluidChanged) {
            fluidChanged = false;
            sendData();
        }
    }

    @Override public boolean addToGoggleTooltip(List<Component> lines, boolean shift) {
        super.addToGoggleTooltip(lines, shift);
        int selected = level!=null && level.isClientSide ? NarrowRenderer.selected(this) : -1;
        for (int i = 0; i < masks.length; i++) {
            if (!occupied(i)) continue;
            if (!shift && selected>=0 && selected!=i) continue;
            Component name = laneItem(i, false).getHoverName();
            var faces = Component.empty();
            for (Direction face : Direction.values()) {
                if ((mask(i) & bit(face)) == 0) continue;
                if (!faces.getSiblings().isEmpty()) faces.append(" / ");
                faces.append(directionName(face));
            }
            lines.add(Component.literal(" "+(i+1)+" ["+(char)(65+group(i))+"] ").append(name).append(" ").append(faces));
            if (pump(i)) {
                boolean positive = (getSpeed() >= 0) != reversed(i);
                for (Direction face : Direction.values()) {
                    if ((mask(i) & bit(face)) != 0 && (face.getAxisDirection() == Direction.AxisDirection.POSITIVE) == positive) {
                        lines.add(Component.literal("  → ").append(directionName(face)));
                    }
                }
            }
            var fluid = tanks[i].getFluid();
            var amount = Component.literal("  " + tanks[i].getFluidAmount() + " / " + tanks[i].getCapacity() + " mB");
            if (!fluid.isEmpty()) amount.append(" ").append(fluid.getHoverName());
            lines.add(amount);
        }
        return true;
    }

    private static Component directionName(Direction face) {
        return Component.translatableWithFallback("direction.create_kombinat." + face.getName(), face.getName());
    }

    @Override protected void write(CompoundTag tag, HolderLookup.Provider lookup, boolean packet) {
        super.write(tag, lookup, packet);
        tag.putInt("Groups",groups);
        for (int i = 0; i < masks.length; i++) {
            if (!occupied(i)) continue;
            CompoundTag lane = new CompoundTag();
            lane.putInt("Mask", masks[i]);
            lane.putInt("Corner", corners[i]);
            lane.putBoolean("Pump", pumps[i]);
            lane.putBoolean("Reversed", reversals[i]);
            lane.put("Tank", tanks[i].writeToNBT(lookup, new CompoundTag()));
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
            reversals[i] = lane.getBoolean("Reversed");
            tanks[i].setFluid(FluidStack.EMPTY);
            if (occupied(i)) tanks[i].readFromNBT(lookup, lane.getCompound("Tank"));
        }
        loading = false;
        int saved=tag.getInt("Groups");
        groups=tag.contains("Groups") && legal(saved) ? saved : SEPARATE;
        fluidChanged = false;
    }
}

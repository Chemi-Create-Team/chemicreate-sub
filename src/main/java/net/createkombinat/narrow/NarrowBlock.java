package net.createkombinat.narrow;

import java.util.ArrayList;
import java.util.List;
import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class NarrowBlock extends KineticBlock implements IBE<NarrowBE> {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.AXIS;

    public NarrowBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.Y));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(AXIS);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction.Axis axis = NarrowItem.placementAxis(context);
        Direction.Axis shaft = axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
        return defaultBlockState().setValue(AXIS, shaft);
    }

    @Override public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        super.neighborChanged(state,level,pos,block,from,moving);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof NarrowBE be) {
            be.neighborTopologyChanged();
            if (be.driven()) NarrowDrive.refresh(level,pos);
        }
    }

    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(state,level,pos,next,moving);
        if (!next.is(this)) NarrowDrive.refresh(level,pos);
    }

    @Override public Direction.Axis getRotationAxis(BlockState state) { return state.getValue(AXIS); }

    @Override public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return false;
    }

    @Override public Class<NarrowBE> getBlockEntityClass() { return NarrowBE.class; }

    @Override public BlockEntityType<? extends NarrowBE> getBlockEntityType() { return NarrowRegistry.ENTITY.get(); }

    private static VoxelShape arm(int corner, Direction face, int length) {
        int x = (corner & 1) == 0 ? 4 : 12;
        int y = (corner & 2) == 0 ? 4 : 12;
        int z = (corner & 4) == 0 ? 4 : 12;
        return box(face == Direction.WEST ? x-length : x-3, face == Direction.DOWN ? y-length : y-3,
            face == Direction.NORTH ? z-length : z-3, face == Direction.EAST ? x+length : x+3,
            face == Direction.UP ? y+length : y+3, face == Direction.SOUTH ? z+length : z+3);
    }

    static final class ShapeCache {
        final int[] keys = new int[NarrowBE.CELLS];
        final VoxelShape[] lanes = new VoxelShape[NarrowBE.CELLS];
        VoxelShape combined;
    }

    private static final Direction[] FACES = Direction.values();

    public static VoxelShape laneShape(NarrowBE be, int i) {
        var cache = be.shapes;
        int key = be.corner(i) | (be.mask(i)<<3) | (be.pump(i)?512:0);
        int exposed = 0;
        for (Direction face : FACES) {
            if (!NarrowFlow.open(be,i,face)) continue;
            if (NarrowFlow.exposed(be,i,face)) exposed |= NarrowBE.bit(face);
            if (be.length(i,face)>4) key |= NarrowBE.bit(face)<<10;
        }
        key |= exposed<<16;
        if (cache.lanes[i]!=null && cache.keys[i]==key) return cache.lanes[i];
        cache.keys[i] = key;
        cache.combined = null;
        return cache.lanes[i] = buildLane(be,i,exposed);
    }

    private static VoxelShape buildLane(NarrowBE be, int i, int exposed) {
        VoxelShape shape = Shapes.empty();
        if (be.pump(i)) {
            int c = be.corner(i);
            int x = (c&1)==0?4:12, y = (c&2)==0?4:12, z = (c&4)==0?4:12;
            boolean alongX = be.mask(i)==NarrowBE.straight(Direction.Axis.X);
            boolean alongY = be.mask(i)==NarrowBE.straight(Direction.Axis.Y);
            boolean alongZ = be.mask(i)==NarrowBE.straight(Direction.Axis.Z);
            return box(alongX?0:x-3.5,alongY?0:y-3.5,alongZ?0:z-3.5,
                alongX?16:x+3.5,alongY?16:y+3.5,alongZ?16:z+3.5);
        }
        for (Direction face : Direction.values()) {
            if (!NarrowFlow.open(be,i,face)) continue;
            int length = be.length(i,face);
            shape = Shapes.or(shape,arm(be.corner(i),face,length));
            if ((exposed & NarrowBE.bit(face))!=0) {
                int c = be.corner(i);
                double x = (c&1)==0?4:12, y = (c&2)==0?4:12, z = (c&4)==0?4:12;
                double end = face.getAxisDirection().getStep()*length;
                double lo = Math.min(end,end-face.getAxisDirection().getStep());
                double hi = Math.max(end,end-face.getAxisDirection().getStep());
                shape = Shapes.or(shape,box(x+(face.getAxis()==Direction.Axis.X?lo:-3.5),
                    y+(face.getAxis()==Direction.Axis.Y?lo:-3.5),z+(face.getAxis()==Direction.Axis.Z?lo:-3.5),
                    x+(face.getAxis()==Direction.Axis.X?hi:3.5),y+(face.getAxis()==Direction.Axis.Y?hi:3.5),
                    z+(face.getAxis()==Direction.Axis.Z?hi:3.5)));
            }
        }
        return shape;
    }

    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (!(level.getBlockEntity(pos) instanceof NarrowBE be)) return Shapes.empty();
        var cache = be.shapes;
        for (int i=0;i<NarrowBE.CELLS;i++) {
            if (be.occupied(i)) laneShape(be,i);
            else if (cache.lanes[i]!=null) {
                cache.lanes[i] = null;
                cache.combined = null;
            }
        }
        if (cache.combined==null) {
            VoxelShape shape = Shapes.empty();
            for (VoxelShape lane : cache.lanes)
                if (lane!=null) shape = Shapes.joinUnoptimized(shape,lane,net.minecraft.world.phys.shapes.BooleanOp.OR);
            cache.combined = shape;
        }
        return cache.combined;
    }

    @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return getShape(state, level, pos, context);
    }

    public static int hitCorner(BlockPos pos, Vec3 location) {
        Vec3 hit = location.subtract(Vec3.atLowerCornerOf(pos));
        return (hit.x >= .5 ? 1 : 0) | (hit.y >= .5 ? 2 : 0) | (hit.z >= .5 ? 4 : 0);
    }

    public static int targeted(NarrowBE be, Vec3 location) {
        Vec3 hit = location.subtract(Vec3.atLowerCornerOf(be.getBlockPos()));
        int best = -1;
        double distance = .001;
        for (int i = 0; i < NarrowBE.CELLS; i++) {
            if (!be.occupied(i)) continue;
            for (AABB bounds : laneShape(be, i).toAabbs()) {
                double dx = Math.max(0, Math.max(bounds.minX - hit.x, hit.x - bounds.maxX));
                double dy = Math.max(0, Math.max(bounds.minY - hit.y, hit.y - bounds.maxY));
                double dz = Math.max(0, Math.max(bounds.minZ - hit.z, hit.z - bounds.maxZ));
                double next = dx * dx + dy * dy + dz * dz;
                if (next < distance || next == distance && best >= 0 && be.corner(i) == hitCorner(be.getBlockPos(),location)) {
                    distance = next;
                    best = i;
                }
            }
        }
        return best;
    }

    @Override public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        if (!(context.getLevel().getBlockEntity(context.getClickedPos()) instanceof NarrowBE be)) return InteractionResult.PASS;
        int i = targeted(be, context.getClickLocation());
        if (i < 0) return InteractionResult.PASS;
        if (!context.getLevel().isClientSide) {
            var hit = context.getClickLocation().subtract(Vec3.atLowerCornerOf(context.getClickedPos()));
            int c = be.corner(i);
            double x = (c&1)==0?.25:.75, y = (c&2)==0?.25:.75, z = (c&4)==0?.25:.75;
            boolean middle = Math.abs(hit.x-x)<=.126 && Math.abs(hit.y-y)<=.126 && Math.abs(hit.z-z)<=.126;
            if (middle && !be.pump(i) && be.cycleGroups()) return InteractionResult.SUCCESS;
            for (var axis : Direction.Axis.values()) {
                if (be.pump(i) || be.mask(i) != NarrowBE.straight(axis)) continue;
                double offset = Math.abs(axis.choose(hit.x-x, hit.y-y, hit.z-z));
                if (offset <= .126 && be.toggleWindow(i)) return InteractionResult.SUCCESS;
                if (offset < .1875 && be.cycleGroups()) return InteractionResult.SUCCESS;
            }
            be.cycle(i);
            if (be.pump(i)) com.simibubi.create.content.equipment.wrench.IWrenchable.playRotateSound(context.getLevel(), context.getClickedPos());
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    @Override public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
            boolean willHarvest, FluidState fluid) {
        if (!(level.getBlockEntity(pos) instanceof NarrowBE be)) return false;
        HitResult target = player.pick(player.blockInteractionRange(), 1, false);
        if (!(target instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos))
            return false;
        int i = targeted(be, hit.getLocation());
        if (i < 0) return false;
        boolean last = true;
        for (int j = 0; j < NarrowBE.CELLS; j++) {
            if (j != i && be.occupied(j)) last = false;
        }
        if (last) return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
        if (!level.isClientSide) {
            ItemStack stack = be.removeLane(i);
            if (!player.isCreative() && willHarvest) popResource(level, pos, stack);
        }
        return false;
    }

    @Override public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (!(level.getBlockEntity(pos) instanceof NarrowBE be)) return InteractionResult.PASS;
        int i = targeted(be, context.getClickLocation());
        if (i < 0) return InteractionResult.PASS;
        if (!level.isClientSide) {
            ItemStack stack = be.removeLane(i);
            Player player = context.getPlayer();
            if (player == null) popResource(level, pos, stack);
            else if (!player.isCreative()) player.getInventory().placeItemBackInInventory(stack);
            boolean empty = true;
            for (int j = 0; j < NarrowBE.CELLS; j++) empty &= !be.occupied(j);
            if (empty) level.destroyBlock(pos, false);
            com.simibubi.create.content.equipment.wrench.IWrenchable.playRemoveSound(context.getLevel(), context.getClickedPos());
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        List<ItemStack> drops = new ArrayList<>();
        if (builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof NarrowBE be) {
            for (int i = 0; i < NarrowBE.CELLS; i++) {
                if (be.occupied(i)) drops.add(be.laneItem(i, true));
            }
        }
        return drops;
    }

    @Override public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        if (target instanceof BlockHitResult hit && level.getBlockEntity(pos) instanceof NarrowBE be) {
            int i = targeted(be, hit.getLocation());
            if (i >= 0) return be.laneItem(i, false);
        }
        return new ItemStack(NarrowRegistry.PIPE.get());
    }
}

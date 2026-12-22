package net.createkombinat.block;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.fluids.FluidTransportBehaviour;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlockEntity;
import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.List;
import net.createkombinat.transport.PipeConnections;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.createkombinat.registry.CETransport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** A single route, represented by the same two open faces used by Create's fluid transport. */
public final class StainlessStraightPipeBlock extends StainlessPipeBlock {
    private static final MapCodec<StainlessStraightPipeBlock> CODEC = simpleCodec(StainlessStraightPipeBlock::new);
    private static final Direction[] SIDES = Direction.values();

    public StainlessStraightPipeBlock(Properties properties) {
        super(properties);
        BlockState state = defaultBlockState();
        for (var property : PROPERTY_BY_DIRECTION.values()) state = state.setValue(property, false);
        registerDefaultState(state);
    }

    @Override protected MapCodec<? extends PipeBlock> codec() { return CODEC; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(BlockStateProperties.AXIS);
    }

    @Override public BlockState getAxisState(Direction.Axis axis) {
        return super.getAxisState(axis).setValue(BlockStateProperties.AXIS, axis);
    }

    public static BlockState route(BlockState state, Direction a, Direction b) {
        for (Direction side : SIDES)
            state = state.setValue(PROPERTY_BY_DIRECTION.get(side), side == a || side == b);
        return state.setValue(BlockStateProperties.AXIS, a.getAxis());
    }

    public static boolean opens(BlockState state, Direction side) {
        return state.getValue(PROPERTY_BY_DIRECTION.get(side));
    }

    private List<Direction> candidates(BlockAndTintGetter world, BlockPos pos) {
        List<Direction> sides = new ArrayList<>(6);
        for (Direction side : SIDES) {
            BlockPos next = pos.relative(side);
            if (world instanceof Level level && !level.hasChunkAt(next)) continue;
            if (canConnectTo(world, next, world.getBlockState(next), side)) sides.add(side);
        }
        return sides;
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var pos = context.getClickedPos();
        var level = context.getLevel();
        Direction face = context.getClickedFace().getOpposite();
        var sides = candidates(level, pos);
        if (level.getBlockState(pos.relative(face)).is(this) && !sides.contains(face)
            && !PipeConnections.isClosed(level, pos, face)) sides.add(0, face);
        // A floor click beside a pipe can start a bend or a new selectable branch.
        // Prefer existing open connections so a parallel run keeps its direction.
        if (sides.isEmpty()) {
            for (Direction side : SIDES) {
                if (!level.hasChunkAt(pos.relative(side)) || !level.getBlockState(pos.relative(side)).is(this)
                        || PipeConnections.isClosed(level, pos, side)) continue;
                sides.add(side);
                break;
            }
        }
        return choose(getAxisState(face.getAxis()), sides, face)
            .setValue(BlockStateProperties.WATERLOGGED, level.getFluidState(pos).getType() == net.minecraft.world.level.material.Fluids.WATER);
    }

    @Override public BlockState updateBlockState(BlockState state, Direction preferred, Direction ignored, BlockAndTintGetter world, BlockPos pos) {
        return PipeConnections.apply(world, pos, choose(state, candidates(world, pos), preferred));
    }

    private BlockState choose(BlockState state, List<Direction> sides, Direction preferred) {
        if (sides.isEmpty()) return state;
        if (sides.size() == 1) {
            Direction only = sides.getFirst();
            return route(state, only, only.getOpposite());
        }
        Direction first = null;
        for (Direction side : sides) {
            if (!opens(state, side)) continue;
            if (first != null) return state;
            first = side;
        }
        if (first == null) first = sides.contains(preferred) ? preferred : sides.getFirst();
        Direction second = sides.contains(first.getOpposite()) ? first.getOpposite() : sides.get(first == sides.getFirst() ? 1 : 0);
        return route(state, first, second);
    }

    @Override public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        if (tryRemoveBracket(context)) return InteractionResult.SUCCESS;
        Level world = context.getLevel();
        if (world.isClientSide) return InteractionResult.SUCCESS;
        BlockPos pos = context.getClickedPos();
        var sides = candidates(world, pos);
        if (sides.size() < 2) return InteractionResult.SUCCESS;
        var pairs = new ArrayList<BlockState>();
        int current = -1;
        for (int i = 0; i < sides.size(); i++) {
            for (int j = i + 1; j < sides.size(); j++) {
                Direction a = sides.get(i), b = sides.get(j);
                if (opens(state, a) && opens(state, b)) current = pairs.size();
                pairs.add(route(state, a, b));
            }
        }
        if (pairs.size() == 1 && current == 0) return InteractionResult.SUCCESS;
        var next = pairs.get((current + 1) % pairs.size());
        FluidTransportBehaviour.cacheFlows(world, pos);
        world.setBlockAndUpdate(pos, next);
        FluidTransportBehaviour.loadFlows(world, pos);
        IWrenchable.playRotateSound(world, pos);
        return InteractionResult.SUCCESS;
    }

    /** No casing: the pipe stays a straight pipe. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        return new ItemStack(CETransport.STAINLESS_STRAIGHT_PIPE.get());
    }

    @Override
    public BlockEntityType<? extends FluidPipeBlockEntity> getBlockEntityType() {
        return CETransport.STAINLESS_STRAIGHT_PIPE_ENTITY.get();
    }

    /** Old saves contain only axis and waterlogged; initialize their two faces once. */
    public static final class Entity extends FluidPipeBlockEntity {
        public Entity(BlockPos pos, BlockState state) {
            super(CETransport.STAINLESS_STRAIGHT_PIPE_ENTITY.get(), pos, state);
        }

        @Override public void initialize() {
            super.initialize();
            var state = getBlockState();
            if (level == null || level.isClientSide || !(state.getBlock() instanceof StainlessStraightPipeBlock)) return;
            for (Direction side : SIDES) if (opens(state, side)) return;
            Direction end = Direction.fromAxisAndDirection(state.getValue(BlockStateProperties.AXIS), Direction.AxisDirection.POSITIVE);
            level.setBlockAndUpdate(worldPosition, PipeConnections.apply(level, worldPosition, route(state, end, end.getOpposite())));
        }
    }
}

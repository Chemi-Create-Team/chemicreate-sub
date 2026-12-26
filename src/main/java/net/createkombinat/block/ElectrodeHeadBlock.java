package net.createkombinat.block;

import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.device.ElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.NodeConfigurator;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import com.simibubi.create.foundation.item.ItemHelper;
import java.util.ArrayList;
import java.util.Map;
import net.createkombinat.block.entity.ElectrodeHeadBlockEntity;
import net.createkombinat.block.entity.ElectrolysisControllerBlockEntity;
import net.createkombinat.compat.electro.ElectroDevices;
import net.createkombinat.compat.electro.ElectrolysisCellDevice;
import net.createkombinat.registry.CEElectrolysis;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class ElectrodeHeadBlock extends Block implements IBE<ElectrodeHeadBlockEntity>, IWrenchable, ElectricalDeviceBlock<ElectrolysisCellDevice> {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;

    private static final NodeConfigurator NODES = new NodeConfigurator.Builder().add(-1, 8, 8).add(17, 8, 8).simple(Direction.NORTH);

    public static Direction endFace(BlockState state) {
        return state.getValue(AXIS) == Direction.Axis.X ? Direction.WEST : Direction.NORTH;
    }

    public static double lift(float position) { return 11.5 * (1 - position); }

    private static final net.minecraft.world.phys.shapes.VoxelShape BODY = box(0, 2, 0, 16, 16, 16);
    private static final net.minecraft.world.phys.shapes.VoxelShape X = net.minecraft.world.phys.shapes.Shapes.or(
        BODY, box(6, 6, -2, 10, 10, 0), box(6, 6, 16, 10, 10, 18));
    private static final net.minecraft.world.phys.shapes.VoxelShape Z = net.minecraft.world.phys.shapes.Shapes.or(
        BODY, box(-2, 6, 6, 0, 10, 10), box(16, 6, 6, 18, 10, 10));

    @Override protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) {
        return state.getValue(AXIS) == Direction.Axis.X ? X : Z;
    }

    @Override public SimulatedDeviceType<ElectrolysisCellDevice> getDevice() { return ElectroDevices.ELECTROLYZER.get(); }
    @Override public Map<Integer, Vec3> getNodePositions(Level level, BlockPos pos, BlockState state) {
        var face = endFace(state);
        return Map.of(0, NODES.getNodePos(face, 0), 1, NODES.getNodePos(face, 1));
    }
    @Override public Vec3 getNodePosition(Level level, BlockPos pos, BlockState state, int node) {
        return NODES.getNodePos(endFace(state), node);
    }

    @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        InfrastructureSavedData.load(level).registerOrUpdateNodes(pos, new ArrayList<>(getNodePositions(level, pos, state).keySet()));
        super.tick(state, level, pos, random);
    }

    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (level instanceof ServerLevel server) {
            var circuit = InfrastructureSavedData.load(server);
            for (var node : circuit.getNodesAt(pos)) for (var connection : circuit.getConnections(node)) {
                if (player.isCreative()) circuit.removeConnectionNoDrops(connection);else circuit.removeConnection(connection);
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        removeWiresByPlayer(context.getPlayer(), context.getLevel(), context.getClickedPos());
        return IWrenchable.super.onSneakWrenched(state, context);
    }

    /** A comparator reads how full the electrode racks are: 15 fully loaded, 0 with none left. */
    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        var owner = level.getBlockEntity(pos) instanceof ElectrolysisControllerBlockEntity part ? part.master() : null;
        return owner == null || owner.plateCapacity() == 0 ? 0 : (owner.totalPlates() * 15 + owner.plateCapacity() - 1) / owner.plateCapacity();
    }

    public ElectrodeHeadBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.Z));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(AXIS); }

    @Override public boolean canSurvive(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos) {
        return !level.getBlockState(pos.below()).is(CEElectrolysis.CELL.get())
            && !com.simibubi.create.content.processing.basin.BasinBlock.isBasin(level, pos.below());
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var below = context.getLevel().getBlockState(context.getClickedPos().below(2));
        var beside = context.getLevel().getBlockState(context.getClickedPos().relative(context.getClickedFace().getOpposite()));
        var axis = below.is(CEElectrolysis.CELL.get()) ? below.getValue(ElectrolysisCellBlock.AXIS)
            : beside.is(this) ? beside.getValue(AXIS) : context.getHorizontalDirection().getAxis();
        return defaultBlockState().setValue(AXIS, axis);
    }

    @Override public void onPlace(BlockState state, Level level, BlockPos pos, BlockState previous, boolean moving) {
        super.onPlace(state, level, pos, previous, moving);
        if (!level.isClientSide) level.scheduleTick(pos, this, 1);
        if (previous.is(this)) return;
        if (level.getBlockEntity(pos.below(2)) instanceof net.createkombinat.block.entity.ElectrolysisCellBlockEntity cell) cell.invalidateMachine();
    }

    private boolean hitsTerminal(BlockState state, Level level, BlockPos pos, BlockHitResult hit) {
        Vec3 local = hit.getLocation().subtract(Vec3.atLowerCornerOf(pos));
        boolean x = state.getValue(AXIS) == Direction.Axis.X;
        for (Vec3 node : getNodePositions(level, pos, state).values()) {
            if (Math.abs(local.x - node.x) <= (x ? .125001 : .062501) && Math.abs(local.z - node.z) <= (x ? .062501 : .125001)
                && Math.abs(local.y - node.y) <= .125001) return true;
        }
        return false;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hitsTerminal(state, level, pos, hit)) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if (!(level.getBlockEntity(pos) instanceof ElectrodeHeadBlockEntity head)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        var result = head.use(stack, player);
        // Unhandled items must reach Item.useOn without triggering the empty-hand lift.
        return !stack.isEmpty() && result == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION
            ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION : result;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (hitsTerminal(state, level, pos, hit)) return InteractionResult.PASS;
        if (!(level.getBlockEntity(pos) instanceof ElectrodeHeadBlockEntity head)) return InteractionResult.PASS;
        var result = head.use(ItemStack.EMPTY, player);
        return result.consumesAction() ? InteractionResult.sidedSuccess(level.isClientSide) : InteractionResult.PASS;
    }

    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof ElectrodeHeadBlockEntity head) {
            head.invalidateMachine();
            ItemHelper.dropContents(level, pos, head.electrodes);ItemHelper.dropContents(level, pos, head.deposits);ItemHelper.dropContents(level, pos, head.legacy);
        }
        super.onRemove(state, level, pos, next, moving);
        IBE.onRemove(state, level, pos, next);
    }

    @Override public Class<ElectrodeHeadBlockEntity> getBlockEntityClass() { return ElectrodeHeadBlockEntity.class; }
    @Override public BlockEntityType<? extends ElectrodeHeadBlockEntity> getBlockEntityType() { return CEElectrolysis.HEAD_ENTITY.get(); }
}

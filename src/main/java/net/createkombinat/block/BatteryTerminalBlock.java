package net.createkombinat.block;

import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.content.accumulator.AccumulatorBlock;
import com.george_vi.electroenergetics.content.accumulator.AccumulatorStack;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.base.SimpleElectricalDeviceBlock;
import com.george_vi.electroenergetics.foundation.nodes.NodeConfigurator;
import com.simibubi.create.foundation.block.IBE;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.createkombinat.block.entity.BatteryTerminalBlockEntity;
import net.createkombinat.compat.electro.BatteryDevice;
import net.createkombinat.compat.electro.ElectroDevices;
import net.createkombinat.registry.CEBattery;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;

/** Standalone battery cells with independent electrolyte, charge, and positive and negative posts for Electro Energetics wires. */
public class BatteryTerminalBlock extends SimpleElectricalDeviceBlock<BatteryDevice> implements IBE<BatteryTerminalBlockEntity> {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty DOUBLE = BooleanProperty.create("double");
    public static final BooleanProperty SECOND_REVERSED = BooleanProperty.create("second_reversed");
    public static final DirectionProperty MOUNT = DirectionProperty.create("mount");
    public static final BooleanProperty FLIP = AccumulatorBlock.FLIP;
    private final BatteryChemistry chemistry;

    public BatteryTerminalBlock(Properties properties, BatteryChemistry chemistry) {
        super(properties);
        this.chemistry = chemistry;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(DOUBLE, false).setValue(SECOND_REVERSED, false)
            .setValue(MOUNT, Direction.UP).setValue(FLIP, false));
    }

    public BatteryChemistry chemistry() { return chemistry; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { super.createBlockStateDefinition(builder);builder.add(FACING, DOUBLE, SECOND_REVERSED, MOUNT, FLIP); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction mount = context.getClickedFace();
        var hit = context.getClickLocation().subtract(Vec3.atLowerCornerOf(context.getClickedPos()));
        var orientation = AccumulatorBlock.desirableState(hit, mount);
        return defaultBlockState().setValue(MOUNT, mount)
            .setValue(FACING, orientation.firstBoolean() ? Direction.WEST : Direction.NORTH)
            .setValue(FLIP, orientation.secondBoolean());
    }

    @Override public BlockState rotate(BlockState state, Rotation rotation) {
        Direction mount = state.getValue(MOUNT);
        if (mount.getAxis().isHorizontal()) return state.setValue(MOUNT, rotation.rotate(mount));
        Direction facing = state.getValue(FACING);
        if (mount == Direction.DOWN && (rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90))
            return state.setValue(FACING, rotation.rotate(facing).getOpposite());
        return state.setValue(FACING, rotation.rotate(facing));
    }

    @Override public SimulatedDeviceType<BatteryDevice> getDevice() { return ElectroDevices.BATTERY.get(); }

    private NodeConfigurator nodes(BlockState state) {
        boolean opposite = state.getValue(DOUBLE) && state.getValue(SECOND_REVERSED);
        var stack = !state.getValue(DOUBLE) ? AccumulatorStack.SINGLE
            : opposite ? AccumulatorStack.DOUBLE_OPPOSITE : AccumulatorStack.DOUBLE_PARALLEL;
        int angle = switch (state.getValue(FACING)) {
            case WEST -> 90;
            case SOUTH -> 180;
            case EAST -> -90;
            default -> 0;
        };
        return stack.getNodes().scale(state.getValue(FLIP) != opposite ? -1 : 1, 1, 1).rotate(new Vec3(0, angle, 0));
    }

    @Override public Map<Integer, Vec3> getNodePositions(Level level, BlockPos pos, BlockState state) { return nodes(state).getNodes(state.getValue(MOUNT)); }
    @Override public Vec3 getNodePosition(Level level, BlockPos pos, BlockState state, int node) { return nodes(state).getNodePos(state.getValue(MOUNT), node); }
    @Override public boolean canSelfConnect(Level level, BlockPos pos, BlockState state, int first, int second) {
        return state.getValue(DOUBLE) && first >= 0 && first < 4 && second >= 0 && second < 4 && first / 2 != second / 2;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        var fluid = FluidUtil.getFluidContained(stack).orElse(null);
        if (fluid == null || fluid.isEmpty()) return super.useItemOn(stack, state, level, pos, player, hand, hit);
        if (!(level.getBlockEntity(pos) instanceof BatteryTerminalBlockEntity bank)) return ItemInteractionResult.FAIL;
        var transfer = FluidUtil.tryEmptyContainerAndStow(stack, bank.electrolytePort(), new PlayerMainInvWrapper(player.getInventory()), Integer.MAX_VALUE, player, !level.isClientSide);
        if (!transfer.isSuccess()) return ItemInteractionResult.FAIL;
        if (!level.isClientSide) player.setItemInHand(hand, transfer.getResult());
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override public MutableComponent getNodeLabel(Level level, BlockPos pos, BlockState state, int node) {
        return Component.translatable("battery.create_kombinat.terminal." + (node % 2 == 0 ? "positive" : "negative"));
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var equivalent = CEEBlocks.ACCUMULATOR.getDefaultState()
            .setValue(AccumulatorBlock.FACING, state.getValue(MOUNT))
            .setValue(AccumulatorBlock.ROLL, state.getValue(FACING).getAxis() == Direction.Axis.X)
            .setValue(AccumulatorBlock.STACK, state.getValue(DOUBLE) ? AccumulatorStack.DOUBLE_PARALLEL : AccumulatorStack.SINGLE);
        return equivalent.getShape(level, pos, context);
    }

    @Override public Class<BatteryTerminalBlockEntity> getBlockEntityClass() { return BatteryTerminalBlockEntity.class; }
    @Override public BlockEntityType<? extends BatteryTerminalBlockEntity> getBlockEntityType() { return CEBattery.TERMINAL_ENTITY.get(); }
    @Override protected List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        var drops = super.getDrops(state, builder);
        if (!(builder.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof BatteryTerminalBlockEntity bank)) return drops;
        List<ItemStack> result = new ArrayList<>();
        for (ItemStack drop : drops) {
            if (!drop.is(CEBattery.LEAD_ACID_TERMINAL.get().asItem())) {
                result.add(drop);
                continue;
            }
            for (int i = 0; i < bank.cellCount(); i++) {
                ItemStack cell = new ItemStack(bank.electrolyte(i).isEmpty() ? CEBattery.EMPTY_LEAD_ACID_BATTERY.get() : CEBattery.LEAD_ACID_TERMINAL.get().asItem(), drop.getCount());
                BlockItem.setBlockEntityData(cell, bank.getType(), bank.saveCell(i));
                result.add(cell);
            }
        }
        return result;
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        super.onRemove(state, level, pos, newState, moved);
        IBE.onRemove(state, level, pos, newState);
    }
}

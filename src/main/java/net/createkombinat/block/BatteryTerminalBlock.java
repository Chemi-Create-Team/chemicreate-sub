package net.createkombinat.block;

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
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;

/** Standalone battery cells with independent electrolyte, charge, and positive and negative posts for Electro Energetics wires. */
public class BatteryTerminalBlock extends SimpleElectricalDeviceBlock<BatteryDevice> implements IBE<BatteryTerminalBlockEntity> {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty DOUBLE = BooleanProperty.create("double");
    public static final BooleanProperty SECOND_REVERSED = BooleanProperty.create("second_reversed");
    private static final NodeConfigurator DOUBLE_NODES = new NodeConfigurator.Builder().add(4, 13, 4).add(12, 13, 4).add(4, 13, 12).add(12, 13, 12).simple(Direction.NORTH);
    private static final NodeConfigurator REVERSED_DOUBLE_NODES = new NodeConfigurator.Builder().add(4, 13, 4).add(12, 13, 4).add(12, 13, 12).add(4, 13, 12).simple(Direction.NORTH);
    private static final NodeConfigurator NODES = new NodeConfigurator.Builder().add(4, 13, 8).add(12, 13, 8).simple(Direction.NORTH);
    private static final VoxelShape SHAPE_X = Shapes.or(Block.box(0, 0, 4, 16, 11, 12), Block.box(2, 11, 6, 6, 13, 10), Block.box(10, 11, 6, 14, 13, 10));
    private static final VoxelShape SHAPE_Z = Shapes.or(Block.box(4, 0, 0, 12, 11, 16), Block.box(6, 11, 2, 10, 13, 6), Block.box(6, 11, 10, 10, 13, 14));
    private static final VoxelShape DOUBLE_SHAPE_X = Shapes.or(Block.box(0, 0, 0, 16, 11, 16), Block.box(2, 11, 2, 6, 13, 6), Block.box(10, 11, 2, 14, 13, 6), Block.box(2, 11, 10, 6, 13, 14), Block.box(10, 11, 10, 14, 13, 14));
    private final BatteryChemistry chemistry;

    public BatteryTerminalBlock(Properties properties, BatteryChemistry chemistry) {
        super(properties);
        this.chemistry = chemistry;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(DOUBLE, false).setValue(SECOND_REVERSED, false));
    }

    public BatteryChemistry chemistry() { return chemistry; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { super.createBlockStateDefinition(builder);builder.add(FACING, DOUBLE, SECOND_REVERSED); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()); }
    @Override public BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }
    @Override public SimulatedDeviceType<BatteryDevice> getDevice() { return ElectroDevices.BATTERY.get(); }
    private NodeConfigurator nodes(BlockState state) {
        if (!state.getValue(DOUBLE)) return NODES;
        return state.getValue(SECOND_REVERSED) ? REVERSED_DOUBLE_NODES : DOUBLE_NODES;
    }
    @Override public Map<Integer, Vec3> getNodePositions(Level level, BlockPos pos, BlockState state) { return nodes(state).getNodes(state.getValue(FACING)); }
    @Override public Vec3 getNodePosition(Level level, BlockPos pos, BlockState state, int node) { return nodes(state).getNodePos(state.getValue(FACING), node); }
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
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return state.getValue(DOUBLE) ? DOUBLE_SHAPE_X : state.getValue(FACING).getAxis() == Direction.Axis.Z ? SHAPE_X : SHAPE_Z; }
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

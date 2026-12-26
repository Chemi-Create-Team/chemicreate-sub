package net.createkombinat.block;

import net.minecraft.core.Direction;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import com.simibubi.create.foundation.block.WrenchableDirectionalBlock;
import net.createkombinat.block.entity.InstrumentLinkBlockEntity;
import net.createkombinat.dcs.PlantNetworkSavedData;
import net.createkombinat.registry.CEHeating;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The instrument link: a plate on any face of a machine, valve or pipe, shaped like a stock link and set with the same two frequency items.
 * Links of one frequency form one plant network; an instrument board of that frequency draws their devices. LINKED shows whether it reads a device.
 */
public class InstrumentLinkBlock extends WrenchableDirectionalBlock implements IBE<InstrumentLinkBlockEntity>, IWrenchable {
    public static final BooleanProperty LINKED=BooleanProperty.create("linked");

    public InstrumentLinkBlock(Properties properties) {
        super(properties.dynamicShape());
        registerDefaultState(defaultBlockState().setValue(LINKED,false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { super.createBlockStateDefinition(builder.add(LINKED)); }
    private static final VoxelShape CASE = Shapes.or(
        Block.box(2,2,15,14,14,16),
        Block.box(1,1,12,15,15,15),
        Block.box(5,8,10,11,12,12),
        Block.box(3,12,10.75,13,22,11.25));
    private static final net.createmod.catnip.math.VoxelShaper SHAPE =
        net.createmod.catnip.math.VoxelShaper.forDirectional(CASE, Direction.NORTH);
    // Blockstate rotations about X put the aerial south on floors and north on ceilings.
    private static final VoxelShape FLOOR = Shapes.or(
        Block.box(2,0,2,14,1,14), Block.box(1,1,1,15,4,15),
        Block.box(5,4,8,11,6,12), Block.box(3,4.75,12,13,5.25,22));
    private static final VoxelShape CEILING = Shapes.or(
        Block.box(2,15,2,14,16,14), Block.box(1,12,1,15,15,15),
        Block.box(5,10,4,11,12,8), Block.box(3,10.75,-6,13,11.25,4));

    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        var side = state.getValue(FACING);
        double shift = offset(level, pos, state);
        var shape = switch (side) {
            case UP -> FLOOR;
            case DOWN -> CEILING;
            default -> SHAPE.get(side);
        };
        return shape.move(side.getStepX() * shift, side.getStepY() * shift, side.getStepZ() * shift);
    }

    public static double offset(BlockGetter level, BlockPos pos, BlockState state) {
        var side = state.getValue(FACING);
        var support = pos.relative(side.getOpposite());
        var target = level.getBlockState(support);
        if (target.getBlock() instanceof SmartControlPipeBlock) {
            // The actuator dish sits outside the valve body. Only its own face touches it.
            var axis = target.getValue(SmartControlPipeBlock.AXIS);
            if (side.getAxis() == axis) return 0;
            Direction actuator = axis == Direction.Axis.Y ? Direction.NORTH : Direction.UP;
            return (side == actuator ? 10 : -2.5) / 16d;
        }
        return TowerSurface.offset(level, support, level.getBlockState(support), side) / 16d;
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING,context.getClickedFace()); }
    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) { return !level.getBlockState(getTargetPos(state,pos)).canBeReplaced(); }
    /** Pops off, dropping itself, when the block it sits on goes. */
    @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block block,BlockPos from,boolean moving) {
        if (!level.isClientSide && from.equals(getTargetPos(state,pos)) && !canSurvive(state,level,pos)) level.destroyBlock(pos,true);
    }

    /** The block the link is attached to. */
    public BlockPos getTargetPos(BlockState state,BlockPos pos) { return pos.relative(state.getValue(FACING).getOpposite()); }

    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack) {
        super.setPlacedBy(level,pos,state,placer,stack);
        if (placer!=null && level.getBlockEntity(pos) instanceof InstrumentLinkBlockEntity be) be.placedBy(placer.getUUID());
    }

    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState newState,boolean moved) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel server) InstrumentLinkBlockEntity.leave(server,GlobalPos.of(level.dimension(),pos));
        super.onRemove(state,level,pos,newState,moved);
    }

    @Override public Class<InstrumentLinkBlockEntity> getBlockEntityClass() { return InstrumentLinkBlockEntity.class; }
    @Override public BlockEntityType<? extends InstrumentLinkBlockEntity> getBlockEntityType() { return CEHeating.INSTRUMENT_LINK_ENTITY.get(); }
}

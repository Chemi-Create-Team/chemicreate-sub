package net.createkombinat.block;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import net.createkombinat.block.entity.SmartBoilerControllerBlockEntity;
import net.createkombinat.registry.CEPressure;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

/** Fitted on a stainless boiler, flange to the shell; FACING points away from the boiler, where the steam pipe joins. */
public class SmartBoilerControllerBlock extends Block implements IBE<SmartBoilerControllerBlockEntity>, IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    public SmartBoilerControllerBlock(Properties p) { super(p);registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getClickedFace()); }
    @Override public BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
    @Override public BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }
    @Override public Class<SmartBoilerControllerBlockEntity> getBlockEntityClass() { return SmartBoilerControllerBlockEntity.class; }
    @Override public BlockEntityType<? extends SmartBoilerControllerBlockEntity> getBlockEntityType() { return CEPressure.BOILER_CONTROLLER_ENTITY.get(); }
}

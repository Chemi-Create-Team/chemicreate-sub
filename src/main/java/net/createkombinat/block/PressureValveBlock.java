package net.createkombinat.block;

import com.simibubi.create.content.fluids.pipes.AxisPipeBlock;
import com.simibubi.create.foundation.block.IBE;
import net.createkombinat.block.entity.PressureValveBlockEntity;
import net.createkombinat.registry.CEPressure;
import net.minecraft.core.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.item.context.BlockPlaceContext;

public class PressureValveBlock extends AxisPipeBlock implements IBE<PressureValveBlockEntity> {
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    public PressureValveBlock(Properties p) {super(p);registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH).setValue(AXIS,Direction.Axis.Z));}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {super.createBlockStateDefinition(b);b.add(FACING);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) {var d=c.getHorizontalDirection().getOpposite();return defaultBlockState().setValue(FACING,d).setValue(AXIS,d.getAxis());}
    @Override public BlockState rotate(BlockState s,Rotation r) {var d=r.rotate(s.getValue(FACING));return s.setValue(FACING,d).setValue(AXIS,d.getAxis());}
    @Override public BlockState mirror(BlockState s,Mirror m) {return rotate(s,m.getRotation(s.getValue(FACING)));}
    private static net.minecraft.world.phys.shapes.VoxelShape shape(boolean x) {
        return net.minecraft.world.phys.shapes.Shapes.or(
            x ? Block.box(0,4,4,16,12,12) : Block.box(4,4,0,12,12,16),
            x ? Block.box(0,3,3,2,13,13) : Block.box(3,3,0,13,13,2),
            x ? Block.box(14,3,3,16,13,13) : Block.box(3,3,14,13,13,16),
            x ? Block.box(4.5,3.5,3,11.5,12.5,13) : Block.box(3,3.5,4.5,13,12.5,11.5),
            x ? Block.box(5.5,2.5,4,10.5,3.5,12) : Block.box(4,2.5,5.5,12,3.5,10.5),
            x ? Block.box(3,2.5,2.5,4.5,13.5,13.5) : Block.box(2.5,2.5,3,13.5,13.5,4.5),
            x ? Block.box(11.5,2.5,2.5,13,13.5,13.5) : Block.box(2.5,2.5,11.5,13.5,13.5,13),
            Block.box(4.7,12.5,4.7,11.3,18.45,11.3), Block.box(6.25,18.45,6.25,9.75,22,9.75));
    }
    private static final net.minecraft.world.phys.shapes.VoxelShape X = shape(true), Z = shape(false);
    @Override public net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState s,net.minecraft.world.level.BlockGetter l,BlockPos p,net.minecraft.world.phys.shapes.CollisionContext c) {return s.getValue(AXIS)==Direction.Axis.X ? X : Z;}
    @Override public Class<PressureValveBlockEntity> getBlockEntityClass() {return PressureValveBlockEntity.class;}
    @Override public BlockEntityType<? extends PressureValveBlockEntity> getBlockEntityType() {return CEPressure.VALVE_ENTITY.get();}
    @Override public net.minecraft.world.InteractionResult onWrenched(BlockState s,net.minecraft.world.item.context.UseOnContext c) {if(c.getClickedFace().getAxis()!=s.getValue(AXIS)) return net.minecraft.world.InteractionResult.PASS;
        if(!c.getLevel().isClientSide) {c.getLevel().setBlock(c.getClickedPos(),s.setValue(FACING,s.getValue(FACING).getOpposite()),3);com.simibubi.create.content.fluids.FluidPropagator.propagateChangedPipe(c.getLevel(),c.getClickedPos(),s);}
        return net.minecraft.world.InteractionResult.SUCCESS;}
}

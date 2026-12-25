package net.createkombinat.block;

import net.createkombinat.block.entity.HorizontalTankBlockEntity;
import net.createkombinat.registry.CETransport;
import net.createkombinat.registry.PlantWarnings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.foundation.block.IBE;
import net.createkombinat.block.entity.BoilerSafetyValveBlockEntity;
import net.createkombinat.registry.CEPressure;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

/** Fitted on a stainless boiler, flange to the shell; FACING points away from the boiler, where the steam pipe joins. */
public class BoilerSafetyValveBlock extends Block implements IBE<BoilerSafetyValveBlockEntity>, IWrenchable {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    public BoilerSafetyValveBlock(Properties p) { super(p);registerDefaultState(defaultBlockState().setValue(FACING, Direction.UP)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getClickedFace()); }
    @Override public BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
    @Override public BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }
    @Override public Class<BoilerSafetyValveBlockEntity> getBlockEntityClass() { return BoilerSafetyValveBlockEntity.class; }
    @Override public BlockEntityType<? extends BoilerSafetyValveBlockEntity> getBlockEntityType() { return CEPressure.SAFETY_VALVE_ENTITY.get(); }
    private static final VoxelShape[] SHAPES = new VoxelShape[6];
    static {
        for (Direction d : Direction.values()) {
            int x = d.getStepX(), y = d.getStepY(), z = d.getStepZ();
            int a = 8 - 7*x, b = 8 - 7*y, c = 8 - 7*z;
            SHAPES[d.ordinal()] = Shapes.or(
                box(a-7+6*Math.abs(x), b-7+6*Math.abs(y), c-7+6*Math.abs(z),
                    a+7-6*Math.abs(x), b+7-6*Math.abs(y), c+7-6*Math.abs(z)),
                box(4-4*Math.abs(x), 4-4*Math.abs(y), 4-4*Math.abs(z),
                    12+4*Math.abs(x), 12+4*Math.abs(y), 12+4*Math.abs(z)));
        }
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPES[state.getValue(FACING).ordinal()];
    }

    @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.relative(state.getValue(FACING).getOpposite())).is(CETransport.STAINLESS_BOILER.get());
    }

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        level.scheduleTick(pos, this, 10);
    }

    @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!canSurvive(state, level, pos)) {
            level.destroyBlock(pos, true);
            return;
        }
        level.scheduleTick(pos, this, 10);
        Direction face = state.getValue(FACING);
        if (!level.isEmptyBlock(pos.relative(face))) return;
        if (level.getBlockEntity(pos.relative(state.getValue(FACING).getOpposite())) instanceof HorizontalTankBlockEntity cell
                && cell.getControllerBE() instanceof HorizontalTankBlockEntity root && root.releaseExcessSteam()) {
            PlantWarnings.discharge(level, pos, true);
            level.sendParticles(ParticleTypes.CLOUD, pos.getX()+.5+.8*face.getStepX(), pos.getY()+.5+.8*face.getStepY(), pos.getZ()+.5+.8*face.getStepZ(), 12, .08, .22, .08, .05);
        }
    }
}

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

public class BoilerSafetyValveBlock extends Block {
    private static final VoxelShape SHAPE = Shapes.or(box(2,0,2,14,3,14), box(4,3,4,12,16,12));

    public BoilerSafetyValveBlock(Properties properties) { super(properties); }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).is(CETransport.STAINLESS_BOILER.get());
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
        if (!level.isEmptyBlock(pos.above())) return;
        if (level.getBlockEntity(pos.below()) instanceof HorizontalTankBlockEntity cell
                && cell.getControllerBE() instanceof HorizontalTankBlockEntity root && root.releaseExcessSteam()) {
            PlantWarnings.discharge(level, pos, true);
            level.sendParticles(ParticleTypes.CLOUD, pos.getX()+.5, pos.getY()+1.1, pos.getZ()+.5, 12, .08, .22, .08, .05);
        }
    }
}

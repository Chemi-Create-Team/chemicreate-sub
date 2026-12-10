package net.createplant.block;

import com.simibubi.create.foundation.block.IBE;
import net.createplant.block.entity.ColumnRingBlockEntity;
import net.createplant.registry.CEReactor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The ring of a large absorption tower storey. It holds a passive block entity because Create's pipes connect only to blocks that have one;
 * every port it shows belongs to the storey at its centre. It is shaped like the part of the 2 m shell, and the half pipe, that reaches into it.
 */
public class LargeAbsorptionTowerRingBlock extends ColumnRingBlock implements IBE<ColumnRingBlockEntity> {
    /** Half the shell's width and the corner chamfer, in pixels from the centre block's middle. */
    static final double HALF = 16, CHAMFER = 2 * HALF / (2 + Math.sqrt(2));

    public LargeAbsorptionTowerRingBlock(Properties properties) { super(properties); }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        BlockPos centre = centre(level, pos, state);
        if (centre == null) return Shapes.block();
        int dx = pos.getX() - centre.getX(), dz = pos.getZ() - centre.getZ();
        // Centre-relative pixels to this cell's own.
        double ox = 8 - 16 * dx, oz = 8 - 16 * dz;
        VoxelShape shape = Shapes.empty();
        if (dx == 0 || dz == 0) shape = shell(-HALF, -HALF, HALF, HALF, ox, oz);
        else {
            // The corner past the chamfer, as three steps.
            double sx = Math.signum(dx), sz = Math.signum(dz);
            for (double[] step : new double[][] {{HALF - CHAMFER, HALF}, {HALF - CHAMFER / 2, HALF - CHAMFER / 2}, {HALF, HALF - CHAMFER}}) {
                double ux = step[0], uz = step[1];
                shape = Shapes.or(shape, shell(Math.min(8 * sx, ux * sx), Math.min(8 * sz, uz * sz), Math.max(8 * sx, ux * sx), Math.max(8 * sz, uz * sz), ox, oz));
            }
        }
        var storey = level.getBlockState(centre);
        if (dx * dz == 0 && storey.hasProperty(LargeAbsorptionTowerBlock.PART) && storey.getValue(LargeAbsorptionTowerBlock.PART).port()
            && storey.getValue(LargeAbsorptionTowerBlock.FACING) == Direction.fromDelta(dx, 0, dz)) {
            // The half pipe from the shell out to this cell's outer face.
            double ax = dx == 0 ? -4 : dx * HALF, bx = dx == 0 ? 4 : dx * (HALF + 8), az = dz == 0 ? -4 : dz * HALF, bz = dz == 0 ? 4 : dz * (HALF + 8);
            shape = Shapes.or(shape, Shapes.box(clip(Math.min(ax, bx) + ox), 4 / 16d, clip(Math.min(az, bz) + oz), clip(Math.max(ax, bx) + ox), 12 / 16d, clip(Math.max(az, bz) + oz)));
        }
        return shape.isEmpty() ? Shapes.block() : shape;
    }

    // The shape depends on the world, so the state's cached shape (computed without one) is a full block, which made the cell darken the ground
    // around the tower like a solid cube. The cell is mostly open: no ambient-occlusion darkening and sky light passes.
    @Override protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) { return 1; }

    @Override protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) { return true; }

    private static VoxelShape shell(double x0, double z0, double x1, double z1, double ox, double oz) {
        double a = clip(Math.min(x0, x1) + ox), b = clip(Math.max(x0, x1) + ox), c = clip(Math.min(z0, z1) + oz), d = clip(Math.max(z0, z1) + oz);
        return a >= b || c >= d ? Shapes.empty() : Shapes.box(a, 0, c, b, 1, d);
    }

    private static double clip(double pixels) { return Math.clamp(pixels, 0, 16) / 16; }

    @Override public Class<ColumnRingBlockEntity> getBlockEntityClass() { return ColumnRingBlockEntity.class; }

    @Override public BlockEntityType<? extends ColumnRingBlockEntity> getBlockEntityType() { return CEReactor.RING_ENTITY.get(); }
}

package net.createkombinat.block;

import java.util.List;
import net.createkombinat.block.entity.ElectrodeHeadBlockEntity;
import net.createkombinat.block.entity.ElectrolysisCellBlockEntity;
import net.createkombinat.registry.CEElectrolysis;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

public record ElectrolysisStructure(BlockPos panel, Direction facing, BlockPos minimum, int length,
    List<BlockPos> cells, List<BlockPos> controls, List<BlockPos> heads) {
    public static final int MAX_LENGTH = 1;

    public static ElectrolysisStructure find(Level level, BlockPos candidate) {
        var first = level.getBlockState(candidate);
        if (!first.is(CEElectrolysis.HEAD.get())) return null;
        var axis = first.getValue(ElectrodeHeadBlock.AXIS);
        var face = axis == Direction.Axis.X ? Direction.WEST : Direction.NORTH;
        if (!level.isEmptyBlock(candidate.below())) return null;
        var start = candidate.below(2);
        if (!cell(level, start, axis)) return null;
        return new ElectrolysisStructure(candidate, face, start, 1, List.of(start), List.of(candidate), List.of(candidate));
    }

    public static List<BlockPos> heads(List<BlockPos> cells) { return cells.stream().map(pos -> pos.above(2)).toList(); }
    public BlockPos terminal() { return panel; }

    private static boolean head(Level level, BlockPos at, Direction.Axis axis) {
        return level.hasChunkAt(at) && level.getBlockState(at).is(CEElectrolysis.HEAD.get())
            && level.getBlockState(at).getValue(ElectrodeHeadBlock.AXIS) == axis;
    }

    private static boolean cell(Level level, BlockPos at, Direction.Axis axis) {
        return level.hasChunkAt(at) && level.getBlockState(at).is(CEElectrolysis.CELL.get())
            && level.getBlockState(at).getValue(ElectrolysisCellBlock.AXIS) == axis;
    }

    public boolean intact(Level level) {
        for (var at : cells) if (!cell(level, at, facing.getAxis())) return false;
        for (var at : heads) if (!level.isEmptyBlock(at.below()) || !head(level, at, facing.getAxis())) return false;
        return true;
    }

    public void bind(Level level, boolean running) {
        for (var at : cells) if (level.getBlockEntity(at) instanceof ElectrolysisCellBlockEntity cell) cell.bind(panel);
        for (var at : heads) {
            if (level.getBlockEntity(at) instanceof ElectrodeHeadBlockEntity head) head.bind(panel, running);
        }
    }
}

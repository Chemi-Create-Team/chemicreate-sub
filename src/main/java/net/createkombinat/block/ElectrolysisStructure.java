package net.createkombinat.block;

import java.util.ArrayList;
import java.util.List;
import net.createkombinat.block.entity.ElectrodeHeadBlockEntity;
import net.createkombinat.block.entity.ElectrolysisCellBlockEntity;
import net.createkombinat.registry.CEElectrolysis;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

public record ElectrolysisStructure(BlockPos panel, Direction facing, BlockPos minimum, int length,
    List<BlockPos> cells, List<BlockPos> controls, List<BlockPos> heads) {
    public static final int MAX_LENGTH = 8;

    public static ElectrolysisStructure find(Level level, BlockPos candidate) {
        var first = level.getBlockState(candidate);
        if (!first.is(CEElectrolysis.HEAD.get())) return null;
        var axis = first.getValue(ElectrodeHeadBlock.AXIS);
        var face = axis == Direction.Axis.X ? Direction.WEST : Direction.NORTH;
        var start = candidate.below();
        for (int n = 0; cell(level, start.relative(face), axis); n++) {
            if (n >= MAX_LENGTH - 1) return null;
            start = start.relative(face);
        }
        if (!level.hasChunkAt(start.relative(face))) return null;
        var cells = new ArrayList<BlockPos>();
        var at = start;
        while (cell(level, at, axis)) {
            if (cells.size() >= MAX_LENGTH || !head(level, at.above(), axis)) return null;
            cells.add(at);
            at = at.relative(face.getOpposite());
        }
        if (cells.isEmpty() || !level.hasChunkAt(at) || !cells.contains(candidate.below())) return null;
        var owner = start.above();
        return new ElectrolysisStructure(owner, face, start, cells.size(), List.copyOf(cells), List.of(owner), heads(cells));
    }

    public static List<BlockPos> heads(List<BlockPos> cells) { return cells.stream().map(BlockPos::above).toList(); }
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
        var before = minimum.relative(facing);
        var after = cells.getLast().relative(facing.getOpposite());
        if (!level.hasChunkAt(before) || !level.hasChunkAt(after) || cell(level, before, facing.getAxis()) || cell(level, after, facing.getAxis())) return false;
        for (var at : cells) if (!cell(level, at, facing.getAxis())) return false;
        for (var at : heads) if (!head(level, at, facing.getAxis())) return false;
        return true;
    }

    public void bind(Level level, boolean running) {
        for (var at : cells) if (level.getBlockEntity(at) instanceof ElectrolysisCellBlockEntity cell) cell.bind(panel);
        for (var at : heads) {
            if (level.getBlockEntity(at) instanceof ElectrodeHeadBlockEntity head) head.bind(panel, running);
        }
    }
}

package net.createkombinat.control;

import net.createkombinat.block.entity.InstrumentPanelBlockEntity;
import net.createkombinat.block.entity.SmartControlPipeBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** The link operations behind {@link ControlPairing}: a valve controls alone, or a panel commands it. */
public final class ControlLinking {
    private ControlLinking() { }

    /** Makes the valve control alone over the machine that the clicked block belongs to. False when that machine cannot be measured. */
    public static boolean linkLocal(SmartControlPipeBlockEntity valve,BlockPos clicked) {
        // Another smart control pipe makes this one its ratio follower.
        var master=valve.getLevel().getBlockState(clicked).getBlock() instanceof net.createkombinat.block.SmartControlPipeBlock
            ? clicked.equals(valve.getBlockPos()) ? null : clicked.immutable() : ProcessMeasurement.master(valve.getLevel(),clicked);
        if (master==null) return false;
        release(valve.getLevel(),valve.panel(),valve.getBlockPos());
        valve.linkLocal(master);
        return true;
    }
    /** Pairs the valve with the panel over the machine that the clicked block belongs to; either one's earlier partner is released. */
    public static boolean linkRemote(SmartControlPipeBlockEntity valve,InstrumentPanelBlockEntity panel,BlockPos clicked) {
        var level=valve.getLevel();var master=ProcessMeasurement.master(level,clicked);
        if (master==null) return false;
        if (panel.valvePos()!=null && !panel.valvePos().equals(valve.getBlockPos()) && level.hasChunkAt(panel.valvePos()) && level.getBlockEntity(panel.valvePos()) instanceof SmartControlPipeBlockEntity old) old.unlink();
        release(level,valve.panel(),valve.getBlockPos());
        valve.linkRemote(panel.getBlockPos(),master);panel.link(valve.getBlockPos(),master);
        return true;
    }
    /** The valve leaves its panel, which stops waiting for it. */
    private static void release(Level level,BlockPos panel,BlockPos valve) {
        if (panel!=null && level.hasChunkAt(panel) && level.getBlockEntity(panel) instanceof InstrumentPanelBlockEntity old && valve.equals(old.valvePos())) old.unlink();
    }
}

package net.createkombinat.dcs;

import net.createkombinat.block.entity.SmartControlPipeBlockEntity;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntity;

/** What a field transmitter measures, with the letters of its P&ID tag (R-101, TK-102, CV-101...). */
public enum DeviceType {
    REACTOR("R"),COLUMN("T"),ABSORBER("T"),HEAT_EXCHANGER("E"),SEPARATOR("V"),TANK("TK"),PUMP("P"),COMPRESSOR("K"),TURBINE("KT"),CONTROL_VALVE("CV"),PIPE_SENSOR("FT"),EQUIPMENT("X"),STIRRED_TANK("R"),REACTION_TOWER("R");

    public final String letters;
    DeviceType(String letters) { this.letters=letters; }

    /** The type of the machine whose block entity this is. */
    public static DeviceType classify(BlockEntity be) {
        if (be instanceof SmartControlPipeBlockEntity) return CONTROL_VALVE;
        // ponytail: guesses from the registry path; a machine named oddly lands in EQUIPMENT. Upgrade path: a type registered per machine.
        var path=BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).getPath();
        if (has(path,"control_pipe","valve")) return CONTROL_VALVE;
        if (has(path,"exchanger")) return HEAT_EXCHANGER;
        if (has(path,"stirred")) return STIRRED_TANK;
        if (has(path,"reaction_tower")) return REACTION_TOWER;
        if (has(path,"absorb","absorption","scrubber")) return ABSORBER; // "absorption" does not contain "absorb"
        if (has(path,"column","distill")) return COLUMN;
        if (has(path,"reactor","tower","gasifier","furnace")) return REACTOR;
        if (has(path,"separator")) return SEPARATOR;
        if (has(path,"compressor")) return COMPRESSOR;
        if (has(path,"turbine","expander")) return TURBINE;
        if (has(path,"pump")) return PUMP;
        if (has(path,"tank","vault","holder","drum","cylinder")) return TANK;
        if (has(path,"pipe")) return PIPE_SENSOR;
        return EQUIPMENT;
    }

    /** Drawn two rows tall on the instrument board. */
    public boolean tall() { return this==REACTOR || this==REACTION_TOWER; }

    /** An exchanger is drawn as a long shell and tube, a slot wide on either side of its own, its shell nozzles there. */
    public boolean wide() { return this==HEAT_EXCHANGER; }

    private static boolean has(String path,String... words) {
        for (var word:words) if (path.contains(word)) return true;
        return false;
    }
}

package net.createkombinat.block.entity;

import net.minecraft.nbt.CompoundTag;

public final class LegacyExpanderTest {
    public static void main(String[] args) {
        var old = new CompoundTag();old.putBoolean("Expand", true);
        require(CentrifugalTurbomachineBlockEntity.isLegacyExpander(old, false), "Expand=1 on a compressor block migrates");
        require(!CentrifugalTurbomachineBlockEntity.isLegacyExpander(old, true), "An expansion turbine stays");
        require(!CentrifugalTurbomachineBlockEntity.isLegacyExpander(new CompoundTag(), false), "A plain compressor stays");
        System.out.println("LegacyExpanderTest: 3 checks passed");
    }
    private static void require(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
}

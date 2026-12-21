package net.createkombinat.block.entity;

import net.minecraft.nbt.CompoundTag;

public final class LegacyExpanderTest {
    public static void main(String[] args) {
        var old = new CompoundTag();
        require(CentrifugalTurbomachineBlockEntity.needsLegacyDrain(old, true), "Unmarked split-era inventory must be evacuated");
        require(!CentrifugalTurbomachineBlockEntity.needsLegacyDrain(old, false), "An empty split-era machine can accept either direction");
        old.putBoolean("Expand", true);
        require(!CentrifugalTurbomachineBlockEntity.needsLegacyDrain(old, true), "The older shared machine preserves its direction");
        old.putBoolean("LegacyInventory", true);
        require(CentrifugalTurbomachineBlockEntity.needsLegacyDrain(old, true), "A partly evacuated inventory remains protected after reload");
        System.out.println("LegacyExpanderTest: 4 checks passed");
    }
    private static void require(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
}

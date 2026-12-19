package net.createkombinat.gametest;

import net.createkombinat.thermal.FluidForm;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import net.createkombinat.CreateKombinat;
import net.createkombinat.chemistry.ElectrolysisProcess;
import net.createkombinat.block.*;
import net.createkombinat.block.entity.*;
import net.createkombinat.registry.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ModularPortsGameTests {
    @GameTest(template="test_petrochemical")
    public static void electrolysisPortsExposeSeparateFiniteGasBuffers(GameTestHelper h) {
        ElectrolysisCellGameTests.waterUsesFinitePowerAndSeparatesBothGasPorts(h);
    }
    @GameTest(template="test_petrochemical")
    public static void theLongSidesExportCathodeAndAnodeGases(GameTestHelper h) {
        var owner = ElectrolysisCellGameTests.one(h);
        ElectrolysisCellGameTests.feed(owner, new FluidStack(Fluids.WATER, 300));ElectrolysisCellGameTests.run(owner, 10, 400);
        var low = (ElectrolysisCellBlockEntity)h.getLevel().getBlockEntity(owner.structure().minimum());var high = low;
        var a = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, low.getBlockPos(), Direction.WEST);
        var b = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, high.getBlockPos(), Direction.EAST);
        h.assertTrue(h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, low.getBlockPos(), Direction.UP) == null, "The electrode head closes the top of the cell");
        h.assertTrue(a != null && b != null && a.drain(1000, EXECUTE).is(CEFluids.HYDROGEN_GAS.get()) && b.drain(1000, EXECUTE).is(CEFluids.OXYGEN_GAS.get()), "The two long sides expose both gases separately to standard pipes");h.succeed();
    }

}

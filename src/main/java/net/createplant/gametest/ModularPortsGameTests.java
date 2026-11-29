package net.createplant.gametest;

import net.createplant.registry.CESharedChemicals;
import net.createplant.thermal.FluidForm;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import net.createplant.CreatePlant;
import net.createplant.chemistry.ElectrolysisProcess;
import net.createplant.block.*;
import net.createplant.block.entity.*;
import net.createplant.registry.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreatePlant.MOD_ID)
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
    @GameTest(template="test_fractionation")
    public static void hydrogenFluorideGivesHydrogenAndFluorineWithoutWater(GameTestHelper h) {
        var base = new BlockPos(12, 3, 12);
        var vessel = (LiddedVesselBlockEntity) ReactorGameTests.assemble(h.getLevel(), h.absolutePos(base), net.createplant.chemistry.ReactorModule.STIRRED, 2);
        h.setBlock(base.below(), AllBlocks.BLAZE_BURNER.getDefaultState().setValue(
            com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HEAT_LEVEL,
            com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED));
        var items = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, vessel.getBlockPos(), Direction.NORTH);
        var fluids = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, vessel.getBlockPos(), Direction.NORTH);
        h.assertTrue(vessel.formed() && items != null && fluids != null, "The impeller vessel exposes standard feed ports");
        h.assertTrue(items.insertItem(0, CESharedChemicals.FLUORITE.toStack(), false).isEmpty()
            && fluids.fill(new FluidStack(CESharedChemicals.SULFURIC_ACID.get(), 250), EXECUTE) == 250, "Load one fluorite and 250 mB sulfuric acid");
        ReactorGameTests.speed(vessel, 32);
        for (int tick = 0; tick < 300; tick++) vessel.tickProcess();
        var gas = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, vessel.getBlockPos().above(vessel.sections() - 1), Direction.UP);
        h.assertTrue(gas != null && !gas.drain(new FluidStack(CESharedChemicals.HYDROGEN_FLUORIDE.get(), 1), SIMULATE).isEmpty(),
            "Hydrogen fluoride gas leaves through the top; with no liquid left, the sides may give it too");
        var feed = gas.drain(new FluidStack(CESharedChemicals.HYDROGEN_FLUORIDE.get(), 1000), EXECUTE);
        h.assertTrue(feed.getAmount() == 1000 && items.getStackInSlot(0).isEmpty()
            && fluids.drain(new FluidStack(CESharedChemicals.SULFURIC_ACID.get(), 1), SIMULATE).isEmpty(),
            "Fluorite and sulfuric acid give exactly 1000 mB hydrogen fluoride: " + vessel.status() + ", recovered=" + feed.getAmount());
        var owner = ElectrolysisCellGameTests.one(h);
        h.assertTrue(ElectrolysisCellGameTests.feed(owner, feed) == 1000, "Recovered hydrogen fluoride feeds the electrolysis cell");
        ElectrolysisCellGameTests.run(owner, 500, 400);
        h.assertTrue(owner.stored(0) == 0 && owner.stored(1) == 500 && owner.fluid(1).is(CEFluids.HYDROGEN_GAS.get())
            && owner.stored(2) == 500 && owner.fluid(2).is(CESharedChemicals.FLUORINE.get()), "One fluorite yields 500 mB each of hydrogen and fluorine without water");
        var shown = net.createplant.ponder.ManufacturingRecipe.resolve(h.getLevel(), "operation:fluoride_electrolysis");
        h.assertTrue(shown.fluids().getFirst().is(CESharedChemicals.HYDROGEN_FLUORIDE.get()) && shown.fluids().getFirst().getAmount() == 200
            && shown.fluidProducts().size() == 2 && shown.fluidProducts().get(1).is(CESharedChemicals.FLUORINE.get())
            && shown.fluidProducts().get(1).getAmount() == 100, "Ponder shows the same fluoride-electrolysis batch");h.succeed();
    }

}

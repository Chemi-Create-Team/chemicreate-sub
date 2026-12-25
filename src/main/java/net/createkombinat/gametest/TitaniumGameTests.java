package net.createkombinat.gametest;

import com.simibubi.create.api.connectivity.ConnectivityHandler;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ExchangerStructure;
import net.createkombinat.block.entity.AmmoniaSeparatorBlockEntity;
import net.createkombinat.chemistry.DistillationProfile;
import net.createkombinat.registry.*;
import net.createkombinat.thermal.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class TitaniumGameTests {
    @GameTest(template = "test_petrochemical")
    public static void moltenSaltNeedsHotFeedAndPoweredStainlessPlates(GameTestHelper h) {
        var owner = ElectrolysisCellGameTests.assemble(h.getLevel(), h.absolutePos(new BlockPos(3, 1, 3)), 1, Direction.NORTH);
        var head = owner.heads().getFirst();
        head.electrodes.insertItem(0, CEElectrolysis.ELECTRODE_PLATE.toStack(), false);
        owner.setRunning(true);
        ElectrolysisCellGameTests.lower(owner);
        var salt = new FluidStack(CEProcessFluids.MOLTEN_SALT.get(), 1000);
        h.assertTrue(ElectrolysisCellGameTests.feed(owner, salt) == 1000, "Molten salt enters the basin");
        ElectrolysisCellGameTests.run(owner, 10, 400);
        h.assertTrue(owner.stored(0) == 1000, "Ordinary electrodes cannot split molten salt");
        head.electrodes.insertItem(1, CEElectrolysis.STAINLESS_ELECTRODE_PLATE.toStack(), false);
        var tank = owner.cells().getFirst().tanks.getFirst();
        tank.setFluid(FluidState.with(salt, 1000, FluidState.ATMOSPHERIC_PA));
        ElectrolysisCellGameTests.run(owner, 10, 400);
        h.assertTrue(owner.stored(0) == 1000, "Cold salt stays in the basin");
        tank.setFluid(salt);
        owner.step();
        h.assertTrue(owner.stored(0) == 1000, "No power, no electrolysis");
        ElectrolysisCellGameTests.run(owner, 500, 400);
        h.assertTrue(owner.stored(0) == 0 && owner.stored(1) == 500 && owner.stored(2) == 500
            && owner.fluid(1).is(CEProcessFluids.MOLTEN_SODIUM.get()) && owner.fluid(2).is(CEChlorAlkali.CHLORINE.get()),
            "One stainless plate splits 1000 mB of salt into 500 mB each of sodium and chlorine");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void chlorinationNeedsBothPowdersAndSuperheat(GameTestHelper h) {
        var level = h.getLevel();
        var tower = ReactionTowerGameTests.tower(level, h.absolutePos(new BlockPos(1, 2, 1)), 3, ItemStack.EMPTY);
        var port = ReactionTowerGameTests.port(tower);
        var top = level.getCapability(Capabilities.ItemHandler.BLOCK, tower.getBlockPos().above(2), Direction.UP);
        h.assertTrue(port.fill(new FluidStack(CEChlorAlkali.CHLORINE.get(), 500), EXECUTE) == 500, "Chlorine enters the tower");
        top.insertItem(3, CEMetals.RUTILE_POWDER.toStack(), false);
        top.insertItem(4, CEItems.CARBON_POWDER.toStack(), false);
        ReactionTowerGameTests.heat(tower, BlazeBurnerBlock.HeatLevel.SEETHING);
        tower.process(120);
        h.assertTrue(tower.contents(2).isEmpty() && tower.contents(0).getAmount() == 500, "One carbon powder is insufficient");
        top.insertItem(4, CEItems.CARBON_POWDER.toStack(), false);
        ReactionTowerGameTests.heat(tower);
        tower.process(120);
        h.assertTrue(tower.contents(2).isEmpty(), "Kindled heat is insufficient");
        ReactionTowerGameTests.heat(tower, BlazeBurnerBlock.HeatLevel.SEETHING);
        tower.process(60);
        var lookup = level.registryAccess();
        tower.loadWithComponents(tower.saveWithoutMetadata(lookup), lookup);
        tower.process(60);
        var hot = port.drain(150000, EXECUTE);
        h.assertTrue(FluidForm.HOT_TITANIUM_CHLORIDE_STREAM.matches(hot) && hot.getAmount() == 150000 && FluidState.gas(hot)
            && top.getStackInSlot(3).isEmpty() && top.getStackInSlot(4).isEmpty() && tower.contents(0).isEmpty(),
            "The tower consumes one complete charge and discharges 150000 mB of vapour after reload");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void exchangerDrumAndColumnRefineCrudeVapour(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(1, 2, 1));
        var exchanger = ThermalControlGameTests.exchanger(level, at, Direction.EAST, 12, ExchangerStructure.Kind.SHELL);
        var hot = FluidForm.HOT_TITANIUM_CHLORIDE_STREAM.stack(150000);
        var conversion = ThermalStreams.cooling(hot);
        h.assertTrue(conversion.inputAmount() == 200 && conversion.outputAmount() == 1, "Cooling uses the same 200:1 phase ratio as the exchanger");
        var inlet = ThermalControlGameTests.tube(exchanger, 0);
        var water = ThermalControlGameTests.shell(exchanger, 1);
        var warmed = ThermalControlGameTests.shell(exchanger, 0);
        for (int tick = 0, left = hot.getAmount(); tick < 3000; tick++) {
            if (left > 0) left -= inlet.fill(hot.copyWithAmount(left), EXECUTE);
            water.fill(new FluidStack(Fluids.WATER, 1000), EXECUTE);
            exchanger.thermal().tick();
            warmed.drain(1000, EXECUTE);
        }
        var cooled = ThermalControlGameTests.tube(exchanger, 1).drain(750, EXECUTE);
        var drumPos = at.south(3);
        for (int y = 0; y < 2; y++) level.setBlock(drumPos.above(y), CETransport.AMMONIA_SEPARATOR.get().defaultBlockState(), 3);
        var drum = (AmmoniaSeparatorBlockEntity) level.getBlockEntity(drumPos);
        ConnectivityHandler.formMulti(drum);
        var feed = level.getCapability(Capabilities.FluidHandler.BLOCK, drumPos.above(), Direction.NORTH);
        h.assertTrue(feed.fill(hot, SIMULATE) == 0 && feed.fill(cooled, EXECUTE) == 750,
            "Only cooled feed enters the drum, got " + cooled + " at " + FluidState.kelvin(cooled) + " K");
        for (int tick = 0; tick < 3; tick++) drum.process(1);
        var crude = level.getCapability(Capabilities.FluidHandler.BLOCK, drumPos, Direction.DOWN).drain(500, EXECUTE);
        var gas = level.getCapability(Capabilities.FluidHandler.BLOCK, drumPos.above(), Direction.UP).drain(250, EXECUTE);
        h.assertTrue(crude.is(CEProcessFluids.CRUDE_TITANIUM_TETRACHLORIDE.get()) && crude.getAmount() == 500
            && gas.is(CEProcessFluids.CHLORINATION_OFFGAS.get()) && gas.getAmount() == 250, "Drum sends liquid down and off-gas up");
        var steel = net.createkombinat.transport.PipeMaterial.STAINLESS;
        var glass = net.createkombinat.transport.PipeMaterial.GLASS;
        h.assertTrue(steel.carries(crude) && !steel.carries(gas) && glass.carries(gas) && !glass.carries(hot),
            "Dry chloride travels through stainless, off-gas through glass, hot feed cannot enter glass");
        int height = DistillationProfile.PAIR_HEIGHT;
        var column = DistillationGameTests.build(level, at.south(5), 1, height);
        h.assertTrue(DistillationGameTests.inlet(column, DistillationProfile.feedLayer(height)).fill(crude, EXECUTE) == 500,
            "The short column accepts crude liquid");
        DistillationGameTests.run(column, 120);
        var refined = DistillationGameTests.outlet(column, DistillationProfile.fractionLayer(1, height, 2)).drain(250, EXECUTE);
        var waste = DistillationGameTests.outlet(column, DistillationProfile.fractionLayer(2, height, 2)).drain(250, EXECUTE);
        h.assertTrue(refined.is(CEProcessFluids.TITANIUM_TETRACHLORIDE.get()) && refined.getAmount() == 250
            && waste.is(CEProcessFluids.TITANIUM_CHLORIDE_RESIDUE.get()) && waste.getAmount() == 250, "Column yields equal cuts of refined liquid and residue");
        h.succeed();
    }
}

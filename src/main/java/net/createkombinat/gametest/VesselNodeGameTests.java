package net.createkombinat.gametest;

import java.util.Map;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.createkombinat.CreateKombinat;
import net.createkombinat.api.capability.ChemiCreateCapabilities;
import net.createkombinat.api.capability.IProcessSensor;
import net.createkombinat.api.fluid.PhaseState;
import net.createkombinat.api.fluid.ThermodynamicConstants;
import net.createkombinat.chemistry.ChemicalSpeciesRegistry;
import net.createkombinat.chemistry.Moles;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CETransport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class VesselNodeGameTests {
    private static final BlockPos AT = new BlockPos(3, 2, 3);
    private static final ResourceLocation WATER = BuiltInRegistries.FLUID.getKey(Fluids.WATER);

    private static boolean near(double a, double b, double relative) { return Math.abs(a - b) <= relative * Math.max(Math.abs(a), Math.abs(b)); }

    @GameTest(template = "test_fractionation")
    public static void createAndModTanksProvideTheNodeCapabilities(GameTestHelper h) {
        for (var block : new net.minecraft.world.level.block.Block[] {AllBlocks.FLUID_TANK.get(), CETransport.IRON_TANK.get()}) {
            h.setBlock(AT, block);
            var pos = h.absolutePos(AT);
            var thermal = h.getLevel().getCapability(ChemiCreateCapabilities.THERMAL_NODE, pos, null);
            var pressure = h.getLevel().getCapability(ChemiCreateCapabilities.PRESSURE_FLUID_NODE, pos, null);
            var sensor = h.getLevel().getCapability(ChemiCreateCapabilities.PROCESS_SENSOR, pos, null);
            h.assertTrue(thermal != null && pressure != null && sensor != null, block + " provides THERMAL_NODE, PRESSURE_FLUID_NODE and PROCESS_SENSOR");
            var tank = ((FluidTankBlockEntity) h.getBlockEntity(AT)).getTankInventory();
            h.assertTrue(pressure.getInternalVolumeM3() > 0 && near(pressure.getInternalVolumeM3(), ((net.createkombinat.thermal.ThermalFluidTank) tank).volumeCapacity() * 1e-3, 1e-9), "The volume is the tank's volume");
            h.assertTrue(near(pressure.getMaxDesignPressurePa(), net.createkombinat.thermal.TankGrade.of(block).rating.maxPascal(), 1e-9), "The design pressure is the grade's rating");
            h.assertTrue(thermal.getThermalConductance() == 25 && Double.isNaN(sensor.measure(IProcessSensor.Quantity.MASS_FLOW_KGS, null)), "Wall conductance 25 and unmeasured quantities are NaN");
        }
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aLiquidTankReportsStateMolesAndTakesHeatAndMoles(GameTestHelper h) {
        h.setBlock(AT, AllBlocks.FLUID_TANK.get());
        var pos = h.absolutePos(AT);
        var tank = ((FluidTankBlockEntity) h.getBlockEntity(AT)).getTankInventory();
        var thermal = h.getLevel().getCapability(ChemiCreateCapabilities.THERMAL_NODE, pos, null);
        var node = h.getLevel().getCapability(ChemiCreateCapabilities.PRESSURE_FLUID_NODE, pos, null);
        var sensor = h.getLevel().getCapability(ChemiCreateCapabilities.PROCESS_SENSOR, pos, null);
        h.assertTrue(near(node.getTemperatureKelvin(), 293.15, 1e-9) && near(node.getPressurePa(), 101325, 1e-9) && node.getMixture().totalMoles() == 0, "An empty tank is at ambient state with no moles");
        h.assertTrue(tank.fill(new FluidStack(Fluids.WATER, 1000), EXECUTE) == 1000, "The tank takes water");
        var mixture = node.getMixture();
        double molesPerBucket = Moles.liquid(ChemicalSpeciesRegistry.species(WATER), 1000);
        h.assertTrue(mixture.phaseState() == PhaseState.LIQUID && near(mixture.molesBySpecies().get(WATER), molesPerBucket, 1e-9) && near(molesPerBucket, 55509, 1e-3), "1000 mB of water is 55.5 kmol: " + mixture);
        h.assertTrue(near(sensor.measure(IProcessSensor.Quantity.MOLE_FRACTION, WATER), 1, 1e-9) && near(sensor.measure(IProcessSensor.Quantity.TEMPERATURE_K, null), node.getTemperatureKelvin(), 1e-9), "The sensor reads temperature and mole fraction");
        double heatCapacity = thermal.getHeatCapacity(), before = thermal.getTemperatureKelvin();
        double simulated = thermal.transferHeat(heatCapacity * 10, true);
        h.assertTrue(near(thermal.getTemperatureKelvin(), before, 1e-9) && near(simulated, heatCapacity * 10, 1e-9), "A simulated transfer changes nothing");
        double moved = thermal.transferHeat(heatCapacity * 10, false);
        h.assertTrue(near(moved, heatCapacity * 10, 1e-9) && Math.abs(thermal.getTemperatureKelvin() - before - 10) < 0.02, "J / C raises the temperature by 10 K: " + thermal.getTemperatureKelvin());
        double cooled = thermal.transferHeat(-heatCapacity * 10, false);
        h.assertTrue(near(cooled, -heatCapacity * 10, 1e-6) && Math.abs(thermal.getTemperatureKelvin() - before) < 0.02, "And the same heat taken out brings it back");

        double hundred = molesPerBucket / 10;
        var added = node.applyMassAndEnthalpyFlow(Map.of(WATER, hundred * 0.5), 0, true);
        h.assertTrue(tank.getFluidAmount() == 1000 && near(added.get(WATER), hundred * 0.5, 1e-9), "A simulated flow changes nothing");
        added = node.applyMassAndEnthalpyFlow(Map.of(WATER, hundred), 0, false);
        h.assertTrue(tank.getFluidAmount() == 1100 && near(added.get(WATER), hundred, 1e-9), "100 mB worth of moles adds exactly 100 mB: " + tank.getFluidAmount());
        var removed = node.applyMassAndEnthalpyFlow(Map.of(WATER, -hundred * 1.5), 0, false);
        h.assertTrue(tank.getFluidAmount() == 950 && near(removed.get(WATER), -hundred * 1.5, 1e-9), "Removing 150 mB worth of moles takes exactly 150 mB: " + tank.getFluidAmount());
        var short_ = node.applyMassAndEnthalpyFlow(Map.of(WATER, -molesPerBucket * 5), 0, false);
        h.assertTrue(tank.isEmpty() && near(short_.get(WATER), -molesPerBucket * 0.95, 1e-9), "A removal is limited to what is in the tank");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aGasTankPressureFollowsTheIdealGasLawWithTemperature(GameTestHelper h) {
        h.setBlock(AT, CETransport.IRON_TANK.get());
        var pos = h.absolutePos(AT);
        var tank = ((FluidTankBlockEntity) h.getBlockEntity(AT)).getTankInventory();
        var node = h.getLevel().getCapability(ChemiCreateCapabilities.PRESSURE_FLUID_NODE, pos, null);
        var thermal = h.getLevel().getCapability(ChemiCreateCapabilities.THERMAL_NODE, pos, null);
        int filled = tank.fill(new FluidStack(CEFluids.HYDROGEN_GAS.get(), 4000), EXECUTE);
        h.assertTrue(filled == 4000, "The receiver takes hydrogen: " + filled);
        double volume = node.getInternalVolumeM3(), kelvin = node.getTemperatureKelvin();
        double expected = Moles.gas(4000) * ThermodynamicConstants.GAS_CONSTANT * kelvin / volume;
        double p0 = node.getPressurePa();
        h.assertTrue(near(p0, expected, 1e-9) && near(p0, 4000 / (volume * 1000) * 101325, 2e-3) && node.getMixture().phaseState() == PhaseState.GAS, "P = nRT/V: " + p0 + " vs " + expected);
        thermal.transferHeat(thermal.getHeatCapacity() * kelvin, false);
        double p1 = node.getPressurePa();
        h.assertTrue(near(node.getTemperatureKelvin(), 2 * kelvin, 1e-3) && near(p1, 2 * p0, 2e-3), "Doubling T doubles P: " + p0 + " -> " + p1);
        var removed = node.applyMassAndEnthalpyFlow(Map.of(ChemicalSpeciesRegistry.species(CEFluids.HYDROGEN_GAS.get()).id(), -Moles.gas(1000)), 0, false);
        h.assertTrue(tank.getFluidAmount() == 3000 && near(removed.values().iterator().next(), -Moles.gas(1000), 1e-9), "Gas moles convert at 1 atm and 293.15 K per mB");
        h.succeed();
    }
}

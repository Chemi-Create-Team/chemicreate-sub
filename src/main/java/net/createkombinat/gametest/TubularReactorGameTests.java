package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ExchangerStructure;
import net.createkombinat.block.entity.ReactorMachineBlockEntity;
import net.createkombinat.mixture.MixtureHelper;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CEHeating;
import net.createkombinat.registry.CEProcessFluids;
import net.createkombinat.thermal.FluidState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** The tubular reactor (PFR): a shell-and-tube run whose tube-side stream reacts by the datapack's continuous reactions on its way through. */
@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class TubularReactorGameTests {
    private static BlockPos at(GameTestHelper h, int lane) { return h.absolutePos(new BlockPos(1, 2, 1 + lane * 3)); }

    private static ReactorMachineBlockEntity reactor(GameTestHelper h, int lane, int length) {
        return ThermalControlGameTests.exchanger(h.getLevel(), at(h, lane), Direction.UP, length, ExchangerStructure.Kind.REACTOR);
    }

    /** 160 mB of carbon monoxide and 80 mB of oxygen into the tubes at the given temperature, less than one step's flow; one exchanger step; the outlet. */
    private static FluidStack pass(ReactorMachineBlockEntity be, double kelvin) {
        var tube = ThermalControlGameTests.tube(be, 0);
        tube.fill(FluidState.with(new FluidStack(CEProcessFluids.CARBON_MONOXIDE.get(), 160), kelvin, FluidState.ATMOSPHERIC_PA), EXECUTE);
        tube.fill(FluidState.with(new FluidStack(CEFluids.OXYGEN_GAS.get(), 80), kelvin, FluidState.ATMOSPHERIC_PA), EXECUTE);
        for (int tick = 0; tick < 5; tick++) be.thermal().tick();
        return be.thermal().tank(1).getFluid();
    }

    private static int amount(FluidStack stack, Fluid fluid) { return MixtureHelper.extractContents(stack).amounts().getOrDefault(BuiltInRegistries.FLUID.getKey(fluid), 0); }

    @GameTest(template = "test_fractionation")
    public static void aRunOfTubularReactorsFormsAndDropsItsBlocks(GameTestHelper h) {
        var be = reactor(h, 0, 4);
        h.assertTrue(be.formed() && be.getBlockState().is(CEHeating.TUBULAR_REACTOR_CONTROLLER.get()) && be.members().size() == 4 && be.sections() == 4, "Four tubular reactors form one");
        var drops = Block.getDrops(be.getBlockState(), h.getLevel(), be.getBlockPos(), be).stream().map(net.minecraft.world.item.ItemStack::getItem).toList();
        h.assertTrue(drops.contains(CEHeating.TUBULAR_REACTOR.get().asItem()), "The controller drops a tubular reactor");
        h.assertTrue(be.getBlockPos().equals(at(h, 0)) && be.members().getLast().equals(at(h, 0).above(3)), "The column forms upright with its controller at the bottom");
        var lying = at(h, 2);
        for (int index = 0; index < 4; index++)
            h.getLevel().setBlock(lying.east(index), CEHeating.TUBULAR_REACTOR.get().defaultBlockState().setValue(net.createkombinat.block.ThermalCasingBlock.FACING, Direction.EAST), 3);
        for (int index = 0; index < 4; index++)
            h.assertTrue(!(h.getLevel().getBlockEntity(lying.east(index)) instanceof ReactorMachineBlockEntity), "A lying run of tubular reactors does not form");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aHotFeedLeavesAsCarbonDioxideAndAColdOnePassesUnchanged(GameTestHelper h) {
        var cold = pass(reactor(h, 0, 12), 300);
        h.assertTrue(amount(cold, CEProcessFluids.CARBON_DIOXIDE.get()) == 0 && amount(cold, CEProcessFluids.CARBON_MONOXIDE.get()) == 160 && amount(cold, CEFluids.OXYGEN_GAS.get()) == 80,
            "A cold feed passes the tubes unchanged: " + MixtureHelper.extractContents(cold).amounts());
        var hotRun = reactor(h, 1, 12);
        var hot = pass(hotRun, 1000);
        int co2 = amount(hot, CEProcessFluids.CARBON_DIOXIDE.get()), co = amount(hot, CEProcessFluids.CARBON_MONOXIDE.get());
        h.assertTrue(co2 >= 120 && co + co2 <= 160, "A 1000 K feed leaves the tubes mostly burnt to carbon dioxide: " + MixtureHelper.extractContents(hot).amounts());
        h.assertTrue(hotRun.thermal().tank(1).kelvin() > 1000, "The exothermic reaction heats the stream with no coolant in the shell: " + hotRun.thermal().tank(1).kelvin());
        // Somewhere below the runaway the burn is slow enough that the residence time shows; never does the shorter run convert more.
        var seen = new StringBuilder();
        boolean shows = false;
        for (int i = 0; i < 4; i++) {
            double kelvin = 780 + 40 * i;
            int shortCo2 = amount(pass(reactor(h, 2 + i * 2, 2), kelvin), CEProcessFluids.CARBON_DIOXIDE.get()), longCo2 = amount(pass(reactor(h, 3 + i * 2, 12), kelvin), CEProcessFluids.CARBON_DIOXIDE.get());
            seen.append(kelvin).append(" K: ").append(shortCo2).append("/").append(longCo2).append("; ");
            h.assertTrue(shortCo2 <= longCo2, "Shorter tubes never convert more: " + seen);
            shows |= shortCo2 < longCo2;
        }
        h.assertTrue(shows, "Shorter tubes give the stream less time and convert less: " + seen);
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void theShellCarriesTheReactionHeatAway(GameTestHelper h) {
        var adiabatic = reactor(h, 0, 12);
        pass(adiabatic, 1000);
        var be = reactor(h, 1, 12);
        var water = FluidState.with(new FluidStack(Fluids.WATER, 1000), 293.15, FluidState.nominalPascal(Fluids.WATER));
        ThermalControlGameTests.shell(be, 1).fill(water, EXECUTE);
        var out = pass(be, 1000);
        h.assertTrue(be.thermal().tank(3).kelvin() > 293.15 + .01, "The shell-side water is heated: " + be.thermal().tank(3).kelvin());
        h.assertTrue(be.thermal().tank(1).kelvin() < adiabatic.thermal().tank(1).kelvin(), "The cooled tube stream leaves cooler than with an empty shell: "
            + be.thermal().tank(1).kelvin() + " < " + adiabatic.thermal().tank(1).kelvin() + " " + MixtureHelper.extractContents(out).amounts());
        h.succeed();
    }
}

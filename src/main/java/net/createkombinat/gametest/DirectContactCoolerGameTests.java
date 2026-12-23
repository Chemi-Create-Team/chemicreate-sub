package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.DirectContactCoolerBlock;
import net.createkombinat.block.DirectContactCoolerBlock.Section;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CEProcessBlocks;
import net.createkombinat.thermal.AirImpurities;
import net.createkombinat.thermal.FluidState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DirectContactCoolerGameTests {
    private DirectContactCoolerGameTests() { }

    @GameTest(template = "test_fractionation")
    public static void shellAndRoofHaveMatchingCollision(GameTestHelper h) {
        var base = new BlockPos(3, 2, 3);
        stack(h, base, 4);
        var shell = h.getBlockState(base).getCollisionShape(h.getLevel(), h.absolutePos(base)).bounds();
        h.assertTrue(shell.minX == -15./16 && shell.maxX == 31./16 && shell.minZ == -1, "Shell and front flange");
        var roof = h.getBlockState(base.above(3)).getShape(h.getLevel(), h.absolutePos(base.above(3)));
        h.assertTrue(roof.toAabbs().stream().noneMatch(b -> b.maxY > 13./16 && b.minX < 0)
            && roof.bounds().maxY == 1, "Only the central cap reaches full height");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void adjacentTowersJoinOnlyTheirShells(GameTestHelper h) {
        var base = new BlockPos(3, 2, 3);
        var right = base.east(3);
        var further = right.east(3);
        stack(h, base, 4);
        stack(h, right, 4);
        stack(h, further, 4);
        for (int i = 0; i < 4; i++) {
            expectShell(h, base.above(i), false, true);
            expectShell(h, right.above(i), true, true);
            expectShell(h, further.above(i), true, false);
        }
        var firstWater = port(h, base.above(3), Direction.NORTH);
        var secondWater = port(h, right.above(3), Direction.NORTH);
        h.assertTrue(firstWater.fill(new FluidStack(Fluids.WATER, 500), EXECUTE) == 500, "First tower accepts water");
        h.assertTrue(secondWater.getFluidInTank(0).isEmpty(), "Joined shells retain independent tanks");
        var joined = h.getBlockState(right).getCollisionShape(h.getLevel(), h.absolutePos(right)).bounds();
        h.assertTrue(joined.minX == -1 && joined.maxX == 2, "Both sides extend to shared boundaries");

        h.setBlock(right.above(3), Blocks.AIR);
        expectShell(h, base.above(3), false, false);
        expectShell(h, further.above(3), false, false);
        expectShell(h, right.above(2), false, false);
        expectShell(h, base.above(2), false, false);
        expectShell(h, further.above(2), false, false);
        expectShell(h, right, true, true);
        h.setBlock(right.above(3), CEProcessBlocks.DIRECT_CONTACT_COOLER.get().defaultBlockState());
        expectShell(h, right.above(3), true, true);
        h.assertTrue(firstWater.getFluidInTank(0).getAmount() == 500, "Neighbour changes preserve water");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void joinsFollowFacingAndSpacing(GameTestHelper h) {
        var base = new BlockPos(3, 2, 3);
        var block = CEProcessBlocks.DIRECT_CONTACT_COOLER.get();
        var east = block.defaultBlockState().setValue(DirectContactCoolerBlock.FACING, Direction.EAST);
        h.setBlock(base, east);
        h.setBlock(base.south(3), east);
        h.setBlock(base.north(3), east.setValue(DirectContactCoolerBlock.FACING, Direction.WEST));
        h.setBlock(base.east(3), east);
        expectShell(h, base, false, true);
        expectShell(h, base.south(3), true, false);
        expectShell(h, base.north(3), false, false);
        expectShell(h, base.east(3), false, false);
        var shape = h.getBlockState(base).getCollisionShape(h.getLevel(), h.absolutePos(base)).bounds();
        h.assertTrue(shape.minZ == -15./16 && shape.maxZ == 2, "Joined collision rotates with facing");
        h.setBlock(base.south(3), Blocks.AIR);
        expectShell(h, base, false, false);
        h.succeed();
    }

    private static void expectShell(GameTestHelper h, BlockPos pos, boolean left, boolean right) {
        var state = h.getBlockState(pos);
        h.assertTrue(state.getValue(DirectContactCoolerBlock.LEFT) == left
            && state.getValue(DirectContactCoolerBlock.RIGHT) == right, "Shell joins at " + pos + ": " + state);
    }

    private static void stack(GameTestHelper h, BlockPos base, int height) {
        for (int i = 0; i < height; i++) h.setBlock(base.above(i), CEProcessBlocks.DIRECT_CONTACT_COOLER.get().defaultBlockState().setValue(DirectContactCoolerBlock.FACING, Direction.NORTH));
    }

    private static IFluidHandler port(GameTestHelper h, BlockPos pos, Direction side) {
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), side);
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 160)
    public static void coolsAndSaturatesGas(GameTestHelper h) {
        var base = new BlockPos(2, 2, 2);
        stack(h, base, 4);
        var gasIn = port(h, base.above(1), Direction.NORTH); var waterIn = port(h, base.above(3), Direction.NORTH);
        h.assertTrue(gasIn != null && waterIn != null, "ports " + gasIn + " " + waterIn + " " + h.getBlockState(base.above(1)) + h.getBlockState(base.above(3)));
        h.assertTrue(port(h, base.above(2), Direction.NORTH) == null, "middle has no port");
        h.assertTrue(gasIn.fill(new FluidStack(Fluids.WATER, 100), EXECUTE) == 0, "gas inlet takes no water");
        var air = AirImpurities.with(FluidState.with(new FluidStack(CEFluids.AIR_GAS.get(), 2000), 420, 6e5), AirImpurities.AMBIENT);
        h.assertTrue(gasIn.fill(air, EXECUTE) > 0, "gas in");
        h.assertTrue(waterIn.fill(FluidState.with(new FluidStack(Fluids.WATER, 2000), 293.15, 101325), EXECUTE) > 0, "water in");
        h.runAfterDelay(60, () -> {
            var gas = port(h, base.above(3), Direction.UP).drain(100, IFluidHandler.FluidAction.SIMULATE);
            h.assertTrue(!gas.isEmpty() && gas.getFluid() == CEFluids.AIR_GAS.get(), "gas out: " + gas);
            h.assertTrue(Math.abs(FluidState.kelvin(gas) - 296) <= 1.5, "gas out K " + FluidState.kelvin(gas));
            h.assertTrue(Math.abs(FluidState.pascal(gas) - 6e5) <= 3e4, "gas out Pa " + FluidState.pascal(gas));
            double expected = AirImpurities.saturationWaterPpm(296.15, 6e5);
            h.assertTrue(Math.abs(AirImpurities.of(gas).waterPpm() - expected) <= expected * .05, "ppm " + AirImpurities.of(gas).waterPpm() + " vs " + expected);
            var water = port(h, base, Direction.NORTH).drain(100, IFluidHandler.FluidAction.SIMULATE);
            h.assertTrue(water.getFluid() == Fluids.WATER && FluidState.kelvin(water) > 293.15 && FluidState.kelvin(water) < 415, "water out " + water + " K " + FluidState.kelvin(water));
            h.assertTrue(port(h, base, Direction.EAST) == null && port(h, base.above(3), Direction.SOUTH) == null, "other faces closed");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation")
    public static void sectionsFollowTheStack(GameTestHelper h) {
        var base = new BlockPos(2, 2, 2);
        stack(h, base, 5);
        expect(h, base, Section.BOTTOM, Section.INLET, Section.MIDDLE, Section.MIDDLE, Section.TOP);
        h.setBlock(base.above(4), Blocks.AIR);
        expect(h, base, Section.BOTTOM, Section.INLET, Section.MIDDLE, Section.TOP);
        h.setBlock(base.above(1), Blocks.AIR);
        expect(h, base.above(2), Section.BOTTOM, Section.TOP);
        h.succeed();
    }

    private static void expect(GameTestHelper h, BlockPos base, Section... sections) {
        for (int i = 0; i < sections.length; i++) h.assertTrue(h.getBlockState(base.above(i)).getValue(DirectContactCoolerBlock.SECTION) == sections[i], "section " + i + " is " + h.getBlockState(base.above(i)).getValue(DirectContactCoolerBlock.SECTION));
    }
}

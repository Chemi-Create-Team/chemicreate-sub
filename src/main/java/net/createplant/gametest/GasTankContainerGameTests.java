package net.createplant.gametest;

import net.createplant.thermal.FluidForm;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.createplant.CreatePlant;
import net.createplant.block.GasTankContainerBlock;
import net.createplant.item.GasTankContainerItem;
import net.createplant.registry.CEFluids;
import net.createplant.registry.CETransport;
import net.createplant.thermal.FluidThermal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreatePlant.MOD_ID) @PrefixGameTestTemplate(false)
public class GasTankContainerGameTests {
    /** Lays a run of containers east from {@code first}, {@code width} across and {@code length} long. */
    private static void run(GameTestHelper h, BlockPos first, int width, int length) {
        var state = CETransport.GAS_TANK_CONTAINER.get().defaultBlockState().setValue(GasTankContainerBlock.RUN_AXIS, Direction.Axis.X);
        for (int x = 0; x < length; x++) for (int y = 0; y < width; y++) for (int z = 0; z < width; z++) h.setBlock(first.offset(x, y, z), state);
    }

    private static int size(GameTestHelper h, BlockPos pos) { return h.getBlockState(pos).getValue(GasTankContainerBlock.SIZE); }

    private static boolean open(GameTestHelper h, BlockPos pos) { return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), Direction.UP) != null; }

    private static int cell(GameTestHelper h, BlockPos pos) { return h.getBlockState(pos).getValue(GasTankContainerBlock.CELL); }

    private static void stand(GameTestHelper h, BlockPos first, int width, int height) {
        var state = CETransport.GAS_TANK_CONTAINER.get().defaultBlockState().setValue(GasTankContainerBlock.RUN_AXIS, Direction.Axis.Y);
        for (int x = 0; x < width; x++) for (int y = 0; y < height; y++) for (int z = 0; z < width; z++) h.setBlock(first.offset(x, y, z), state);
    }

    @GameTest(template = "test_fractionation")
    public static void anySquareRunFormsAGasTank(GameTestHelper h) {
        var one = new BlockPos(1, 2, 1);
        run(h, one, 1, 1);
        var wide = new BlockPos(1, 2, 4);
        run(h, wide, 2, 6);
        var far = wide.offset(5, 1, 1);
        var root = ((FluidTankBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(wide))).getControllerBE();
        h.assertTrue(size(h, wide) == 2 && size(h, far) == 2 && open(h, far) && root.getWidth() == 2 && root.getHeight() == 6, "A 2 x 2 x 6 run along X is one tank of size 2");
        var cells = new java.util.HashSet<Integer>();
        for (int y = 0; y < 2; y++) for (int z = 0; z < 2; z++) cells.add(cell(h, wide.offset(0, y, z)));
        h.assertTrue(cells.equals(java.util.Set.of(0, 1, 2, 3)) && cell(h, wide.offset(0, 0, 1)) == 0 && cell(h, wide.offset(0, 1, 0)) == 3, "Cells follow a + size * b in model coordinates: " + cells);
        h.runAfterDelay(3, () -> {
            h.assertTrue(size(h, one) == 1 && open(h, one), "A single block is a 1 wide tank");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation")
    public static void anUprightFiveByFiveTankHasDistinctCells(GameTestHelper h) {
        var first = new BlockPos(0, 1, 0);
        stand(h, first, 5, 2);
        var cells = new java.util.HashSet<Integer>();
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) {
            var pos = first.offset(x, 1, z);
            h.assertTrue(size(h, pos) == 5, "Every block of the tank has size 5");
            cells.add(cell(h, pos));
        }
        h.assertTrue(cells.size() == 25 && cells.stream().allMatch(c -> c >= 0 && c < 25), "A 5 x 5 layer has 25 distinct cells: " + cells);
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aLayerFillsInOneGoOnTopOfAWideUprightTank(GameTestHelper h) {
        var first = new BlockPos(1, 1, 1);
        stand(h, first, 3, 2);
        var top = first.offset(1, 2, 1);
        var state = CETransport.GAS_TANK_CONTAINER.get().defaultBlockState().setValue(GasTankContainerBlock.RUN_AXIS, Direction.Axis.Y);
        h.setBlock(top, state);
        int placed = GasTankContainerItem.fillLayer(h.getLevel(), h.absolutePos(top), state, 64);
        h.assertTrue(placed == 8, "The rest of the layer is filled: " + placed);
        h.runAfterDelay(3, () -> {
            var root = ((FluidTankBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(first))).getControllerBE();
            h.assertTrue(root.getWidth() == 3 && root.getHeight() == 3 && size(h, top) == 3, "The tank is 3 x 3 and one higher: " + root.getWidth() + "x" + root.getHeight());
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation")
    public static void aFinishedTankHoldsGasOnlyAndFormsAgainWhenRepaired(GameTestHelper h) {
        var first = new BlockPos(2, 2, 2);
        run(h, first, 2, 5);
        var handler = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(first.east(2)), Direction.NORTH);
        h.assertTrue(handler != null && handler.fill(new FluidStack(net.createplant.registry.CEPetroFluids.DIESEL.get(), 1000), FluidAction.SIMULATE) == 0, "A liquid is turned away");
        var gas = FluidThermal.at(new FluidStack(CEFluids.NITROGEN_GAS.get(), 4000), 293.15);
        h.assertTrue(handler.fill(gas, FluidAction.EXECUTE) == 4000, "Nitrogen goes in");
        var last = first.offset(4, 1, 1);
        var removed = h.getBlockState(last);
        h.setBlock(last, net.minecraft.world.level.block.Blocks.AIR);
        h.runAfterDelay(3, () -> {
            h.assertTrue(((FluidTankBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(first))).getControllerBE().getHeight() == 4, "Without one block the run is a shorter tank");
            h.setBlock(last, removed.setValue(GasTankContainerBlock.SIZE, 0));
            h.runAfterDelay(3, () -> {
                var root = ((FluidTankBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(first))).getControllerBE();
                h.assertTrue(size(h, first) == 2 && open(h, first) && root.getTankInventory().getFluidAmount() == 4000 - 4000 / 20,
                    "Putting the block back finishes the tank again, keeping all the gas but the removed block's share, as Create's tanks do: " + root.getTankInventory().getFluidAmount());
                h.succeed();
            });
        });
    }

    @GameTest(template = "test_fractionation")
    public static void wetGasLeavesDrainWaterAtTheBottom(GameTestHelper h) {
        var first=new BlockPos(2,2,2);
        run(h,first,1,2);
        var world=h.getLevel();
        var at=h.absolutePos(first);
        var side=world.getCapability(Capabilities.FluidHandler.BLOCK,at,Direction.NORTH);
        var drain=world.getCapability(Capabilities.FluidHandler.BLOCK,at,Direction.DOWN);
        var wet=net.createplant.mixture.MixtureHelper.merge(new FluidStack(CEFluids.NITROGEN_GAS.get(),500),
            FluidForm.STEAM.stack(100*net.createplant.thermal.Steam.ratio()),true);
        h.assertTrue(side!=null && drain!=null && side.fill(wet,FluidAction.EXECUTE)==wet.getAmount(),"Wet gas enters the tank as one mixture");
        h.runAfterDelay(24,()-> {
            var water=new FluidStack(net.minecraft.world.level.material.Fluids.WATER,100);
            h.assertTrue(drain.drain(water,FluidAction.SIMULATE).getAmount()==100 &&
                drain.drain(water,FluidAction.EXECUTE).getAmount()==100,"A bottom pump can take the condensed water");
            h.assertTrue(side.getFluidInTank(0).is(CEFluids.NITROGEN_GAS.get()) && side.getFluidInTank(0).getAmount()==500,
                "Draining the water keeps the original dry gas volume");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation")
    public static void aTankRunsThreeBlocksPerWidthAndTakesNoPipeOnItsHeads(GameTestHelper h) {
        var first = new BlockPos(1, 2, 1);
        run(h, first, 1, 4);
        var level = h.getLevel();
        var root = ((FluidTankBlockEntity) level.getBlockEntity(h.absolutePos(first))).getControllerBE();
        h.assertTrue(root.getHeight() == 3, "A 1 x 1 tank is at most 3 long: " + root.getHeight());
        h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(first), Direction.WEST) == null
            && level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(first.east(2)), Direction.EAST) == null, "No pipe connects to a dished head");
        h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(first), Direction.NORTH) != null
            && level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(first.east()), Direction.UP) != null, "The shell takes pipes");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aSliceFillsInOneGoAtTheEndOfAWideLyingTank(GameTestHelper h) {
        var first = new BlockPos(1, 2, 1);
        run(h, first, 2, 2);
        var end = first.offset(2, 1, 0);
        var state = CETransport.GAS_TANK_CONTAINER.get().defaultBlockState().setValue(GasTankContainerBlock.RUN_AXIS, Direction.Axis.X);
        h.runAfterDelay(3, () -> {
            h.setBlock(end, state);
            int placed = GasTankContainerItem.fillLayer(h.getLevel(), h.absolutePos(end), state, 64);
            h.assertTrue(placed == 3, "The rest of the end slice is filled: " + placed);
            h.runAfterDelay(3, () -> {
                var root = ((FluidTankBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(first))).getControllerBE();
                h.assertTrue(root.getWidth() == 2 && root.getHeight() == 3, "The tank is 2 x 2 and one longer: " + root.getWidth() + "x" + root.getHeight());
                h.succeed();
            });
        });
    }
}

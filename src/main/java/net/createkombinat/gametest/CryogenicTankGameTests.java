package net.createkombinat.gametest;

import net.createkombinat.thermal.FluidForm;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.CryogenicTankBlock;
import net.createkombinat.block.CryogenicTankShellBlock;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CETransport;
import net.createkombinat.thermal.FluidThermal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class CryogenicTankGameTests {
    /** Lays a run of containers east from {@code first}, {@code width} across and {@code length} long. */
    private static void run(GameTestHelper h, BlockPos first, int width, int length) {
        var block = width == 3 ? CETransport.CRYOGENIC_TANK_3X3 : width == 2 ? CETransport.CRYOGENIC_TANK_2X2 : CETransport.CRYOGENIC_TANK;
        var state = block.get().defaultBlockState().setValue(CryogenicTankBlock.RUN_AXIS, Direction.Axis.X);
        for (int x = 0; x < length; x++) h.setBlock(first.offset(x, 0, 0), state);
    }

    private static FluidTankBlockEntity root(GameTestHelper h, BlockPos pos) {
        return ((FluidTankBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(pos))).getControllerBE();
    }

    @GameTest(template = "test_fractionation")
    public static void wetGasLeavesDrainWaterAtTheBottom(GameTestHelper h) {
        var first=new BlockPos(2,2,2);
        run(h,first,1,2);
        var world=h.getLevel();
        var at=h.absolutePos(first);
        var side=world.getCapability(Capabilities.FluidHandler.BLOCK,at,Direction.NORTH);
        var drain=world.getCapability(Capabilities.FluidHandler.BLOCK,at,Direction.DOWN);
        var wet=net.createkombinat.mixture.MixtureHelper.merge(new FluidStack(CEFluids.NITROGEN_GAS.get(),500),
            FluidForm.STEAM.stack(100*net.createkombinat.thermal.Steam.ratio()),true);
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
    public static void aOneByOneTankRunsFiveBlocksAndTakesNoPipeOnItsHeads(GameTestHelper h) {
        var first = new BlockPos(1, 2, 1);
        run(h, first, 1, 6);
        var level = h.getLevel();
        h.assertTrue(root(h, first).getHeight() == 5, "A 1 x 1 tank is at most 5 long: " + root(h, first).getHeight());
        h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(first), Direction.WEST) == null
            && level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(first.east(4)), Direction.EAST) == null, "No pipe connects to a dished head");
        h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(first), Direction.NORTH) != null
            && level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(first.east()), Direction.UP) != null, "The shell takes pipes");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aWideTankStandsOnOneCentreBlockAndHoldsSpanSquaredPerBlock(GameTestHelper h) {
        var core = new BlockPos(2, 3, 3);
        run(h, core, 2, 4);
        var small = new BlockPos(2, 1, 6);
        run(h, small, 1, 3);
        h.runAfterDelay(3, () -> {
            for (int x = 0; x < 4; x++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) if (dy != 0 || dz != 0)
                h.assertBlockPresent(CETransport.CRYOGENIC_TANK_SHELL.get(), core.offset(x, dy, dz));
            var wide = root(h, core);
            h.assertTrue(wide.getHeight() == 4, "A 2 x 2 run of four centre blocks is one tank: " + wide.getHeight());
            int one = root(h, small).getTankInventory().getCapacity() / 3;
            h.assertTrue(wide.getTankInventory().getCapacity() == one * 4 * 4, "Each 2 x 2 block holds four times a 1 x 1 block: " + wide.getTankInventory().getCapacity());
            h.setBlock(core, net.minecraft.world.level.block.Blocks.AIR);
            h.runAfterDelay(3, () -> {
                for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++)
                    h.assertBlockNotPresent(CETransport.CRYOGENIC_TANK_SHELL.get(), core.offset(0, dy, dz));
                h.assertBlockPresent(CETransport.CRYOGENIC_TANK_SHELL.get(), core.offset(1, 1, 0));
                h.succeed();
            });
        });
    }

    @GameTest(template = "test_fractionation")
    public static void aWideTankTakesPipesOnItsSideShellsAndGrowsAStubToThem(GameTestHelper h) {
        var core = new BlockPos(2, 3, 3);
        run(h, core, 2, 2);
        var level = h.getLevel();
        var side = core.north();
        h.assertTrue(CryogenicTankShellBlock.outward(h.getBlockState(side)) == Direction.NORTH, "The north edge faces north");
        h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(side), Direction.NORTH) != null, "A pipe can fill the tank through its side shell");
        h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(side), Direction.WEST) == null
            && level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(core.north().above()), Direction.NORTH) == null, "Heads and corners take no pipe");
        var pipe = com.simibubi.create.AllBlocks.FLUID_PIPE.get().defaultBlockState()
            .setValue(net.minecraft.world.level.block.PipeBlock.NORTH, true).setValue(net.minecraft.world.level.block.PipeBlock.SOUTH, true)
            .setValue(net.minecraft.world.level.block.PipeBlock.EAST, false).setValue(net.minecraft.world.level.block.PipeBlock.WEST, false)
            .setValue(net.minecraft.world.level.block.PipeBlock.UP, false).setValue(net.minecraft.world.level.block.PipeBlock.DOWN, false);
        h.setBlock(side.north(), pipe);
        h.runAfterDelay(3, () -> {
            h.assertTrue(h.getBlockState(side).getValue(CryogenicTankShellBlock.PIPE), "The tank reaches out to the pipe");
            h.setBlock(side.north(), net.minecraft.world.level.block.Blocks.AIR);
            h.runAfterDelay(3, () -> {
                h.assertTrue(!h.getBlockState(side).getValue(CryogenicTankShellBlock.PIPE), "The stub goes when the pipe goes");
                h.succeed();
            });
        });
    }

    @GameTest(template = "test_fractionation")
    public static void uprightSections(GameTestHelper h) { sections(h, Direction.UP); }

    @GameTest(template = "test_fractionation")
    public static void eastSections(GameTestHelper h) { sections(h, Direction.EAST); }

    @GameTest(template = "test_fractionation")
    public static void northSections(GameTestHelper h) { sections(h, Direction.NORTH); }

    private static void sections(GameTestHelper h, Direction face) {
        var level = h.getLevel();
        var axis = face.getAxis();
        var origin = h.absolutePos(new BlockPos(2, 2, 3));
        var block = CETransport.CRYOGENIC_TANK.get();
        var state = block.defaultBlockState().setValue(CryogenicTankBlock.RUN_AXIS, axis);
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        java.util.function.IntFunction<net.minecraft.world.item.ItemStack> extend = count -> {
            var stack = new net.minecraft.world.item.ItemStack(block, count);
            player.setItemInHand(hand, stack);
            stack.useOn(new net.minecraft.world.item.context.UseOnContext(player, hand,
                new net.minecraft.world.phys.BlockHitResult(origin.getCenter().relative(face, .5), face, origin, false)));
            return stack;
        };
        level.setBlockAndUpdate(origin, state);
        var first = (FluidTankBlockEntity)level.getBlockEntity(origin);
        int one = first.getTankInventory().getCapacity();
        first.getTankInventory().fill(new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 500), FluidAction.EXECUTE);
        for (int width = 2; width <= 3; width++) {
            for (int u = 0; u < width; u++) for (int v = 0; v < width; v++)
                if (Math.max(u, v) == width - 1)
                    level.setBlockAndUpdate(net.createkombinat.block.SizedCryogenicTankBlock.cell(origin, axis, u, v), state);
            h.assertTrue(first.getControllerBE().getWidth() == width, "Expected width " + width + " on " + axis);
        }
        h.assertTrue(extend.apply(8).getCount() == 8 && level.isEmptyBlock(origin.relative(face)), "No partial layer");
        h.assertTrue(extend.apply(9).isEmpty(), "Layer costs nine items");
        h.runAfterDelay(5, () -> {
            var owner = first.getControllerBE();
            h.assertTrue(owner.getWidth() == 3 && owner.getHeight() == 2, "Two full sections " + owner.getWidth() + "x" + owner.getHeight());
            h.assertTrue(owner.getTankInventory().getCapacity() == 18 * one && owner.getTankInventory().getFluidAmount() == 500, "Contents and volume");
            for (int layer = 0; layer < 2; layer++) {
                var cells = new java.util.HashSet<Integer>();
                for (int u = 0; u < 3; u++) for (int v = 0; v < 3; v++) {
                    var at = net.createkombinat.block.TankCells.at(owner, layer, u, v);
                    var part = level.getBlockState(at);
                    h.assertTrue(part.getValue(CryogenicTankBlock.SIZE) == 3, "Formed size");
                    cells.add(part.getValue(CryogenicTankBlock.CELL));
                }
                h.assertTrue(cells.size() == 9, "All model parts");
            }
            level.removeBlock(origin.relative(face), false);
            h.runAfterDelay(5, () -> {
                var roots = new java.util.HashSet<FluidTankBlockEntity>();
                for (int i = 0; i < 2; i++) for (int u = 0; u < 3; u++) for (int v = 0; v < 3; v++) {
                    var at = net.createkombinat.block.SizedCryogenicTankBlock.cell(origin.relative(face, i), axis, u, v);
                    if (level.getBlockEntity(at) instanceof FluidTankBlockEntity tank) roots.add(tank.getControllerBE());
                }
                h.assertTrue(roots.stream().mapToInt(t -> t.getTankInventory().getFluidAmount()).sum() == 500, "Water after split");
                h.succeed();
            });
        });
    }
}

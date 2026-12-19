package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.AgriculturalSprayerBlock;
import net.createkombinat.block.PressureValveBlock;
import net.createkombinat.block.entity.FuelCellBlockEntity;
import net.createkombinat.block.entity.PressureValveBlockEntity;
import net.createkombinat.block.entity.ReciprocatingCylinderBlockEntity;
import net.createkombinat.client.GoggleSpec;
import net.createkombinat.registry.CEAgriculture;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CEFuelCell;
import net.createkombinat.registry.CEPressure;
import net.createkombinat.registry.CEProcessFluids;
import net.createkombinat.registry.CEReciprocating;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** Every machine's goggles keep the same keys in the same order, whether it is idle or working: status, process, tanks, conditions, equipment, throughput, hint. */
@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class GoggleMachinesGameTests {
    private static final List<String> TAIL = List.of("goggle_spec.conditions", "goggle_spec.equipment", "goggle_spec.throughput", "goggle_spec.hint");

    /** The keys of a readout's lines, the status line aside. */
    private static List<String> keys(GoggleSpec.Readout readout) {
        var lines = new ArrayList<Component>();
        GoggleSpec.render(lines, readout, false);
        return lines.stream().skip(1).map(line -> line.getString().split(":", 2)[0].strip()).toList();
    }

    private static void sameKeys(GameTestHelper h, String machine, GoggleSpec.Readout idle, GoggleSpec.Readout working) {
        var first = keys(idle);
        var second = keys(working);
        h.assertTrue(first.equals(second), machine + " keeps its lines whatever it is doing: " + first + " / " + second);
        var tail = TAIL.stream().map(key -> Component.translatable(key.replace("goggle_spec.", "goggle_spec." + CreateKombinat.MOD_ID + ".")).getString()).toList();
        h.assertTrue(first.size() >= 5 && first.subList(first.size() - 4, first.size()).equals(tail) && first.getFirst().equals(Component.translatable("goggle_spec." + CreateKombinat.MOD_ID + ".process").getString()),
            machine + " lists the process first and conditions, equipment, throughput and hint last: " + first);
        h.assertTrue(!idle.running() && working.running(), machine + " reads idle, then running: " + idle.status() + " / " + working.status());
    }

    @GameTest(template = "test_reactor", timeoutTicks = 100)
    public static void aFuelCellKeepsItsKeysIdleAndRunning(GameTestHelper h) {
        BlockPos pos = new BlockPos(2, 2, 2);
        h.setBlock(pos, CEFuelCell.FUEL_CELL.get());
        var cell = (FuelCellBlockEntity) h.getBlockEntity(pos);
        var idle = cell.readout();
        var ports = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), Direction.UP);
        ports.fill(new FluidStack(CEFluids.HYDROGEN_GAS.get(), 1000), EXECUTE);
        ports.fill(new FluidStack(CEFluids.OXYGEN_GAS.get(), 500), EXECUTE);
        h.runAfterDelay(5, () -> {
            long time = h.getLevel().getGameTime();
            for (int i = 0; i < 3; i++) cell.supplied(200, true, time);
            sameKeys(h, "the fuel cell", idle, cell.readout());
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation")
    public static void aSprayerKeepsItsKeysIdleAndRunning(GameTestHelper h) {
        BlockPos pos = new BlockPos(6, 3, 6);
        h.setBlock(pos, CEAgriculture.SPRAYER.get().defaultBlockState().setValue(AgriculturalSprayerBlock.FACING, Direction.EAST));
        var sprayer = (net.createkombinat.block.entity.AgriculturalSprayerBlockEntity) h.getBlockEntity(pos);
        var idle = sprayer.readout();
        h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), Direction.WEST).fill(new FluidStack(CEProcessFluids.LIQUID_FERTILIZER.get(), 100), EXECUTE);
        h.setBlock(pos.south(), Blocks.REDSTONE_BLOCK);
        h.runAfterDelay(5, () -> {
            sameKeys(h, "the sprayer", idle, sprayer.readout());
            h.succeed();
        });
    }

    @GameTest(template = "test_empty")
    public static void aStorageTankKeepsItsKeysEmptyAndFull(GameTestHelper h) {
        BlockPos pos = new BlockPos(2, 2, 2);
        h.setBlock(pos, AllBlocks.FLUID_TANK.get());
        var tank = (FluidTankBlockEntity) h.getBlockEntity(pos);
        var empty = GoggleSpec.tank(tank);
        tank.getTankInventory().setFluid(new FluidStack(Fluids.WATER, 4000));
        var full = GoggleSpec.tank(tank);
        h.assertTrue(keys(empty).equals(keys(full)) && keys(full).getLast().equals(Component.translatable("goggle_spec." + CreateKombinat.MOD_ID + ".hint").getString()), "a tank lists the same keys empty and full: " + keys(empty) + " / " + keys(full));
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void aCylinderKeepsItsKeysEmptyAndFull(GameTestHelper h) {
        BlockPos pos = new BlockPos(2, 2, 2);
        h.setBlock(pos, CEReciprocating.CYLINDER.get());
        var cylinder = (ReciprocatingCylinderBlockEntity) h.getBlockEntity(pos);
        var empty = cylinder.readout();
        cylinder.outlet().fillAt(new FluidStack(CEFluids.HYDROGEN_GAS.get(), 100), 300, EXECUTE);
        h.assertTrue(keys(empty).equals(keys(cylinder.readout())) && keys(empty).size() == 7, "a cylinder lists the same keys empty and full: " + keys(empty) + " / " + keys(cylinder.readout()));
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void aValveKeepsItsKeysIdleAndPassing(GameTestHelper h) {
        BlockPos pos = new BlockPos(2, 2, 2);
        h.setBlock(pos, CEPressure.REDUCER.get());
        var valve = (PressureValveBlockEntity) h.getBlockEntity(pos);
        var idle = valve.readout();
        valve.port(h.getBlockState(pos).getValue(PressureValveBlock.FACING).getOpposite()).fill(new FluidStack(CEFluids.HYDROGEN_GAS.get(), 100), EXECUTE);
        sameKeys(h, "the valve", idle, valve.readout());
        h.succeed();
    }
}

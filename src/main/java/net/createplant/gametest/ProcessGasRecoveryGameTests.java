package net.createplant.gametest;

import net.createplant.thermal.FluidForm;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.createplant.CreatePlant;
import net.createplant.block.PulsationTubeBlock;
import net.createplant.block.entity.FlareTipBlockEntity;
import net.createplant.registry.CEFlare;
import net.createplant.registry.CEFluids;
import net.createplant.registry.CEProcessFluids;
import net.createplant.registry.CESafety;
import net.createplant.registry.CETransport;
import net.createplant.registry.CEWaterTreatment;
import net.createplant.cloud.CloudVolume;
import net.createplant.cloud.GasCloud;
import net.createplant.cloud.GasClouds;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

@GameTestHolder(CreatePlant.MOD_ID) @PrefixGameTestTemplate(false)
public final class ProcessGasRecoveryGameTests {
    @GameTest(template = "test_petrochemical", timeoutTicks = 170)
    public static void removingAPipeWithHighPressureSteamTriggersAnIncident(GameTestHelper h) {
        var sourceAt = new BlockPos(1, 2, 3);
        var pipe = sourceAt.east(2);
        var source = receiver(h, sourceAt);
        var destination = receiver(h, sourceAt.east(3));
        h.setBlock(pipe, AllBlocks.FLUID_PIPE.getDefaultState().setValue(FluidPipeBlock.EAST, true).setValue(FluidPipeBlock.WEST, true));
        h.assertTrue(source.getTankInventory().fill(FluidForm.HIGH_PRESSURE_STEAM.stack(500), EXECUTE) == 500,
            "The pipe uses a finite charge of steam");
        pump(h, sourceAt.east()).generatedSpeed.setValue(64);
        var level = h.getLevel();
        var incident = h.absolutePos(pipe);
        h.startSequence().thenWaitUntil(() ->
            h.assertTrue(!destination.getTankInventory().isEmpty(), "High-pressure steam passed through a Create pipe")
        ).thenExecute(() -> {
            h.assertTrue(GasClouds.in(level, new AABB(incident)).isEmpty(), "An intact pipe produces no residue");
            h.setBlock(pipe, Blocks.AIR);
        }).thenWaitUntil(() ->
            h.assertTrue(net.createplant.thermal.Steam.is(onlyCloud(h, incident).content()), "The removed pipe leaves a water steam cloud")
        ).thenSucceed();
    }

    @GameTest(template = "test_rbmk", timeoutTicks = 80)
    public static void steamVentedFromARealFlareCanBeRecovered(GameTestHelper h) {
        var tip = h.absolutePos(new BlockPos(3, 10, 5));
        var level = h.getLevel();
        for (int y = 1; y <= 70; y++) level.removeBlock(tip.above(y), false);
        var pipe = AllBlocks.FLUID_PIPE.getDefaultState().setValue(FluidPipeBlock.UP, true).setValue(FluidPipeBlock.DOWN, true);
        for (int y = 1; y <= 3; y++) level.setBlockAndUpdate(tip.below(y), pipe);
        level.setBlockAndUpdate(tip, CEFlare.TIP.get().defaultBlockState());
        var flare = (FlareTipBlockEntity) level.getBlockEntity(tip);
        h.assertTrue(port(h, tip, Direction.DOWN).fill(FluidForm.STEAM.stack(600), EXECUTE) == 600, "A clear chimney accepts steam");
        h.succeedWhen(() -> {
            h.assertTrue(flare.vented() == 600 && flare.gas().isEmpty(), "The existing flare has vented the charge");
            int collected = GasClouds.collect(level, tip.above(), FluidStack.EMPTY, 1000).getAmount();
            h.assertTrue(collected > 0 && collected <= 600, "Recoverable exhaust is bounded by the amount actually vented");
        });
    }

    @GameTest(template = "test_reactor")
    public static void voxelVolumeFillsByLayerAndStopsAtADoor(GameTestHelper h) {
        var level = h.getLevel();
        var start = new BlockPos(4, 3, 5);
        var origin = h.absolutePos(start);
        for (int x = 2; x <= 8; x++) for (int y = 1; y <= 5; y++) for (int z = 3; z <= 7; z++) {
            if (x == 2 || x == 8 || y == 1 || y == 5 || z == 3 || z == 7 || x == 5)
                h.setBlock(new BlockPos(x, y, z), Blocks.STONE);
        }
        var door = new BlockPos(5, 2, 5);
        var lower = Blocks.IRON_DOOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        h.setBlock(door, lower);
        h.setBlock(door.above(), lower.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,
            net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        var ceiling = CloudVolume.build(level, origin, 1, true);
        var floor = CloudVolume.build(level, origin, 1, false);
        h.assertTrue(ceiling.size() == 8 && floor.size() == 8, "Small clouds fill eight cells");
        h.assertTrue(ceiling.bounds().maxY > floor.bounds().maxY && floor.bounds().minY < ceiling.bounds().minY,
            "Ceiling and floor priorities produce different occupied layers");
        var beyond = h.absolutePos(door.east());
        var closed = CloudVolume.build(level, origin, 5000, true);
        h.assertTrue(!closed.contains(beyond) && !CloudVolume.reachable(level, origin, 4).contains(beyond),
            "A closed door and the adjacent wall stop volume and sampling");
        level.setBlock(h.absolutePos(door), lower.setValue(BlockStateProperties.OPEN, true), Block.UPDATE_CLIENTS);
        level.setBlock(h.absolutePos(door.above()), lower.setValue(BlockStateProperties.OPEN, true)
            .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS);
        var open = CloudVolume.build(level, origin, 5000, true);
        h.assertTrue(open.contains(beyond) && CloudVolume.reachable(level, origin, 4).contains(beyond),
            "Opening the door connects both rooms");
        h.succeed();
    }

    @GameTest(template = "test_rbmk", timeoutTicks = 145)
    public static void cloudMergesPersistsAndDissipatesOutside(GameTestHelper h) {
        var level = h.getLevel();
        var origin = h.absolutePos(new BlockPos(7, 12, 7));
        for (int y = 0; y <= 70; y++) level.removeBlock(origin.above(y), false);
        GasClouds.release(level, origin, new FluidStack(Fluids.WATER, 1000));
        h.assertTrue(GasClouds.in(level, new AABB(origin)).isEmpty(), "Unregistered water creates no cloud");
        var stack = steam(1000);
        net.createplant.thermal.FluidState.setKelvin(stack, 573.15);
        GasClouds.release(level, origin, stack);
        var cloud = onlyCloud(h, origin);
        h.assertTrue(cloud.lifetime() == 100 && cloud.volume().size() == 58, "Open sky shortens 600 ticks to 100 and 1000 mB has 58 cells");
        GasClouds.release(level, origin, stack.copyWithAmount(2000));
        h.assertTrue(onlyCloud(h, origin) == cloud && cloud.amount() == 3000 && cloud.lifetime() == 166, "Matching steam merges into a single cloud");
        GasClouds.release(level, origin, FluidForm.SUPERHEATED_STEAM.stack(100));
        h.assertTrue(GasClouds.in(level, new AABB(origin)).size() == 2, "Steam grades keep distinct clouds");
        h.runAfterDelay(105, () -> {
            var saved = cloud.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            var loaded = new GasCloud(CESafety.GAS_CLOUD.get(), level);
            loaded.load(saved);
            h.assertTrue(loaded.volume().sameCells(cloud.volume()) && loaded.amount() == cloud.amount() && loaded.age() == cloud.age()
                && FluidStack.isSameFluidSameComponents(loaded.content(), stack), "Entity NBT preserves cells, amount, age and fluid components");
            h.assertTrue(cloud.volume().size() > 58, "A combined charge expands on its scheduled rebuild");
            var max = CloudVolume.build(level, origin, 20000, true);
            h.assertTrue(max.size() == 512 && max.bounds().getXsize() <= 17 && max.bounds().getYsize() <= 9 && max.bounds().getZsize() <= 17,
                "Even the largest cloud stays inside the fixed box");
            h.succeed();
        });
    }

    private static FluidStack steam(int amount) { return FluidForm.STEAM.stack(amount); }

    private static GasCloud onlyCloud(GameTestHelper h, BlockPos pos) {
        var clouds = GasClouds.in(h.getLevel(), new AABB(pos));
        h.assertTrue(clouds.size() == 1, "Expected exactly one cloud at the source, got " + clouds.size());
        return clouds.getFirst();
    }

    private static IFluidHandler port(GameTestHelper h, BlockPos position, Direction side) {
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, position, side);
    }

    private static FluidTankBlockEntity receiver(GameTestHelper h, BlockPos pos) {
        h.setBlock(pos, CETransport.GAS_RECEIVER.get().defaultBlockState().setValue(PulsationTubeBlock.AXIS, Direction.Axis.X));
        return (FluidTankBlockEntity) h.getBlockEntity(pos);
    }

    private static CreativeMotorBlockEntity pump(GameTestHelper h, BlockPos pos) {
        h.setBlock(pos, AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
        h.setBlock(pos.south(), AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        return motor(h, pos.south().west(), Direction.EAST);
    }

    private static CreativeMotorBlockEntity motor(GameTestHelper h, BlockPos pos, Direction facing) {
        h.setBlock(pos, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, facing));
        var motor = (CreativeMotorBlockEntity) h.getBlockEntity(pos);
        motor.generatedSpeed.setValue(0);
        return motor;
    }
}

package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ForcedDraftCoolerBlock;
import net.createkombinat.block.entity.ForcedDraftCoolerBlockEntity;
import net.createkombinat.registry.CEForcedDraftCooler;
import net.createkombinat.thermal.FluidForm;
import net.createkombinat.thermal.FluidState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class ForcedDraftCoolerGameTests {
    private static final BlockPos BASE = new BlockPos(3, 2, 3);

    private static boolean place(GameTestHelper h, BlockPos base, Direction front, ItemStack kit) {
        var context = new DirectionalPlaceContext(h.getLevel(), h.absolutePos(base), front.getOpposite(), kit, Direction.UP);
        return ((BlockItem)kit.getItem()).place(context).consumesAction();
    }

    private static void slice(GameTestHelper h, BlockPos pos, Direction front) {
        h.assertTrue(place(h, pos, front, new ItemStack(CEForcedDraftCooler.COOLER.get())), "Slice placement failed at " + pos);
    }

    private static ForcedDraftCoolerBlockEntity cooler(GameTestHelper h, BlockPos pos) {
        return (ForcedDraftCoolerBlockEntity)h.getBlockEntity(pos);
    }

    private static IFluidHandler header(GameTestHelper h, BlockPos pos, Direction side) {
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos.above(2)), side);
    }

    private static void westboundPump(GameTestHelper h, BlockPos pump) {
        h.setBlock(pump, AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING, Direction.WEST));
        h.setBlock(pump.south(), AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        h.setBlock(pump.south().west(), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void everyBlockOfALongestBankIsMeasuredAsOneMachine(GameTestHelper h) {
        for (int i = 0; i < ForcedDraftCoolerBlock.MAX_LENGTH; i++) slice(h, BASE.south(i), Direction.NORTH);
        h.runAfterDelay(20, () -> {
            var masters = new java.util.TreeMap<String, String>();
            for (int z = -1; z <= ForcedDraftCoolerBlock.MAX_LENGTH; z++) for (int y = -1; y < 4; y++) for (int dx = -3; dx <= 3; dx++) {
                var at = h.absolutePos(BASE.south(z).above(y).east(dx));
                var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(h.getLevel().getBlockState(at).getBlock());
                if (!id.getNamespace().equals("create_kombinat")) continue;
                masters.put(z + "," + y + "," + dx + " " + id.getPath(), String.valueOf(net.createkombinat.control.ProcessMeasurement.master(h.getLevel(), at)));
            }
            h.assertTrue(masters.values().stream().distinct().count() == 1 && !masters.containsValue("null"), "One master for the whole bank: " + masters);
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation")
    public static void formingTheBankOpensTheBranchOfAnExistingCreateTee(GameTestHelper h) {
        slice(h, BASE, Direction.NORTH);
        slice(h, BASE.south(), Direction.NORTH);
        var tee = BASE.above(2).north();
        var pipe = AllBlocks.FLUID_PIPE.getDefaultState();
        for (var direction : Direction.values())
            pipe = pipe.setValue(FluidPipeBlock.PROPERTY_BY_DIRECTION.get(direction), direction.getAxis() == Direction.Axis.X);
        for (int dx = -1; dx <= 1; dx++) h.setBlock(tee.east(dx), pipe);
        h.runAfterDelay(3, () -> {
            h.assertTrue(!h.getBlockState(tee).getValue(FluidPipeBlock.PROPERTY_BY_DIRECTION.get(Direction.SOUTH)), "Incomplete bank should not open the tee");
            slice(h, BASE.south(2), Direction.NORTH);
        });
        h.runAfterDelay(10, () -> {
            var state = h.getBlockState(tee);
            for (var side : new Direction[]{Direction.WEST, Direction.EAST, Direction.SOUTH})
                h.assertTrue(state.getValue(FluidPipeBlock.PROPERTY_BY_DIRECTION.get(side)), "The newly formed header must connect the " + side + " branch");
            h.getLevel().destroyBlock(h.absolutePos(BASE.south(2)), false);
        });
        h.runAfterDelay(16, () -> {
            h.assertTrue(!h.getBlockState(tee).getValue(FluidPipeBlock.PROPERTY_BY_DIRECTION.get(Direction.SOUTH)), "The straight pipe is restored on dismantle");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 260)
    public static void createPumpsDriveFluidThroughTheRunningBank(GameTestHelper h) {
        BlockPos front = new BlockPos(14, 2, 10);
        BlockPos back = front.west(2);
        BlockPos intake = front.above(2), discharge = back.above(2);
        var pipe = AllBlocks.FLUID_PIPE.getDefaultState();
        for (Direction side : Direction.values())
            pipe = pipe.setValue(FluidPipeBlock.PROPERTY_BY_DIRECTION.get(side), side.getAxis() == Direction.Axis.X);
        // Install one line before assembly and the other afterwards.
        h.setBlock(intake.east(), pipe);
        westboundPump(h, intake.east(2));
        h.setBlock(intake.east(3), AllBlocks.FLUID_TANK.getDefaultState());
        BlockPos fan = front.west();
        h.setBlock(fan.below(2), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.UP));
        h.setBlock(fan.below(), AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        for (int i = 0; i < 3; i++) slice(h, front.west(i), Direction.EAST);
        h.setBlock(discharge.west(), pipe);
        westboundPump(h, discharge.west(2));
        h.setBlock(discharge.west(3), AllBlocks.FLUID_TANK.getDefaultState());
        var source = ((FluidTankBlockEntity)h.getBlockEntity(intake.east(3))).getTankInventory();
        var receiver = ((FluidTankBlockEntity)h.getBlockEntity(discharge.west(3))).getTankInventory();
        var feed = FluidForm.WARM_WATER.stack(1000);
        source.fill(feed, EXECUTE);
        h.runAfterDelay(4, () -> {
            for (var motor : new BlockPos[]{fan.below(2), intake.east().south(), discharge.west(3).south()})
                ((CreativeMotorBlockEntity)h.getBlockEntity(motor)).generatedSpeed.setValue(64);
        });
        h.succeedWhen(() -> {
            h.assertTrue(Math.abs(cooler(h, fan).getSpeed()) == 64, "Drive shaft should couple even if the motor was installed first");
            h.assertTrue(receiver.getFluidAmount() == 1000, "Recover the entire batch via the outlet pump; stored " + receiver.getFluidAmount() + " mB");
            h.assertTrue(FluidState.kelvin(receiver.getFluid()) < FluidState.kelvin(feed), "The product in the remote Create tank must be cooler");
        });
    }

    @GameTest(template = "test_fractionation")
    public static void onlyCompleteFanBaysFormAndExposeTheirEnds(GameTestHelper h) {
        Direction face = Direction.WEST;
        IFluidHandler previousInlet = null;
        for (int length = 1; length <= 13; length++) {
            BlockPos last = BASE.east(length - 1);
            slice(h, last, face);
            var head = cooler(h, BASE);
            if (length == 3 || length == 6 || length == 9 || length == 12) {
                h.assertTrue(head.length() == length, "Length " + length + " must form");
                previousInlet = header(h, BASE, face);
                h.assertTrue(previousInlet != null && header(h, last, face.getOpposite()) != null, "Both end nozzles must connect");
                h.assertTrue(header(h, last, Direction.NORTH) == null && header(h, last.west(), Direction.EAST) == null, "Only exposed header faces may connect");
            } else {
                h.assertTrue(header(h, BASE, face) == null && header(h, last, face.getOpposite()) == null, "Reject banks of length " + length);
                h.assertTrue(previousInlet == null || previousInlet.getTanks() == 0, "An obsolete inlet cannot access stock during expansion");
                for (int i = 0; i < length; i++)
                    h.assertTrue(cooler(h, BASE.east(i)).owner() == null, "A partial or oversized bank cannot leave an active sub-bank");
            }
        }
        h.getLevel().destroyBlock(h.absolutePos(BASE.east(12).above(3).north()), false);
        cooler(h, BASE).refresh();
        h.assertBlockNotPresent(CEForcedDraftCooler.COOLER.get(), BASE.east(12));
        h.assertTrue(cooler(h, BASE).length() == 12 && header(h, BASE.east(11), Direction.EAST) != null,
            "Removing the extra roof restores all four complete fan bays and their outlet");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void blockedFootprintLeavesItsKitAndTheWorldIntact(GameTestHelper h) {
        var obstacle = BASE.east().above(3);
        h.setBlock(obstacle, Blocks.STONE);
        var kit = new ItemStack(CEForcedDraftCooler.COOLER.get(), 2);
        h.assertTrue(!place(h, BASE, Direction.NORTH, kit) && kit.getCount() == 2, "Obstructed placement must keep both kits");
        h.assertBlockPresent(Blocks.STONE, obstacle);
        h.assertBlockPresent(Blocks.AIR, BASE);
        h.assertBlockPresent(Blocks.AIR, BASE.west());
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void onlyFansWithTheirOwnVerticalShaftRun(GameTestHelper h) {
        var oldFrontMotor = BASE.below();
        BlockPos hubOne = BASE.south(), hubTwo = BASE.south(4);
        var motor = AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.UP);
        var shaft = AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y);
        h.setBlock(oldFrontMotor, motor);
        h.setBlock(hubOne.below(2), motor);
        h.setBlock(hubOne.below(), shaft);
        for (int i = 0; i < 6; i++) slice(h, BASE.south(i), Direction.NORTH);
        var head = cooler(h, BASE);
        h.runAfterDelay(2, () -> {
            ((CreativeMotorBlockEntity)h.getBlockEntity(oldFrontMotor)).generatedSpeed.setValue(256);
            ((CreativeMotorBlockEntity)h.getBlockEntity(hubOne.below(2))).generatedSpeed.setValue(32);
        });
        h.runAfterDelay(12, () -> {
            head.process();
            h.assertTrue(head.getSpeed() == 0 && Math.abs(cooler(h, hubOne).getSpeed()) == 32
                && cooler(h, hubTwo).getSpeed() == 0 && head.activeFans() == 1, "Only the connected hub should turn");
            h.setBlock(hubTwo.below(), shaft);
            h.setBlock(hubTwo.below(2), motor);
            ((CreativeMotorBlockEntity)h.getBlockEntity(hubTwo.below(2))).generatedSpeed.setValue(-64);
        });
        h.runAfterDelay(24, () -> {
            head.process();
            h.assertTrue(head.activeFans() == 2 && head.peakFanSpeed() == 64
                && cooler(h, hubOne).getSpeed() * cooler(h, hubTwo).getSpeed() < 0, "Hub speeds and directions are independent");
            h.setBlock(hubOne.below(), Blocks.AIR);
        });
        h.runAfterDelay(36, () -> {
            head.process();
            h.assertTrue(cooler(h, hubOne).getSpeed() == 0 && head.activeFans() == 1 && head.peakFanSpeed() == 64,
                "Disconnecting one shaft leaves only the second fan running");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation")
    public static void reloadedBankSendsAllFourFanPositionsToJoiningClients(GameTestHelper h) {
        var level = h.getLevel();
        var lookup = level.registryAccess();
        for (int i = 0; i < 12; i++) slice(h, BASE.south(i), Direction.NORTH);
        header(h, BASE, Direction.NORTH).fill(FluidForm.WARM_WATER.stack(1000), EXECUTE);
        for (int i = 0; i < 12; i++) {
            var old = cooler(h, BASE.south(i));
            var saved = old.saveWithoutMetadata(lookup);
            var pos = old.getBlockPos();
            level.removeBlockEntity(pos);
            var fresh = new ForcedDraftCoolerBlockEntity(pos, level.getBlockState(pos));
            fresh.loadWithComponents(saved, lookup);
            level.setBlockEntity(fresh);
        }
        var head = cooler(h, BASE);
        head.refresh();
        h.assertTrue(head.hotTank().getFluidAmount() == 1000, "Reloading all twelve slices must retain the input");
        for (int i = 0; i < 12; i++) {
            var slice = cooler(h, BASE.south(i));
            var mirror = new ForcedDraftCoolerBlockEntity(slice.getBlockPos(), slice.getBlockState());
            mirror.setLevel(level);
            mirror.handleUpdateTag(slice.getUpdateTag(lookup), lookup);
            h.assertTrue(mirror.length() == 12 && mirror.index() == i && mirror.hasFan() == (i % 3 == 1),
                "The chunk update for slice " + i + " must carry the position of its 3x3 fan");
            var side = slice.getBlockPos().west();
            var boxes = level.getBlockState(side).getCollisionShape(level, side).toAabbs();
            h.assertTrue(boxes.stream().noneMatch(b -> b.contains(.19, .7, .5)), "Open space between support posts must remain passable");
            h.assertTrue(boxes.stream().anyMatch(b -> b.contains(.19, .7, .19)) == (i % 3 == 0)
                && boxes.stream().anyMatch(b -> b.contains(.19, .7, .81)) == (i % 3 == 2),
                "Support collisions must only occupy corners of each 3x3 bay");
        }
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aLongerBankCoolsMoreAtTheSameShaftSpeed(GameTestHelper h) {
        var hot = FluidState.with(new FluidStack(Fluids.LAVA, 2000), 823.15, FluidState.ATMOSPHERIC_PA);
        for (int i = 0; i < 3; i++) slice(h, BASE.south(i), Direction.NORTH);
        var head = cooler(h, BASE);
        head.refresh();
        header(h, BASE, Direction.NORTH).fill(hot, EXECUTE);
        cooler(h, BASE.south()).setSpeed(64);
        head.process();
        int shortPass = header(h, BASE.south(2), Direction.SOUTH).drain(2000, EXECUTE).getAmount();
        for (int i = 3; i < 12; i++) slice(h, BASE.south(i), Direction.NORTH);
        head.refresh();
        for (int i = 1; i < 12; i += 3) cooler(h, BASE.south(i)).setSpeed(64);
        head.process();
        int longPass = header(h, BASE.south(11), Direction.SOUTH).drain(2000, EXECUTE).getAmount();
        h.assertTrue(shortPass > 0 && Math.abs(longPass - 4 * shortPass) <= 3, "Four bays should cool four times as much as one bay at 64 RPM: " + shortPass + ", " + longPass);
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void removingOneLoadedSliceCanRecoverItsInventoryExactlyOnce(GameTestHelper h) {
        for (int i = 0; i < 3; i++) slice(h, BASE.south(i), Direction.NORTH);
        var head = cooler(h, BASE);
        head.refresh();
        var feed = FluidState.with(new FluidStack(Fluids.LAVA, 420), 823.15, FluidState.ATMOSPHERIC_PA);
        h.assertTrue(header(h, BASE, Direction.NORTH).fill(feed, EXECUTE) == 420, "Supply the front header");
        h.getLevel().destroyBlock(h.absolutePos(BASE.east().above(2)), true);
        var drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(BASE)).inflate(4),
            item -> item.getItem().is(CEForcedDraftCooler.COOLER.asItem()));
        h.assertTrue(drops.size() == 1 && drops.getFirst().getItem().getCount() == 1, "Breaking a single side tile must drop exactly one kit");
        var recovered = drops.getFirst().getItem().copy();
        drops.getFirst().discard();
        h.assertTrue(place(h, BASE, Direction.NORTH, recovered), "The recovered kit can be reinstalled in place");
        head = cooler(h, BASE);
        head.refresh();
        h.assertTrue(head.hotTank().getFluidAmount() == 420 && Math.abs(FluidState.pascal(head.hotTank().getFluid()) - FluidState.ATMOSPHERIC_PA) < 1, "Recovered kit keeps the original amount and pressure");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void emptyClosedAndOpenLouversUseTheSameRealPorts(GameTestHelper h) {
        for (int z = 0; z < 3; z++) slice(h, BASE.south(z), Direction.NORTH);
        var head = cooler(h, BASE);
        head.refresh();
        var inlet = header(h, BASE, Direction.NORTH);
        var outlet = header(h, BASE.south(2), Direction.SOUTH);
        var feed = FluidState.with(new FluidStack(Fluids.LAVA, 1000), 823.15, FluidState.ATMOSPHERIC_PA);
        h.assertTrue(inlet != null && outlet != null, "A 3x3x4 unit needs both ports");
        h.assertTrue(inlet.fill(feed, SIMULATE) == 1000 && head.hotTank().isEmpty(), "Probing the inlet must not consume or store fluid");
        h.assertTrue(outlet.fill(feed, EXECUTE) == 0 && inlet.fill(feed, EXECUTE) == 1000, "A pump can feed only the designated hot header");
        head.process();
        h.assertTrue(head.hotTank().getFluidAmount() == 1000 && head.coldTank().isEmpty(), "Stopped fan must keep the feed");
        BlockPos lever = BASE.south(2).west().above(4);
        h.setBlock(lever, Blocks.REDSTONE_BLOCK);
        head.refresh();
        h.assertTrue(h.getBlockState(BASE.east().above(3)).getValue(ForcedDraftCoolerBlock.CLOSED), "Power at the far roof corner closes the whole bank");
        cooler(h, BASE.south()).setSpeed(64);
        head.process();
        h.assertTrue(head.hotTank().getFluidAmount() == 1000 && outlet.drain(1000, SIMULATE).isEmpty(), "Closed louvers stop cooling even when the shaft turns");
        h.setBlock(lever, Blocks.AIR);
        head.refresh();
        h.assertTrue(!h.getBlockState(BASE.south().above(3)).getValue(ForcedDraftCoolerBlock.CLOSED), "Removing power opens the louvers");
        head.process();
        var cold = outlet.drain(1000, EXECUTE);
        h.assertTrue(!cold.isEmpty() && FluidState.kelvin(cold) < FluidState.kelvin(feed) && Math.abs(FluidState.pascal(cold) - FluidState.pascal(feed)) < 1, "The rear pipe receives cooler fluid at the original pressure");
        h.assertTrue(head.hotTank().getFluidAmount() + cold.getAmount() == 1000, "Sensible cooling must conserve the entire charge");
        var regs = h.getLevel().registryAccess();
        var saved = head.saveWithoutMetadata(regs);
        head.loadWithComponents(saved, regs);
        head.refresh();
        h.assertTrue(head.hotTank().getFluidAmount() == 1000 - cold.getAmount(), "Reload restores the remaining hot inventory");
        slice(h, BASE.south(3), Direction.NORTH);
        head.refresh();
        h.assertTrue(outlet.drain(1000, EXECUTE).isEmpty() && header(h, BASE.south(2), Direction.SOUTH) == null, "Extending the bank retires the old outlet");
        h.assertTrue(inlet.fill(feed, EXECUTE) == 0, "A cached inlet must stop accepting fluid in an incomplete bay");
        cooler(h, BASE.south()).setSpeed(64);
        head.process();
        int remaining = 1000 - cold.getAmount();
        h.assertTrue(head.hotTank().getFluidAmount() == remaining && head.coldTank().isEmpty(), "An incomplete bay must keep its stock without processing");
        slice(h, BASE.south(4), Direction.NORTH);
        slice(h, BASE.south(5), Direction.NORTH);
        cooler(h, BASE.south()).setSpeed(64);
        head.process();
        var newOutlet = header(h, BASE.south(5), Direction.SOUTH);
        var recovered = newOutlet.drain(1000, EXECUTE);
        h.assertTrue(!recovered.isEmpty() && head.hotTank().getFluidAmount() + recovered.getAmount() == remaining,
            "Completing the second bay resumes cooling and recovers its original stock at the new outlet");
        h.succeed();
    }
}

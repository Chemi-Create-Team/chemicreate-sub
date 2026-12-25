package net.createkombinat.gametest;

import net.createkombinat.thermal.FluidForm;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ReciprocatingCompressorBlock;
import net.createkombinat.block.ReciprocatingShaftBlock;
import net.createkombinat.block.entity.ReciprocatingCompressorBlockEntity;
import net.createkombinat.block.entity.ReciprocatingCylinderBlockEntity;
import net.createkombinat.block.entity.ReciprocatingShaftBlockEntity;
import net.createkombinat.registry.CEProcessFluids;
import net.createkombinat.registry.CEReciprocating;
import net.createkombinat.thermal.FluidThermal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class ReciprocatingCompressorGameTests {
    private static final BlockPos BASE = new BlockPos(4, 2, 4);

    private static FluidStack gas(int amount) { return FluidThermal.at(new FluidStack(CEProcessFluids.CARBON_MONOXIDE.get(), amount), 300); }

    /** A cylinder with an engine on top facing north, so the crank shaft runs along X three blocks above the cylinder. */
    private static ReciprocatingCompressorBlockEntity build(GameTestHelper h) {
        return build(h, BASE);
    }

    private static ReciprocatingCompressorBlockEntity build(GameTestHelper h, BlockPos pos) {
        var level = h.getLevel();
        BlockPos cylinder = h.absolutePos(pos);
        level.setBlock(cylinder, CEReciprocating.CYLINDER.get().defaultBlockState(), 3);
        var state = CEReciprocating.COMPRESSOR.get().defaultBlockState().setValue(ReciprocatingCompressorBlock.FACE, AttachFace.FLOOR).setValue(ReciprocatingCompressorBlock.FACING, Direction.NORTH);
        level.setBlock(cylinder.above(), state, 3);
        level.setBlock(cylinder.above(3), AllBlocks.SHAFT.getDefaultState().setValue(RotatedPillarKineticBlock.AXIS, Direction.Axis.X), 3);
        var engine = (ReciprocatingCompressorBlockEntity) level.getBlockEntity(cylinder.above());
        engine.attachShaft();
        return engine;
    }

    static void poweredCompressor(GameTestHelper h, BlockPos cylinder) {
        drive(h, build(h, cylinder));
    }

    /** A creative motor beside the shaft, so the kinetic network is real and the shaft keeps its speed. */
    private static void drive(GameTestHelper h, ReciprocatingCompressorBlockEntity engine) {
        BlockPos motor = engine.shaftPos().west();
        h.getLevel().setBlock(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(com.simibubi.create.content.kinetics.base.DirectionalKineticBlock.FACING, Direction.EAST), 3);
        ((com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity) h.getLevel().getBlockEntity(motor)).generatedSpeed.setValue(128);
    }

    @GameTest(template = "test_fractionation")
    public static void engineStandsOnlyOnACylinderAndTakesOverTheShaft(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos floating = h.absolutePos(new BlockPos(9, 2, 9));
        var state = CEReciprocating.COMPRESSOR.get().defaultBlockState();
        h.assertTrue(!state.canSurvive(level, floating), "An engine cannot stand without a cylinder");
        var engine = build(h);
        h.assertTrue(level.getBlockState(engine.shaftPos()).getBlock() instanceof ReciprocatingShaftBlock, "The shaft at the end of the crank is taken over");
        h.assertTrue(level.getBlockEntity(engine.shaftPos()) instanceof ReciprocatingShaftBlockEntity shaft && engine.getBlockPos().equals(shaft.engine()), "The shaft knows its engine");
        level.destroyBlock(engine.getBlockPos(), false);
        h.assertTrue(AllBlocks.SHAFT.has(level.getBlockState(h.absolutePos(BASE).above(3))), "The shaft is a Create shaft again once the engine is gone");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void wrongShaftAxisIsNotTakenOver(GameTestHelper h) {
        var level = h.getLevel();
        var engine = build(h);
        level.setBlock(engine.shaftPos(), AllBlocks.SHAFT.getDefaultState().setValue(RotatedPillarKineticBlock.AXIS, Direction.Axis.Z), 3);
        engine.attachShaft();
        h.assertTrue(AllBlocks.SHAFT.has(level.getBlockState(engine.shaftPos())), "A shaft across the crank stays a plain shaft");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void cylinderPortsAreSuctionOnTopAndDischargeBelow(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos pos = h.absolutePos(BASE);
        level.setBlock(pos, CEReciprocating.CYLINDER.get().defaultBlockState(), 3);
        var cylinder = (ReciprocatingCylinderBlockEntity) level.getBlockEntity(pos);
        var up = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.UP);
        var down = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.DOWN);
        h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.EAST) == null, "The sides have no port");
        h.assertTrue(up.fill(gas(1000), FluidAction.SIMULATE) == 1000 && cylinder.inlet().isEmpty(), "Suction takes gas and a simulation changes nothing");
        h.assertTrue(up.fill(gas(1000), FluidAction.EXECUTE) == 1000 && cylinder.inlet().getFluidAmount() == 1000, "The top feeds the suction chamber");
        h.assertTrue(down.fill(gas(1000), FluidAction.EXECUTE) == 0 && up.drain(1000, FluidAction.EXECUTE).isEmpty(), "The bottom takes no gas and the top gives none");
        cylinder.outlet().fill(gas(500), FluidAction.EXECUTE);
        h.assertTrue(down.drain(500, FluidAction.EXECUTE).getAmount() == 500, "The bottom gives the compressed gas");
        h.succeed();
    }


    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void stoppedShaftDoesNotCompressOrLoad(GameTestHelper h) {
        var engine = build(h);
        var shaft = (ReciprocatingShaftBlockEntity) h.getLevel().getBlockEntity(engine.shaftPos());
        var cylinder = (ReciprocatingCylinderBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(BASE));
        cylinder.inlet().fill(gas(1000), FluidAction.EXECUTE);
        h.runAfterDelay(30, () -> {
            h.assertTrue(cylinder.outlet().isEmpty() && cylinder.inlet().getFluidAmount() == 1000, "No rotation, no compression");
            h.assertTrue(shaft.calculateStressApplied() == 0 && engine.status().equals("speed"), "A stopped engine adds no load");
            h.succeed();
        });
    }




    @GameTest(template="test_fractionation",timeoutTicks=120)
    public static void realShaftMovesExactlyOneCompressionGradeAndRestartsAfterAFullOutlet(GameTestHelper h) {
        var engine=build(h);var cylinder=(ReciprocatingCylinderBlockEntity)h.getLevel().getBlockEntity(h.absolutePos(BASE));
        cylinder.inlet().fill(gas(1000),FluidAction.EXECUTE);drive(h,engine);
        h.runAfterDelay(60,()-> {
            h.assertTrue(FluidForm.PRESSURISED_CARBON_MONOXIDE.matches(cylinder.outlet().getFluid()),"Native shaft produces the mapped gas type");
            h.assertTrue(cylinder.inlet().getFluidAmount()+cylinder.outlet().getFluidAmount()==1000,"No gas is lost to compression");
            cylinder.inlet().fill(gas(1000),FluidAction.EXECUTE);
            cylinder.outlet().setFluid(FluidForm.PRESSURISED_CARBON_MONOXIDE.stack(cylinder.outlet().getCapacity()));engine.tick();
            h.assertTrue(engine.flow()==0 && engine.status().equals("output"),"A full outlet pauses without locking the engine");
            cylinder.outlet().drain(cylinder.outlet().getFluidAmount(),FluidAction.EXECUTE);
        });
        h.runAfterDelay(85,()-> {h.assertTrue(engine.flow()>0 && engine.work()>0 && !cylinder.outlet().isEmpty(),"Clearing outlet restores flow and shaft load automatically");h.succeed();});
    }
    @GameTest(template = "test_fractionation", timeoutTicks = 110)
    public static void realCompressorReducesAirVolumeWithoutLosingAir(GameTestHelper h) {
        var engine = build(h);
        var cylinder = (ReciprocatingCylinderBlockEntity) h.getBlockEntity(BASE);
        var raw = new FluidStack(net.createkombinat.registry.CEFluids.AIR_GAS.get(), 1000);
        h.assertTrue(cylinder.inlet().getCapacity() >= 1000 && cylinder.inlet().fill(raw, FluidAction.EXECUTE) == 1000, "The suction chamber takes 1000 mB of atmospheric air within its ideal-gas quota");
        drive(h, engine);
        h.runAfterDelay(90, () -> {
            var output = cylinder.outlet().getFluid();
            h.assertTrue(cylinder.inlet().isEmpty() && FluidForm.COMPRESSED_AIR.matches(output)
                && output.getAmount() == 1000 && net.createkombinat.thermal.Compression.airVolume(output) == 125,
                "The real shaft converts all 1000 mB of raw air into 125 mB of physical compressed volume");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 110)
    public static void realCompressorKeepsTheComponentsOfAMixture(GameTestHelper h) {
        var engine = build(h);
        var cylinder = (ReciprocatingCylinderBlockEntity) h.getBlockEntity(BASE);
        var ids = net.minecraft.core.registries.BuiltInRegistries.FLUID;
        var feed = net.createkombinat.mixture.MixtureHelper.createStack(new net.createkombinat.mixture.MixtureContents(java.util.Map.of(
            ids.getKey(net.createkombinat.registry.CEFluids.NITROGEN_GAS.get()), 250, ids.getKey(net.createkombinat.registry.CEFluids.HYDROGEN_GAS.get()), 750)), false);
        h.assertTrue(cylinder.inlet().fill(FluidThermal.at(feed, 300), FluidAction.EXECUTE) == 1000, "The suction chamber takes the nitrogen and hydrogen mixture");
        drive(h, engine);
        h.runAfterDelay(90, () -> {
            var output = cylinder.outlet().getFluid();
            var amounts = net.createkombinat.mixture.MixtureHelper.extractContents(output).amounts();
            h.assertTrue(cylinder.inlet().isEmpty() && output.getAmount() == 1000 && amounts.get(ids.getKey(net.createkombinat.registry.CEFluids.NITROGEN_GAS.get())) == 250
                && amounts.get(ids.getKey(net.createkombinat.registry.CEFluids.HYDROGEN_GAS.get())) == 750
                && Math.abs(net.createkombinat.thermal.FluidState.pascal(output) - 8e5) < 1
                && net.createkombinat.mixture.MixtureHelper.components(output).stream().allMatch(part -> Math.abs(net.createkombinat.thermal.FluidState.pascal(part) - 8e5) < 1),
                "The compressor keeps the 1 : 3 mixture and raises it, components included, eight-fold: " + amounts + " " + net.createkombinat.thermal.FluidState.pascal(output) + " inlet " + cylinder.inlet().getFluidAmount() + " amount " + output.getAmount());
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void opposedDriveTogglesTheRoofAndCompressesThroughBothCylinders(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(BASE);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setYRot(0);
        h.setBlock(BASE.below(), Blocks.SMOOTH_STONE);
        var block = CEReciprocating.COMPRESSOR.get();
        var placement = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, new ItemStack(block),
            new BlockHitResult(pos.getCenter(), Direction.UP, pos.below(), false));
        var state = block.getStateForPlacement(placement);
        h.assertTrue(state.getValue(ReciprocatingCompressorBlock.OPPOSED), "Ordinary block placement places the new opposed drive");
        h.setBlock(BASE.east(2), Blocks.STONE);
        h.assertTrue(block.getStateForPlacement(placement) == null, "Obstructed end blocks placement");
        h.setBlock(BASE.east(2), Blocks.AIR);
        h.setBlock(BASE.west(), Blocks.STONE);
        h.assertTrue(block.getStateForPlacement(placement) == null, "Obstructed piston blocks placement");
        h.setBlock(BASE.west(), Blocks.AIR);
        h.assertTrue(((net.minecraft.world.item.BlockItem) block.asItem()).place(placement).consumesAction(), "Place the entire unit in one click");
        h.assertTrue(!level.getBlockState(pos.west()).canBeReplaced() && !level.getBlockState(pos.east()).canBeReplaced(), "Both rods reserve their blocks");
        var left = (ReciprocatingCylinderBlockEntity) level.getBlockEntity(pos.west(2));
        var right = (ReciprocatingCylinderBlockEntity) level.getBlockEntity(pos.east(2));
        left.inlet().fill(gas(650), FluidAction.EXECUTE);
        right.inlet().fill(gas(650), FluidAction.EXECUTE);
        var shaft = pos.south();
        level.setBlock(shaft, AllBlocks.SHAFT.getDefaultState().setValue(RotatedPillarKineticBlock.AXIS, Direction.Axis.Z), 3);
        level.setBlock(shaft.south(), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(DirectionalKineticBlock.FACING, Direction.NORTH), 3);
        ((CreativeMotorBlockEntity) level.getBlockEntity(shaft.south())).generatedSpeed.setValue(64);
        var drive = (ReciprocatingCompressorBlockEntity) level.getBlockEntity(pos);
        h.assertTrue(drive.shaftPos().equals(shaft), "The drive takes power from the shaft directly behind it");

        var wrench = AllItems.WRENCH.asStack();
        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        var roof = new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(pos.above().getCenter(), Direction.UP, pos, false));
        wrench.useOn(roof);
        h.assertTrue(level.getBlockState(pos).getValue(ReciprocatingCompressorBlock.WINDOW), "The Create wrench opens the 12 px roof window");
        wrench.useOn(roof);
        h.assertTrue(!level.getBlockState(pos).getValue(ReciprocatingCompressorBlock.WINDOW), "A second click closes the window");

        h.runAfterDelay(20, () -> {
            h.assertTrue(drive.connectedSides() == 3 && FluidForm.PRESSURISED_CARBON_MONOXIDE.matches(left.outlet().getFluid())
                && FluidForm.PRESSURISED_CARBON_MONOXIDE.matches(right.outlet().getFluid()), "Both cylinders share the powered drive");
            h.assertTrue(drive.flow() == 16, "Parallel cylinders deliver twice the single-side flow at 64 RPM");
            h.assertTrue(left.inlet().getFluidAmount() + left.outlet().getFluidAmount() == 650
                && right.inlet().getFluidAmount() + right.outlet().getFluidAmount() == 650, "Each cylinder conserves its gas");
            level.destroyBlock(pos.west(), true);
            for (int offset = -2; offset <= 2; offset++)
                h.assertTrue(level.getBlockState(pos.east(offset)).isAir(), "No parts left behind at " + offset);
            var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(3), entity -> entity.getItem().is(block.asItem()));
            h.assertTrue(drops.stream().mapToInt(entity -> entity.getItem().getCount()).sum() == 1, "Exactly one compressor drops");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void opposedCompressorCanFeedItsSecondStageThroughExternalPorts(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(BASE);
        var state = CEReciprocating.COMPRESSOR.get().defaultBlockState()
            .setValue(ReciprocatingCompressorBlock.OPPOSED, true).setValue(ReciprocatingCompressorBlock.FACING, Direction.WEST);
        level.setBlock(pos, state, 3);
        ReciprocatingCompressorBlock.setParts(level, pos, state, true);
        h.setBlock(BASE.east(), AllBlocks.SHAFT.getDefaultState().setValue(RotatedPillarKineticBlock.AXIS, Direction.Axis.X));
        h.setBlock(BASE.east(2), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(DirectionalKineticBlock.FACING, Direction.WEST));
        ((CreativeMotorBlockEntity) h.getBlockEntity(BASE.east(2))).generatedSpeed.setValue(64);
        var inlet = level.getCapability(Capabilities.FluidHandler.BLOCK, pos.north(2), Direction.UP);
        var first = level.getCapability(Capabilities.FluidHandler.BLOCK, pos.north(2), Direction.DOWN);
        var second = level.getCapability(Capabilities.FluidHandler.BLOCK, pos.south(2), Direction.UP);
        var outlet = level.getCapability(Capabilities.FluidHandler.BLOCK, pos.south(2), Direction.DOWN);
        var hydrogen = new FluidStack(net.createkombinat.registry.CEFluids.HYDROGEN_GAS.get(), 32);
        h.assertTrue(inlet.fill(hydrogen, FluidAction.EXECUTE) == 32, "First stage accepts hydrogen");
        h.runAfterDelay(24, () -> {
            var transfer = first.drain(32, FluidAction.EXECUTE);
            h.assertTrue(FluidForm.PRESSURISED_HYDROGEN.matches(transfer) && transfer.getAmount() == 32
                && outlet.drain(32, FluidAction.SIMULATE).isEmpty(), "No internal crossfeed");
            h.assertTrue(second.fill(transfer, FluidAction.EXECUTE) == 32, "External return accepted");
        });
        h.runAfterDelay(48, () -> {
            var result = outlet.drain(64, FluidAction.EXECUTE);
            h.assertTrue(FluidForm.COMPRESSED_HYDROGEN.matches(result) && result.getAmount() == 32, "Second pressure grade with no loss");
            level.destroyBlock(pos.south(2), false);
            for (int i = -2; i <= 2; i++) h.assertTrue(level.isEmptyBlock(pos.south(i)), "Breaking an end removes the entire machine");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation")
    public static void aCylinderHasOneDriveAndCanBeReusedWhenItIsRemoved(GameTestHelper h) {
        var state = CEReciprocating.COMPRESSOR.get().defaultBlockState().setValue(ReciprocatingCompressorBlock.OPPOSED, true);
        h.setBlock(BASE.west(2), state);
        h.setBlock(BASE.east(2), state);
        placedCylinder(h, BASE);
        var west = (ReciprocatingCompressorBlockEntity) h.getBlockEntity(BASE.west(2));
        var east = (ReciprocatingCompressorBlockEntity) h.getBlockEntity(BASE.east(2));
        h.runAfterDelay(5, () -> {
            h.assertTrue((west.connectedSides() == 2) != (east.connectedSides() == 1), "Only one drive claims the shared cylinder");
            var owner = west.connectedSides() == 2 ? west : east;
            var other = owner == west ? east : west;
            h.getLevel().destroyBlock(owner.getBlockPos(), false);
            h.runAfterDelay(5, () -> {
                h.assertTrue(other.connectedSides() != 0, "The remaining drive claims the cylinder after teardown");
                h.succeed();
            });
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void frontShaftDrivesBothRowsWithAnIdleRearShaft(GameTestHelper h) {
        var state = CEReciprocating.COMPRESSOR.get().defaultBlockState()
            .setValue(ReciprocatingCompressorBlock.OPPOSED, true);
        for (var row : java.util.List.of(BASE, BASE.south())) {
            h.setBlock(row, state);
            placedCylinder(h, row.east(2)).inlet().fill(gas(1000), FluidAction.EXECUTE);
        }
        var shaft = AllBlocks.SHAFT.getDefaultState().setValue(RotatedPillarKineticBlock.AXIS, Direction.Axis.Z);
        h.setBlock(BASE.south(2), shaft);
        h.setBlock(BASE.north(), shaft);
        h.setBlock(BASE.north(2), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(DirectionalKineticBlock.FACING, Direction.SOUTH));
        ((CreativeMotorBlockEntity) h.getBlockEntity(BASE.north(2))).generatedSpeed.setValue(64);
        h.runAfterDelay(30, () -> {
            for (var row : java.util.List.of(BASE, BASE.south())) {
                var engine = (ReciprocatingCompressorBlockEntity) h.getBlockEntity(row);
                h.assertTrue(engine.driveShaft() == h.getBlockEntity(BASE.north()) && engine.flow() > 0, "Front shaft drives each row");
            }
            h.getLevel().destroyBlock(h.absolutePos(BASE), false);
            h.assertTrue(AllBlocks.SHAFT.has(h.getBlockState(BASE.north())), "Front shaft released");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 120)
    public static void threeRowsDriveSixCylindersAndShareOneShaft(GameTestHelper h) {
        var level = h.getLevel();
        var state = CEReciprocating.COMPRESSOR.get().defaultBlockState().setValue(ReciprocatingCompressorBlock.OPPOSED, true);
        var rows = new ReciprocatingCompressorBlockEntity[3];
        var cylinders = new ReciprocatingCylinderBlockEntity[6];
        for (int row = 0; row < rows.length; row++) {
            var pos = BASE.south(row);
            h.setBlock(pos, state);
            rows[row] = (ReciprocatingCompressorBlockEntity) h.getBlockEntity(pos);
            cylinders[row * 2] = placedCylinder(h, pos.west(2));
            cylinders[row * 2 + 1] = placedCylinder(h, pos.east(2));
        }
        for (var cylinder : cylinders) cylinder.inlet().fill(gas(1000), FluidAction.EXECUTE);
        h.setBlock(BASE.south(3), AllBlocks.SHAFT.getDefaultState().setValue(RotatedPillarKineticBlock.AXIS, Direction.Axis.Z));
        h.setBlock(BASE.south(4), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(DirectionalKineticBlock.FACING, Direction.NORTH));
        ((CreativeMotorBlockEntity) h.getBlockEntity(BASE.south(4))).generatedSpeed.setValue(64);
        h.runAfterDelay(25, () -> {
            var shaft = (ReciprocatingShaftBlockEntity) h.getBlockEntity(BASE.south(3));
            double work = 0;
            for (var row : rows) {
                h.assertTrue(row.driveShaft() == shaft && row.work() > 0, "Each row takes power from the rear shaft");
                work += row.work();
            }
            h.assertTrue(Math.abs(shaft.calculateStressApplied() - work * 20 / Math.abs(shaft.getSpeed())) < .01, "The shaft bears the sum of the three rows' stress");
            for (var cylinder : cylinders)
                h.assertTrue(FluidForm.PRESSURISED_CARBON_MONOXIDE.matches(cylinder.outlet().getFluid())
                    && cylinder.inlet().getFluidAmount() + cylinder.outlet().getFluidAmount() == 1000, "All six cylinders compress and conserve gas");
            level.destroyBlock(h.absolutePos(BASE.south()), false);
            int frontAmount = cylinders[0].outlet().getFluidAmount(), rearAmount = cylinders[4].outlet().getFluidAmount();
            h.runAfterDelay(30, () -> {
                h.assertTrue(rows[0].driveShaft() == null && cylinders[0].outlet().getFluidAmount() == frontAmount,
                    "A break in the line stops the isolated front row");
                h.assertTrue(rows[2].driveShaft() == shaft && cylinders[4].outlet().getFluidAmount() > rearAmount
                    && Math.abs(shaft.calculateStressApplied() - rows[2].work() * 20 / Math.abs(shaft.getSpeed())) < .01,
                    "The rear row continues and stale load is cleared");
                h.succeed();
            });
        });
    }

    private static ReciprocatingCylinderBlockEntity placedCylinder(GameTestHelper h, BlockPos pos) {
        h.setBlock(pos, CEReciprocating.CYLINDER.get().defaultBlockState());
        return (ReciprocatingCylinderBlockEntity) h.getBlockEntity(pos);
    }
}

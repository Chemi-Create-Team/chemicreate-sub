package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllBlockEntityTypes;
import com.simibubi.create.content.kinetics.mixer.MechanicalMixerBlockEntity;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ElectrolysisCellBlock;
import net.createkombinat.block.ElectrodeHeadBlock;
import net.createkombinat.block.entity.ElectrodeHeadBlockEntity;
import net.createkombinat.block.entity.ElectrolysisCellBlockEntity;
import net.createkombinat.block.entity.ElectrolysisControllerBlockEntity;
import net.createkombinat.registry.*;
import net.createkombinat.registry.CESharedChemicals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class ElectrolysisCellGameTests {
    static ElectrolysisControllerBlockEntity assemble(ServerLevel level, BlockPos minimum, int length, Direction facing) {
        var along = facing.getAxis() == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
        for (int n = 0; n < length; n++) {
            level.setBlock(minimum.relative(along, n), CEElectrolysis.CELL.get().defaultBlockState().setValue(ElectrolysisCellBlock.AXIS, facing.getAxis()), 3);
            level.setBlock(minimum.relative(along, n).above(2), CEElectrolysis.HEAD.get().defaultBlockState().setValue(ElectrodeHeadBlock.AXIS, facing.getAxis()), 3);
        }
        var panel = minimum.above(2);
        var owner = (ElectrolysisControllerBlockEntity) level.getBlockEntity(panel);
        owner.validate();
        return owner;
    }

    public static ElectrolysisControllerBlockEntity one(GameTestHelper h) {
        var owner = assemble(h.getLevel(), h.absolutePos(new BlockPos(3, 1, 3)), 1, Direction.NORTH);
        owner.heads().getFirst().electrodes.insertItem(0, new ItemStack(CEElectrolysis.ELECTRODE_PLATE.get()), false);
        owner.setRunning(true);lower(owner);
        return owner;
    }

    /** Moves the heads until each has finished the stroke the controller asked for. */
    static void lower(ElectrolysisControllerBlockEntity owner) { for (var head : owner.heads()) turn(head, 17); }
    static void turn(ElectrodeHeadBlockEntity head, int ticks) { for (int n = 0; n < ticks; n++) head.move(); }
    static void load(ElectrolysisControllerBlockEntity owner, int plates) {
        for (var head : owner.heads()) { int amount = Math.min(8, plates);head.electrodes.insertItem(0, new ItemStack(CEElectrolysis.ELECTRODE_PLATE.get(), amount), false);plates -= amount; }
    }

    public static int feed(ElectrolysisControllerBlockEntity owner, FluidStack fluid) { return owner.cells().getFirst().port(Direction.DOWN).fill(fluid, EXECUTE); }
    public static void run(ElectrolysisControllerBlockEntity owner, int ticks, double volts) {
        for (int n = 0; n < ticks; n++) { for (var head : owner.heads()) head.supply(owner.getLevel().getGameTime(), head.resistance(), volts * volts);owner.step(); }
    }

    @GameTest(template = "test_petrochemical")
    public static void armCyclesDepositedPlatesAutomatically(GameTestHelper h) {
        var owner = assemble(h.getLevel(), h.absolutePos(new BlockPos(3, 1, 3)), 1, Direction.NORTH);
        var head = owner.heads().getFirst();
        var point = CEElectrolysis.HEAD_POINT.get().createPoint(h.getLevel(), head.getBlockPos(), head.getBlockState());
        var plate = CEElectrolysis.ELECTRODE_PLATE.toStack();
        feed(owner, new FluidStack(net.createkombinat.registry.CEMetals.COPPER_SULFATE_SOLUTION.get(), 3000));
        h.assertTrue(point.insert(null, plate, true).isEmpty() && head.plates() == 0, "Simulated insertion");
        point.insert(null, plate.copyWithCount(2), false);
        run(owner, 1, 0);
        h.assertTrue(!head.lowering(), "No voltage");
        run(owner, 1, 400);
        h.assertTrue(head.lowering() && !point.insert(null, plate, false).isEmpty(), "Automatic descent locks the rack");
        lower(owner);
        run(owner, 600, 400);
        lower(owner);
        h.assertTrue(head.raised() && head.deposited() == 2, "Both plates finished");
        h.assertTrue(!point.extract(null, 0, 1, true).isEmpty() && head.deposited() == 2, "Simulated extraction");
        point.extract(null, 0, 1, false);
        point.insert(null, plate, false);
        run(owner, 1, 400);
        h.assertTrue(!head.lowering() && head.deposited() == 1, "Finish unloading first");
        point.extract(null, 0, 1, false);
        run(owner, 1, 400);
        h.assertTrue(head.lowering(), "Resume after unloading");
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void headPlacementSkipsBasinGap(GameTestHelper h) {
        var level = h.getLevel();
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.getAbilities().instabuild = false;
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        var stack = CEElectrolysis.HEAD.toStack(4);
        player.setItemInHand(hand, stack);
        for (int i = 0; i < 4; i++) {
            var at = h.absolutePos(new BlockPos(2 + 2 * (i % 2), 1, 2 + 2 * (i / 2)));
            var axis = i == 0 ? Direction.Axis.X : Direction.Axis.Z;
            level.setBlockAndUpdate(at, CEElectrolysis.CELL.get().defaultBlockState().setValue(ElectrolysisCellBlock.AXIS, axis));
            h.assertTrue(!CEElectrolysis.HEAD.get().defaultBlockState().canSurvive(level, at.above()), "No head directly on basin");
            if (i >= 2) level.setBlockAndUpdate(at.above(i - 1), Blocks.STONE.defaultBlockState());
            var face = i == 0 ? Direction.UP : Direction.NORTH;
            var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at).relative(face, .5), face, at, false);
            stack.useOn(new net.minecraft.world.item.context.UseOnContext(player, hand, hit));
            var placed = level.getBlockState(at.above(2));
            if (i < 2) h.assertTrue(level.isEmptyBlock(at.above()) && placed.is(CEElectrolysis.HEAD.get())
                && placed.getValue(ElectrodeHeadBlock.AXIS) == axis, "Place above gap on basin axis");
            else h.assertTrue(!placed.is(CEElectrolysis.HEAD.get()) && level.getBlockState(at.above(i - 1)).is(Blocks.STONE), "Do not replace obstructions");
        }
        h.assertTrue(stack.getCount() == 2, "Consume only successful placements");
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void pressKeepsGapAndFixedTerminals(GameTestHelper h) {
        var level = h.getLevel();
        for (var face : new Direction[]{Direction.NORTH, Direction.EAST}) {
            var owner = assemble(level, h.absolutePos(new BlockPos(face == Direction.NORTH ? 3 : 6, 1, 3)), 1, face);
            var head = owner.heads().getFirst();
            var pos = head.getBlockPos();
            var state = head.getBlockState();
            var block = CEElectrolysis.HEAD.get();
            for (boolean down : new boolean[]{false, true, false}) {
                head.lower(down);
                turn(head, 17);
                var shape = state.getShape(level, pos);
                h.assertTrue(level.isEmptyBlock(pos.below()) && pos.below(2).equals(owner.cells().getFirst().getBlockPos()), "Leave one air block above basin");
                h.assertTrue(shape.min(Direction.Axis.Y)*16 == 2 && shape.max(Direction.Axis.Y)*16 == 16, "Shape stays at press height");
                for (var node : block.getNodePositions(level, pos, state).values()) {
                    double lateral = face == Direction.NORTH ? node.x : node.z;
                    h.assertTrue(Math.abs(lateral*16-8)==9 && node.y*16 == 8, "Fixed side terminal: " + node);
                }
            }
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            h.assertTrue(!owner.structure().intact(level) && net.createkombinat.block.ElectrolysisStructure.find(level, pos) == null, "Blocked stroke prevents assembly");
        }
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void stainlessBasinIsNotAMixingBasin(GameTestHelper h) {
        var at = new BlockPos(2, 1, 2);
        var mixer = h.absolutePos(at.above(2));
        class MixerProbe extends MechanicalMixerBlockEntity {
            MixerProbe() { super(AllBlockEntityTypes.MECHANICAL_MIXER.get(), mixer, AllBlocks.MECHANICAL_MIXER.getDefaultState()); }
            boolean acceptsBasin() { return getBasin().isPresent(); }
        }
        h.setBlock(at, AllBlocks.BASIN.get());
        var probe = new MixerProbe();
        probe.setLevel(h.getLevel());
        h.assertTrue(probe.acceptsBasin(), "Mixer detects a Create basin below");
        h.setBlock(at, CEElectrolysis.CELL.get());
        h.assertTrue(!probe.acceptsBasin(), "Mixer must ignore a stainless electrolysis basin");
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void stainlessBasinsKeepSeparateWalls(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 1, 2));
        for (var side : new Direction[]{Direction.EAST, Direction.SOUTH}) {
            var basin = CEElectrolysis.CELL.get().defaultBlockState().setValue(ElectrolysisCellBlock.AXIS, side.getAxis());
            level.setBlockAndUpdate(pos, basin);
            double x = side == Direction.EAST ? .98 : .5, z = side == Direction.SOUTH ? .98 : .5;
            var end = basin.getShape(level, pos);
            h.assertTrue(!end.toAabbs().stream().anyMatch(box -> box.contains(x, .05, z)), "Single foot is inset");
            level.setBlockAndUpdate(pos.relative(side), basin);
            var joined = level.getBlockState(pos).getShape(level, pos);
            h.assertTrue(joined.toAabbs().stream().noneMatch(box -> box.contains(x, .05, z)), "Separate bases");
            h.assertTrue(joined.toAabbs().stream().anyMatch(box -> box.contains(x, .7, z)), "Separate walls");
            level.removeBlock(pos.relative(side), false);
            h.assertTrue(level.getBlockState(pos).getShape(level, pos).toAabbs().stream().anyMatch(box -> box.contains(x, .7, z)), "End wall returns");
            level.removeBlock(pos, false);
        }
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void waterUsesFinitePowerAndSeparatesBothGasPorts(GameTestHelper h) {
        var owner = one(h);
        h.assertTrue(feed(owner, new FluidStack(Fluids.WATER, 300)) == 300, "Input accepts real water");
        h.assertTrue(owner.resistance() == 160, "One normal plate draws 1 kW at 400 V");
        run(owner, 100, 400);
        h.assertTrue(owner.stored(0) == 0 && owner.stored(1) == 200 && owner.stored(2) == 100 && Math.abs(owner.consumed() - 5000) < .001,
            "100 powered ticks conserve the 300:200:100 fluid ledger and 5000 J");
        var cell = (ElectrolysisCellBlockEntity) h.getLevel().getBlockEntity(owner.structure().minimum());
        var cathode = cell.narrowPort(Direction.WEST, 2);var anode = cell.narrowPort(Direction.EAST, 3);
        h.assertTrue(cathode.drain(50, SIMULATE).getAmount() == 50 && owner.stored(1) == 200, "Preview is read only");
        h.assertTrue(cathode.drain(new FluidStack(CEFluids.OXYGEN_GAS.get(), 10), EXECUTE).isEmpty(), "Gas identities remain separate");
        h.assertTrue(cathode.drain(100, EXECUTE).is(CEFluids.HYDROGEN_GAS.get()) && anode.drain(100, EXECUTE).is(CEFluids.OXYGEN_GAS.get()), "Exposed top sides export the correct gas");
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void brineProductsUseTwoSidesWithoutMixing(GameTestHelper h) {
        var owner = one(h);
        feed(owner, new FluidStack(CEChlorAlkali.BRINE.get(), 200));
        run(owner, 100, 400);
        var cell = owner.cells().getFirst();
        var cathode = cell.narrowPort(Direction.WEST, 2);
        var anode = cell.narrowPort(Direction.EAST, 3);
        var liquid = cell.port(Direction.SOUTH);
        var soda = liquid.getFluidInTank(1);
        h.assertTrue(soda.is(CEChlorAlkali.SALINE_SODA.get()), "Brine remains in the liquor");
        for (var side : Direction.values()) {
            h.assertTrue(cell.port(side).fill(new FluidStack(CEChlorAlkali.BRINE.get(), 10), SIMULATE) == 10, "Feed from " + side);
            h.assertTrue(cell.port(side).drain(500, SIMULATE).is(CEChlorAlkali.SALINE_SODA.get()), "Liquid only");
        }
        h.assertTrue(anode.drain(soda, SIMULATE).isEmpty() && cathode.drain(soda, SIMULATE).isEmpty(), "Upper gas outlets");
        owner.polarity(400);
        h.assertTrue(cathode.drain(1, SIMULATE).is(CEChlorAlkali.CHLORINE.get()) && anode.drain(1, SIMULATE).is(CEFluids.HYDROGEN_GAS.get()), "Reversing voltage swaps outlets");
        owner.polarity(-400);
        h.assertTrue(cathode.drain(1000, EXECUTE).is(CEFluids.HYDROGEN_GAS.get()) && cathode.drain(1000, EXECUTE).isEmpty(), "Gas pipe never draws liquid");
        h.assertTrue(anode.drain(1000, EXECUTE).is(CEChlorAlkali.CHLORINE.get()), "Separate chlorine outlet");
        h.assertTrue(liquid.drain(soda, EXECUTE).getAmount() == soda.getAmount() && owner.stored(3) == 0, "Extract soda exactly once");
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void sulfurousAcidSplitsIntoHydrogenAndSulfuricAcidOnLessPower(GameTestHelper h) {
        var owner = one(h);
        h.assertTrue(feed(owner, new FluidStack(CESharedChemicals.SULFUROUS_ACID.get(), 200)) == 200, "Input accepts sulfurous acid");
        run(owner, 100, 400);
        h.assertTrue(owner.stored(0) == 0 && owner.stored(1) == 100 && owner.stored(2) == 0 && owner.stored(3) == 100,
            "100 cycles turn 200 mB sulfurous acid into 100 mB hydrogen and 100 mB sulfuric acid, with no anode gas: "
                + owner.stored(0) + " " + owner.stored(1) + " " + owner.stored(2) + " " + owner.stored(3));
        var cell = (ElectrolysisCellBlockEntity) h.getLevel().getBlockEntity(owner.structure().minimum());
        h.assertTrue(cell.narrowPort(Direction.WEST, 2).drain(100, SIMULATE).is(CEFluids.HYDROGEN_GAS.get()), "Hydrogen leaves the cathode side");
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void outletLabelsFollowTheExposedFaceAndItsProduct(GameTestHelper h) {
        var owner = assemble(h.getLevel(), h.absolutePos(new BlockPos(3, 1, 3)), 1, Direction.WEST);
        var last = owner.cells().getFirst();
        feed(owner, new FluidStack(CEChlorAlkali.BRINE.get(), 300));
        outlet(h, last.outletTooltip(Direction.EAST, 0), "liquid", CEChlorAlkali.SALINE_SODA.get().getFluidType().getDescription());
        var stored = new FluidStack(CESharedChemicals.SULFURIC_ACID.get(), 100);
        last.tanks.get(3).setFluid(stored);
        outlet(h, last.outletTooltip(Direction.EAST, 0), "liquid", stored.getHoverName());
        var head = owner.heads().getFirst();
        var summary = new java.util.ArrayList<net.minecraft.network.chat.Component>();
        for (int corner : new int[]{2, 3, 6, 7}) {
            net.createkombinat.client.ProcessGoggles.brief(last, summary, Direction.EAST, corner);
            h.assertTrue(summary.getFirst().equals(last.outletTooltip(Direction.EAST, corner)) && summary.size() <= 3, "Only the targeted gas port");
        }
        net.createkombinat.client.ProcessGoggles.brief(last, summary, Direction.EAST, 0);
        h.assertTrue(summary.getLast().getString().contains(stored.getHoverName().getString()), "Lower basin shows liquid");
        net.createkombinat.client.ProcessGoggles.brief(head, summary, Direction.UP, 0);
        h.assertTrue(summary.size() <= 4 && summary.getLast().getString().endsWith(" A"), "Head shows electrical readings");
        var metal = CEElectrolysis.Deposit.IRON.plate(false);
        head.deposits.setStackInSlot(0, metal);
        outlet(h, head.outletTooltip(Direction.UP), "metal", metal.getHoverName());
        head.lower(true);turn(head, 17);
        outlet(h, head.outletTooltip(Direction.NORTH), "metal_locked", metal.getHoverName());
        h.assertTrue(head.outletTooltip(Direction.DOWN) == null, "The head's underside does not expose an item port");
        h.succeed();
    }

    private static void outlet(GameTestHelper h, Component label, String port, Component product) {
        h.assertTrue(label != null && label.getContents() instanceof TranslatableContents text
            && text.getKey().equals("electrolysis.port." + port) && product.equals(text.getArgs()[0]), "The " + port + " outlet identifies " + product);
    }

    @GameTest(template = "test_petrochemical")
    public static void missingHeadsAndIncompleteRowsCannotRunAndResourcesSurviveReload(GameTestHelper h) {
        var owner = one(h);feed(owner, new FluidStack(Fluids.WATER, 300));run(owner, 10, 400);
        var lookup = h.getLevel().registryAccess();
        int[] before = {owner.stored(0), owner.stored(1), owner.stored(2)};
        for (var cell : owner.cells()) cell.loadWithComponents(cell.saveWithoutMetadata(lookup), lookup);
        for (var head : owner.heads()) head.loadWithComponents(head.saveWithoutMetadata(lookup), lookup);
        owner.loadWithComponents(owner.saveWithoutMetadata(lookup), lookup);owner.validate();
        h.assertTrue(owner.stored(0) == before[0] && owner.stored(1) == before[1] && owner.stored(2) == before[2] && owner.totalPlates() == 1
            && owner.heads().stream().allMatch(ElectrodeHeadBlockEntity::lowered), "Reload does not copy or add contents and keeps the heads lowered");
        var head = owner.heads().getFirst().getBlockPos();h.getLevel().setBlock(head, Blocks.AIR.defaultBlockState(), 3);
        h.assertTrue(!owner.validate(), "A missing electrode head stops the stack from forming");
        h.getLevel().setBlock(head, CEElectrolysis.HEAD.get().defaultBlockState(), 3);owner = (ElectrodeHeadBlockEntity) h.getLevel().getBlockEntity(head);h.assertTrue(owner.validate(), "A head set back on the cell reforms the stack");
        var end = owner.structure().minimum().south();
        h.getLevel().setBlock(end, CEElectrolysis.CELL.get().defaultBlockState(), 3);
        h.assertTrue(owner.validate(), "Uncovered neighbour has no effect");
        h.getLevel().setBlock(end, Blocks.AIR.defaultBlockState(), 3);h.assertTrue(owner.validate(), "Removing the extension permits reforming");
        var removed = owner.cells().getLast().getBlockPos();
        h.getLevel().setBlock(removed, Blocks.AIR.defaultBlockState(), 3);
        owner.step();h.assertTrue(owner.running() == 0 && !owner.validate(), "A missing cross-section cell stops electrolysis immediately");
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void blockedProductsAndARaisedHeadConsumeNoFeedOrStoredWork(GameTestHelper h) {
        var owner = one(h);feed(owner, new FluidStack(Fluids.WATER, 300));
        for (var cell : owner.cells()) cell.tanks.get(2).fill(new FluidStack(CEFluids.OXYGEN_GAS.get(), ElectrolysisCellBlockEntity.CAPACITY), EXECUTE);
        run(owner, 10, 400);
        h.assertTrue(owner.stored(0) == 300 && owner.consumed() == 0 && owner.status().equals("output"), "Full anode output disconnects the circuit before material consumption");
        for (var cell : owner.cells()) cell.tanks.get(2).drain(ElectrolysisCellBlockEntity.CAPACITY, EXECUTE);
        var head = owner.heads().getLast();head.lower(false);turn(head, 2);
        run(owner, 10, 400);
        h.assertTrue(owner.stored(0) == 300 && owner.consumed() == 0 && owner.status().equals("raised"), "A head on its way up interlocks the whole stack");
        head.lower(true);turn(head, 17);run(owner, 1, 400);
        h.assertTrue(owner.running() == 1 && owner.stored(0) == 297, "Lowering it again permits the next paid cycle");h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void lowerVoltagePaysForFewerCyclesAndRedstoneStopsTheActualLoad(GameTestHelper h) {
        var owner = one(h);feed(owner, new FluidStack(Fluids.WATER, 300));
        run(owner, 100, 200);
        h.assertTrue(owner.stored(1) == 50 && owner.stored(0) == 225 && Math.abs(owner.consumed() - 1250) < .001,
            "Half voltage delivers a quarter of the work: 250 W, 25 cycles and 1250 J");
        var panel = owner.getBlockPos();h.getLevel().setBlock(panel.north(), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
        run(owner, 10, 400);
        h.assertTrue(owner.resistance() == 0 && owner.running() == 0 && owner.status().equals("redstone") && owner.stored(0) == 225, "Panel redstone breaks the electrical load without consuming feed");h.succeed();
    }

    @GameTest(template = "test_petrochemical", timeoutTicks = 260)
    public static void aDrivenCreatePumpFeedsTheBottomAndConservesItsFiniteSource(GameTestHelper h) {
        var owner = one(h);var below = new BlockPos(3, 0, 3);var pump = below.west(2);
        h.setBlock(below.west(3), com.simibubi.create.AllBlocks.FLUID_TANK.get());
        h.setBlock(pump, com.simibubi.create.AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.EAST));
        var pipe = com.simibubi.create.AllBlocks.FLUID_PIPE.getDefaultState();var bend = pipe;
        for (var side : Direction.values()) {
            pipe = pipe.setValue(com.simibubi.create.content.fluids.pipes.FluidPipeBlock.PROPERTY_BY_DIRECTION.get(side), side.getAxis() == Direction.Axis.X);
            bend = bend.setValue(com.simibubi.create.content.fluids.pipes.FluidPipeBlock.PROPERTY_BY_DIRECTION.get(side), side == Direction.WEST || side == Direction.UP);
        }
        h.setBlock(below.west(), pipe);h.setBlock(below, bend);
        var source = ((com.simibubi.create.content.fluids.tank.FluidTankBlockEntity) h.getBlockEntity(below.west(3))).getTankInventory();
        source.fill(new FluidStack(Fluids.WATER, 4000), EXECUTE);
        h.setBlock(pump.south(), com.simibubi.create.AllBlocks.COGWHEEL.getDefaultState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, Direction.Axis.X));
        h.setBlock(pump.south().west(), com.simibubi.create.AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.EAST));
        h.runAfterDelay(4, () -> ((com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity) h.getBlockEntity(pump.south().west())).generatedSpeed.setValue(64));
        h.runAfterDelay(200, () -> {
            h.assertTrue(owner.stored(0) > 0 && owner.stored(0) + source.getFluidAmount() == 4000 && owner.consumed() == 0,
                "Real rotating Create pump transfers finite water up into the bottom without electrical processing or fluid loss: " + owner.stored(0) + "+" + source.getFluidAmount());h.succeed();
        });
    }

    @GameTest(template = "test_petrochemical", timeoutTicks = 120)
    public static void aFunnelOnTheHeadLoadsPlatesOnlyWhileItIsRaised(GameTestHelper h) {
        var owner = assemble(h.getLevel(), h.absolutePos(new BlockPos(3, 1, 3)), 1, Direction.NORTH);var head = owner.heads().getFirst();
        h.assertTrue(head.raised(), "A new stack starts with its heads raised");
        var funnel = head.getBlockPos().west();
        h.getLevel().setBlock(funnel, com.simibubi.create.AllBlocks.ANDESITE_FUNNEL.getDefaultState()
            .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.WEST)
            .setValue(com.simibubi.create.content.logistics.funnel.FunnelBlock.EXTRACTING, false)
            .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED, false), 3);
        var item = new net.minecraft.world.entity.item.ItemEntity(h.getLevel(), funnel.getX() + .3, funnel.getY() + .35, funnel.getZ() + .5, CEElectrolysis.STAINLESS_STEEL_ELECTRODE_PLATE.toStack(4));
        item.setNoGravity(true);item.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);h.getLevel().addFreshEntity(item);
        h.succeedWhen(() -> {
            h.assertTrue(head.stainlessSteel() == 4 && !item.isAlive(), "The funnel on the raised head collects the four stainless steel electrodes once: " + head.stainlessSteel());
            var port = h.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, head.getBlockPos(), Direction.WEST);
            h.assertTrue(port.extractItem(1, 1, false).isEmpty(), "Funnels never pull the plates back out");
            owner.setRunning(true);turn(head, 17);
            h.assertTrue(head.lowered() && port.insertItem(0, CEElectrolysis.ELECTRODE_PLATE.toStack(), false).getCount() == 1, "The same item port is locked while the plates are down");h.succeed();
        });
    }

    @GameTest(template = "test_petrochemical", timeoutTicks = 100)
    public static void startLowersEveryHeadAndStopRaisesThemWithoutRotation(GameTestHelper h) {
        var owner = assemble(h.getLevel(), h.absolutePos(new BlockPos(3, 1, 3)), 3, Direction.NORTH);
        load(owner, 3);
        h.assertTrue(owner.heads().size() == 1 && owner.heads().stream().allMatch(ElectrodeHeadBlockEntity::raised), "The heads start raised");
        owner.setRunning(true);
        h.runAfterDelay(8, () -> {
            owner.step();
            h.assertTrue(owner.heads().stream().noneMatch(ElectrodeHeadBlockEntity::lowered) && owner.status().equals("lowering"), "The plates are on their way down: " + owner.status());
        });
        h.runAfterDelay(30, () -> {
            h.assertTrue(owner.heads().stream().allMatch(ElectrodeHeadBlockEntity::lowered), "START lowers every head by itself, with no rotation");
            owner.setRunning(false);
        });
        h.runAfterDelay(60, () -> {
            h.assertTrue(owner.heads().stream().allMatch(ElectrodeHeadBlockEntity::raised), "STOP brings them back up");h.succeed();
        });
    }

    @GameTest(template = "test_petrochemical")
    public static void survivalPlacementAboveACellDoesNotOpenItsHatchAndMinedContentsCanBePlacedAgain(GameTestHelper h) {
        var pos = new BlockPos(2, 1, 2);h.setBlock(pos, CEElectrolysis.CELL.get());
        var at = h.absolutePos(pos);var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.getAbilities().instabuild = false;
        var stack = CEElectrolysis.CELL.toStack(2);player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at).add(0, .5, 0), Direction.UP, at, false);
        var state = h.getLevel().getBlockState(at);
        h.assertTrue(state.useItemOn(stack, h.getLevel(), player, net.minecraft.world.InteractionHand.MAIN_HAND, hit) == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION
            && state.useWithoutItem(h.getLevel(), player, hit) == net.minecraft.world.InteractionResult.PASS, "A held construction block leaves both normal placement stages available");
        stack.useOn(new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, hit));
        h.assertTrue(h.getLevel().getBlockState(at.above()).is(CEElectrolysis.CELL.get()), "Normal block placement completes the second layer");
        var upper = (ElectrolysisCellBlockEntity)h.getLevel().getBlockEntity(at.above());
        upper.tanks.getFirst().fill(new FluidStack(Fluids.WATER, 321), EXECUTE);
        var drops = net.minecraft.world.level.block.Block.getDrops(upper.getBlockState(), h.getLevel(), upper.getBlockPos(), upper);
        h.assertTrue(drops.size() == 1 && drops.getFirst().has(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA), "Survival loot includes the finite cell inventory");
        h.getLevel().setBlock(upper.getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
        var replacement = drops.getFirst();player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, replacement);
        replacement.useOn(new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, hit));
        var restored = (ElectrolysisCellBlockEntity)h.getLevel().getBlockEntity(at.above());
        h.assertTrue(restored != null && restored.tanks.getFirst().getFluidAmount() == 321 && replacement.isEmpty(), "Replacing the mined block restores its 321 mB and consumes the dropped item once");h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void headOperatesWithoutPanel(GameTestHelper h) {
        var owner = one(h);
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var head = owner.heads().getFirst();
        head.use(ItemStack.EMPTY, player);
        h.assertTrue(!owner.enabled(), "Empty hand raises the rack");
        turn(head, 17);
        head.use(ItemStack.EMPTY, player);
        h.assertTrue(owner.enabled(), "Empty hand lowers the rack");
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void onePercentAccumulatesEnoughRealWorkForOneCycle(GameTestHelper h) {
        var owner=one(h);feed(owner,new FluidStack(Fluids.WATER,300));owner.selectLoad(1);run(owner,100,400);
        h.assertTrue(owner.stored(0)==297 && owner.stored(1)==2 && owner.stored(2)==1 && Math.abs(owner.consumed()-50)<.001,
            "At one percent, one plate draws 10 W and pays 50 J for exactly one cycle in 100 ticks");h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void aComparatorReadsHowFullTheElectrodeRacksAre(GameTestHelper h) {
        var owner = one(h);owner.step();
        BlockPos panel = owner.structure().terminal();
        var state = h.getLevel().getBlockState(panel);
        h.assertTrue(state.hasAnalogOutputSignal() && state.getAnalogOutputSignal(h.getLevel(), panel) == 2, "One plate of eight reads 2 of 15: " + state.getAnalogOutputSignal(h.getLevel(), panel));
        owner.setRunning(false);for (var head : owner.heads()) turn(head, 17);load(owner, 8);
        owner.electrodeInventoryChanged();owner.step();
        h.assertTrue(owner.totalPlates() == owner.plateCapacity() && state.getAnalogOutputSignal(h.getLevel(), panel) == 15, "Full racks read 15: " + owner.totalPlates() + "/" + owner.plateCapacity());
        for (var head : owner.heads()) head.electrodes.extractItem(0, 64, false);
        owner.electrodeInventoryChanged();owner.step();
        owner.setRunning(true);owner.step();
        h.assertTrue(owner.totalPlates() == 0 && state.getAnalogOutputSignal(h.getLevel(), panel) == 0 && owner.status().equals("plates"), "With no electrode left the signal is 0 and the cell stops: " + owner.status());
        h.succeed();
    }
    @GameTest(template = "test_petrochemical", timeoutTicks = 200)
    public static void actualCeePowerIsIsolatedAcrossAdjacentCells(GameTestHelper h) {
        var owner = assemble(h.getLevel(), h.absolutePos(new BlockPos(3, 1, 3)), 2, Direction.NORTH);
        var first = owner.heads().getFirst();
        var second = (ElectrodeHeadBlockEntity) h.getLevel().getBlockEntity(first.getBlockPos().south());
        second.validate();
        for (var head : java.util.List.of(first, second)) {
            head.electrodes.insertItem(0, CEElectrolysis.ELECTRODE_PLATE.toStack(), false);
            feed(head, new FluidStack(Fluids.WATER, 3000));
            head.setRunning(true);lower(head);
        }
        var source = h.absolutePos(new BlockPos(1, 1, 1));
        var battery = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("electroenergetics", "creative_battery"));
        h.getLevel().setBlockAndUpdate(source, battery.defaultBlockState());
        h.runAfterDelay(25, () -> {
            var device = com.george_vi.electroenergetics.devices.device.DevicesSavedData.load(h.getLevel()).getDevice(source, com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice.class);
            device.voltage = 400;device.acFrequency = 0;
            var wires = com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData.load(h.getLevel());
            var copper = com.george_vi.electroenergetics.CEERegistries.WIRE_TYPE.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("electroenergetics", "copper"));
            for (int node = 0; node < 2; node++) wires.connect(new com.george_vi.electroenergetics.foundation.nodes.InWorldNode(node, source), new com.george_vi.electroenergetics.foundation.nodes.InWorldNode(node, second.getBlockPos()), copper);
        });
        h.runAfterDelay(120, () -> {
            h.assertTrue(second.watts() > 900 && second.stored(1) > 0 && first.stored(0) == 3000 && first.stored(1) == 0, "Only one independently wired cell draws power");
            h.assertTrue(first.localRunning() == 0 && second.consumed() > 0 && first.joules() == 0, "Unwired head cannot borrow the wired head's electrical credit");
            var wires = com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData.load(h.getLevel());
            var copper = com.george_vi.electroenergetics.CEERegistries.WIRE_TYPE.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("electroenergetics", "copper"));
            for (int node = 0; node < 2; node++) wires.connect(new com.george_vi.electroenergetics.foundation.nodes.InWorldNode(node, source),
                new com.george_vi.electroenergetics.foundation.nodes.InWorldNode(1 - node, first.getBlockPos()), copper);
        });
        h.runAfterDelay(170, () -> {
            h.assertTrue(first.watts() > 900 && first.positiveAtZero() && !second.positiveAtZero(), "Cross-wiring reverses the signed DC potential");
            var west = first.cells().getFirst().narrowPort(Direction.WEST, 2);
            h.assertTrue(west.drain(1, SIMULATE).is(CEFluids.OXYGEN_GAS.get()), "The positive electrode releases oxygen");
            h.succeed();
        });
    }

    @GameTest(template = "test_petrochemical")
    public static void mixedPlatesShareEightSpacesAndBreakDropsEachOnce(GameTestHelper h) {
        var owner = one(h);
        var head = owner.heads().getFirst();
        owner.setRunning(false);lower(owner);
        var rack = head.rack();
        h.assertTrue(rack.insertItem(1, CEElectrolysis.STAINLESS_STEEL_ELECTRODE_PLATE.toStack(8), false).getCount() == 1, "Both materials share eight spaces");
        feed(owner, new FluidStack(net.createkombinat.registry.CEMetals.COPPER_SULFATE_SOLUTION.get(), 1000));
        owner.setRunning(true);lower(owner);run(owner, 400, 400);
        owner.setRunning(false);lower(owner);
        h.assertTrue(head.plates() == 8 && head.cleanSteel() == 6 && head.deposited() == 1 && head.stainlessSteel() == 7, "One stainless plate carries the copper");
        h.assertTrue(!rack.insertItem(0, CEElectrolysis.ELECTRODE_PLATE.toStack(), false).isEmpty(), "The deposit occupies a rack space");
        for (int slot = 0; slot < rack.getSlots(); slot++) h.assertTrue(rack.extractItem(slot, 64, false).isEmpty(), "No automated extraction");
        var pos = head.getBlockPos();
        h.getLevel().destroyBlock(pos, true);
        var drops = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(2));
        int clean = 0, plated = 0;
        for (var entity : drops) {
            var stack = entity.getItem();
            if (stack.is(CEElectrolysis.ELECTRODE_PLATE.get()) || stack.is(CEElectrolysis.STAINLESS_STEEL_ELECTRODE_PLATE.get())) clean += stack.getCount();
            if (stack.is(CEElectrolysis.Deposit.COPPER.plate(true).getItem())) plated += stack.getCount();
        }
        h.assertTrue(clean == 7 && plated == 1, "Breaking the head returns seven clean plates and one plated electrode");
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void oldHeadsReturnOverflowAndLooseMetalOnce(GameTestHelper h) {
        var head = one(h).heads().getFirst();
        var lookup = h.getLevel().registryAccess();
        var tag = head.saveWithoutMetadata(lookup);
        var old = new net.neoforged.neoforge.items.ItemStackHandler(3);
        old.setStackInSlot(0, CEElectrolysis.ELECTRODE_PLATE.toStack(10));
        old.setStackInSlot(1, CEElectrolysis.STAINLESS_STEEL_ELECTRODE_PLATE.toStack(6));
        tag.put("Electrodes", old.serializeNBT(lookup));
        old = new net.neoforged.neoforge.items.ItemStackHandler(1);
        old.setStackInSlot(0, new ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 3));
        tag.put("Products", old.serializeNBT(lookup));
        tag.remove("Deposits");tag.remove("Legacy");
        head.loadWithComponents(tag, lookup);
        head.loadWithComponents(head.saveWithoutMetadata(lookup), lookup);
        h.assertTrue(head.plates() == 8 && head.legacy.getStackInSlot(0).getCount() == 2 && head.legacy.getStackInSlot(1).getCount() == 6
            && head.legacy.getStackInSlot(2).getCount() == 3, "Overflow survives a save before the first tick");
        head.tick();head.tick();
        var drops = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(head.getBlockPos()).inflate(2));
        h.assertTrue(drops.stream().mapToInt(entity -> entity.getItem().getCount()).sum() == 11, "Overflow is returned only once");
        h.succeed();
    }
}

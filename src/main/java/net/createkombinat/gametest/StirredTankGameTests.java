package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.StirredTankBlock;
import net.createkombinat.block.entity.StirredTankBlockEntity;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CETransport;
import net.createkombinat.thermal.FluidMaterials;
import net.createkombinat.thermal.FluidThermal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class StirredTankGameTests {
    private static final BlockPos BASE = new BlockPos(3, 2, 3);

    private static StirredTankBlockEntity at(GameTestHelper h, BlockPos pos) { return (StirredTankBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(pos)); }

    private static StirredTankBlockEntity root(GameTestHelper h, BlockPos pos) { return (StirredTankBlockEntity) at(h, pos).getControllerBE(); }

    private static void square(GameTestHelper h, int width) {
        for (int x = 0; x < width; x++) for (int z = 0; z < width; z++) h.setBlock(BASE.offset(x, 0, z), CETransport.COVERED_STIRRED_TANK.get().defaultBlockState());
    }

    private static void stirredSquare(GameTestHelper h, int width, int layers) { stirredSquare(h, width, layers, CETransport.COVERED_STIRRED_TANK.get()); }

    private static void stirredSquare(GameTestHelper h, int width, int layers, net.minecraft.world.level.block.Block block) {
        for (int y = 0; y < layers; y++) for (int x = 0; x < width; x++) for (int z = 0; z < width; z++) h.setBlock(BASE.offset(x, y, z), block.defaultBlockState());
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void aStirredTankIsABoreWithoutItsStirrerCatchesThrownItemsAndStopsAtThreeHigh(GameTestHelper h) {
        stirredSquare(h, 3, 4, CETransport.STIRRED_TANK.get());
        var root = root(h, BASE);
        h.assertTrue(root.getWidth() == 3 && root.getHeight() == StirredTankBlockEntity.STIRRED_MAX_HEIGHT && root(h, BASE.above(3)).getHeight() == 1, "A stirred tank stands at most three blocks high");
        h.assertTrue(root.bored() && root.openTop() && root.open() && root.stirred() && root.rotationSpeed()==0, "A 3x3 stirred tank has its open octagonal bore with an idle integral drive");
        for (var side : Direction.Plane.HORIZONTAL) {
            var pos = BASE.offset(1, 0, 1).relative(side);
            var shape = h.getBlockState(pos).getShape(h.getLevel(), h.absolutePos(pos));
            double inset = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 - shape.max(side.getAxis()) : shape.min(side.getAxis());
            h.assertTrue(inset == 2. / 16, "44 px stirred tank inset on " + side);
        }
        var hub = BASE.offset(1, 2, 1);
        var target = h.getBlockState(hub).getShape(h.getLevel(), h.absolutePos(hub));
        h.assertTrue(target.max(Direction.Axis.Y, .5, .5) == 1, "The centre bearing can be targeted from above");
        h.assertTrue(target.max(Direction.Axis.Y, .05, .05) < 1, "The gaps between the arms remain open");
        root.toggleLid();
        h.assertTrue(root.open(), "The bore has no hatch to toggle");
        int capacity = root.getTankInventory().getCapacity();
        h.assertTrue(capacity == 105000 && capacity < 9 * 3 * StirredTankBlockEntity.getCapacityMultiplier(), "The round bore holds less than the square blocks round it: " + capacity);
        var items = root.itemPort();
        int accepted = 0;
        for (var item : new net.minecraft.world.item.Item[] {net.minecraft.world.item.Items.IRON_INGOT, net.minecraft.world.item.Items.GOLD_INGOT, net.minecraft.world.item.Items.COPPER_INGOT, net.minecraft.world.item.Items.COAL, net.minecraft.world.item.Items.FLINT})
            if (net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(items, new net.minecraft.world.item.ItemStack(item, 64), false).isEmpty()) accepted++;
        h.assertTrue(accepted == 4, "The charge holds four stacks: " + accepted);
        for (int slot = 0; slot < 4; slot++) items.extractItem(slot, 64, false);
        var thrown = new net.minecraft.world.entity.item.ItemEntity(h.getLevel(), h.absolutePos(BASE).getX() + 1.5, h.absolutePos(BASE).getY() + 2.5, h.absolutePos(BASE).getZ() + 1.5, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 5));
        h.getLevel().addFreshEntity(thrown);
        h.runAfterDelay(60, () -> {
            h.assertTrue(thrown.isRemoved() && items.getStackInSlot(0).is(net.minecraft.world.item.Items.IRON_INGOT) && items.getStackInSlot(0).getCount() == 5, "An item thrown into the bore lands in the item slots: " + items.getStackInSlot(0));
            stirredSquare(h, 2, 1, CETransport.STIRRED_TANK.get());
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation")
    public static void storageAndBuffersShareTheStirredTanksVolume(GameTestHelper h) {
        stirredSquare(h, 3, 3);
        var root = root(h, BASE);
        ReactorGameTests.stir(h.getLevel(), h.absolutePos(BASE));
        root.validateStructure();
        h.assertTrue(root.stirred() && root.getTankInventory().getCapacity() == 105000, "A three-high stirred tank holds 105000 mB");
        root.getTankInventory().fill(new FluidStack(Fluids.WATER, 40000), FluidAction.EXECUTE);
        h.assertTrue(root.getDisplayedCapacity(2) == 65000, "With 40000 mB of water in, a product buffer has the remaining 65000 mB: " + root.getDisplayedCapacity(2));
        var port = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(BASE.offset(2, 1, 1)), Direction.EAST);
        h.assertTrue(port != null && port.fill(new FluidStack(Fluids.WATER, 80000), FluidAction.EXECUTE) == 65000 && port.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE) == 0,
            "Pipes fill only the free part of the shared volume");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aFullStirredTankStillTurnsItsWaterIntoBrine(GameTestHelper h) {
        stirredSquare(h, 3, 3);
        var root = root(h, BASE);
        ReactorGameTests.stir(h.getLevel(), h.absolutePos(BASE));
        root.validateStructure();
        root.getTankInventory().fill(new FluidStack(Fluids.WATER, 105000), FluidAction.EXECUTE);
        root.itemPort().insertItem(0, new net.minecraft.world.item.ItemStack(net.createkombinat.registry.CEChlorAlkali.SALT.get(), 4), false);
        ReactorGameTests.speed(root, 32);
        for (int i = 0; i < 1200; i++) root.tickProcess();
        long brine = 0, total = 0;
        for (int slot = 0; slot < root.displayedFluidSlots(); slot++) {
            var fluid = root.displayedLiquid(slot);
            total += fluid.getAmount();
            if (fluid.is(net.createkombinat.registry.CEChlorAlkali.BRINE.get())) brine += fluid.getAmount();
        }
        h.assertTrue(brine == 1000 && total == 105000, "Water becomes brine in a full tank because the reaction adds no volume: brine " + brine + ", total " + total + ", " + root.status());
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aTwoByTwoStirredTankIsAPlainTank(GameTestHelper h) {
        stirredSquare(h, 2, 2);
        var root = root(h, BASE);
        h.assertTrue(root.getWidth() == 2 && !root.bored() && root.getTankInventory().getCapacity() == 8 * StirredTankBlockEntity.getCapacityMultiplier(), "Smaller stirred tanks keep the square hatch and full volume");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void funnelsCanTakeTheFeedOutOfAStirringTank(GameTestHelper h) {
        stirredSquare(h, 3, 2);
        var root = root(h, BASE);
        ReactorGameTests.stir(h.getLevel(), h.absolutePos(BASE));
        root.validateStructure();
        h.assertTrue(root.stirred(), "The tank stirs");
        var side = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(BASE.offset(2, 1, 1)), Direction.EAST);
        h.assertTrue(side != null && side.insertItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FLINT, 3), false).isEmpty(), "A side port accepts feed");
        h.assertTrue(side.extractItem(0, 64, false).getCount() == 3, "Like a basin, the unused feed can be pulled back out through a side port");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void vesselsJoinUpToThreeByThreeButStayOneBlockHigh(GameTestHelper h) {
        square(h, 3);
        h.setBlock(BASE.offset(1, 1, 1), CETransport.COVERED_STIRRED_TANK.get().defaultBlockState());
        var root = root(h, BASE);
        h.assertTrue(root.getWidth() == 3 && root.getHeight() == 1, "Nine vessels form one 3x3 vessel one block high: " + root.getWidth() + "x" + root.getHeight());
        h.assertTrue(root(h, BASE.offset(1, 1, 1)).getWidth() == 1, "A vessel stacked on top stays a vessel of its own");
        var corner = h.getBlockState(BASE);
        var middle = h.getBlockState(BASE.offset(1, 0, 1));
        h.assertTrue(corner.getValue(StirredTankBlock.NORTH) && corner.getValue(StirredTankBlock.WEST) && !corner.getValue(StirredTankBlock.EAST) && !corner.getValue(StirredTankBlock.SOUTH),
            "The north-west block has walls on its two outer faces only");
        h.assertTrue(!middle.getValue(StirredTankBlock.NORTH) && !middle.getValue(StirredTankBlock.EAST) && !middle.getValue(StirredTankBlock.SOUTH) && !middle.getValue(StirredTankBlock.WEST),
            "The middle block has no walls");
        h.getLevel().destroyBlock(h.absolutePos(BASE.offset(2, 0, 2)), false);
        var after = h.getBlockState(BASE.offset(2, 0, 1));
        h.assertTrue(root(h, BASE.offset(2, 0, 1)).getWidth() < 3 && after.getValue(StirredTankBlock.EAST), "Breaking a corner splits the vessel and the cut faces become outer walls again");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void fullLayersStackUpToThreeHighWithTheFloorAndLidOnlyAtTheEnds(GameTestHelper h) {
        for (int y = 0; y < 4; y++) for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) h.setBlock(BASE.offset(x, y, z), CETransport.COVERED_STIRRED_TANK.get().defaultBlockState());
        var root = root(h, BASE);
        h.assertTrue(root.getWidth() == 2 && root.getHeight() == 3, "Three 2x2 layers join into one vessel: " + root.getWidth() + "x" + root.getHeight());
        h.assertTrue(root(h, BASE.above(3)).getHeight() == 1, "A fourth layer is a vessel of its own");
        h.assertTrue(h.getBlockState(BASE).getValue(StirredTankBlock.BOTTOM) && !h.getBlockState(BASE.above()).getValue(StirredTankBlock.BOTTOM), "Only the bottom layer has the floor");
        root.toggleLid();
        var level = h.getLevel();
        h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(BASE.above(2)), Direction.UP) == null, "The open lid is on the top layer");
        var lower = h.getBlockState(BASE.above()).getCollisionShape(level, h.absolutePos(BASE.above()), CollisionContext.empty());
        var top = h.getBlockState(BASE.above(2)).getCollisionShape(level, h.absolutePos(BASE.above(2)), CollisionContext.empty());
        h.assertTrue(lower.toAabbs().size() == 1 && lower.bounds().getSize() == 1, "Only the top is opened by the hatch: " + lower.toAabbs());
        h.assertTrue(top.toAabbs().size() > 1, "The top block has its quarter of the hatch hollow: " + top.toAabbs());
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aHeldVesselPlacesAWholeLayerAndTheLadderIsClimbedFromItsSide(GameTestHelper h) {
        square(h, 3);
        var level = h.getLevel();
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var stack = new net.minecraft.world.item.ItemStack(CETransport.COVERED_STIRRED_TANK.get(), 64);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
        BlockPos top = h.absolutePos(BASE.offset(2, 0, 0));
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(top).add(0, .5, 0), Direction.UP, top, false);
        var result = h.getBlockState(BASE.offset(2, 0, 0)).useItemOn(stack, level, player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        h.assertTrue(result == net.minecraft.world.ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION && !h.getBlockState(BASE).getValue(StirredTankBlock.OPEN), "A vessel in the hand never opens the hatch");
        stack.useOn(new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, hit));
        var root = root(h, BASE);
        h.assertTrue(root.getWidth() == 3 && root.getHeight() == 2 && stack.getCount() == 63, "One vessel placed on a 3x3 fills the whole layer above: " + root.getWidth() + "x" + root.getHeight() + ", left " + stack.getCount());
        BlockPos beside = BASE.offset(-1, 1, 0);
        h.assertTrue(net.createkombinat.block.ColumnLadder.isLadderAt(level, h.absolutePos(beside)) && !net.createkombinat.block.ColumnLadder.isLadderAt(level, h.absolutePos(beside.south())),
            "The ladder is climbed at the west wall's left edge when viewed from outside");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void openingUnderPressureVentsTheGasAndKeepsTheVesselWhole(GameTestHelper h) {
        for(int x=0;x<2;x++)for(int z=0;z<2;z++)h.setBlock(BASE.offset(x,0,z), CETransport.COVERED_STIRRED_TANK.get().defaultBlockState());
        var root = root(h, BASE);
        var gas = FluidThermal.at(new FluidStack(CEFluids.NITROGEN_GAS.get(), 160000), 293.15);
        h.assertTrue(root.getTankInventory().fill(gas, FluidAction.EXECUTE) == 160000, "The closed vessel holds compressed nitrogen");
        root.toggleLid();
        h.assertTrue(root.getTankInventory().isEmpty(), "The open lid lets all the gas out");
        h.assertBlockPresent(CETransport.COVERED_STIRRED_TANK.get(), BASE);
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aGasHeavierThanAirSettlesInTheOpenVessel(GameTestHelper h) {
        for(int x=0;x<2;x++)for(int z=0;z<2;z++)h.setBlock(BASE.offset(x,0,z), CETransport.COVERED_STIRRED_TANK.get().defaultBlockState());
        var root = root(h, BASE);
        var tank = (net.createkombinat.thermal.GradeFluidTank) root.getTankInventory();
        int volume = tank.volumeCapacity();
        var gas = FluidThermal.at(new FluidStack(net.createkombinat.registry.CEProcessFluids.CARBON_DIOXIDE.get(), volume * 4), 293.15);
        h.assertTrue(tank.fill(gas, FluidAction.EXECUTE) == volume * 4, "The closed vessel holds compressed carbon dioxide");
        root.toggleLid();
        var left = tank.getFluid();
        h.assertTrue(left.getAmount() == volume && Math.abs(net.createkombinat.thermal.FluidState.pascal(left) - net.createkombinat.thermal.FluidState.ATMOSPHERIC_PA) < 1,
            "Opening lets out the compression but carbon dioxide, heavier than air, stays at atmospheric pressure: " + left.getAmount() + " of " + volume);
        root.toggleLid();root.toggleLid();
        h.assertTrue(tank.getFluidAmount() == volume, "Opening again loses none of the settled gas");
        h.succeed();
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 200)
    public static void theOpenStirredTankLetsItsGasOutAndTheCoveredOneKeepsIt(GameTestHelper h) {
        stirredSquare(h, 3, 2, CETransport.STIRRED_TANK.get());
        var open = root(h, BASE);
        h.assertTrue(open.bored() && open.open() && !open.covered(), "The plain stirred tank's bore is open to the air");
        int volume = ((net.createkombinat.thermal.GradeFluidTank) open.getTankInventory()).volumeCapacity();
        open.getTankInventory().fill(FluidThermal.at(new FluidStack(CEFluids.NITROGEN_GAS.get(), volume), 293.15), FluidAction.EXECUTE);
        h.assertTrue(open.getTankInventory().getFluidAmount() > 0, "Nitrogen goes into the open tank");
        var coveredBase = BASE.offset(4, 0, 0);
        for (int y = 0; y < 2; y++) for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) h.setBlock(coveredBase.offset(x, y, z), CETransport.COVERED_STIRRED_TANK.get().defaultBlockState());
        var covered = root(h, coveredBase);
        h.assertTrue(covered.bored() && covered.covered() && !covered.open() && !covered.openTop(), "The covered tank's roof closes the bore");
        h.assertTrue(covered.getTankInventory().fill(FluidThermal.at(new FluidStack(CEFluids.NITROGEN_GAS.get(), volume * 2), 293.15), FluidAction.EXECUTE) == volume * 2,
            "The covered tank holds compressed nitrogen");
        h.runAfterDelay(net.createkombinat.thermal.TankHeating.INTERVAL + 5, () -> {
            h.assertTrue(open.getTankInventory().isEmpty(), "Nitrogen, lighter than air, drifts out of the open bore: " + open.getTankInventory().getFluidAmount());
            h.assertTrue(covered.getTankInventory().getFluidAmount() == volume * 2, "The covered tank loses none of its gas");
            h.succeed();
        });
    }
}

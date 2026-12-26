package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.pipes.AxisPipeBlock;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.FractionatingColumnBlock;
import net.createkombinat.chemistry.DistillationProfile;
import net.createkombinat.registry.CEBlocks;
import net.createkombinat.registry.CEDistillation;
import net.createkombinat.registry.CEHeating;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class ProtrudingShapePlacementGameTests {
    private static final BlockPos BASE = new BlockPos(3, 2, 3);

    private static InteractionResult place(GameTestHelper h, ItemStack stack, BlockPos clicked, Direction face) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        GameType.SURVIVAL.updatePlayerAbilities(player.getAbilities());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var pos = h.absolutePos(clicked);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5)), face, pos, false);
        return stack.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
    }

    @GameTest(template = "test_fractionation")
    public static void separatorNeedsClearanceBeforePlacement(GameTestHelper h) {
        var stack = new ItemStack(net.createkombinat.registry.CETransport.AMMONIA_SEPARATOR.get(), 2);
        h.setBlock(BASE.below(), Blocks.STONE);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            h.setBlock(BASE.relative(side), Blocks.STONE);
            h.assertTrue(!place(h, stack, BASE.below(), Direction.UP).consumesAction()
                && stack.getCount() == 2 && h.getBlockState(BASE).isAir(), "Blocked on " + side);
            h.setBlock(BASE.relative(side), Blocks.AIR);
        }
        h.assertTrue(place(h, stack, BASE.below(), Direction.UP).consumesAction() && stack.getCount() == 1, "Clear separator fits");
        h.assertTrue(place(h, new ItemStack(AllBlocks.FLUID_PIPE.get()), BASE, Direction.WEST).consumesAction(), "Top inlet accepts a pipe");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void valvePlateBlocksPlacementWithoutConsumingItems(GameTestHelper h) {
        for (Direction.Axis axis : Direction.Axis.values()) {
            h.setBlock(BASE, CEHeating.SMART_PIPE.get().defaultBlockState().setValue(AxisPipeBlock.AXIS, axis));
            Direction plate = axis == Direction.Axis.Y ? Direction.NORTH : Direction.UP;
            var stack = new ItemStack(Blocks.STONE, 2);
            h.assertTrue(place(h, stack, BASE, plate) == InteractionResult.FAIL, "The protruding plate prevents placement for axis " + axis);
            h.assertTrue(h.getBlockState(BASE.relative(plate)).isAir() && stack.getCount() == 2, "Rejected placement leaves the target and stack intact");
            Direction pipe = axis == Direction.Axis.X ? Direction.EAST : axis == Direction.Axis.Y ? Direction.UP : Direction.SOUTH;
            var pipeStack = new ItemStack(AllBlocks.FLUID_PIPE.get(), 2);
            h.assertTrue(place(h, pipeStack, BASE, pipe).consumesAction() && pipeStack.getCount() == 1, "A pipe still fits at the valve's axial connection");
            h.setBlock(BASE.relative(pipe), Blocks.AIR);
        }
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void towerSlopesBlockSideAndDiagonalPlacement(GameTestHelper h) {
        h.setBlock(BASE, CEDistillation.COLUMN.get().defaultBlockState().setValue(FractionatingColumnBlock.SECTION, FractionatingColumnBlock.Section.TOP));
        var stack = new ItemStack(Blocks.STONE, 3);
        h.assertTrue(place(h, stack, BASE, Direction.WEST) == InteractionResult.FAIL, "The side slope blocks a full block");
        h.assertTrue(h.getBlockState(BASE.west()).isAir() && stack.getCount() == 3, "Side placement consumes nothing");
        var diagonal = BASE.north().west();
        h.setBlock(diagonal.below(), Blocks.STONE);
        h.assertTrue(place(h, stack, diagonal.below(), Direction.UP) == InteractionResult.FAIL, "The diagonal slope blocks placement from another support");
        h.assertTrue(h.getBlockState(diagonal).isAir() && stack.getCount() == 3, "Diagonal placement consumes nothing");
        h.assertTrue(place(h, stack, BASE, Direction.UP).consumesAction() && stack.getCount() == 2, "The unoccupied cell above the tower remains usable");
        h.assertTrue(h.getBlockState(BASE.above()).is(Blocks.STONE), "Allowed placement sets the block");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void towerPortsAllowConnectedPipes(GameTestHelper h) {
        var owner = DistillationGameTests.build(h.getLevel(), h.absolutePos(BASE), 1, DistillationProfile.AIR_HEIGHT);
        h.assertTrue(owner.ready(), "The air column is formed");
        var stack = new ItemStack(AllBlocks.FLUID_PIPE.get(), 5);
        for (Direction port : new Direction[]{Direction.NORTH, Direction.WEST, Direction.EAST}) {
            var layer = port == Direction.EAST ? BASE.above(DistillationProfile.feedLayer(DistillationProfile.AIR_HEIGHT)) : BASE;
            h.assertTrue(DistillationGameTests.port(owner, 0, layer.getY() - BASE.getY(), 0, port) != null, "The fixture has the declared " + port + " port");
            h.assertTrue(place(h, stack, layer, port).consumesAction(), "A pipe fits on the " + port + " port despite the tower casing");
            h.assertTrue(h.getBlockState(layer.relative(port)).is(AllBlocks.FLUID_PIPE.get()), "The legitimate pipe is placed");
        }
        h.assertTrue(stack.getCount() == 2, "Each permitted placement consumes one item");
        h.assertTrue(place(h, stack, BASE, Direction.SOUTH) == InteractionResult.FAIL && stack.getCount() == 2,
            "A pipe cannot overlap the casing on a face without a connection");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void towerSideExtendsAboveTheTopAndStopsAtAnObstacle(GameTestHelper h) {
        var stack = new ItemStack(net.createkombinat.registry.CEDistillation.COLUMN.get(), 3);
        h.setBlock(BASE, net.createkombinat.registry.CEDistillation.COLUMN.get());
        h.assertTrue(place(h, stack, BASE, Direction.WEST).consumesAction(), "Side click adds a storey");
        h.assertTrue(h.getBlockState(BASE.above()).is(net.createkombinat.registry.CEDistillation.COLUMN.get()), "Storey is centred");
        h.assertTrue(place(h, stack, BASE.above(), Direction.DOWN).consumesAction()
            && h.getBlockState(BASE.above(2)).is(CEDistillation.COLUMN.get()), "Underside of an upper ledge extends the stack");
        h.setBlock(BASE.above(3), Blocks.STONE);
        h.assertTrue(!place(h, stack, BASE, Direction.WEST).consumesAction() && stack.getCount() == 1, "Blocked top consumes nothing");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void columnShellPlacementSurvivesRebuild(GameTestHelper h) {
        var column = CEDistillation.COLUMN.get();
        h.setBlock(BASE, column);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var stack = new ItemStack(column, 5);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var item = (net.createkombinat.item.ColumnStoreyItem)stack.getItem();
        var pos = h.absolutePos(BASE);
        for (var face : Direction.Plane.HORIZONTAL) {
            var shell = new BlockHitResult(Vec3.atCenterOf(pos).relative(face, 1.25), face, pos, false);
            var hit = item.placementHit(h.getLevel(), shell);
            h.assertTrue(hit.getLocation().distanceTo(Vec3.atCenterOf(pos)) <= 1 && hit.getDirection() == face,
                "Shell click fits server packet bounds");
            h.assertTrue(item.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(), "Stack on shell");
        }
        h.runAfterDelay(60, () -> {
            for (int i = 0; i < 5; i++) h.assertTrue(h.getBlockState(BASE.above(i)).is(column), "Missing storey " + i);
            h.assertTrue(stack.getCount() == 1, "Consume one item per placement");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation")
    public static void recessedLinkCanBeCheckedOnEveryPipeFace(GameTestHelper h) {
        var center = BASE.above(2);
        for (var axis : Direction.Axis.values()) {
            h.setBlock(center, CEHeating.SMART_PIPE.get().defaultBlockState().setValue(AxisPipeBlock.AXIS, axis));
            for (var face : Direction.values()) {
                var result = place(h, new ItemStack(CEHeating.INSTRUMENT_LINK.get()), center, face);
                var pos = h.absolutePos(center.relative(face));
                var state = h.getLevel().getBlockState(pos);
                h.assertTrue(result.consumesAction() && state.is(CEHeating.INSTRUMENT_LINK.get()), "Mount " + axis + "/" + face);
                var shape = state.getShape(h.getLevel(), pos);
                double back = face.getAxisDirection() == Direction.AxisDirection.POSITIVE
                    ? shape.min(face.getAxis()) : 1 - shape.max(face.getAxis());
                var dish = axis == Direction.Axis.Y ? Direction.NORTH : Direction.UP;
                double expected = face.getAxis() == axis ? 0 : face == dish ? 10 : -2.5;
                h.assertTrue(Math.abs(back * 16 - expected) < .001, "Flush " + axis + "/" + face);
                if (face == Direction.UP) h.assertTrue(shape.max(Direction.Axis.Z) == 22/16d, "Floor aerial south");
                if (face == Direction.DOWN) h.assertTrue(shape.min(Direction.Axis.Z) == -6/16d, "Ceiling aerial north");
                h.setBlock(center.relative(face), Blocks.AIR);
            }
        }
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void placementSoundsFollowCreate(GameTestHelper h) {
        var at = h.absolutePos(BASE);
        h.setBlock(BASE.below(), Blocks.STONE);
        var heard = new java.util.ArrayList<net.minecraft.sounds.SoundEvent>();
        java.util.function.Consumer<net.neoforged.neoforge.event.PlayLevelSoundEvent.AtPosition> listener = event -> {
            if (event.getLevel() == h.getLevel() && BlockPos.containing(event.getPosition()).equals(at) && event.getSound() != null)
                heard.add(event.getSound().value());
        };
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener(listener);
        try {
            var blocks = java.util.List.of(net.createkombinat.registry.CETransport.IRON_TANK.get(),
                net.createkombinat.registry.CEElectrolysis.CELL.get(), CEHeating.SMART_PIPE.get(),
                net.createkombinat.registry.CETransport.STAINLESS_PIPE.get(), Blocks.STONE);
            var references = java.util.List.of(AllBlocks.FLUID_TANK.getDefaultState(), AllBlocks.RAILWAY_CASING.getDefaultState(),
                AllBlocks.FLUID_PIPE.getDefaultState(), AllBlocks.FLUID_PIPE.getDefaultState(), Blocks.STONE.defaultBlockState());
            for (int i = 0; i < blocks.size(); i++) {
                heard.clear();
                var expected = references.get(i).getSoundType(h.getLevel(), at, null).getPlaceSound();
                var result = place(h, new ItemStack(blocks.get(i)), BASE.below(), Direction.UP);
                h.assertTrue(result.consumesAction(), "Place " + blocks.get(i));
                if (blocks.get(i) == net.createkombinat.registry.CETransport.STAINLESS_PIPE.get()) {
                    var pipe = AllBlocks.FLUID_PIPE.getDefaultState().getSoundType(h.getLevel(), at, null);
                    var actual = h.getBlockState(BASE).getSoundType(h.getLevel(), at, null);
                    h.assertTrue(actual == pipe && actual.getBreakSound() == pipe.getBreakSound(),
                        "Use Create pipe sound type including break variants, volume and pitch");
                }
                h.assertTrue(heard.contains(expected), "Expected " + expected.getLocation() + " for " + blocks.get(i) + ", heard " + heard);
                h.setBlock(BASE, Blocks.AIR);
            }
        } finally {
            bus.unregister(listener);
        }
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void wallLinkFollowsModel(GameTestHelper h) {
        h.setBlock(BASE, Blocks.STONE);
        for (var side : Direction.Plane.HORIZONTAL) {
            var state = CEHeating.INSTRUMENT_LINK.get().defaultBlockState().setValue(net.createkombinat.block.InstrumentLinkBlock.FACING, side);
            var shape = state.getShape(h.getLevel(), h.absolutePos(BASE.relative(side)));
            var axis = side.getAxis();
            double depth = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? shape.max(axis) : 1 - shape.min(axis);
            h.assertTrue(depth == 6 / 16d && shape.max(Direction.Axis.Y) == 22 / 16d, "Socket and aerial face " + side);
        }
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void linkTracksSeparatorShell(GameTestHelper h) {
        h.setBlock(BASE, net.createkombinat.registry.CETransport.AMMONIA_SEPARATOR.get());
        var stack = new ItemStack(net.createkombinat.registry.CEHeating.INSTRUMENT_LINK.get());
        h.assertTrue(place(h, stack, BASE, Direction.EAST).consumesAction(), "Link fits over the drum");
        var pos = h.absolutePos(BASE.east());
        var shape = h.getLevel().getBlockState(pos).getShape(h.getLevel(), pos);
        h.assertTrue(shape.min(Direction.Axis.X) == .25, "Link back meets the 4 px overhang");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void axialTrimClearsFlatFloor(GameTestHelper h) {
        for (var floor : BlockPos.betweenClosed(BASE.below().offset(-2, 0, -2), BASE.below().offset(2, 0, 2)))
            h.setBlock(floor, Blocks.STONE);
        for (var block : java.util.List.of(CEHeating.SMART_PIPE.get(), CEBlocks.LARGE_FLYWHEEL.get())) {
            var stack = new ItemStack(block, 2);
            h.assertTrue(place(h, stack, BASE.below(), Direction.UP).consumesAction(), "Floor placement of " + block);
            h.assertTrue(h.getBlockState(BASE).is(block) && stack.getCount() == 1, "Place exactly one " + block);
            h.setBlock(BASE, Blocks.AIR);
        }
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void flywheelAcceptsShaftButNotRadialObstructions(GameTestHelper h) {
        var hub = BASE.above(4);
        var shaft = AllBlocks.SHAFT.getDefaultState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, Direction.Axis.X);
        h.setBlock(hub.west(), shaft);
        var stack = new ItemStack(CEBlocks.LARGE_FLYWHEEL.get(), 2);
        h.setBlock(hub.north(), Blocks.STONE);
        h.assertTrue(!place(h, stack, hub.west(), Direction.EAST).consumesAction() && stack.getCount() == 2, "Wheel rim is blocked");
        h.setBlock(hub.north(), Blocks.AIR);
        h.assertTrue(place(h, stack, hub.west(), Direction.EAST).consumesAction(), "Wheel mounts on shaft");
        h.assertTrue(place(h, new ItemStack(AllBlocks.SHAFT.get()), hub, Direction.EAST).consumesAction(), "Output shaft mounts on wheel");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void horizontalSmartPipeFitsOnFlatGround(GameTestHelper h) {
        for (var floor : BlockPos.betweenClosed(BASE.below().offset(-1, 0, -1), BASE.below().offset(1, 0, 1)))
            h.setBlock(floor, Blocks.STONE);
        h.setBlock(BASE.west(), AllBlocks.FLUID_PIPE.get());
        var stack = new ItemStack(net.createkombinat.registry.CEHeating.SMART_PIPE.get());
        h.assertTrue(place(h, stack, BASE.west(), Direction.EAST).consumesAction(), "A horizontal pipe clears the floor");
        h.assertTrue(h.getBlockState(BASE).is(net.createkombinat.registry.CEHeating.SMART_PIPE.get()), "The valve is placed");
        h.succeed();
    }
}

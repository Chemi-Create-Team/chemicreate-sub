package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ColumnLadder;
import net.createkombinat.block.StirredTankBlock;
import net.createkombinat.block.entity.StirredTankBlockEntity;
import net.createkombinat.chemistry.ReactorModule;
import net.createkombinat.registry.CETransport;
import net.createkombinat.thermal.FluidThermal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class StirredTankPlacementGameTests {
    private static final BlockPos BASE = new BlockPos(3, 2, 3);

    private static StirredTankBlockEntity root(GameTestHelper h, BlockPos at) {
        return (StirredTankBlockEntity) ((StirredTankBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(at))).getControllerBE();
    }

    private static void square(GameTestHelper h, int width) { square(h, width, Direction.NORTH); }

    private static void square(GameTestHelper h, int width, Direction hinge) { square(h, BASE, width, hinge); }

    private static void square(GameTestHelper h, BlockPos base, int width, Direction hinge) { square(h, base, width, hinge, CETransport.COVERED_STIRRED_TANK.get()); }

    private static void square(GameTestHelper h, BlockPos base, int width, Direction hinge, net.minecraft.world.level.block.Block block) {
        for (int x = 0; x < width; x++) for (int z = 0; z < width; z++)
            h.setBlock(base.offset(x, 0, z), block.defaultBlockState().setValue(StirredTankBlock.HINGE, hinge));
    }

    private static int vessels(GameTestHelper h, BlockPos base, int width) {
        int count = 0;
        for (int x = 0; x < width; x++) for (int z = 0; z < width; z++) if (h.getBlockState(base.offset(x, 0, z)).is(CETransport.COVERED_STIRRED_TANK.get())) count++;
        return count;
    }

    private static Player holding(GameTestHelper h, GameType mode, InteractionHand hand, ItemStack stack) {
        var player = h.makeMockPlayer(mode);
        mode.updatePlayerAbilities(player.getAbilities());
        player.setYRot(Direction.NORTH.toYRot());
        player.setItemInHand(hand, stack);
        return player;
    }

    private static BlockHitResult hit(GameTestHelper h, BlockPos at, Direction face) {
        BlockPos absolute = h.absolutePos(at);
        return new BlockHitResult(Vec3.atCenterOf(absolute).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5)), face, absolute, false);
    }

    private static InteractionResult place(GameTestHelper h, Player player, InteractionHand hand, BlockPos at, Direction face) {
        return player.getItemInHand(hand).useOn(new UseOnContext(player, hand, hit(h, at, face)));
    }

    @GameTest(template = "test_fractionation")
    public static void flowingWaterCannotWashAwayTankCorners(GameTestHelper h) {
        var open = BASE.above(4);
        square(h, 3);
        square(h, open, 3, Direction.NORTH, CETransport.STIRRED_TANK.get());
        for (var corner : java.util.List.of(BASE, open)) {
            var source = corner.west();
            for (var direction : new Direction[]{Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST})
                h.setBlock(source.relative(direction), Blocks.STONE_BRICKS);
            h.setBlock(source, Blocks.WATER);
        }
        h.runAfterDelay(30, () -> {
            h.assertTrue(vessels(h, BASE, 3) == 9, "Water must not destroy a covered layer");
            for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++)
                h.assertTrue(h.getBlockState(open.offset(x, 0, z)).is(CETransport.STIRRED_TANK.get()),
                    "Water must not destroy an open layer");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation")
    public static void legacyTwoWideLayersRejectExtension(GameTestHelper h) {
        square(h, 2);
        var stack = new ItemStack(CETransport.COVERED_STIRRED_TANK.get(), 4);
        var player = holding(h, GameType.SURVIVAL, InteractionHand.MAIN_HAND, stack);
        var at = BASE.offset(1, 0, 1);
        h.assertTrue(h.getBlockState(at).useItemOn(stack, h.getLevel(), player, InteractionHand.MAIN_HAND, hit(h, at, Direction.UP))
            == ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION, "Holding a vessel skips the empty-hand hatch interaction");
        h.assertTrue(place(h, player, InteractionHand.MAIN_HAND, at, Direction.UP) == InteractionResult.FAIL
            && vessels(h, BASE.above(), 2) == 0 && stack.getCount() == 4, "Legacy 2x2 vessels cannot gain partial layers");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aThreeWideVesselAlsoGrowsByAWholeLayerFromBelow(GameTestHelper h) {
        BlockPos base = BASE.above();
        square(h, base, 3, Direction.NORTH);
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++)
            h.assertTrue(h.getBlockState(base.offset(x, -1, z)).isAir(), "The fixture leaves clear space below the vessel");
        var stack = new ItemStack(CETransport.COVERED_STIRRED_TANK.get(), 10);
        var player = holding(h, GameType.SURVIVAL, InteractionHand.MAIN_HAND, stack);
        var result = place(h, player, InteractionHand.MAIN_HAND, base.offset(2, 0, 0), Direction.DOWN);
        h.assertTrue(result.consumesAction(), "The lower outer corner accepts another layer: " + result);
        h.assertTrue(vessels(h, base.below(), 3) == 9 && root(h, base).getBlockPos().equals(h.absolutePos(base.below()))
            && root(h, base).getWidth() == 3 && root(h, base).getHeight() == 2 && stack.getCount() == 9,
            "Nine blocks form the lower layer, relocate the controller and consume one item");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aVesselInTheOffHandDoesNotLoseItsClickToTheEmptyMainHand(GameTestHelper h) {
        square(h, 3);
        var stack = new ItemStack(CETransport.COVERED_STIRRED_TANK.get(), 1);
        var player = holding(h, GameType.SURVIVAL, InteractionHand.OFF_HAND, stack);
        var at = BASE.offset(2, 0, 1);
        h.assertTrue(h.getBlockState(at).useWithoutItem(h.getLevel(), player, hit(h, at, Direction.UP)) == InteractionResult.PASS && !root(h, BASE).open(),
            "The empty main-hand fallback leaves the hatch closed while the off hand holds a vessel");
        h.assertTrue(place(h, player, InteractionHand.OFF_HAND, at, Direction.UP).consumesAction() && vessels(h, BASE.above(), 3) == 9 && stack.isEmpty(),
            "The off hand places a complete layer with one item");
        h.assertTrue(!root(h, BASE).open(), "Off-hand placement never opens the hatch");
        h.getLevel().destroyBlock(h.absolutePos(at.above()), false);
        h.assertTrue(vessels(h, BASE, 3) == 9 && vessels(h, BASE.above(), 3) == 0, "Other layers survive removal");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void anObstructedLayerPlacesNothingAndConsumesNothing(GameTestHelper h) {
        square(h, 3);
        var stack = new ItemStack(CETransport.COVERED_STIRRED_TANK.get(), 9);
        var player = holding(h, GameType.SURVIVAL, InteractionHand.MAIN_HAND, stack);
        var obstruction = BASE.offset(2, 1, 2);
        h.setBlock(obstruction, Blocks.STONE);
        h.assertTrue(place(h, player, InteractionHand.MAIN_HAND, BASE, Direction.UP) == InteractionResult.FAIL
            && vessels(h, BASE.above(), 3) == 0 && stack.getCount() == 9, "A blocked far corner prevents the entire layer before any item is spent");
        h.assertBlockPresent(Blocks.STONE, obstruction);
        h.assertTrue(root(h, BASE).getWidth() == 3 && root(h, BASE).getHeight() == 1 && !root(h, BASE).open(), "A failed placement keeps the original vessel whole and closed");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aCollidingEntityPreventsTheEntireLayer(GameTestHelper h) {
        square(h, 3);
        var stack = new ItemStack(CETransport.COVERED_STIRRED_TANK.get(), 4);
        var player = holding(h, GameType.SURVIVAL, InteractionHand.MAIN_HAND, stack);
        var occupied = h.absolutePos(BASE.offset(1, 1, 1));
        var stand = new ArmorStand(h.getLevel(), occupied.getX() + .5, occupied.getY(), occupied.getZ() + .5);
        stand.setNoGravity(true);
        h.getLevel().addFreshEntity(stand);
        h.assertTrue(place(h, player, InteractionHand.MAIN_HAND, BASE, Direction.UP) == InteractionResult.FAIL
            && vessels(h, BASE.above(), 3) == 0 && stack.getCount() == 4, "Collision at a different cell stops the whole layer before placement or consumption");
        stand.discard();
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void adventureModeCannotBypassPlacementPermissionsThroughTheBulkItem(GameTestHelper h) {
        square(h, 3);
        var stack = new ItemStack(CETransport.COVERED_STIRRED_TANK.get(), 4);
        var player = holding(h, GameType.ADVENTURE, InteractionHand.MAIN_HAND, stack);
        var context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit(h, BASE, Direction.UP));
        h.assertTrue(((net.minecraft.world.item.BlockItem) stack.getItem()).place(context) == InteractionResult.FAIL
            && vessels(h, BASE.above(), 3) == 0 && stack.getCount() == 4, "The bulk item respects mayUseItemAt instead of placing directly");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void creativeSneakingPlacesAWholeLayerWithoutConsumption(GameTestHelper h) {
        square(h, 3);
        var stack = new ItemStack(CETransport.COVERED_STIRRED_TANK.get(), 1);
        var player = holding(h, GameType.CREATIVE, InteractionHand.MAIN_HAND, stack);
        h.assertTrue(place(h, player, InteractionHand.MAIN_HAND, BASE, Direction.UP).consumesAction() && vessels(h, BASE.above(), 3) == 9 && stack.getCount() == 1,
            "Creative placement fills a 3x3 layer without consuming its one held item");
        player.setShiftKeyDown(true);
        h.assertTrue(place(h, player, InteractionHand.MAIN_HAND, BASE.above(), Direction.UP).consumesAction() && vessels(h, BASE.above(2), 3) == 9 && stack.getCount() == 1,
            "Sneaking also places a complete layer");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void sidePlacementBesideALegacyCellIsFullSize(GameTestHelper h) {
        square(h, 1);
        var stack = new ItemStack(CETransport.COVERED_STIRRED_TANK.get(), 3);
        var player = holding(h, GameType.SURVIVAL, InteractionHand.MAIN_HAND, stack);
        h.assertTrue(place(h, player, InteractionHand.MAIN_HAND, BASE, Direction.UP) == InteractionResult.FAIL
            && stack.getCount() == 3 && root(h, BASE).getHeight() == 1, "Legacy single cells cannot receive a partial layer");
        h.assertTrue(place(h, player, InteractionHand.MAIN_HAND, BASE, Direction.EAST).consumesAction()
            && stack.getCount() == 2 && vessels(h, BASE.offset(1, 0, -1), 3) == 9, "Side placement lays an entire layer");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void uncoveredLayerBreaksFromItsCenter(GameTestHelper h) {
        var block = CETransport.STIRRED_TANK.get();
        var stack = new ItemStack(block, 1);
        var player = holding(h, GameType.SURVIVAL, InteractionHand.MAIN_HAND, stack);
        var middle = BASE.offset(1, 0, 1);
        h.setBlock(middle.below(), Blocks.STONE);
        h.assertTrue(place(h, player, InteractionHand.MAIN_HAND, middle.below(), Direction.UP).consumesAction()
            && stack.isEmpty(), "One uncovered tank places the full layer");
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) h.assertBlockPresent(block, BASE.offset(x, 0, z));
        h.getLevel().destroyBlock(h.absolutePos(middle), true);
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++)
            h.assertTrue(h.getBlockState(BASE.offset(x, 0, z)).isAir(), "No uncovered tank parts remain");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void aVesselPlacedOnItsOwnLaysAThreeByThreeLayerRoundItsMiddle(GameTestHelper h) {
        var stack = new ItemStack(CETransport.COVERED_STIRRED_TANK.get(), 10);
        var player = holding(h, GameType.SURVIVAL, InteractionHand.MAIN_HAND, stack);
        var middle = BASE.offset(1, 0, 1);
        h.setBlock(middle.below(), Blocks.STONE);
        h.assertTrue(place(h, player, InteractionHand.MAIN_HAND, middle.below(), Direction.UP).consumesAction() && stack.getCount() == 9
            && vessels(h, BASE, 3) == 9, "One click on the ground places a whole 3x3 layer round the block clicked, using one item");
        h.assertTrue(root(h, middle).getWidth() == 3 && root(h, middle).getHeight() == 1, "The layer is one 3x3 vessel");
        var level = h.getLevel();
        var corner = h.absolutePos(BASE.offset(2, 0, 2));
        var be = level.getBlockEntity(corner);
        be.loadWithComponents(be.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
        level.destroyBlock(corner, true);
        h.assertTrue(vessels(h, BASE, 3) == 0, "Breaking a corner removes the entire saved layer");
        int drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
            new net.minecraft.world.phys.AABB(corner).inflate(3)).stream()
            .map(e -> e.getItem()).filter(i -> i.is(CETransport.COVERED_STIRRED_TANK.get().asItem()))
            .mapToInt(ItemStack::getCount).sum();
        h.assertTrue(drops == 1, "One broken layer drops exactly one tank: " + drops);
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void eachFacingAndWidthHasOneClimbableLadderColumnOnOnlyOneSide(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        for (int width = 1; width <= 3; width++) for (Direction hinge : Direction.Plane.HORIZONTAL) {
            clearColumn(h);
            for (int y = 0; y < 3; y++) square(h, BASE.above(y), width, hinge);
            h.assertTrue(root(h, BASE).getHeight() == 3, "Every fixture merges into one three-layer vessel");
            root(h, BASE).toggleWindows();
            for (int y = 0; y < 3; y++) assertLadderLayer(h, player, width, hinge, y);
        }
        h.succeed();
    }

    private static void clearColumn(GameTestHelper h) {
        for (int y = 3; y >= 0; y--) for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) h.setBlock(BASE.offset(x, y, z), Blocks.AIR);
    }

    private static BlockPos leftEdge(int width, Direction hinge, int y) {
        return switch (hinge) {
            case NORTH -> BASE.offset(0, y, 0);
            case SOUTH -> BASE.offset(width - 1, y, width - 1);
            case WEST -> BASE.offset(0, y, width - 1);
            case EAST -> BASE.offset(width - 1, y, 0);
            default -> throw new IllegalArgumentException(hinge.toString());
        };
    }

    private static void assertLadderLayer(GameTestHelper h, Player player, int width, Direction hinge, int y) {
        int ladders = 0, climbable = 0;
        for (int x = 0; x < width; x++) for (int z = 0; z < width; z++) {
            BlockPos at = BASE.offset(x, y, z);
            h.assertTrue(h.getBlockState(at).getValue(StirredTankBlock.LADDER) == at.equals(leftEdge(width, hinge, y)),
                "Only the outside viewer's leftmost wall cell carries a ladder: " + width + ", " + hinge + ", layer " + y);
            h.assertTrue(root(h, at).windowsEnabled(), "Windows remain enabled along the complete climbing column");
            if (h.getBlockState(at).getValue(StirredTankBlock.LADDER)) ladders++;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                if (x + side.getStepX() >= 0 && x + side.getStepX() < width && z + side.getStepZ() >= 0 && z + side.getStepZ() < width) continue;
                BlockPos beside = at.relative(side);
                boolean expected = h.getBlockState(at).getValue(StirredTankBlock.LADDER) && side == hinge.getCounterClockWise();
                h.assertTrue(ColumnLadder.isLadderAt(h.getLevel(), h.absolutePos(beside)) == expected, "Only the ladder-facing exterior cell is climbable: " + width + ", " + hinge + ", " + side);
                if (expected) {
                    climbable++;
                    BlockPos absolute = h.absolutePos(beside);
                    player.setPos(absolute.getX() + .5, absolute.getY(), absolute.getZ() + .5);
                    h.assertTrue(player.onClimbable(), "The actual living-entity climbing path recognizes the vessel ladder");
                }
            }
        }
        h.assertTrue(ladders == 1 && climbable == 1, "There is exactly one continuous ladder column per layer for width " + width + " and hinge " + hinge);
    }

    @GameTest(template = "test_fractionation")
    public static void oldFrontLaddersMoveToTheLeftSideWithoutMovingStoredMaterials(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        for (int width = 2; width <= 3; width++) for (Direction hinge : Direction.Plane.HORIZONTAL) {
            clearColumn(h);
            // A stirred tank stands at most three high.
            int layers = 3;
            // Only a stirred tank stirs, so the 3x3 case is built as one.
            for (int y = 0; y < layers; y++) square(h, BASE.above(y), width, hinge, width == 3 ? CETransport.COVERED_STIRRED_TANK.get() : CETransport.COVERED_STIRRED_TANK.get());
            var owner = root(h, BASE);owner.toggleWindows();
            if (width == 3) ReactorGameTests.stir(h.getLevel(), h.absolutePos(BASE));
            owner.validateStructure();
            owner.getTankInventory().fill(FluidThermal.at(new FluidStack(Fluids.WATER, 1000), 310), EXECUTE);
            owner.itemPort().insertItem(0, new ItemStack(Items.IRON_INGOT, 7), false);
            double energy = FluidThermal.energy(owner.getTankInventory().getFluid());
            var lookup = h.getLevel().registryAccess();
            for (int y = 0; y < layers; y++) for (int x = 0; x < width; x++) for (int z = 0; z < width; z++) {
                BlockPos at = BASE.offset(x, y, z);var part = (StirredTankBlockEntity) h.getBlockEntity(at);
                var saved = part.saveWithoutMetadata(lookup);Direction side = hinge.getOpposite();
                int across = side.getAxis() == Direction.Axis.Z ? x : z, out = side.getAxis() == Direction.Axis.Z ? z : x;
                int oldColumn = y % 2 == 0 ? (width - 1) / 2 : side == Direction.NORTH || side == Direction.EAST ? width - 1 : 0;
                boolean old = across == oldColumn && out == (side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? width - 1 : 0);
                h.setBlock(at, h.getBlockState(at).setValue(StirredTankBlock.LADDER, old));
                part.loadWithComponents(saved, lookup);part.lazyTick();
            }
            for (int y = 0; y < layers; y++) assertLadderLayer(h, player, width, hinge, y);
            h.assertTrue(owner.stirred() == (width == 3), "Migration keeps a 3x3 tank stirred over its stirrer");
            h.assertTrue(owner.getTankInventory().getFluidAmount() == 1000 && Math.abs(FluidThermal.energy(owner.getTankInventory().getFluid()) - energy) < 1e-6
                && owner.itemPort().getStackInSlot(0).is(Items.IRON_INGOT) && owner.itemPort().getStackInSlot(0).getCount() == 7,
                "Reloading an old ladder layout preserves all fluid heat and stored items");
        }
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void ladderMigrationWaitsForTheControllerWithoutLoadingItsChunk(GameTestHelper h) {
        square(h, 3);
        BlockPos at = BASE.above();square(h, at, 3, Direction.NORTH);var part = (StirredTankBlockEntity) h.getBlockEntity(at);
        var lookup = h.getLevel().registryAccess();var saved = part.saveWithoutMetadata(lookup);
        var detached = saved.copy();BlockPos absent = h.absolutePos(BASE).offset(1_000_000, 0, 1_000_000);
        h.assertTrue(!h.getLevel().hasChunkAt(absent), "The fixture controller chunk starts unloaded");
        detached.put("Controller", net.minecraft.nbt.NbtUtils.writeBlockPos(absent));
        h.setBlock(at, h.getBlockState(at).setValue(StirredTankBlock.LADDER, false));
        part.loadWithComponents(detached, lookup);part.initialize();part.lazyTick();
        h.assertTrue(!h.getLevel().hasChunkAt(absent) && !h.getBlockState(at).getValue(StirredTankBlock.LADDER),
            "A pending migration neither loads the missing owner chunk nor guesses a ladder position");
        part.loadWithComponents(saved, lookup);part.lazyTick();
        h.assertTrue(h.getBlockState(at).getValue(StirredTankBlock.LADDER) && ColumnLadder.isLadderAt(h.getLevel(), h.absolutePos(at.west())),
            "The deferred migration updates the correct climbable left edge once its owner is available");h.succeed();
    }
}

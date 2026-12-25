package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmInteractionPoint;
import com.simibubi.create.content.logistics.funnel.FunnelBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ReductionFurnaceBlock;
import net.createkombinat.block.entity.ReductionFurnaceBlockEntity;
import net.createkombinat.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class ReductionFurnaceGameTests {
    private static ReductionFurnaceBlockEntity place(GameTestHelper h, BlockPos pos, Direction facing) {
        var level = h.getLevel();
        var state = CEReduction.FURNACE.get().defaultBlockState().setValue(ReductionFurnaceBlock.FACING, facing);
        level.setBlockAndUpdate(pos, state);
        CEReduction.FURNACE.get().setPlacedBy(level, pos, state, h.makeMockPlayer(GameType.SURVIVAL), CEReduction.FURNACE.toStack());
        return (ReductionFurnaceBlockEntity) level.getBlockEntity(pos);
    }

    private static void hatch(GameTestHelper h, BlockPos pos) {
        var level = h.getLevel();
        var facing = level.getBlockState(pos).getValue(ReductionFurnaceBlock.FACING);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(facing, .5), facing, pos, false);
        level.getBlockState(pos).useWithoutItem(level, h.makeMockPlayer(GameType.SURVIVAL), hit);
    }

    @GameTest(template = "test_petrochemical")
    public static void reductionRequiresHeatClosedHatchAndBothFeeds(GameTestHelper h) {
        var level = h.getLevel();
        var front = h.absolutePos(new BlockPos(3, 2, 3));
        var furnace = place(h, front, Direction.NORTH);
        var chloride = level.getCapability(Capabilities.FluidHandler.BLOCK, front.south(), Direction.EAST);
        var sodium = level.getCapability(Capabilities.FluidHandler.BLOCK, front.south(2), Direction.WEST);
        var feed = new FluidStack(CEProcessFluids.TITANIUM_TETRACHLORIDE.get(), 500);
        h.assertTrue(chloride.fill(feed, SIMULATE) == 250 && chloride.getFluidInTank(0).isEmpty()
            && sodium.fill(feed, EXECUTE) == 0 && chloride.fill(feed, EXECUTE) == 250, "Dedicated ports simulate and limit the charge");
        h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, front.south(), Direction.UP) == null
            && level.getCapability(Capabilities.ItemHandler.BLOCK, front, Direction.NORTH) == null, "Closed hatch and top are sealed");
        furnace.tick();
        sodium.fill(new FluidStack(CEProcessFluids.MOLTEN_SODIUM.get(), 500), EXECUTE);
        furnace.tick();
        level.setBlockAndUpdate(front.south().below(), AllBlocks.BLAZE_BURNER.getDefaultState()
            .setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.KINDLED));
        hatch(h, front);
        var port = level.getCapability(Capabilities.ItemHandler.BLOCK, front, Direction.NORTH);
        furnace.tick();
        h.assertTrue(port.getStackInSlot(0).isEmpty() && furnace.saveWithoutMetadata(level.registryAccess()).getInt("Progress") == 0,
            "Missing input, cold burner and open hatch prevent progress");
        hatch(h, front);
        for (int i = 0; i < 100; i++) furnace.tick();
        h.assertTrue(level.getBlockState(front).getValue(ReductionFurnaceBlock.LIT), "The heating indicator lights up");
        furnace.loadWithComponents(furnace.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        for (int i = 0; i < 99; i++) furnace.tick();
        h.assertTrue(chloride.getFluidInTank(0).getAmount() == 250, "Unfinished charge survives reload");
        furnace.tick();
        furnace.tick();
        h.assertTrue(port.extractItem(0, 1, false).isEmpty() && sodium.getFluidInTank(0).isEmpty()
            && chloride.getFluidInTank(0).isEmpty(), "Cached handler cannot bypass hatch");
        hatch(h, front);
        h.assertTrue(port.extractItem(0, 1, true).is(CEMetals.SPONGE_TITANIUM.get())
            && port.extractItem(0, 1, false).is(CEMetals.SPONGE_TITANIUM.get())
            && port.extractItem(0, 1, false).isEmpty(), "One sponge, no duplication");
        furnace.loadWithComponents(furnace.saveWithoutMetadata(level.registryAccess()), level.registryAccess());
        var point = ArmInteractionPoint.create(level, front, level.getBlockState(front));
        h.assertTrue(point != null && point.getSlotCount(null) == 2 && point.extract(null, 1, true).getCount() == 4, "The arm targets the hatch");
        hatch(h, front);
        h.assertTrue(point.extract(null, 1, false).isEmpty(), "Closing the hatch blocks the arm");
        hatch(h, front);
        var salt = point.extract(null, 1, false);
        h.assertTrue(salt.is(CEChlorAlkali.SALT.get()) && salt.getCount() == 4
            && salt.get(DataComponents.CUSTOM_DATA).copyTag().getBoolean(ReductionFurnaceBlockEntity.RECOVERED_SALT), "Four marked salt");
        var recipes = level.getRecipeManager();
        var recovered = (com.simibubi.create.content.processing.recipe.ProcessingRecipe<?, ?>)
            recipes.byKey(CreateKombinat.location("mixing/molten_salt_from_recovered_salt")).orElseThrow().value();
        var fresh = recipes.byKey(CreateKombinat.location("mixing/molten_salt_from_salt")).orElseThrow().value();
        var plain = CEChlorAlkali.SALT.toStack();
        h.assertTrue(recovered.getIngredients().getFirst().test(salt) && !fresh.getIngredients().getFirst().test(salt)
            && !recovered.getIngredients().getFirst().test(plain) && fresh.getIngredients().getFirst().test(plain), "Salt recipes never overlap");
        var molten = recovered.getFluidResults().getFirst().copyWithAmount(1000);
        h.assertTrue(molten.get(DataComponents.CUSTOM_DATA).copyTag().getBoolean(ReductionFurnaceBlockEntity.RECOVERED_SALT),
            "The mixer preserves the recovered salt marker");
        var owner = ElectrolysisCellGameTests.assemble(level, h.absolutePos(new BlockPos(8, 1, 8)), 1, Direction.NORTH);
        var head = owner.heads().getFirst();
        head.electrodes.insertItem(1, CEElectrolysis.STAINLESS_ELECTRODE_PLATE.toStack(), false);
        owner.setRunning(true);
        ElectrolysisCellGameTests.lower(owner);
        h.assertTrue(ElectrolysisCellGameTests.feed(owner, molten) == 1000, "Recovered salt enters the cell");
        ElectrolysisCellGameTests.run(owner, 500, 400);
        h.assertTrue(owner.stored(0) == 0 && owner.stored(1) == 500 && owner.stored(2) == 500, "Recovered salt restores both reagents");
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void breakingRearReturnsOneChargedKit(GameTestHelper h) {
        var level = h.getLevel();
        var front = h.absolutePos(new BlockPos(3, 2, 3));
        place(h, front, Direction.WEST);
        var input = level.getCapability(Capabilities.FluidHandler.BLOCK, front.east(), Direction.NORTH);
        var feed = new FluidStack(CEProcessFluids.TITANIUM_TETRACHLORIDE.get(), 100);
        input.fill(feed, EXECUTE);
        level.destroyBlock(front.east(2), true);
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(front).inflate(3));
        h.assertTrue(level.isEmptyBlock(front) && level.isEmptyBlock(front.east()) && drops.size() == 1
            && drops.getFirst().getItem().is(CEReduction.FURNACE.asItem()) && input.fill(feed, EXECUTE) == 0, "Single kit, no orphan ports");
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setYRot(-90);
        var kit = drops.getFirst().getItem();
        var hit = new BlockHitResult(Vec3.atCenterOf(front.below()).add(0, .5, 0), Direction.UP, front.below(), false);
        level.setBlockAndUpdate(front.below(), Blocks.STONE.defaultBlockState());
        var context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, kit, hit);
        var obstruction = front.relative(context.getHorizontalDirection(), 2);
        level.setBlockAndUpdate(obstruction, Blocks.STONE.defaultBlockState());
        h.assertTrue(CEReduction.FURNACE.get().getStateForPlacement(context) == null, "An obstruction prevents partial placement");
        level.removeBlock(obstruction, false);
        h.assertTrue(kit.useOn(context).consumesAction(), "The charged kit can be placed again");
        var restored = (ReductionFurnaceBlockEntity) level.getBlockEntity(front);
        h.assertTrue(restored.input(1).getFluidInTank(0).getAmount() == 100, "The dropped kit preserves the charge");
        h.succeed();
    }

    @GameTest(template = "test_petrochemical", timeoutTicks = 160)
    public static void funnelExtractsOnlyFromOpenHatch(GameTestHelper h) {
        var level = h.getLevel();
        var front = h.absolutePos(new BlockPos(3, 2, 3));
        var furnace = place(h, front, Direction.NORTH);
        furnace.input(1).fill(new FluidStack(CEProcessFluids.TITANIUM_TETRACHLORIDE.get(), 250), EXECUTE);
        furnace.input(2).fill(new FluidStack(CEProcessFluids.MOLTEN_SODIUM.get(), 500), EXECUTE);
        level.setBlockAndUpdate(front.south().below(), AllBlocks.BLAZE_BURNER.getDefaultState()
            .setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.KINDLED));
        for (int i = 0; i < ReductionFurnaceBlockEntity.DURATION; i++) furnace.tick();
        level.setBlockAndUpdate(front.north(), AllBlocks.ANDESITE_FUNNEL.getDefaultState()
            .setValue(FunnelBlock.FACING, Direction.NORTH).setValue(FunnelBlock.EXTRACTING, true)
            .setValue(BlockStateProperties.POWERED, false));
        h.runAfterDelay(20, () -> {
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(front).inflate(4)).isEmpty(), "Closed hatch blocks funnel");
            hatch(h, front);
            h.succeedWhen(() -> {
                var port = level.getCapability(Capabilities.ItemHandler.BLOCK, front, Direction.NORTH);
                h.assertTrue(port.getStackInSlot(0).isEmpty() && port.getStackInSlot(1).isEmpty(), "Funnel empties both slots");
            });
        });
    }

    @GameTest(template = "test_petrochemical", timeoutTicks = 260)
    public static void createPumpFeedsTheBarrel(GameTestHelper h) {
        pumpCharge(h, 1, new FluidStack(CEProcessFluids.TITANIUM_TETRACHLORIDE.get(), 1000), 250);
    }

    @GameTest(template = "test_petrochemical", timeoutTicks = 260)
    public static void createPumpFeedsTheRear(GameTestHelper h) {
        pumpCharge(h, 2, new FluidStack(CEProcessFluids.MOLTEN_SODIUM.get(), 1000), 500);
    }

    private static void pumpCharge(GameTestHelper h, int index, FluidStack fluid, int amount) {
        var middle = new BlockPos(4, 2, 3);
        var furnace = place(h, h.absolutePos(middle.north(index)), Direction.NORTH);
        var pump = middle.west(2);
        h.setBlock(middle.west(3), AllBlocks.FLUID_TANK.get());
        h.setBlock(pump, AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
        var pipe = AllBlocks.FLUID_PIPE.getDefaultState();
        for (var side : Direction.values())
            pipe = pipe.setValue(FluidPipeBlock.PROPERTY_BY_DIRECTION.get(side), side.getAxis() == Direction.Axis.X);
        h.setBlock(middle.west(), pipe);
        var source = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(middle.west(3)), Direction.EAST);
        h.assertTrue(source.fill(fluid, EXECUTE) == 1000, "Source tank accepts the feed");
        h.setBlock(pump.south(), AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        h.setBlock(pump.south().west(), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
        h.runAfterDelay(4, () -> ((CreativeMotorBlockEntity) h.getBlockEntity(pump.south().west())).generatedSpeed.setValue(64));
        h.succeedWhen(() -> {
            h.assertTrue(furnace.input(index).getFluidInTank(0).getAmount() == amount && source.getFluidInTank(0).getAmount() == 1000 - amount,
                "Create pump transfers exactly one charge: " + furnace.input(index).getFluidInTank(0)
                    + " source=" + source.getFluidInTank(0).getAmount() + " pump=" + ((com.simibubi.create.content.fluids.pump.PumpBlockEntity) h.getBlockEntity(pump)).getSpeed()
                    + " pipe=" + h.getBlockState(middle.west()) + " source fluid=" + source.getFluidInTank(0));
        });
    }
}

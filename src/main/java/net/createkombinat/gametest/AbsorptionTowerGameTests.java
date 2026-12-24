package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ColumnSectionBlock;
import net.createkombinat.block.ColumnRingBlock;
import net.createkombinat.block.entity.AbsorptionTowerBlockEntity;
import net.createkombinat.registry.CEChlorAlkali;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.thermal.AirImpurities;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.registry.CEOstwaldFluids;
import net.createkombinat.registry.CEReactor;
import net.createkombinat.registry.CESharedChemicals;
import net.createkombinat.registry.CEWaterTreatment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

/** The counter-current absorption tower in the supported large size: its height limits, the faces of its four ports and the three acids. */
@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class AbsorptionTowerGameTests {
    /** The middle of the 3x3 square the tower stands on. */
    private static final BlockPos CENTRE = new BlockPos(5, 2, 5);

    /** One storey: its center and the eight ring cells pointing in towards it. */
    public static void storey(ServerLevel level, BlockPos centre, boolean large) { storey(level, centre, Direction.NORTH); }

    /** One storey whose half pipes face {@code facing}; a storey set on another takes the tower's side as it restacks. */
    public static void storey(ServerLevel level, BlockPos centre, Direction facing) {
        level.setBlock(centre, CEReactor.LARGE_ABSORPTION_TOWER.get().defaultBlockState().setValue(net.createkombinat.block.LargeAbsorptionTowerBlock.FACING, facing), 3);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (x != 0 || z != 0)
            level.setBlock(centre.offset(x, 0, z), CEReactor.LARGE_ABSORPTION_RING.get().defaultBlockState().setValue(ColumnRingBlock.FACING,
                ColumnSectionBlock.ringFacing(x, z)), 3);
    }

    /** A tower of the given storeys whose bottom storey stands at {@code centre}, returned validated. */
    public static AbsorptionTowerBlockEntity tower(ServerLevel level, BlockPos centre, int storeys, boolean large) { return tower(level, centre, storeys, Direction.NORTH); }

    /**
     * A tower whose half pipes face {@code facing}: from {@code centre.relative(facing)} the bottom storey gives the wash liquid, the one above
     * takes the gas and the top storey gives the spent gas, each through its {@code facing} face; water enters the top storey's centre from above.
     */
    public static AbsorptionTowerBlockEntity tower(ServerLevel level, BlockPos centre, int storeys, Direction facing) {
        for (int y = 0; y < storeys; y++) storey(level, centre.above(y), facing);
        var tower = (AbsorptionTowerBlockEntity) level.getBlockEntity(centre);tower.validateStructure();return tower;
    }

    private static AbsorptionTowerBlockEntity tower(GameTestHelper h, int storeys, boolean large) { return tower(h.getLevel(), h.absolutePos(CENTRE), storeys, large); }

    private static IFluidHandler port(GameTestHelper h, BlockPos pos, Direction side) {
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, pos, side);
    }

    @GameTest(template = "test_reactor")
    public static void coolCompressedAir(GameTestHelper h) {
        var tower = tower(h, 4, true);
        var base = tower.getBlockPos();
        var gasIn = port(h, base.above().north(), Direction.NORTH);
        var waterIn = port(h, base.above(3), Direction.UP);
        var air = AirImpurities.with(FluidState.with(new FluidStack(CEFluids.AIR_GAS.get(), 2000), 420, 6e5), AirImpurities.AMBIENT);
        h.assertTrue(gasIn.fill(air, EXECUTE) > 0, "gas in");
        h.assertTrue(waterIn.fill(FluidState.with(new FluidStack(Fluids.WATER, 2000), 293.15, 101325), EXECUTE) > 0, "water in");
        run(tower, 1);
        var gas = port(h, base.above(3).north(), Direction.NORTH).drain(2000, SIMULATE);
        h.assertTrue(gas.getAmount()==80 && gas.getFluid() == CEFluids.AIR_GAS.get(), "gas out: " + gas);
        h.assertTrue(Math.abs(FluidState.kelvin(gas) - 296) <= 1.5, "gas out K " + FluidState.kelvin(gas));
        h.assertTrue(Math.abs(FluidState.pascal(gas) - 6e5) <= 3e4, "gas out Pa " + FluidState.pascal(gas));
        double expected = AirImpurities.saturationWaterPpm(296.15, 6e5);
        h.assertTrue(Math.abs(AirImpurities.of(gas).waterPpm() - expected) <= expected * .05, "ppm " + AirImpurities.of(gas).waterPpm() + " vs " + expected);
        var water = port(h, base.north(), Direction.NORTH).drain(2000, SIMULATE);
        h.assertTrue(water.getFluid() == Fluids.WATER && FluidState.kelvin(water) > 293.15 && FluidState.kelvin(water) < 415, "water out " + water + " K " + FluidState.kelvin(water));
        h.succeed();
    }

    private static void run(AbsorptionTowerBlockEntity tower, int ticks) { for (int i = 0; i < ticks; i++) tower.tickProcess(); }

    @GameTest(template = "test_reactor")
    public static void fourToEightStoreysOfOneSizeFormWithoutRotation(GameTestHelper h) {
        var tower = tower(h, 3, false);var level = h.getLevel();var bottom = tower.getBlockPos();
        h.assertTrue(!tower.formed() && tower.status().equals("column"), "Three storeys are too short");
        storey(level, bottom.above(3), false);tower.validateStructure();
        h.assertTrue(tower.formed() && tower.sections() == 4 && tower.calculateStressApplied() == 0 && tower.rotationSpeed() == 32,
            "Four large storeys form a tower that needs no rotation");
        for (int y = 4; y < 9; y++) storey(level, bottom.above(y), false);tower.validateStructure();
        h.assertTrue(!tower.formed() && tower.status().equals("column"), "Nine storeys are too tall");
        level.removeBlock(bottom.above(8), false);tower.validateStructure();
        h.assertTrue(tower.formed() && tower.sections() == 8, "Eight storeys form");
        h.succeed();
    }

    @GameTest(template = "test_reactor", timeoutTicks = 40)
    public static void gasEntersBelowWaterAboveAndEachOutletGivesOnlyItsProduct(GameTestHelper h) {
        var tower = tower(h, 4, false);var bottom = tower.getBlockPos();var top = bottom.above(3);
        var no2 = new FluidStack(CEOstwaldFluids.NITROGEN_DIOXIDE.get(), 300);var water = new FluidStack(Fluids.WATER, 100);
        var gasIn = port(h, bottom.above().north(), Direction.NORTH);var waterIn = port(h, top, Direction.UP);
        var liquidOut = port(h, bottom.north(), Direction.NORTH);var gasOut = port(h, top.north(), Direction.NORTH);
        h.assertTrue(gasIn != null && waterIn != null && liquidOut != null && gasOut != null, "Each of the four ports exists");
        h.assertTrue(gasIn.fill(water, SIMULATE) == 0 && gasIn.fill(no2, SIMULATE) == 300 && waterIn.fill(no2, SIMULATE) == 0 && waterIn.fill(water, SIMULATE) == 100,
            "Gas goes in at the inlet storey and water at the top");
        h.assertTrue(liquidOut.fill(no2, SIMULATE) == 0 && liquidOut.fill(water, SIMULATE) == 0 && gasOut.fill(no2, SIMULATE) == 0 && gasOut.fill(water, SIMULATE) == 0,
            "The outlets take nothing");
        for (var d : Direction.values()) {
            if (d != Direction.NORTH) h.assertTrue(port(h, bottom.north(), d) == null && port(h, bottom.above().north(), d) == null && port(h, top.north(), d) == null,
                "The port cells only have their port on the facing side: " + d);
            if (d != Direction.NORTH) h.assertTrue(port(h, bottom.relative(d), d) == null && port(h, bottom.above().relative(d), d) == null && port(h, top.relative(d), d) == null,
                "The other straight ring sides have no port: " + d);
            if (d != Direction.UP) h.assertTrue(port(h, top, d) == null, "The top centre only takes water from above: " + d);
            h.assertTrue(port(h, bottom.above(2).north(), d) == null && port(h, bottom.above(2), d) == null && port(h, bottom.above(), d) == null, "The middle storeys have no port: " + d);
        }
        h.assertTrue(port(h, bottom, Direction.DOWN) == null && port(h, bottom.north(), Direction.DOWN) == null && port(h, bottom.south(), Direction.DOWN) == null
            && port(h, bottom.east(), Direction.DOWN) == null && port(h, bottom.west(), Direction.DOWN) == null, "Nothing leaves under the bottom storey");
        for (var y : new BlockPos[] {bottom, bottom.above(), top}) for (var d : Direction.values())
            h.assertTrue(port(h, y.north().east(), d) == null && port(h, y.south().west(), d) == null && port(h, y.north().west(), d) == null && port(h, y.south().east(), d) == null,
                "The corners have no port: " + d);
        h.assertTrue(port(h, top.north(), Direction.UP) == null && port(h, top.east(), Direction.UP) == null, "The ring tops of the top storey take no water");
        h.assertTrue(gasIn.fill(no2, EXECUTE) == 300 && waterIn.fill(water, EXECUTE) == 100, "Nitrogen dioxide and water enter their own ends");
        run(tower, 101);
        var acid = liquidOut.drain(new FluidStack(CEFluids.NITRIC_ACID.get(), 1000), EXECUTE);
        var monoxide = gasOut.drain(new FluidStack(CEOstwaldFluids.NITRIC_OXIDE.get(), 1000), EXECUTE);
        h.assertTrue(acid.getAmount() == 200 && monoxide.getAmount() == 100, "Nitric acid leaves at the bottom outlet and the unabsorbed nitric oxide at the top");
        h.assertTrue(liquidOut.drain(new FluidStack(CEOstwaldFluids.NITRIC_OXIDE.get(), 1000), SIMULATE).isEmpty() && gasOut.drain(new FluidStack(CEFluids.NITRIC_ACID.get(), 1000), SIMULATE).isEmpty(),
            "Each outlet gives only its own product");
        var bottomState = h.getLevel().getBlockState(bottom);
        h.getLevel().setBlock(bottom, bottomState.setValue(net.createkombinat.block.LargeAbsorptionTowerBlock.FACING, Direction.EAST), 3);
        h.assertTrue(port(h, bottom.east(), Direction.EAST) != null && port(h, bottom.above().east(), Direction.EAST) != null && port(h, top.east(), Direction.EAST) != null
            && port(h, bottom.north(), Direction.NORTH) == null && port(h, bottom.above().north(), Direction.NORTH) == null && port(h, top.north(), Direction.NORTH) == null,
            "Turning the tower to the east moves its ports to the east side");
        h.succeed();
    }

    @GameTest(template = "test_reactor", timeoutTicks = 40)
    public static void hydrogenChlorideBecomesHydrochloricAcidAndAFullOutletStopsTheTower(GameTestHelper h) {
        var tower = tower(h, 4, false);var bottom = tower.getBlockPos();var top = bottom.above(3);
        var gasIn = port(h, bottom.above().north(), Direction.NORTH);var out = port(h, bottom.north(), Direction.NORTH);var waterIn = port(h, top, Direction.UP);
        gasIn.fill(new FluidStack(CEChlorAlkali.HYDROGEN_CHLORIDE.get(), 500), EXECUTE);waterIn.fill(new FluidStack(Fluids.WATER, 500), EXECUTE);run(tower, 101);
        h.assertTrue(out.drain(new FluidStack(CEChlorAlkali.HYDROCHLORIC_ACID.get(), 10000), SIMULATE).getAmount() == 1000, "500 mB hydrogen chloride and 500 mB water give 1000 mB hydrochloric acid");
        for (int i = 0; i < 8; i++) { gasIn.fill(new FluidStack(CEChlorAlkali.HYDROGEN_CHLORIDE.get(), 500), EXECUTE);waterIn.fill(new FluidStack(Fluids.WATER, 500), EXECUTE);run(tower, 101); }
        h.assertTrue(out.drain(new FluidStack(CEChlorAlkali.HYDROCHLORIC_ACID.get(), 100000), SIMULATE).getAmount() == 8000
            && tower.port(Direction.NORTH).getFluidInTank(1).getAmount() == 500, "A full acid buffer keeps the next feed untouched");
        h.succeed();
    }

    @GameTest(template = "test_reactor", timeoutTicks = 40)
    public static void sulfurTrioxideBecomesSulfuricAcid(GameTestHelper h) {
        var tower = tower(h, 4, false);var bottom = tower.getBlockPos();
        port(h, bottom.above().north(), Direction.NORTH).fill(new FluidStack(CESharedChemicals.SULFUR_TRIOXIDE.get(), 500), EXECUTE);
        port(h, bottom.above(3), Direction.UP).fill(new FluidStack(Fluids.WATER, 500), EXECUTE);run(tower, 101);
        h.assertTrue(port(h, bottom.north(), Direction.NORTH).drain(new FluidStack(CESharedChemicals.SULFURIC_ACID.get(), 10000), SIMULATE).getAmount() == 500,
            "Two 250 mB batches run in parallel: 500 mB sulfur trioxide and water give 500 mB sulfuric acid");
        h.succeed();
    }

    @GameTest(template = "test_reactor", timeoutTicks = 40)
    public static void sulfurDioxideBecomesSulfurousAcid(GameTestHelper h) {
        var tower = tower(h, 4, false);var bottom = tower.getBlockPos();
        port(h, bottom.above().north(), Direction.NORTH).fill(new FluidStack(CESharedChemicals.SULFUR_DIOXIDE.get(), 500), EXECUTE);
        port(h, bottom.above(3), Direction.UP).fill(new FluidStack(Fluids.WATER, 500), EXECUTE);run(tower, 101);
        h.assertTrue(port(h, bottom.north(), Direction.NORTH).drain(new FluidStack(CESharedChemicals.SULFUROUS_ACID.get(), 10000), SIMULATE).getAmount() == 500,
            "Two 250 mB batches run in parallel: 500 mB sulfur dioxide and water give 500 mB sulfurous acid");
        h.succeed();
    }

    @GameTest(template = "test_reactor", timeoutTicks = 300)
    public static void aTowerLeftToTickAbsorbsSulfurDioxideIntoSulfurousAcid(GameTestHelper h) {
        var tower = tower(h, 4, true);var bottom = tower.getBlockPos();
        h.assertTrue(port(h, bottom.above().north(), Direction.NORTH).fill(new FluidStack(CESharedChemicals.SULFUR_DIOXIDE.get(), 250), EXECUTE) == 250
            && port(h, bottom.above(3), Direction.UP).fill(new FluidStack(Fluids.WATER, 250), EXECUTE) == 250, "The tower takes sulfur dioxide below and water above");
        h.succeedWhen(() -> h.assertTrue(port(h, bottom.north(), Direction.NORTH).drain(new FluidStack(CESharedChemicals.SULFUROUS_ACID.get(), 1000), SIMULATE).getAmount() == 250,
            "The tower runs on its own ticks and makes sulfurous acid: " + tower.status()));
    }

    @GameTest(template = "test_reactor", timeoutTicks = 40)
    public static void causticWashCapturesAnIndustrialGasAndRecoversGypsum(GameTestHelper h) {
        var tower = tower(h, 4, true);
        var bottom = tower.getBlockPos();
        var top = bottom.above(3);
        var gas = new FluidStack(CESharedChemicals.SULFUR_DIOXIDE.get(), 250);
        var wash = new FluidStack(CEChlorAlkali.CAUSTIC_SODA.get(), 250);
        var inlet = port(h, bottom.above().north(), Direction.NORTH);
        var outlet = port(h, bottom.north(), Direction.NORTH);
        var topPort = port(h, top.north(), Direction.NORTH);
        h.assertTrue(inlet.fill(gas, EXECUTE) == 250 && inlet.fill(wash, SIMULATE) == 0 && topPort.fill(gas, SIMULATE) == 0 && topPort.fill(wash, SIMULATE) == 0,
            "Only the inlet storey takes exhaust, and the top outlet takes no wash liquid");
        h.assertTrue(port(h, top, Direction.UP).fill(wash, EXECUTE) == 250, "A formed tower accepts caustic wash at the top of its centre");
        run(tower, 101);
        var recovered = outlet.drain(500, EXECUTE);
        h.assertTrue(recovered.is(CEWaterTreatment.SULFUR_SCRUBBER_LIQUOR.get()) && recovered.getAmount() == 500
            && topPort.drain(500, SIMULATE).isEmpty(), "A finite batch is captured as sulfur scrubber liquor with no exhaust at the top");
        h.assertTrue(net.createkombinat.cloud.GasClouds.in(h.getLevel(), new net.minecraft.world.phys.AABB(bottom).inflate(6)).isEmpty(), "Washing the closed feed creates no gas cloud");

        var basinPos = new BlockPos(9, 2, 5);
        h.setBlock(basinPos, com.simibubi.create.AllBlocks.BASIN.get());
        var basin = (com.simibubi.create.content.processing.basin.BasinBlockEntity) h.getBlockEntity(basinPos);
        basin.getInputInventory().insertItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CALCITE), false);
        basin.inputTank.getCapability().fill(recovered, EXECUTE);
        var recovery = h.getLevel().getRecipeManager().byKey(CreateKombinat.location("mixing/scrubber_gypsum")).orElseThrow().value();
        h.assertTrue(com.simibubi.create.content.processing.basin.BasinRecipe.apply(basin, recovery)
            && basin.getOutputInventory().getStackInSlot(0).is(CESharedChemicals.GYPSUM.get()),
            "Create's basin consumes the recovered wash liquid and yields gypsum");
        h.succeed();
    }

    @GameTest(template = "test_reactor", timeoutTicks = 40)
    public static void causticWashTakesOnlyHydrogenSulfideAndCarbonDioxideFromAnyGasMixture(GameTestHelper h) {
        var tower = tower(h, 4, true);var bottom = tower.getBlockPos();var top = bottom.above(3);
        var feed = net.createkombinat.mixture.MixtureHelper.createStack(new net.createkombinat.mixture.MixtureContents(java.util.Map.of(
            net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(net.createkombinat.registry.CEProcessFluids.CARBON_MONOXIDE.get()), 400,
            net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(CEFluids.HYDROGEN_GAS.get()), 1200,
            net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(CEFluids.NITROGEN_GAS.get()), 400,
            net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(net.createkombinat.registry.CEProcessFluids.CARBON_DIOXIDE.get()), 300,
            net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(net.createkombinat.registry.CEProcessFluids.HYDROGEN_SULFIDE.get()), 100)), false);
        h.assertTrue(port(h, top, Direction.UP).fill(new FluidStack(CEChlorAlkali.CAUSTIC_SODA.get(), 250), EXECUTE) == 250, "The top takes caustic soda solution");
        h.assertTrue(port(h, bottom.above().north(), Direction.NORTH).fill(feed, EXECUTE) == 2400, "The inlet takes the whole mixture");
        var spent = port(h, top.north(), Direction.NORTH).drain(10000, EXECUTE);
        var amounts = net.createkombinat.mixture.MixtureHelper.extractContents(spent).amounts();
        h.assertTrue(spent.getAmount() == 2000 && amounts.size() == 3
            && amounts.get(net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(net.createkombinat.registry.CEProcessFluids.CARBON_MONOXIDE.get())) == 400
            && amounts.get(net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(CEFluids.HYDROGEN_GAS.get())) == 1200
            && amounts.get(net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(CEFluids.NITROGEN_GAS.get())) == 400,
            "The wash leaves the carbon monoxide, hydrogen and nitrogen as they were and no acid gas: " + amounts);
        var liquor = port(h, bottom.north(), Direction.NORTH).drain(10000, EXECUTE);
        h.assertTrue(liquor.is(CEWaterTreatment.SULFUR_SCRUBBER_LIQUOR.get()) && liquor.getAmount() == 100
            && tower.port(Direction.NORTH).getFluidInTank(1).getAmount() == 150, "400 mB of acid gas take 100 mB of the caustic soda and give 100 mB of scrubber liquor: "
            + liquor.getAmount() + " " + tower.port(Direction.NORTH).getFluidInTank(1).getAmount());
        h.succeed();
    }

    @GameTest(template = "test_reactor", timeoutTicks = 40)
    public static void theLargeTowerTakesPipesAtItsRingAndRunsLikeTheSmallOne(GameTestHelper h) {
        var tower = tower(h, 4, true);var bottom = tower.getBlockPos();var top = bottom.above(3);
        h.assertTrue(tower.formed() && tower.sections() == 4 && tower.calculateStressApplied() == 0, "Four large storeys form the tower");
        var gasIn = port(h, bottom.above().north(), Direction.NORTH);var waterIn = port(h, top, Direction.UP);
        h.assertTrue(gasIn != null && waterIn != null && port(h, bottom.above(2).north(), Direction.NORTH) == null, "The ring hands on its storey's ports, and the middle storeys have none");
        h.assertTrue(gasIn.fill(new FluidStack(CEOstwaldFluids.NITROGEN_DIOXIDE.get(), 300), SIMULATE) == 300, "The inlet takes gas");
        gasIn.fill(new FluidStack(CEOstwaldFluids.NITROGEN_DIOXIDE.get(), 300), EXECUTE);waterIn.fill(new FluidStack(Fluids.WATER, 100), EXECUTE);run(tower, 101);
        h.assertTrue(port(h, bottom.north(), Direction.NORTH).drain(new FluidStack(CEFluids.NITRIC_ACID.get(), 1000), EXECUTE).getAmount() == 200
            && port(h, top.north(), Direction.NORTH).drain(new FluidStack(CEOstwaldFluids.NITRIC_OXIDE.get(), 1000), EXECUTE).getAmount() == 100,
            "Nitric acid leaves the bottom ring and nitric oxide the top ring");
        var saved = tower.saveWithoutMetadata(h.getLevel().registryAccess());tower.loadWithComponents(saved, h.getLevel().registryAccess());tower.validateStructure();run(tower, 101);
        h.assertTrue(tower.port(Direction.NORTH).getFluidInTank(2).isEmpty(), "A reloaded tower makes nothing without feed");
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void aLargeStoreyClickedOnTheDeckStacksOnTheCentre(GameTestHelper h) {
        var level = h.getLevel();var bottom = h.absolutePos(CENTRE);storey(level, bottom, true);
        // Neighbouring tests can leave blocks (a casing was found here) in the footprint of the next storey; it must start clear.
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) level.setBlock(bottom.above().offset(x, 0, z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        var player = h.makeMockPlayer(GameType.SURVIVAL);var stack = CEReactor.LARGE_ABSORPTION_TOWER.asItem().getDefaultInstance();
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var corner = bottom.north().east();
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(corner).add(0, .5, 0), Direction.UP, corner, false)));
        h.assertTrue(level.getBlockState(bottom.above()).is(CEReactor.LARGE_ABSORPTION_TOWER.get()) && level.getBlockState(corner.above()).is(CEReactor.LARGE_ABSORPTION_RING.get()),
            "Clicking a corner of the deck places the next storey over the centre with its ring");
        h.succeed();
    }
}

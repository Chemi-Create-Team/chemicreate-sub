package net.createkombinat.gametest;

import java.util.Map;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.fluids.pump.PumpBlock;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.createkombinat.CreateKombinat;
import net.createkombinat.mixture.GasMixturePort;
import net.createkombinat.mixture.MixtureContents;
import net.createkombinat.mixture.MixtureHelper;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CEMixtures;
import net.createkombinat.registry.CESharedChemicals;
import net.createkombinat.registry.CETransport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

/** Gases kept as one mixture by the volume of each component: in tanks, through machine inlets and out of machine outlets. */
@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class GasMixtureGameTests {
    private static final BlockPos AT = new BlockPos(3, 2, 3);

    private static int amountOf(FluidStack stack, Fluid fluid) {
        return MixtureHelper.extractContents(stack).amounts().getOrDefault(BuiltInRegistries.FLUID.getKey(fluid), 0);
    }

    private static FluidStack mixture(Fluid first, int a, Fluid second, int b) {
        return MixtureHelper.createStack(new MixtureContents(Map.of(BuiltInRegistries.FLUID.getKey(first), a, BuiltInRegistries.FLUID.getKey(second), b)), false);
    }

    @GameTest(template = "test_fractionation")
    public static void differentGasesInOneTankBecomeOneMixtureThatDrainsInProportion(GameTestHelper h) {
        h.setBlock(AT, CETransport.IRON_TANK.get());
        var tank = ((FluidTankBlockEntity) h.getBlockEntity(AT)).getTankInventory();
        h.assertTrue(tank.fill(new FluidStack(CEFluids.NITROGEN_GAS.get(), 1000), EXECUTE) == 1000
            && tank.fill(new FluidStack(CEFluids.OXYGEN_GAS.get(), 500), EXECUTE) == 500, "The gas tank takes nitrogen, then oxygen");
        var stored = tank.getFluid();
        h.assertTrue(stored.is(CEMixtures.GAS_MIXTURE.get()) && amountOf(stored, CEFluids.NITROGEN_GAS.get()) == 1000 && amountOf(stored, CEFluids.OXYGEN_GAS.get()) == 500,
            "The two gases share the tank as one gas mixture: " + stored.getComponentsPatch());
        var drained = tank.drain(300, EXECUTE);
        h.assertTrue(amountOf(drained, CEFluids.NITROGEN_GAS.get()) == 200 && amountOf(drained, CEFluids.OXYGEN_GAS.get()) == 100
            && tank.getFluidAmount() == 1200, "Draining keeps the two-to-one ratio");
        h.assertTrue(tank.fill(new FluidStack(Fluids.WATER, 100), SIMULATE) == 0, "A liquid never joins a gas mixture");
        h.succeed();
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 220)
    public static void aPumpUnderAStirredTankTransfersWholeAir(GameTestHelper h) {
        var source = AT.above(5);
        var pump = source.below(2);
        var target = pump.below(2);
        var cog = pump.east();
        var motor = cog.above();
        h.setBlock(source, CETransport.COVERED_STIRRED_TANK.get());
        h.setBlock(target, CETransport.IRON_TANK.get());
        var outlet = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(source), Direction.DOWN);
        var air = new FluidStack(CEFluids.AIR_GAS.get(), 4000);
        h.assertTrue(outlet.fill(air, EXECUTE) == 4000 && outlet.getFluidInTank(0).is(CEFluids.AIR_GAS.get()),
            "The bottom capability lists the entire air parcel");
        h.assertTrue(outlet.drain(new FluidStack(CEFluids.OXYGEN_GAS.get(), 100), SIMULATE).isEmpty(),
            "A normal outlet cannot extract an individual constituent of air");
        var verticalPipe = CETransport.STAINLESS_PIPE.get().defaultBlockState();
        for (var side : Direction.values()) verticalPipe = verticalPipe.setValue(FluidPipeBlock.PROPERTY_BY_DIRECTION.get(side), side.getAxis().isVertical());
        h.setBlock(pump.above(), verticalPipe);
        h.setBlock(pump.below(), verticalPipe);
        h.setBlock(pump, AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(PumpBlock.FACING, Direction.DOWN));
        h.setBlock(cog, AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        h.setBlock(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.DOWN));
        h.runAfterDelay(5, () -> ((CreativeMotorBlockEntity) h.getBlockEntity(motor)).generatedSpeed.setValue(64));
        h.succeedWhen(() -> {
            var received = ((FluidTankBlockEntity) h.getBlockEntity(target)).getTankInventory().getFluid();
            h.assertTrue(received.is(CEFluids.AIR_GAS.get()) && received.getAmount() >= 1000,
                "The powered downward pump transfers air with its original identity: " + received);
            h.assertTrue(received.getAmount() + outlet.getFluidInTank(0).getAmount() == air.getAmount()
                && MixtureHelper.extractContents(received).equals(MixtureHelper.airContents(received.getAmount())),
                "The running pump conserves volume and preserves the air proportions");
        });
    }

    @GameTest(template = "test_fractionation")
    public static void anOutletGivesEveryGasAsOneMixtureAndAPureGasStaysPure(GameTestHelper h) {
        var dioxide = new FluidTank(1000);
        var nitrogen = new FluidTank(4000);
        dioxide.fill(new FluidStack(CESharedChemicals.SULFUR_DIOXIDE.get(), 500), EXECUTE);
        IFluidHandler port = new IFluidHandler() {
            private final FluidTank[] tanks = {dioxide, nitrogen};
            @Override public int getTanks() { return 2; }
            @Override public FluidStack getFluidInTank(int tank) { return tanks[tank].getFluid(); }
            @Override public int getTankCapacity(int tank) { return tanks[tank].getCapacity(); }
            @Override public boolean isFluidValid(int tank, FluidStack stack) { return false; }
            @Override public int fill(FluidStack resource, FluidAction action) { return 0; }
            @Override public FluidStack drain(FluidStack resource, FluidAction action) {
                for (var tank : tanks) if (FluidStack.isSameFluidSameComponents(tank.getFluid(), resource)) return tank.drain(resource, action);
                return FluidStack.EMPTY;
            }
            @Override public FluidStack drain(int maxDrain, FluidAction action) { return dioxide.isEmpty() ? nitrogen.drain(maxDrain, action) : dioxide.drain(maxDrain, action); }
        };
        var outlet = GasMixturePort.outlet(port, null);
        h.assertTrue(outlet.getFluidInTank(0).is(CESharedChemicals.SULFUR_DIOXIDE.get()), "A single gas product leaves as that pure gas");
        nitrogen.fill(new FluidStack(CEFluids.NITROGEN_GAS.get(), 1900), EXECUTE);
        var shown = outlet.getFluidInTank(0);
        h.assertTrue(shown.is(CEMixtures.GAS_MIXTURE.get()) && shown.getAmount() == 2400, "Two gas products show as one 2400 mB mixture");
        var taken = outlet.drain(shown.copyWithAmount(480), EXECUTE);
        h.assertTrue(amountOf(taken, CESharedChemicals.SULFUR_DIOXIDE.get()) == 100 && amountOf(taken, CEFluids.NITROGEN_GAS.get()) == 380
            && dioxide.getFluidAmount() == 400 && nitrogen.getFluidAmount() == 1520, "Draining takes each product in proportion to its stock");
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void airIsAMixtureOfNitrogenOxygenAndArgonInTanksAndMachineInlets(GameTestHelper h) {
        h.setBlock(AT, CETransport.IRON_TANK.get());
        var tank = ((FluidTankBlockEntity) h.getBlockEntity(AT)).getTankInventory();
        tank.fill(new FluidStack(CEFluids.AIR_GAS.get(), 1000), EXECUTE);
        tank.fill(new FluidStack(CEFluids.NITROGEN_GAS.get(), 500), EXECUTE);
        var stored = tank.getFluid();
        h.assertTrue(amountOf(stored, CEFluids.NITROGEN_GAS.get()) == 1280 && amountOf(stored, CEFluids.OXYGEN_GAS.get()) == 210
            && amountOf(stored, CEFluids.ARGON_GAS.get()) == 10, "Air joins nitrogen as its own nitrogen, oxygen and argon: " + stored.getComponentsPatch());
        var taken = new java.util.HashMap<Fluid, Integer>();
        IFluidHandler everything = new IFluidHandler() {
            @Override public int getTanks() { return 0; }
            @Override public FluidStack getFluidInTank(int tank) { return FluidStack.EMPTY; }
            @Override public int getTankCapacity(int tank) { return 0; }
            @Override public boolean isFluidValid(int tank, FluidStack stack) { return true; }
            @Override public int fill(FluidStack resource, FluidAction action) {
                if (resource.is(CEFluids.AIR_GAS.get())) return 0;
                if (action.execute()) taken.merge(resource.getFluid(), resource.getAmount(), Integer::sum);
                return resource.getAmount();
            }
            @Override public FluidStack drain(FluidStack resource, FluidAction action) { return FluidStack.EMPTY; }
            @Override public FluidStack drain(int maxDrain, FluidAction action) { return FluidStack.EMPTY; }
        };
        h.assertTrue(GasMixturePort.inlet(everything, null).fill(new FluidStack(CEFluids.AIR_GAS.get(), 1000), EXECUTE) == 1000
            && taken.get(CEFluids.NITROGEN_GAS.get()) == 780 && taken.get(CEFluids.OXYGEN_GAS.get()) == 210 && taken.get(CEFluids.ARGON_GAS.get()) == 10,
            "A machine that does not take air as such takes its gases one by one: " + taken);
        h.succeed();
    }

    @GameTest(template = "test_fractionation")
    public static void legacyAirComponentsMergeIntoArgon(GameTestHelper h) {
        var legacy = new net.minecraft.nbt.CompoundTag();
        legacy.putString("id", CreateKombinat.MOD_ID + ":gas_mixture");
        legacy.putInt("amount", 30);
        var volumes = new net.minecraft.nbt.CompoundTag();
        volumes.putInt(CreateKombinat.MOD_ID + ":other_gases", 10);
        volumes.putInt(CreateKombinat.MOD_ID + ":argon_gas", 20);
        var components = new net.minecraft.nbt.CompoundTag();
        components.put(CreateKombinat.MOD_ID + ":mixture_contents", volumes);
        legacy.put("components", components);
        var migrated = FluidStack.parseOptional(h.getLevel().registryAccess(), legacy);
        h.assertTrue(migrated.getAmount() == 30 && amountOf(migrated, CEFluids.ARGON_GAS.get()) == 30
            && MixtureHelper.extractContents(migrated).amounts().size() == 1, "Old and new argon volumes merge without loss");
        h.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void aWorkingVesselHoldsNoMoreGasThanItsVolume(GameTestHelper h) {
        var vessel = (net.createkombinat.block.entity.StirredTankBlockEntity) ReactorGameTests.assemble(h.getLevel(), h.absolutePos(new BlockPos(3, 3, 3)),
            net.createkombinat.chemistry.ReactorModule.STIRRED, 1);
        var port = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, vessel.getBlockPos(), Direction.NORTH);
        int limit = ((net.createkombinat.thermal.ThermalFluidTank) vessel.getTankInventory()).gasCapacity();
        int taken = port.fill(new FluidStack(CEFluids.OXYGEN_GAS.get(), 10_000_000), EXECUTE);
        h.assertTrue(taken == limit && vessel.gasRoom() == 0 && port.fill(new FluidStack(CESharedChemicals.SULFUR_DIOXIDE.get(), 1000), SIMULATE) == 0,
            "The process takes gas up to the vessel's volume and no further: " + taken + " of " + limit);
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void theGasReadoutSplitsAirAndListsTheLargestGasFirstWithTracesTogether(GameTestHelper h) {
        var lines = new java.util.ArrayList<net.minecraft.network.chat.Component>();
        boolean shown = net.createkombinat.mixture.MixtureGoggleHelper.appendGasLayers(lines, java.util.List.of(new FluidStack(CEFluids.NITROGEN_GAS.get(), 45600),
            new FluidStack(CEFluids.AIR_GAS.get(), 293760), new FluidStack(CESharedChemicals.SULFUR_DIOXIDE.get(), 12000)), 512000);
        var text = lines.stream().map(net.minecraft.network.chat.Component::getString).toList();
        h.assertTrue(shown && text.size() == 5 && text.getFirst().contains("351,360 / 512,000") && text.get(1).contains("274,733") && text.get(2).contains("61,689") && text.get(3).contains("12,000")
            && text.get(4).contains("2,938"), "Air's nitrogen joins the stored nitrogen, oxygen follows, then sulfur dioxide, and argon is a trace: " + text);
        h.succeed();
    }

    @GameTest(template = "test_reactor", timeoutTicks = 300)
    public static void theAbsorptionTowerTakesTheSulfurDioxideOutOfAMixtureAndLetsTheNitrogenOutAtTheTop(GameTestHelper h) {
        var tower = AbsorptionTowerGameTests.tower(h.getLevel(), h.absolutePos(new BlockPos(5, 2, 5)), 4, true);
        var bottom = tower.getBlockPos();var top = bottom.above(3);var level = h.getLevel();
        // Create attaches the pass-through buffer when the block entity first ticks.
        h.runAfterDelay(2, () -> {
            var feed = mixture(CESharedChemicals.SULFUR_DIOXIDE.get(), 250, CEFluids.NITROGEN_GAS.get(), 950);
            var inlet = level.getCapability(Capabilities.FluidHandler.BLOCK, bottom.above().north(), Direction.NORTH);
            h.assertTrue(inlet.fill(feed, EXECUTE) == 1200, "The bottom takes the whole 1200 mB of burner gas");
            h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, top, Direction.UP).fill(new FluidStack(Fluids.WATER, 250), EXECUTE) == 250, "Water enters at the top");
            var offgas = level.getCapability(Capabilities.FluidHandler.BLOCK, top.north(), Direction.NORTH);
            h.assertTrue(offgas.getFluidInTank(0).is(CEFluids.NITROGEN_GAS.get()) && offgas.getFluidInTank(0).getAmount() == 950,
                "The nitrogen the tower does not absorb waits at the top outlet as pure nitrogen");
            h.succeedWhen(() -> {
                var acid = level.getCapability(Capabilities.FluidHandler.BLOCK, bottom.north(), Direction.NORTH).drain(new FluidStack(CESharedChemicals.SULFUROUS_ACID.get(), 1000), SIMULATE);
                h.assertTrue(acid.getAmount() == 250, "The sulfur dioxide taken from the mixture becomes sulfurous acid: " + tower.status());
                h.assertTrue(offgas.drain(2000, EXECUTE).getAmount() == 950, "All the nitrogen leaves at the top");
            });
        });
    }
}

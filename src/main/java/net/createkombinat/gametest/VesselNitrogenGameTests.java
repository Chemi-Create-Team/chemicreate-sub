package net.createkombinat.gametest;

import net.createkombinat.thermal.FluidForm;
import com.jesz.createdieselgenerators.CDGBlocks;
import com.jesz.createdieselgenerators.content.tools.FueledToolItem;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.logistics.filter.FilterItemStack;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import net.createkombinat.CreateKombinat;
import net.createkombinat.chemistry.DistillationProfile;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CEProcessFluids;
import net.createkombinat.registry.CETransport;
import net.createkombinat.thermal.FluidMaterials;
import net.createkombinat.thermal.FluidThermal;
import net.createkombinat.thermal.PhaseChange;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

/** Liquid and gas nitrogen are two selectable views of the column's one finite nitrogen stock. */
@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class VesselNitrogenGameTests {
    @GameTest(template = "test_fractionation", timeoutTicks = 260)
    public static void finiteColumnStockFeedsLiquidNitrogenThroughANativeSmartPipe(GameTestHelper h) {
        BlockPos base = new BlockPos(8, 2, 8);
        var owner = DistillationGameTests.build(h.getLevel(), h.absolutePos(base), 1, net.createkombinat.chemistry.DistillationProfile.AIR_HEIGHT);
        // Only liquid feed brings liquid credit: 14 mB of dry liquid air plus 5000 mB of cold dry gaseous air, so the nitrogen leaves as both phases.
        int airRatio = PhaseChange.ofLiquid(FluidForm.LIQUID_AIR.stack(1)).ratio(), liquidFed = 14 * airRatio, fed = liquidFed + 5000, batches = fed / 1000;
        DistillationGameTests.reflux(owner);int held = owner.stock(DistillationProfile.NITROGEN);
        h.assertTrue(DistillationGameTests.inlet(owner, 2).fill(FluidForm.LIQUID_AIR.stack(14), EXECUTE) == 14
            && DistillationGameTests.inlet(owner, 2).fill(net.createkombinat.thermal.FluidState.with(new FluidStack(CEFluids.AIR_GAS.get(), 5000), 100, 130000), EXECUTE) == 5000,
            "Liquid and cold gaseous air enter the fifteen-layer air separator");
        DistillationGameTests.run(owner, (batches + 1) * DistillationProfile.CYCLE_TICKS + 5);
        int initial = owner.stock(DistillationProfile.NITROGEN);
        int ratio = PhaseChange.ratio(new FluidStack(CEFluids.NITROGEN_GAS.get(), 1));
        // Nitrogen held against its liquid credit (the nitrogen part of the liquid air fed) is liquid and the gas nozzle leaves it; drawing liquid spends the credit.
        int reserve = (int) Math.min(initial, held + liquidFed * 780 / 1000.0), afterTake = initial - 100 - 3 * ratio, creditAfter = reserve - 3 * ratio, wholeLiquid = (creditAfter - ratio) / ratio,
            leftover = afterTake - wholeLiquid * ratio, fraction = creditAfter - wholeLiquid * ratio;
        var outlet = DistillationGameTests.outlet(owner, 14);
        h.assertTrue(Math.abs(initial - held - 0.78 * fed) <= 2 && owner.stock(DistillationProfile.AIR) == 0 && outlet.getTanks() == 2
            && outlet.getFluidInTank(0).is(CEFluids.NITROGEN_GAS.get()) && outlet.getFluidInTank(0).getAmount() == initial - reserve
            && FluidForm.LIQUID_NITROGEN.matches(outlet.getFluidInTank(1)) && outlet.getFluidInTank(1).getAmount() == (reserve - ratio) / ratio,
            "The nitrogen outlet advertises gas and liquid without duplicating its stored material: initial="+initial+" batches="+batches+" air="+owner.stock(DistillationProfile.AIR)+" fed="+fed+" tanks="+outlet.getTanks()+" liquid="+outlet.getFluidInTank(1)+" gas="+outlet.getFluidInTank(0));
        var liquidRequest = FluidForm.LIQUID_NITROGEN.stack(3);
        var preview = outlet.drain(liquidRequest, SIMULATE);
        h.assertTrue(preview.getAmount() == 3 && FluidForm.LIQUID_NITROGEN.matches(preview)
            && owner.stock(DistillationProfile.NITROGEN) == initial && outlet.drain(100, SIMULATE).getAmount() == 100,
            "Simulating either phase leaves their shared finite gas-equivalent stock untouched");
        var liquid = outlet.drain(liquidRequest, EXECUTE);
        var gas = outlet.drain(100, EXECUTE);
        h.assertTrue(liquid.getAmount() == 3 && gas.is(CEFluids.NITROGEN_GAS.get()) && gas.getAmount() == 100
            && owner.stock(DistillationProfile.NITROGEN) == afterTake && outlet.getFluidInTank(1).getAmount() == wholeLiquid,
            "Taking three liquid mB debits exactly three ratios of gas mB; taking gas then debits the same stock once");

        BlockPos smart = base.above(DistillationProfile.AIR_HEIGHT - 1).north(), pump = smart.north(), receiver = pump.north(), cog = pump.east(), motor = cog.south();
        h.setBlock(smart, AllBlocks.SMART_FLUID_PIPE.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        h.setBlock(pump, AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING, Direction.NORTH));
        h.setBlock(receiver, CETransport.CRYOGENIC_TANK.get());
        h.setBlock(cog, AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        h.setBlock(motor, AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.NORTH));
        var selection = BlockEntityBehaviour.get(h.getBlockEntity(smart), FilteringBehaviour.TYPE);
        selection.setFilter(new ItemStack(Items.WATER_BUCKET));
        var stored = ((FluidTankBlockEntity) h.getBlockEntity(receiver)).getTankInventory();
        // A native canister supplies an ordinary fluid filter sample; the sample is independent of the plant inventory.
        var sample = new ItemStack(CDGBlocks.CANISTER.asItem());
        var sampleContainer = ((FueledToolItem) sample.getItem()).getFluidHandler(sample);
        h.assertTrue(sampleContainer.fill(FluidThermal.at(FluidForm.LIQUID_NITROGEN.stack(1000), 77.36), EXECUTE) == 1000,
            "A real fluid container can hold the liquid-nitrogen filter sample");
        h.runAfterDelay(5, () -> ((CreativeMotorBlockEntity) h.getBlockEntity(motor)).generatedSpeed.setValue(128));
        h.runAfterDelay(40, () -> {
            h.assertTrue(stored.getFluid().isEmpty() && owner.stock(DistillationProfile.NITROGEN) == afterTake,
                "A mismatched native smart-pipe filter cannot drain either phase from the column");
            boolean accepted = selection.setFilter(sample);
            var current = DistillationGameTests.outlet(owner, 14);
            var actualLiquid = current.getFluidInTank(1);var actualGas = current.getFluidInTank(0);
            boolean untrackedMatch = selection.test(FluidForm.LIQUID_NITROGEN.stack(1));
            boolean actualMatch = selection.test(actualLiquid), gasMatch = selection.test(actualGas);
            var resolved = FilterItemStack.of(sample).fluid(h.getLevel());
            h.assertTrue(accepted && actualMatch && !gasMatch,
                "The native fluid filter resolves a filled canister and selects the column's real 77.36 K liquid rather than gas: accepted=" + accepted
                    + ", untrackedMatch=" + untrackedMatch + ", actualMatch=" + actualMatch + ", gasMatch=" + gasMatch
                    + ", liquid=" + actualLiquid + actualLiquid.getComponentsPatch() + ", resolvedSample=" + resolved + resolved.getComponentsPatch()
                    + ", itemCapability=" + sample.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.ITEM)
                    + ", currentBlock=" + h.getBlockState(smart));
        });
        h.runAfterDelay(180, () -> {
            var received = stored.getFluid();
            var live = DistillationGameTests.outlet(owner, 14);
            int remaining = owner.stock(DistillationProfile.NITROGEN);
            h.assertTrue(FluidForm.LIQUID_NITROGEN.matches(received) && received.getAmount() == wholeLiquid && remaining == leftover
                && live.getFluidInTank(1).isEmpty() && live.getFluidInTank(0).getAmount() == leftover - fraction,
                "An outlet-mounted smart pipe and real Create pump extract only whole liquid mB; the gas nozzle shows the stock less the unspent liquid fraction: stock=" + remaining
                    + ", destination=" + received + ", filter=" + selection.getFilter());
            double initialMass = FluidMaterials.mass(new FluidStack(CEFluids.NITROGEN_GAS.get(), initial));
            double finalMass = FluidMaterials.mass(new FluidStack(CEFluids.NITROGEN_GAS.get(), gas.getAmount())) + FluidMaterials.mass(liquid) + FluidMaterials.mass(received)
                + FluidMaterials.mass(new FluidStack(CEFluids.NITROGEN_GAS.get(), remaining));
            h.assertTrue(remaining + gas.getAmount() + (liquid.getAmount() + received.getAmount()) * ratio == initial
                && Math.abs(finalMass - initialMass) < initialMass * 1e-3 && sampleContainer.getFluidInTank(0).getAmount() == 1000,
                "Mixed gas/liquid recovery preserves nitrogen mass to the whole-number ratio's rounding (693.4 rounds to 693), integer stock and the unchanged filter sample");
            h.succeed();
        });
    }
}

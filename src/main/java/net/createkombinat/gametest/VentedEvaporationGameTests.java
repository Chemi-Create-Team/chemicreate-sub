package net.createkombinat.gametest;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlockEntity;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.StirredTankBlockEntity;
import net.createkombinat.chemistry.ReactorModule;
import net.createkombinat.registry.CEChlorAlkali;
import net.createkombinat.registry.CEMetals;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.GradeFluidTank;
import net.createkombinat.thermal.Steam;
import net.createkombinat.thermal.VesselNode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** An evaporation recipe vents its vapour a little every tick, like an evaporator: a gas line draws it off, and without one it builds up to the rating and the batch waits. */
@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class VentedEvaporationGameTests {
    private static final BlockPos BASE = new BlockPos(4, 2, 4);
    /** Iron sulfate liquor: 500 mB leave one crystal and 400 kg of steam. */
    private static final int FEED = 500, STEAM_KG = 400;
    private static final int BATCHES = 4;

    private static StirredTankBlockEntity evaporator(GameTestHelper h) {
        var vessel = (StirredTankBlockEntity) ReactorGameTests.assemble(h.getLevel(), h.absolutePos(BASE), ReactorModule.STIRRED, 1);
        h.assertTrue(ReactorGameTests.in(vessel).fill(new FluidStack(CEMetals.IRON_SULFATE_SOLUTION.get(), FEED * BATCHES), EXECUTE) == FEED * BATCHES, "The vessel takes the liquor");
        ReactorGameTests.heat(vessel, com.simibubi.create.content.processing.recipe.HeatCondition.HEATED);
        ((BlazeBurnerBlockEntity) h.getLevel().getBlockEntity(vessel.getBlockPos().below())).isCreative = true;
        return vessel;
    }

    private static int steamIn(StirredTankBlockEntity vessel) {
        int steam = 0;
        for (int i = 0; i < StirredTankBlockEntity.PROCESS_TANKS; i++) if (Steam.is(vessel.processGasContent(i))) steam += vessel.processGasContent(i).getAmount();
        return steam;
    }

    private static int crystals(StirredTankBlockEntity vessel) {
        var items = vessel.itemPort();
        return items.getStackInSlot(vessel.inputItemSlots()).is(CEMetals.IRON_SULFATE_HYDRATE.get()) ? items.getStackInSlot(vessel.inputItemSlots()).getCount() : 0;
    }

    /** The liquor not yet boiled: the feed buffers and the vessel's own tank, in mB. */
    private static int liquor(StirredTankBlockEntity vessel) {
        int left = vessel.getTankInventory().getFluidAmount();
        for (int i = 0; i < StirredTankBlockEntity.PROCESS_TANKS; i++) if (vessel.processLiquidContent(i).is(CEMetals.IRON_SULFATE_SOLUTION.get())) left += vessel.processLiquidContent(i).getAmount();
        return left;
    }

    @GameTest(template = "test_reactor", timeoutTicks = 100)
    public static void aVesselWithAGasLineVentsEveryBatchOfVapourAndConservesMass(GameTestHelper h) {
        var vessel = evaporator(h);
        var line = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(BASE.offset(1, 1, 1)), Direction.UP);
        h.assertTrue(line != null, "The roof has a gas outlet");
        long vented = 0;
        int peak = 0;
        for (int tick = 0; tick < 1000 && (liquor(vessel) > 0 || crystals(vessel) < BATCHES); tick++) {
            ReactorGameTests.speed(vessel, 32);
            vessel.tickProcess();
            peak = Math.max(peak, steamIn(vessel));
            var out = line.drain(Integer.MAX_VALUE, EXECUTE);
            if (Steam.is(out)) vented += out.getAmount();
        }
        int batchSteam = Steam.mb(STEAM_KG);
        h.assertTrue(crystals(vessel) == BATCHES && liquor(vessel) == 0, "Every batch ends in its crystal: " + crystals(vessel) + " " + liquor(vessel) + " " + vessel.status());
        h.assertTrue(vented + steamIn(vessel) == (long) BATCHES * batchSteam, "All the vapour left through the line: " + vented + " + " + steamIn(vessel));
        h.assertTrue(Math.abs((vented + steamIn(vessel)) * Steam.KG_PER_MB - BATCHES * STEAM_KG) < BATCHES, "Liquor mass equals crystals plus vapour mass");
        h.assertTrue(peak < batchSteam / 2, "The vessel never held more than a share of one batch's vapour: " + peak + " of " + batchSteam);
        h.succeed();
    }

    @GameTest(template = "test_reactor", timeoutTicks = 100)
    public static void aVesselWithNoOutletPressurisesAndStopsWithoutLosingVapour(GameTestHelper h) {
        var vessel = evaporator(h);
        int fed = liquor(vessel);
        for (int tick = 0; tick < 1000; tick++) { ReactorGameTests.speed(vessel, 32); vessel.tickProcess(); }
        var tank = (GradeFluidTank) vessel.getTankInventory();
        int steam = steamIn(vessel), batchSteam = Steam.mb(STEAM_KG), room = tank.gasCapacity();
        h.assertTrue(vessel.status().equals("gas_full") && liquor(vessel) > 0 && crystals(vessel) < BATCHES, "The batch waits for room: " + vessel.status() + " " + liquor(vessel) + " " + crystals(vessel));
        // A later batch starts without room for all of its vapour, and the headspace fills to within one tick's share of the rating.
        h.assertTrue(steam > 2 * batchSteam && steam <= room && steam > room - batchSteam / 50,
            "The vapour fills the vessel's room: " + steam + " of " + room + " mB at " + tank.pressure() + " Pa");
        h.assertTrue(tank.pressure() > VesselNode.VESSEL_RATING_PA * .8 && tank.pressure() <= VesselNode.VESSEL_RATING_PA * 1.05, "The pressure stops at the rating, the air above the liquid adding a little: " + tank.pressure());
        h.assertTrue(Math.abs(steam * Steam.KG_PER_MB - (fed - liquor(vessel)) / (double) FEED * STEAM_KG) < 1,
            "No vapour is lost: " + steam + " mB for " + (fed - liquor(vessel)) + " mB of liquor boiled");
        h.succeed();
    }
}

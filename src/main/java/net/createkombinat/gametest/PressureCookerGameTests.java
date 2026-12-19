package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import java.util.function.Consumer;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.createkombinat.CreateKombinat;
import net.createkombinat.api.event.NetworkOverpressureEvent;
import net.createkombinat.block.entity.StirredTankBlockEntity;
import net.createkombinat.registry.CETransport;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.GradeFluidTank;
import net.createkombinat.thermal.Steam;
import net.createkombinat.thermal.VesselNode;
import net.createkombinat.transport.ContainmentWear;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** A closed vessel keeps the steam it boils: the pressure and the boiling point rise, like a pressure cooker (docs/fluid-states.md). */
@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class PressureCookerGameTests {
    private static final BlockPos BASE = new BlockPos(4, 3, 4);
    /** Four seething burners boil a mB of steam off every few ticks: by now the pressure is well above an atmosphere and the water is still more than half there. */
    private static final int HEATED_TICKS = 200;

    /** A 2x2 vessel of 1000 mB of water over four lit burners, the lid closed unless {@code open}. */
    private static StirredTankBlockEntity cooker(GameTestHelper h, boolean open) {
        for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) {
            var pos = BASE.offset(x, 0, z);
            h.setBlock(pos, CETransport.COVERED_STIRRED_TANK.get());
            var burner = AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.SMOULDERING);
            h.setBlock(pos.below(), burner);
            BlazeBurnerBlock.tryInsert(burner, h.getLevel(), h.absolutePos(pos.below()), com.simibubi.create.AllItems.BLAZE_CAKE.asStack(), false, false, false);
        }
        var vessel = (StirredTankBlockEntity) ((StirredTankBlockEntity) h.getBlockEntity(BASE)).getControllerBE();
        h.assertTrue(vessel.getTankInventory().fill(new FluidStack(Fluids.WATER, 1000), EXECUTE) == 1000, "The vessel takes the water");
        // A burner now gives 15 times less heat, so the water starts warm and the burners only have to finish the job in the allowed ticks.
        var warm = vessel.getTankInventory().getFluid().copy();
        FluidState.setKelvin(warm, 370);
        vessel.getTankInventory().setFluid(warm);
        if (open) vessel.toggleLid();
        h.assertTrue(vessel.open() == open, "The lid is " + (open ? "open" : "closed"));
        return vessel;
    }

    private static int steam(StirredTankBlockEntity vessel) {
        int steam = 0;
        for (int i = 0; i < StirredTankBlockEntity.PROCESS_TANKS; i++) if (Steam.is(vessel.processGasContent(i))) steam += vessel.processGasContent(i).getAmount();
        return steam;
    }

    private static double saturationKelvin(double pascal) { return FluidState.boilingKelvin(new FluidStack(Fluids.WATER, 1), pascal); }

    @GameTest(template = "test_reactor", timeoutTicks = HEATED_TICKS + 100)
    public static void aClosedVesselBoilsWaterAboveOneHundredDegreesAndHoldsItsSteam(GameTestHelper h) {
        var vessel = cooker(h, false);
        h.runAfterDelay(HEATED_TICKS, () -> {
            var tank = (GradeFluidTank) vessel.getTankInventory();
            double kelvin = tank.kelvin(), pressure = tank.pressure(), saturation = saturationKelvin(pressure);
            h.assertTrue(FluidState.liquidWater(tank.getFluid()) && kelvin > 383.15, "The water is liquid above 110 C: " + kelvin + " K");
            h.assertTrue(pressure > 1.4e5, "The vessel is above 1.4 bar: " + pressure);
            h.assertTrue(steam(vessel) > 0, "The boiled steam stays in the headspace buffers");
            // The liquid boils at the saturation temperature of the whole pressure, the air included.
            h.assertTrue(Math.abs(kelvin - saturation) <= 3, "The water sits at the saturation temperature of the vessel pressure: " + kelvin + " K vs " + saturation + " K at " + pressure + " Pa");
            h.succeed();
        });
    }

    @GameTest(template = "test_reactor", timeoutTicks = HEATED_TICKS + 100)
    public static void anOpenVesselBoilsAtOneHundredDegreesAndOneAtmosphere(GameTestHelper h) {
        var vessel = cooker(h, true);
        h.runAfterDelay(HEATED_TICKS, () -> {
            var tank = (GradeFluidTank) vessel.getTankInventory();
            h.assertTrue(tank.getFluidAmount() < 1000 && FluidState.liquidWater(tank.getFluid()), "The water is boiling away: " + tank.getFluidAmount() + " mB");
            h.assertTrue(Math.abs(tank.kelvin() - 373.15) < 1, "It stays at 100 C: " + tank.kelvin() + " K");
            h.assertTrue(Math.abs(tank.pressure() - FluidState.ATMOSPHERIC_PA) < 1 && steam(vessel) == 0, "The pressure stays at the atmosphere and no steam is kept: " + tank.pressure());
            h.succeed();
        });
    }

    @GameTest(template = "test_reactor", timeoutTicks = HEATED_TICKS + 100)
    public static void steamDrainedFromAClosedVesselLeavesAtItsPressure(GameTestHelper h) {
        var vessel = cooker(h, false);
        h.runAfterDelay(HEATED_TICKS, () -> {
            double pressure = ((GradeFluidTank) vessel.getTankInventory()).pressure();
            h.assertTrue(pressure > 1.4e5 && steam(vessel) > 0, "The vessel is under steam pressure: " + pressure);
            var port = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(BASE), Direction.UP);
            var out = port.drain(1, EXECUTE);
            h.assertTrue(Steam.is(out) && Math.abs(FluidState.pascal(out) - pressure) <= pressure * .01, "The steam leaves at the vessel pressure: " + FluidState.pascal(out) + " vs " + pressure);
            h.succeed();
        });
    }

    /** The burners keep the sealed water boiling; it starts already hot enough to stand above the 20 bar rating on its saturation curve. */
    private static StirredTankBlockEntity overheatedCooker(GameTestHelper h) {
        var vessel = cooker(h, false);
        var hot = vessel.getTankInventory().getFluid().copy();
        FluidState.setPascal(hot, VesselNode.VESSEL_RATING_PA * 1.31);
        FluidState.setKelvin(hot, saturationKelvin(VesselNode.VESSEL_RATING_PA * 1.3));
        vessel.getTankInventory().setFluid(hot);
        h.assertTrue(((GradeFluidTank) vessel.getTankInventory()).pressure() > VesselNode.VESSEL_RATING_PA, "The closed vessel is above its 20 bar rating");
        return vessel;
    }

    @GameTest(template = "test_reactor", timeoutTicks = 200)
    public static void aClosedVesselHeatedPastTwentyBarPostsTheOverpressureEventAndWears(GameTestHelper h) {
        var vessel = overheatedCooker(h);
        var pos = h.absolutePos(BASE);
        int[] events = {0};
        Consumer<NetworkOverpressureEvent> listener = event -> { if (event.getPos().equals(pos)) events[0]++; };
        NeoForge.EVENT_BUS.addListener(listener);
        h.runAfterDelay(40, () -> {
            NeoForge.EVENT_BUS.unregister(listener);
            var wear = BlockEntityBehaviour.get(vessel, ContainmentWear.TYPE);
            h.assertTrue(VesselNode.of(vessel).getMaxDesignPressurePa() == VesselNode.VESSEL_RATING_PA, "The vessel is rated 20 bar");
            h.assertTrue(events[0] > 0, "The vessel above its rating posts NetworkOverpressureEvent");
            h.assertTrue(wear.wear() > 0 && wear.reason().equals("pressure"), "and wears for the pressure: " + wear.wear() + " " + wear.reason());
            h.succeed();
        });
    }

    @GameTest(template = "test_reactor", timeoutTicks = 200)
    public static void aListenerThatCancelsTheOverpressureEventKeepsAClosedVesselFromWearing(GameTestHelper h) {
        var vessel = overheatedCooker(h);
        var pos = h.absolutePos(BASE);
        int[] events = {0};
        Consumer<NetworkOverpressureEvent> listener = event -> { if (event.getPos().equals(pos)) { events[0]++;event.setCanceled(true); } };
        NeoForge.EVENT_BUS.addListener(listener);
        h.runAfterDelay(40, () -> {
            NeoForge.EVENT_BUS.unregister(listener);
            var wear = BlockEntityBehaviour.get(vessel, ContainmentWear.TYPE);
            h.assertTrue(events[0] > 0 && wear.wear() == 0, "A cancelled event takes no wear: " + events[0] + " " + wear.wear());
            h.succeed();
        });
    }
}

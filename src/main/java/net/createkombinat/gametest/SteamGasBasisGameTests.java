package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.chemistry.Moles;
import net.createkombinat.thermal.FluidMaterials;
import net.createkombinat.thermal.FluidState;
import net.createkombinat.thermal.PhaseChange;
import net.createkombinat.thermal.Steam;
import net.createkombinat.thermal.TankPressure;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Steam counts like every gas: a mB is {@link Moles#PER_GAS_MILLIBUCKET} mol of H2O, its mass is n·M, and water boils at the generic phase-change ratio. */
@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SteamGasBasisGameTests {
    private SteamGasBasisGameTests() { }

    @GameTest(template = "test_empty")
    public static void steamIsAnOrdinaryGas(GameTestHelper h) {
        var water = FluidState.with(new FluidStack(Fluids.WATER, 1), 300, FluidState.ATMOSPHERIC_PA);
        var boil = PhaseChange.transfer(water, 400, FluidState.ATMOSPHERIC_PA);
        int ratio = PhaseChange.ratio(water);
        h.assertTrue(boil.consumed() == 1 && boil.produced() == ratio && ratio == Steam.ratio(), "A mB of water boils to the generic ratio of steam: " + boil + " vs " + ratio);
        var steam = boil.output(1);
        h.assertTrue(Steam.is(steam) && steam.getAmount() == ratio, "The boiled water is steam: " + steam);
        double kilograms = FluidMaterials.mass(steam) * 1000;
        h.assertTrue(Math.abs(kilograms - 1) < .001, "1 mB of water boils to steam of the same mass (kg): " + kilograms);
        double grams = FluidMaterials.mass(Steam.stack(400, FluidState.ATMOSPHERIC_PA, 1000)) * 1e6;
        h.assertTrue(Math.abs(grams / (1000 * Moles.PER_GAS_MILLIBUCKET * 18.015) - 1) < 1e-6, "1000 mB of steam weighs 1000·n·M: " + grams + " g");
        h.assertTrue(TankPressure.molesPerMb(steam) == Moles.PER_GAS_MILLIBUCKET, "A mB of steam is the gas mole basis: " + TankPressure.molesPerMb(steam));
        h.assertTrue(Math.abs(Steam.mb(1) / (double) ratio - 1) < .001, "The kilogram conversion matches the phase-change ratio: " + Steam.mb(1) + " vs " + ratio);
        var back = PhaseChange.transfer(steam, 300, FluidState.ATMOSPHERIC_PA);
        h.assertTrue(back.consumed() == ratio && back.produced() == 1, "Steam condenses at the same ratio: " + back);
        h.succeed();
    }
}

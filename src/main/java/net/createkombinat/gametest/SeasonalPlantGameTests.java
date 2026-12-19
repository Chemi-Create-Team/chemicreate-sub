package net.createkombinat.gametest;

import java.util.List;
import com.google.gson.JsonObject;
import net.createkombinat.CreateKombinat;
import net.createkombinat.registry.*;
import net.createkombinat.thermal.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class SeasonalPlantGameTests {
    @GameTest(template = "test_empty")
    public static void allPlantAndDieselFluidNamesHaveJapaneseTranslations(GameTestHelper h) throws Exception {
        JsonObject lang;
        lang = net.createkombinat.ResourceStack.object(SeasonalPlantGameTests.class, "/assets/" + CreateKombinat.MOD_ID + "/lang/ja_jp.json");
        for (var fluid : BuiltInRegistries.FLUID) {
            var id = BuiltInRegistries.FLUID.getKey(fluid);
            if ((!id.getNamespace().equals(CreateKombinat.MOD_ID) && !id.getNamespace().equals("createdieselgenerators")) || id.getPath().startsWith("flowing_")) continue;
            String key = fluid.getFluidType().getDescriptionId();
            h.assertTrue(lang.has(key) && lang.get(key).getAsString().codePoints().anyMatch(c -> c > 255), "Actual fluid-type name resolves in Japanese: " + id + " / " + key);
        }
        h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void dieselFuelBucketsStayInTheirOwnModAndNotOurTab(GameTestHelper h) {
        for (var entry : BuiltInRegistries.CREATIVE_MODE_TAB.entrySet()) {
            if (!entry.getKey().location().getNamespace().equals(CreateKombinat.MOD_ID)) continue;
            var tab = entry.getValue();tab.buildContents(new net.minecraft.world.item.CreativeModeTab.ItemDisplayParameters(h.getLevel().enabledFeatures(), true, h.getLevel().registryAccess()));
            for (var stack : tab.getDisplayItems()) h.assertTrue(!stack.is(com.jesz.createdieselgenerators.CDGFluids.GASOLINE.getBucket().get()) && !stack.is(com.jesz.createdieselgenerators.CDGFluids.DIESEL.getBucket().get()), "The plant tab does not duplicate native CDG fuel buckets");
        }
        h.assertTrue(com.jesz.createdieselgenerators.CDGFluids.GASOLINE.getBucket().get() != net.minecraft.world.item.Items.AIR && com.jesz.createdieselgenerators.CDGFluids.DIESEL.getBucket().get() != net.minecraft.world.item.Items.AIR, "Native CDG buckets and fuel fluids remain registered");h.succeed();
    }

    @GameTest(template = "test_empty")
    public static void warmingRatePreservesVolumesAndProgressAcrossReload(GameTestHelper h) {
        var water = new FluidStack(Fluids.WATER, 80);
        var fluids = List.of(water);
        var heater = new TankHeating();
        for (int n = 0; n < 60; n++) heater.tick(fluids, TankHeating.LIT_WATTS);
        h.assertTrue(FluidState.kelvin(water) > FluidState.nominalKelvin(Fluids.WATER) + .01 && !FluidState.gas(water), "Eighty mB of water on one burner warms but has not boiled away after two seconds");
        var saved = new net.minecraft.nbt.CompoundTag();
        heater.write(saved, h.getLevel().registryAccess());
        var restored = new TankHeating();
        restored.read(saved, h.getLevel().registryAccess());
        for (int n = 0; n < 60; n++) restored.tick(fluids, TankHeating.LIT_WATTS);
        h.assertTrue(FluidState.gas(water) && water.getAmount() == 80 * net.createkombinat.thermal.Steam.ratio(), "Heating resumes after reload and the water boils to its whole steam");
        h.succeed();
    }

    @GameTest(template = "test_reactor", timeoutTicks = 100)
    public static void actualSereneSeasonsChangesRatesButAbsenceIsNeutral(GameTestHelper h) {
        if (!SeasonalThermal.available()) {
            h.assertTrue(SeasonalThermal.heating(h.getLevel()) == 1 && SeasonalThermal.cooling(h.getLevel()) == 1, "No optional mod means exactly the original rates");h.succeed();return;
        }
        h.getLevel().getServer().getCommands().performPrefixedCommand(h.getLevel().getServer().createCommandSourceStack().withLevel(h.getLevel()), "season set mid_winter");
        h.runAfterDelay(24, () -> {
            h.assertTrue(SeasonalThermal.cooling(h.getLevel()) == 1.2 && SeasonalThermal.heating(h.getLevel()) == .8, "Native mid-winter state makes cooling stronger and warming slower");
            h.getLevel().getServer().getCommands().performPrefixedCommand(h.getLevel().getServer().createCommandSourceStack().withLevel(h.getLevel()), "season set mid_summer");
        });
        h.runAfterDelay(48, () -> { h.assertTrue(SeasonalThermal.cooling(h.getLevel()) == .8 && SeasonalThermal.heating(h.getLevel()) == 1.2, "Changing the real season refreshes the bounded cache");h.succeed(); });
    }
}

package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.BatteryChemistry;
import net.createkombinat.block.BatteryStructure;
import net.createkombinat.block.entity.BatteryTerminalBlockEntity;
import net.createkombinat.registry.CEBattery;
import net.createkombinat.registry.CESafety;
import net.createkombinat.registry.CESharedChemicals;
import net.createkombinat.safety.CorrosiveContact;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.EffectCures;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class BatteryGameTests {
    private static void box(GameTestHelper h, BlockPos corner, int dx, int dy, int dz) {
        for (int x = 0; x < dx; x++) for (int y = 0; y < dy; y++) for (int z = 0; z < dz; z++)
            h.setBlock(corner.offset(x, y, z), CEBattery.LEAD_ACID_CASING.get());
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void aBankIsASolidBoxOfOneChemistryUnderItsTerminal(GameTestHelper h) {
        box(h, new BlockPos(1, 1, 1), 2, 2, 3);
        var terminal = new BlockPos(1, 3, 1);
        h.setBlock(terminal, CEBattery.LEAD_ACID_TERMINAL.get());
        var level = h.getLevel();
        var at = h.absolutePos(terminal);
        h.assertTrue(BatteryStructure.find(level, at, BatteryChemistry.LEAD_ACID) == 12, "A 2x2x3 box counts its twelve casings");
        h.setBlock(new BlockPos(2, 2, 2), Blocks.AIR);
        h.assertTrue(BatteryStructure.find(level, at, BatteryChemistry.LEAD_ACID) == BatteryStructure.NOT_A_BOX, "A hole leaves a box that is not solid");
        h.setBlock(new BlockPos(2, 2, 2), CEBattery.LEAD_ACID_CASING.get());
        h.setBlock(new BlockPos(1, 4, 1), CEBattery.LEAD_ACID_CASING.get());
        h.assertTrue(BatteryStructure.find(level, at, BatteryChemistry.LEAD_ACID) == 12, "A block above the terminal is not part of the box");
        h.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 100)
    public static void aBankJoinsTheCircuitOnlyWithAFullElectrolyte(GameTestHelper h) {
        box(h, new BlockPos(1, 1, 1), 2, 2, 2);
        var terminal = new BlockPos(1, 3, 1);
        h.setBlock(terminal, CEBattery.LEAD_ACID_TERMINAL.get());
        h.runAfterDelay(60, () -> {
            var bank = (BatteryTerminalBlockEntity) h.getBlockEntity(terminal);
            h.assertTrue(bank.casings() == 8, "The terminal found its eight casings");
            h.assertTrue(!bank.ready(h.getLevel().getGameTime()), "An empty bank is not in the circuit");
            var acid = net.createkombinat.registry.CEMetals.DILUTE_SULFURIC_ACID.get();
            var execute = IFluidHandler.FluidAction.EXECUTE;
            var tank = bank.electrolyte();
            h.assertTrue(tank.fill(new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 500), execute) == 0, "Reject water even when empty");
            h.assertTrue(tank.fill(new FluidStack(acid, 499), execute) == 499 && !bank.ready(h.getLevel().getGameTime()), "499 mB cannot power the bank");
            h.assertTrue(tank.fill(new FluidStack(acid, 1000), execute) == 1 && tank.getCapacity() == 500, "Only 500 mB per bank");
            h.assertTrue(bank.ready(h.getLevel().getGameTime()), "A full bank is in the circuit");
            h.assertTrue(bank.emf() == 0 && bank.ohms() == 5, "An empty charge gives no voltage and eight casings 5 ohms");
            var registries = h.getLevel().registryAccess();
            var saved = bank.saveCustomOnly(registries);
            tank.drain(500, execute);
            h.assertTrue(tank.isEmpty() && !bank.ready(h.getLevel().getGameTime()), "Draining disables the bank");
            bank.loadCustomOnly(saved, registries);
            h.assertTrue(tank.getFluidAmount() == 500 && bank.ready(h.getLevel().getGameTime()), "Full bank survives reload");
            tank.setCapacity(2000);
            tank.fill(new FluidStack(acid, 1500), execute);
            bank.loadCustomOnly(bank.saveCustomOnly(registries), registries);
            h.assertTrue(tank.drain(1500, execute).getAmount() == 1500 && tank.getCapacity() == 500, "Recover legacy surplus once");
            h.succeed();
        });
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void acidInAVesselBurnsUntilDeathAndMilkDoesNotCureIt(GameTestHelper h) {
        var mob = h.spawnWithNoFreeWill(EntityType.HUSK, new Vec3(2.5, 2, 2.5));
        CorrosiveContact.soak(mob, new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1000));
        h.assertTrue(!mob.hasEffect(CESafety.ACID_BURN), "Water does not burn");
        CorrosiveContact.soak(mob, new FluidStack(CESharedChemicals.SULFURIC_ACID.get(), 1000));
        var burn = mob.getEffect(CESafety.ACID_BURN);
        h.assertTrue(burn != null && burn.isInfiniteDuration(), "Acid gives an effect that never runs out");
        mob.removeEffectsCuredBy(EffectCures.MILK);
        h.assertTrue(mob.hasEffect(CESafety.ACID_BURN), "Milk does not cure it");
        h.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void leadComesOnlyFromTheDryProcesses(GameTestHelper h) {
        var manager = h.getLevel().getRecipeManager();
        for (String id : new String[] {"galena_roasting", "lead_sinter_reduction", "galena_direct_smelting"})
            h.assertTrue(manager.byKey(net.minecraft.resources.ResourceLocation.parse(CreateKombinat.MOD_ID + ":pressure_reaction/" + id)).isPresent(), "Missing recipe " + id);
        var galena = CreateKombinat.location("galena");
        h.assertTrue(manager.getRecipes().stream().noneMatch(holder -> holder.value() instanceof net.minecraft.world.item.crafting.AbstractCookingRecipe cooking
            && cooking.getIngredients().stream().anyMatch(ingredient -> java.util.Arrays.stream(ingredient.getItems()).anyMatch(stack -> galena.equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()))))),
            "Galena has no furnace shortcut to lead");
        h.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void leadAlsoComesFromLeachingClarifyingAndElectrowinning(GameTestHelper h) {
        var manager = h.getLevel().getRecipeManager();
        for (String id : new String[] {"pressure_reaction/lead_leaching", "clarifying/lead"})
            h.assertTrue(manager.byKey(net.minecraft.resources.ResourceLocation.parse(CreateKombinat.MOD_ID + ":" + id)).isPresent(), "Missing recipe " + id);
        var process = net.createkombinat.chemistry.ElectrolysisProcess.of(new FluidStack(net.createkombinat.registry.CEMetals.LEAD_CHLORIDE_SOLUTION.get(), 1000));
        h.assertTrue(process != null && process.metal() == net.createkombinat.registry.CEMetals.LEAD_INGOT.get() && process.metalAmount() == 3
            && process.recovered() == net.createkombinat.registry.CEChlorAlkali.HYDROCHLORIC_ACID.get() && process.recoveredAmount() == 250,
            "The cell turns the lead solution into three ingots and gives the hydrochloric acid back");
        h.assertTrue(net.createkombinat.registry.CEWetProcessing.slurry(net.createkombinat.registry.CEWetProcessing.SLURRIES.get("lead_leach_slurry").get()), "The lead slurry is a clarifier slurry");
        h.succeed();
    }
}

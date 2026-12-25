package net.createkombinat.gametest;

import net.createkombinat.thermal.FluidForm;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.*;
import net.createkombinat.chemistry.ReactorModule;
import net.createkombinat.recipe.*;
import net.createkombinat.registry.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class OreLeachingGameTests {
    private static final String[] METALS = {"iron", "copper", "zinc"};
    static Fluid fluid(String name) { return BuiltInRegistries.FLUID.get(CreateKombinat.location(name)); }
    static Item item(String id) { return BuiltInRegistries.ITEM.get(ResourceLocation.parse(id.contains(":") ? id : CreateKombinat.MOD_ID + ":" + id)); }
    @GameTest(template = "test_wet_processing")
    public static void renewableMinerals(GameTestHelper h) {
        var level = h.getLevel();
        var tank = ReactorGameTests.assemble(level, h.absolutePos(new BlockPos(4,2,4)), ReactorModule.STIRRED, 2);
        ReactorGameTests.speed(tank, 64);
        var inputs = level.getCapability(Capabilities.ItemHandler.BLOCK, tank.getBlockPos().offset(2,0,1), Direction.EAST);
        var fluids = level.getCapability(Capabilities.FluidHandler.BLOCK, tank.getBlockPos().offset(1,0,0), Direction.NORTH);
        var output = level.getCapability(Capabilities.FluidHandler.BLOCK, tank.getBlockPos().offset(1,0,2), Direction.SOUTH);
        inputs.insertItem(0, new ItemStack(item("minecraft:sand")), false);
        fluids.fill(new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1000), EXECUTE);
        for (int n = 0; n < 200; n++) tank.tickProcess();
        var slurry = output.drain(1000, EXECUTE);
        h.assertTrue(slurry.is(fluid("mineral_slurry")) && slurry.getAmount() == 1000, "Stir sand and water");
        var pond = WetProcessingGameTests.assemble(h, new BlockPos(15,4,12), 7, 4, Direction.SOUTH);
        pond.setSpeed(2);
        pond.fluidPort(net.createkombinat.block.WetProcessStructure.Role.FEED).fill(slurry, EXECUTE);
        for (int n = 0; n < 200; n++) pond.process();
        var water = pond.fluidPort(net.createkombinat.block.WetProcessStructure.Role.OVERFLOW).drain(1000, EXECUTE);
        var mud = pond.items.getStackInSlot(4);
        h.assertTrue(water.is(net.minecraft.world.level.material.Fluids.WATER) && water.getAmount() == 750 && mud.is(item("tailings_mud")) && mud.getCount() == 1, "Recover water and mud");
        var wash = (com.simibubi.create.content.processing.recipe.StandardProcessingRecipe<?>) level.getRecipeManager().byKey(CreateKombinat.location("splashing/tailings_mud")).orElseThrow().value();
        h.assertTrue(wash.getIngredients().getFirst().test(mud) && wash.getRollableResults().size() == 2
            && wash.getRollableResults().stream().anyMatch(result -> result.getStack().is(item("chromite")))
            && wash.getRollableResults().stream().anyMatch(result -> result.getStack().is(item("create:crushed_raw_lead"))),
            "Mud washes into chromite and crushed lead");
        h.succeed();
    }
    @GameTest(template = "test_wet_processing")
    public static void ironCopperAndZincPlateElectrodesAfterLeachingAndClarification(GameTestHelper h) {
        var level = h.getLevel();
        var electro = ElectrolysisCellGameTests.assemble(level, h.absolutePos(new BlockPos(24, 2, 4)), 1, Direction.NORTH);
        ElectrolysisCellGameTests.load(electro, 3);electro.setRunning(true);ElectrolysisCellGameTests.lower(electro);
        var leach = ReactorGameTests.assemble(level, h.absolutePos(new BlockPos(4,2,4)), ReactorModule.STIRRED, 2);
        var clarifier = WetProcessingGameTests.assemble(h, new BlockPos(15, 4, 12), 7, 4, Direction.SOUTH);
        ReactorGameTests.speed(leach,64);ReactorGameTests.heat(leach,com.simibubi.create.content.processing.recipe.HeatCondition.HEATED);clarifier.setSpeed(2);
        var inputs=level.getCapability(Capabilities.ItemHandler.BLOCK,leach.getBlockPos().offset(2,0,1),Direction.EAST);
        var fluids=level.getCapability(Capabilities.FluidHandler.BLOCK,leach.getBlockPos().offset(1,0,0),Direction.NORTH);
        var oxidant=level.getCapability(Capabilities.FluidHandler.BLOCK,leach.getBlockPos().offset(2,1,0),Direction.EAST);
        var output=level.getCapability(Capabilities.FluidHandler.BLOCK,leach.getBlockPos().offset(1,0,2),Direction.SOUTH);
        h.assertTrue(inputs!=null && fluids!=null && oxidant!=null && output!=null,"The stirred vessel exposes standard funnel and fluid capabilities on the actual lesson faces");
        for (var metal : METALS) {
            var crushed = item("create:crushed_raw_" + metal);
            h.assertTrue(inputs.insertItem(0, new ItemStack(crushed, 3), false).isEmpty(), "Ore enters through the vessel funnel face");
            h.assertTrue(fluids.fill(new FluidStack(CEMetals.DILUTE_SULFURIC_ACID.get(), 750), EXECUTE) == 750, "Acid enters the process tank");
            h.assertTrue(oxidant.fill(FluidForm.COMPRESSED_AIR.stack(250), EXECUTE)==250,"The upper process face accepts the finite gas reagent");
            for (int n = 0; n < 200; n++) leach.tickProcess();
            var slurry = output.drain(new FluidStack(fluid(metal + "_leach_slurry"),4000), EXECUTE);
            h.assertTrue(slurry.getAmount() == 4000 && slurry.is(fluid(metal + "_leach_slurry")) && fluids.getFluidInTank(0).isEmpty() && fluids.getFluidInTank(1).isEmpty(), "Leaching consumes the exact finite ore, acid and gas batch");
            h.assertTrue(clarifier.fluidPort(net.createkombinat.block.WetProcessStructure.Role.FEED).fill(slurry, EXECUTE) == 4000, "Slurry feeds the clarifier");
            for (int n = 0; n < 800; n++) clarifier.process();
            var solution = clarifier.fluidPort(net.createkombinat.block.WetProcessStructure.Role.OVERFLOW).drain(3000, EXECUTE);
            h.assertTrue(solution.is(fluid(metal + "_sulfate_solution")) && solution.getAmount() == 3000 && clarifier.tanks[0].isEmpty() && clarifier.items.getStackInSlot(4).getCount() == 8, "Four settling batches yield exactly 3000 mB solution and eight mud");
            clarifier.itemPort(net.createkombinat.block.WetProcessStructure.Role.UNDERFLOW).extractItem(1, 64, false);
            h.assertTrue(ElectrolysisCellGameTests.feed(electro, solution) == 3000, "Clear overflow goes to electrolysis");
            electro.dropCharge();double before = electro.consumed();ElectrolysisCellGameTests.run(electro, 1600, 400);
            h.assertTrue(electro.metalStored() == 9 && electro.stored(0) == 0 && electro.stored(3) == 750 && Math.abs(electro.consumed() - before - 60000) < .001, metal + " three ores deposit nine ingots worth of metal, recycle 750 mB acid and use 60 kJ");
            electro.setRunning(false);ElectrolysisCellGameTests.lower(electro);
            var head = electro.heads().getFirst();
            for (int i = 0; i < 3; i++) h.assertTrue(!head.takeDeposit(false).isEmpty(), "Each batch coats a separate plate");
            ElectrolysisCellGameTests.load(electro, 3);electro.setRunning(true);ElectrolysisCellGameTests.lower(electro);
            for (var cell : electro.cells()) cell.tanks.get(3).drain(8000, EXECUTE);
        }
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void blockedElectrowinningHasNoMaterialCostAndStainlessSteelStillDiscountsEnergy(GameTestHelper h) {
        var owner = ElectrolysisCellGameTests.one(h);var top = owner.heads().getFirst();
        top.electrodes.setStackInSlot(0, ItemStack.EMPTY);top.electrodes.setStackInSlot(1, CEElectrolysis.STAINLESS_STEEL_ELECTRODE_PLATE.toStack());
        ElectrolysisCellGameTests.feed(owner, new FluidStack(fluid("copper_sulfate_solution"), 1000));
        top.deposit(owner.process(), 1, true);ElectrolysisCellGameTests.run(owner, 400, 400);
        h.assertTrue(owner.stored(0) == 1000 && owner.consumed() == 0, "No feed or electricity accepted with all metal outlets blocked");
        top.deposits.setStackInSlot(0, ItemStack.EMPTY);top.electrodes.setStackInSlot(1, CEElectrolysis.STAINLESS_STEEL_ELECTRODE_PLATE.toStack());
        for (var cell : owner.cells()) cell.tanks.get(3).fill(new FluidStack(CEMetals.DILUTE_SULFURIC_ACID.get(), ElectrolysisCellBlockEntity.CAPACITY), EXECUTE);
        ElectrolysisCellGameTests.run(owner, 400, 400);h.assertTrue(owner.stored(0) == 1000 && owner.consumed() == 0, "Full regenerated acid bank blocks the batch");
        for (var cell : owner.cells()) cell.tanks.get(3).drain(ElectrolysisCellBlockEntity.CAPACITY, EXECUTE);
        ElectrolysisCellGameTests.run(owner, 400, 400);
        h.assertTrue(owner.metalStored() == 3 && owner.stored(3) == 250 && Math.abs(owner.consumed() - 14000) < .001, "Copper electrowinning with stainless steel plates deposits exactly three ingots worth of copper and recovers acid for 14 kJ");
        var port = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, top.getBlockPos(), Direction.UP);
        h.assertTrue(port != null && top.takeDeposit(false).isEmpty() && owner.metalStored() == 3, "The metal stays on the plates while they are down");
        owner.setRunning(false);ElectrolysisCellGameTests.lower(owner);
        var type = com.simibubi.create.content.kinetics.mechanicalArm.ArmInteractionPointType.getPrimaryType(h.getLevel(), top.getBlockPos(), top.getBlockState());
        var point = type.createPoint(h.getLevel(), top.getBlockPos(), top.getBlockState());
        var plated = CEElectrolysis.Deposit.COPPER.plate(true);
        h.assertTrue(point.extract(null, 0, true).is(plated.getItem()) && owner.metalStored() == 3, "Arm simulation leaves the deposit installed");
        h.assertTrue(point.extract(null, 0, false).is(plated.getItem()) && point.extract(null, 0, false).isEmpty()
            && owner.metalStored() == 0 && top.plates() == 0, "Arm removes the stainless electrode exactly once");
        h.assertTrue(port.insertItem(1, CEElectrolysis.STAINLESS_STEEL_ELECTRODE_PLATE.toStack(), false).isEmpty() && top.plates() == 1, "Clean electrode fits again");
        h.succeed();
    }

    @GameTest(template = "test_petrochemical", timeoutTicks = 120)
    public static void aRealFunnelCannotTakePlatedElectrodes(GameTestHelper h) {
        var owner = ElectrolysisCellGameTests.one(h);ElectrolysisCellGameTests.feed(owner, new FluidStack(fluid("iron_sulfate_solution"), 1000));ElectrolysisCellGameTests.run(owner, 400, 400);
        var head = owner.heads().getFirst();var lookup = h.getLevel().registryAccess();
        head.loadWithComponents(head.saveWithoutMetadata(lookup), lookup);owner.validate();
        h.assertTrue(owner.metalStored() == 3 && owner.stored(3) == 250, "Reloading the head keeps the plated electrode and acid once");
        owner.setRunning(false);ElectrolysisCellGameTests.lower(owner);
        var funnel = head.getBlockPos().above();
        h.getLevel().setBlock(funnel, AllBlocks.ANDESITE_FUNNEL.getDefaultState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.UP)
            .setValue(com.simibubi.create.content.logistics.funnel.FunnelBlock.EXTRACTING, true).setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED, false), 3);
        h.runAfterDelay(30, () -> {
            h.assertTrue(owner.metalStored() == 3 && head.plates() == 1 && head.cleanPlates() == 0, "The funnel cannot remove a plated electrode");
            var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
            head.use(ItemStack.EMPTY, player);
            h.assertTrue(player.getInventory().countItem(CEElectrolysis.Deposit.IRON.plate(false).getItem()) == 1 && head.plates() == 0, "Hand removal returns the plated electrode");
            h.succeed();
        });
    }

    @GameTest(template = "test_petrochemical")
    public static void goldHasNoAddedChemicalLine(GameTestHelper h) {
        var manager = h.getLevel().getRecipeManager();
        for (var id : new String[]{"gold_leaching", "gold_pressure_leaching", "gold_from_gold_chloride_solution", "iron_pressure_leaching", "copper_pressure_leaching", "zinc_pressure_leaching"})
            h.assertTrue(manager.byKey(CreateKombinat.location("pressure_reaction/" + id)).isEmpty(), "Obsolete and gold routes are removed: " + id);
        h.assertTrue(!BuiltInRegistries.FLUID.containsKey(CreateKombinat.location("gold_chloride_solution")), "Gold chemical fluid is unregistered");
        var won = net.createkombinat.chemistry.ElectrolysisProcess.all().stream().filter(net.createkombinat.chemistry.ElectrolysisProcess::electrowinning).toList();
        h.assertTrue(won.size() == 5 && won.stream().noneMatch(process -> process.metal() == Items.GOLD_INGOT || process.metal() == Items.GOLD_NUGGET),
            "Exactly five electrowinning feeds (copper twice, via solvent extraction), never gold: " + won.stream().map(process -> process.metal().toString()).toList());
        h.succeed();
    }

    @GameTest(template = "test_empty", timeoutTicks = 20)
    public static void electrowinningFeedsAreReadFromTheDataMap(GameTestHelper h) {
        var copper = net.createkombinat.chemistry.ElectrolysisProcess.of(new net.neoforged.neoforge.fluids.FluidStack(CEMetals.COPPER_SULFATE_SOLUTION.get(), 1));
        h.assertTrue(copper != null && copper.input() == 1000 && copper.metal() == Items.COPPER_INGOT && copper.metalAmount() == 3
            && copper.recovered() == CEMetals.DILUTE_SULFURIC_ACID.get() && copper.recoveredAmount() == 250 && copper.cycleWork() == 20000, "The data map gives three copper and the default acid");
        var electrolyte = net.createkombinat.chemistry.ElectrolysisProcess.of(new net.neoforged.neoforge.fluids.FluidStack(CEMetals.COPPER_ELECTROLYTE.get(), 1));
        h.assertTrue(electrolyte != null && electrolyte.input() == 250 && electrolyte.metalAmount() == 4, "The data map gives four copper from 250 mB electrolyte");
        h.succeed();
    }
}

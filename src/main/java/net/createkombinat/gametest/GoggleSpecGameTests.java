package net.createkombinat.gametest;

import net.createkombinat.registry.CESharedChemicals;
import net.createkombinat.thermal.FluidForm;
import java.util.ArrayList;
import java.util.List;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.StirredTankBlockEntity;
import net.createkombinat.chemistry.ReactorModule;
import net.createkombinat.client.GoggleSpec;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.registry.CEMetals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluids;
import net.createkombinat.registry.CEItems;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.fluids.FluidStack;

/** The goggle layout's number rules: buckets from 1,000 mB, whole buckets from 10,000 mB, mB under Shift, and "&lt;0.1%" for a trace. */
@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class GoggleSpecGameTests {
    @GameTest(template = "test_empty")
    public static void amountsAndSharesFollowTheSpec(GameTestHelper helper) {
        check(helper, GoggleSpec.amount(500, false).equals("500 mB"), "under a bucket stays in mB");
        check(helper, GoggleSpec.amount(2500, false).equals("2.5 B"), "one decimal from 1,000 mB");
        check(helper, GoggleSpec.amount(8000, false).equals("8 B"), "a whole bucket drops .0");
        check(helper, GoggleSpec.amount(2_304_000, false).equals("2,304 B"), "from 10,000 mB whole buckets with commas");
        check(helper, GoggleSpec.amount(8000, true).equals("8,000 mB"), "Shift gives mB");
        check(helper, GoggleSpec.percent(991, 1000).equals("99.1%"), "one decimal");
        check(helper, GoggleSpec.percent(1, 10_000).equals("<0.1%"), "a trace is not 0.0%");
        helper.succeed();
    }

    /** A batch of 250 mB in and 100 mB out, converted in uneven steps, takes and gives exactly its amounts and never makes a product before its feed is paid. */
    @GameTest(template = "test_empty")
    public static void aReactionConvertsAWholeBatchInSmallSteps(GameTestHelper helper) {
        double flow = 0;
        int in = 0, out = 0;
        for (double step : new double[] {0.013, 0.2, 0.0007, 0.35, 0.1, 0.2, 0.1, 0.0363}) {
            int took = net.createkombinat.chemistry.ReactionFlow.owed(250, flow, step), gave = net.createkombinat.chemistry.ReactionFlow.made(100, flow, step);
            in += took;
            out += gave;
            check(helper, out * 250 <= in * 100 + 250, "no product before its feed");
            flow = net.createkombinat.chemistry.ReactionFlow.next(flow, step);
        }
        check(helper, (flow < 1e-9 || flow > 1 - 1e-9) && in == 250 && out == 100, "a whole batch takes 250 and gives 100 (took " + in + ", gave " + out + ", at " + flow + ")");
        helper.succeed();
    }

    @GameTest(template = "test_reactor")
    public static void stirredStockListsAllFluidsAndKeepsWaterAndSteamSeparate(GameTestHelper helper) {
        var level = helper.getLevel();
        var vessel = (StirredTankBlockEntity) ReactorGameTests.assemble(level, helper.absolutePos(new BlockPos(4, 2, 4)), ReactorModule.STIRRED, 2);
        var saved = vessel.saveWithoutMetadata(level.registryAccess());
        var fluids = new FluidStack[] {new FluidStack(Fluids.WATER, 101), FluidForm.STEAM.stack(102),
            new FluidStack(CEFluids.OXYGEN_GAS.get(), 103), new FluidStack(CEFluids.NITROGEN_GAS.get(), 104),
            new FluidStack(CEMetals.ZIRCONIUM_SULFATE_SOLUTION.get(), 105), new FluidStack(CESharedChemicals.SULFURIC_ACID.get(), 106),
            new FluidStack(CEFluids.HYDROGEN_GAS.get(), 107)};
        for (int i = 0; i < fluids.length; i++) saved.put("Tank" + i, fluids[i].save(level.registryAccess()));
        vessel.loadWithComponents(saved, level.registryAccess());
        var tooltip = new ArrayList<Component>();
        GoggleSpec.vessel(vessel, tooltip, false);
        var text = tooltip.stream().map(Component::getString).toList();
        for (var fluid : fluids) check(helper, text.stream().anyMatch(line -> line.contains(" " + fluid.getAmount() + " mB")),
            "Every stock has a row in mB without Shift: " + text);
        helper.succeed();
    }

    /** The lines of a readout under their labels: what comes before the first colon of every line but the status line. */
    private static List<String> shape(GoggleSpec.Source machine) {
        var lines = new ArrayList<Component>();
        GoggleSpec.render(lines, machine.readout(), false);
        return lines.stream().skip(1).map(line -> line.getString().split(":", 2)[0].strip()).toList();
    }

    private static String process(GoggleSpec.Source machine) {
        var lines = new ArrayList<Component>();
        GoggleSpec.render(lines, machine.readout(), false);
        return lines.get(1).getString();
    }

    /** A tower shows the same lines when empty, mid-batch and between batches, and between batches still names its reaction. */
    @GameTest(template = "test_fractionation")
    public static void theTowerReadoutKeepsItsLinesAndItsReaction(GameTestHelper helper) {
        var level = helper.getLevel();
        var owner = ReactionTowerGameTests.tower(level, helper.absolutePos(new BlockPos(5, 3, 5)), 3, new ItemStack(CEItems.IRON_CATALYST.get()));
        ReactionTowerGameTests.heat(owner);
        var idle = shape(owner);
        var idleCount = new ArrayList<Component>();
        GoggleSpec.render(idleCount, owner.readout(), false);
        check(helper, process(owner).endsWith("--"), "an idle tower has no process: " + process(owner));
        ReactionTowerGameTests.port(owner).fill(ReactionTowerGameTests.synthesisFeed(30000), IFluidHandler.FluidAction.EXECUTE);
        owner.process(20);
        var running = shape(owner);
        check(helper, owner.status().equals("running") && process(owner).contains("→"), "a running tower names its reaction: " + owner.status() + " " + process(owner));
        var registries = level.registryAccess();
        var saved = owner.saveWithoutMetadata(registries);
        for (int bank = 0; bank < 4; bank++) saved.remove("TowerTank" + bank);
        saved.putString("TowerStatus", "no_feed");
        owner.loadWithComponents(saved, registries);
        var between = shape(owner);
        check(helper, owner.recipe() == null && process(owner).contains("→"), "between batches the tower still names its reaction: " + process(owner));
        check(helper, idle.equals(running) && running.equals(between) && idle.size() == idleCount.size() - 1, "the same lines whatever the tower is doing: " + idle + " / " + running + " / " + between);
        helper.succeed();
    }

    /** Gas fed at 8 bar makes the tower read 8 bar absolute, and the equilibrium works at that pressure. */
    @GameTest(template = "test_fractionation")
    public static void aTowerFedEightBarGasReadsEightBarAbsolute(GameTestHelper helper) {
        var owner = ReactionTowerGameTests.tower(helper.getLevel(), helper.absolutePos(new BlockPos(5, 3, 5)), 3, new ItemStack(CEItems.IRON_CATALYST.get()));
        ReactionTowerGameTests.heat(owner);
        check(helper, Math.abs(owner.pressure() - 0.101325) < 1e-4, "an empty tower reads the atmosphere: " + owner.pressure());
        ReactionTowerGameTests.port(owner).fill(ReactionTowerGameTests.synthesisFeed(2000), IFluidHandler.FluidAction.EXECUTE);
        owner.process(200);
        double pascal = owner.readout().pascal();
        check(helper, Math.abs(pascal - 8e5) < 8e5 * .03 && Math.abs(owner.bedBar() - 8) < .3, "the tower reads the feed's 8 bar absolute: " + pascal + " Pa, beds " + owner.bedBar() + " bar");
        helper.succeed();
    }

    /** A drum says what it is doing: condensing a cold loop, refusing a warm one, waiting without feed. */
    @GameTest(template = "test_fractionation")
    public static void theSeparatorSaysWhetherItCondenses(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = helper.absolutePos(new BlockPos(4, 2, 4));
        var drum = HaberBoschGameTests.separator(level, at);
        var inlet = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK, at.above(), Direction.NORTH);
        drum.process(.25);
        check(helper, drum.status().equals("no_feed") && !drum.readout().running(), "an empty drum waits for feed: " + drum.status());
        var before = shape(drum);
        check(helper, inlet.fill(HaberBoschGameTests.loop(9000, 300), IFluidHandler.FluidAction.EXECUTE) == 0, "a warm loop is refused");
        drum.process(.25);
        check(helper, drum.status().equals("warm") && drum.readout().needKelvin() != null, "a warm loop is too warm to condense: " + drum.status());
        check(helper, inlet.fill(HaberBoschGameTests.coldLoop(9000), IFluidHandler.FluidAction.EXECUTE) == 9000, "a cold loop is taken");
        drum.process(.25);
        check(helper, drum.status().equals("condensing") && drum.readout().running() && FluidForm.LIQUID_AMMONIA.matches(drum.condensate()), "a cold loop condenses ammonia: " + drum.status());
        check(helper, shape(drum).equals(before), "the same lines in every state: " + before + " / " + shape(drum));
        helper.succeed();
    }

    private static void check(GameTestHelper helper, boolean ok, String what) {
        if (!ok) helper.fail("Goggle layout: " + what);
    }
}

package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.MolecularSieveAdsorberBlock;
import net.createkombinat.block.MolecularSieveAdsorberPartBlock;
import net.createkombinat.block.entity.MolecularSieveAdsorberBlockEntity;
import net.createkombinat.block.entity.MolecularSieveAdsorberBlockEntity.Bed;
import net.createkombinat.registry.CEAirSeparation;
import net.createkombinat.registry.CEFluids;
import net.createkombinat.thermal.AirImpurities;
import net.createkombinat.thermal.FluidState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public class MolecularSieveAdsorberGameTests {
    private static final BlockPos CENTRE = new BlockPos(10, 3, 10);
    private static final Direction FACING = Direction.NORTH;

    private static FluidStack wetAir(int amount) {
        return AirImpurities.with(FluidState.with(new FluidStack(CEFluids.AIR_GAS.get(), amount), 300, 6e5), AirImpurities.AMBIENT);
    }

    private static MolecularSieveAdsorberBlockEntity build(GameTestHelper h) {
        MolecularSieveAdsorberBlock.place(h.getLevel(), h.absolutePos(CENTRE), FACING);
        return (MolecularSieveAdsorberBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(CENTRE));
    }

    private static net.neoforged.neoforge.fluids.capability.IFluidHandler port(GameTestHelper h, int right, int up, Direction face) {
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, MolecularSieveAdsorberBlock.cell(h.absolutePos(CENTRE), FACING, right - 1, up - 1), face);
    }

    @GameTest(template = "test_fractionation")
    public static void placingBuildsNineCellsAndBreakingOneRemovesAll(GameTestHelper h) {
        var level = h.getLevel();
        build(h);
        BlockPos centre = h.absolutePos(CENTRE);
        h.assertTrue(count(level, centre) == 9, "The machine fills 9 cells");
        h.assertTrue(MolecularSieveAdsorberPartBlock.matches(level.getBlockState(MolecularSieveAdsorberBlock.cell(centre, FACING, 1, 1)), FACING, 2, 2), "Right of the front is vessel B, top row");
        h.assertTrue(port(h, 1, 2, FACING) != null && port(h, 1, 2, Direction.UP) != null && port(h, 1, 0, FACING) != null && port(h, 1, 1, FACING.getOpposite()) != null, "The four ports exist");
        h.assertTrue(port(h, 0, 1, FACING) == null && port(h, 1, 1, FACING) == null, "Other faces have no port");
        level.destroyBlock(MolecularSieveAdsorberBlock.cell(centre, FACING, 1, -1), false);
        h.assertTrue(count(level, centre) == 0, "Breaking one cell removes the whole machine");
        int items = 0;
        for (var item : level.getEntitiesOfClass(ItemEntity.class, new AABB(centre).inflate(4))) if (item.getItem().is(CEAirSeparation.ITEM.get())) items += item.getItem().getCount();
        h.assertTrue(items == 1, "It drops one item: " + items);
        h.succeed();
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void feedAirLeavesDryAndLoadsBedA(GameTestHelper h) {
        var machine = build(h);
        h.assertTrue(port(h, 1, 2, FACING).fill(wetAir(640), FluidAction.EXECUTE) == 640, "The wet gas port takes air");
        h.runAfterDelay(2, () -> h.assertTrue(machine.status().equals("running"), machine.status()));
        h.runAfterDelay(30, () -> {
            var out = port(h, 1, 0, FACING).drain(1000, FluidAction.EXECUTE);
            h.assertTrue(out.getAmount() == 640 && AirImpurities.dry(out) && out.is(CEFluids.AIR_GAS.get()), "The same amount leaves as dry air: " + out.getAmount());
            h.assertTrue(machine.load(0) > 0 && machine.load(1) == 0 && machine.bed(0) == Bed.ADSORBING, "Bed A adsorbs: " + machine.load(0));
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void fullBedSwitchesWhenTheOtherIsReady(GameTestHelper h) {
        var machine = build(h);
        machine.setBed(0, Bed.ADSORBING, .95 * MolecularSieveAdsorberBlockEntity.CAPACITY);
        machine.setBed(1, Bed.STANDBY, 0);
        port(h, 1, 2, FACING).fill(wetAir(64), FluidAction.EXECUTE);
        h.runAfterDelay(5, () -> {
            h.assertTrue(machine.activeBed() == 1 && machine.bed(1) == Bed.ADSORBING && machine.bed(0) == Bed.HEATING, "Bed B takes over, A regenerates");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void saturatedBedWithNoReadyBedBreaksThrough(GameTestHelper h) {
        var machine = build(h);
        machine.setBed(0, Bed.ADSORBING, MolecularSieveAdsorberBlockEntity.CAPACITY);
        machine.setBed(1, Bed.HEATING, MolecularSieveAdsorberBlockEntity.CAPACITY);
        port(h, 1, 2, FACING).fill(wetAir(640), FluidAction.EXECUTE);
        h.runAfterDelay(2, () -> h.assertTrue(machine.status().equals("breakthrough"), machine.status()));
        h.runAfterDelay(5, () -> {
            var out = port(h, 1, 0, FACING).drain(1000, FluidAction.EXECUTE);
            h.assertTrue(out.getAmount() > 0 && !AirImpurities.dry(out), "Impurities pass the saturated bed");
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 320)
    public static void hotNitrogenRegeneratesThenCoolsTheBed(GameTestHelper h) {
        var machine = build(h);
        machine.setBed(0, Bed.ADSORBING, 0);
        machine.setBed(1, Bed.HEATING, 100);
        var hot = FluidState.with(new FluidStack(CEFluids.NITROGEN_GAS.get(), 4000), 450, 1.2e5);
        h.assertTrue(port(h, 1, 1, FACING.getOpposite()).fill(hot, FluidAction.EXECUTE) == 4000, "The regeneration port takes hot nitrogen");
        h.runAfterDelay(30, () -> {
            h.assertTrue(machine.load(1) == 0 && machine.bed(1) == Bed.COOLING, "The bed is stripped and cooling: " + machine.load(1) + " " + machine.bed(1) + " K" + machine.regenTank().kelvin() + " amt" + machine.regenTank().getFluidAmount() + " " + machine.status());
            h.assertTrue(machine.ventTank().getFluidAmount() > 0, "The used gas goes to the vent");
        });
        h.runAfterDelay(260, () -> {
            h.assertTrue(machine.bed(1) == Bed.STANDBY, "Cooling ends in standby: " + machine.bed(1));
            h.succeed();
        });
    }

    @GameTest(template = "test_fractionation", timeoutTicks = 100)
    public static void nitrogenJoinsLeftoverCooldownAirAsRegenerationGas(GameTestHelper h) {
        var machine = build(h);
        machine.setBed(0, Bed.ADSORBING, 0);
        machine.setBed(1, Bed.HEATING, 100);
        var inlet = port(h, 1, 1, FACING.getOpposite());
        h.assertTrue(inlet.fill(FluidState.with(new FluidStack(CEFluids.AIR_GAS.get(), 2000), 450, 1.2e5), FluidAction.EXECUTE) == 2000, "Dry air enters");
        h.assertTrue(inlet.fill(FluidState.with(new FluidStack(CEFluids.NITROGEN_GAS.get(), 2000), 450, 1.2e5), FluidAction.EXECUTE) == 2000, "Nitrogen joins the leftover air");
        h.runAfterDelay(30, () -> {
            h.assertTrue(machine.load(1) < 100, "The mixture regenerates the bed: " + machine.load(1) + " " + machine.status());
            h.succeed();
        });
    }

    private static int count(net.minecraft.world.level.Level level, BlockPos centre) {
        int cells = 0;
        for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-1, -1, -1), centre.offset(1, 1, 1)))
            if (level.getBlockState(pos).is(CEAirSeparation.PART.get()) || level.getBlockState(pos).is(CEAirSeparation.MOLECULAR_SIEVE_ADSORBER.get())) cells++;
        return cells;
    }
}

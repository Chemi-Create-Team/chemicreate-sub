package net.createkombinat.gametest;

import net.createkombinat.thermal.FluidForm;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.fluids.pump.PumpBlock;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import net.createkombinat.CreateKombinat;
import net.createkombinat.compat.display.MachineReadings;
import net.createkombinat.block.GasifierBlock;
import net.createkombinat.block.entity.GasifierBlockEntity;
import net.createkombinat.registry.*;
import net.createkombinat.transport.FluidHazards;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreateKombinat.MOD_ID) @PrefixGameTestTemplate(false)
public final class GasifierGameTests {
    private static final BlockPos BASE = new BlockPos(5, 2, 5);
    private static final BlockPos INLET = BASE.north(), TOP = BASE.above(5), OUTLET = TOP.north();
    /** One batch takes 375 mB of steam (1.5 per carbon) and gives 500 mB of CO and H2 (shifted towards CO2, with 3 mB of hydrogen sulfide from coal) and 125 mB of steam riding out; the hot gas holds 26 batches. */
    private static final int BATCH_STEAM = 375, BATCH_GAS = 503 + 125, STEAM_BUFFER = 16000, GAS_BUFFER = 16000 + 16000 / 600 * 125;

    private static GasifierBlockEntity build(GameTestHelper h) {
        for (int y = 0; y < 6; y++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
            h.setBlock(BASE.offset(x, y, z), CEGasifier.GASIFIER.get().defaultBlockState());
        return (GasifierBlockEntity) h.getBlockEntity(BASE);
    }

    private static IFluidHandler fluid(GameTestHelper h, BlockPos pos, Direction side) {
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(pos), side);
    }

    private static IItemHandler items(GameTestHelper h, BlockPos pos, Direction side) {
        return h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(pos), side);
    }

    private static int cell(GameTestHelper h, BlockPos pos) { return h.getBlockState(pos).getValue(GasifierBlock.CELL); }

    private static void charge(GameTestHelper h, int coal, FluidStack steam) { charge(h, new ItemStack(Items.COAL, coal), steam); }

    private static void charge(GameTestHelper h, ItemStack fuel, FluidStack steam) {
        h.assertTrue(items(h, TOP.east(), Direction.UP).insertItem(0, fuel, false).isEmpty(),
            "The roof accepts coal from item automation");
        h.assertTrue(fluid(h, INLET, Direction.NORTH).fill(steam, EXECUTE) == steam.getAmount(),
            "The base inlet accepts the supplied steam");
    }

    private static void burner(GameTestHelper h, BlazeBurnerBlock.HeatLevel heat) {
        h.setBlock(BASE.below(), AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL, heat));
    }

    private static void ticks(GasifierBlockEntity gasifier, int count) {
        for (int tick = 0; tick < count; tick++) gasifier.tick();
    }

    /** Ticks while the furnace body warms to its reaction temperature; the tick that reaches it also runs the batch once. */
    private static void heatUp(GameTestHelper h, GasifierBlockEntity gasifier) {
        for (int tick = 0; tick < 2000; tick++) {
            gasifier.tick();
            if (!gasifier.status().equals("preheat")) return;
        }
        h.fail("The furnace never reaches its reaction temperature: " + gasifier.temperature());
    }

    static FluidStack makeWaterGas(GameTestHelper h, int batches) {
        var gasifier = build(h);
        h.assertTrue(gasifier.rebuild(), "The 3x3x6 gasifier forms before feeding the synthesis line");
        charge(h, batches, FluidForm.STEAM.stack(BATCH_STEAM * batches));
        burner(h, BlazeBurnerBlock.HeatLevel.KINDLED);
        for (int tick = 0; tick < 4000 && gasifier.fluid(2).getAmount() < BATCH_GAS * batches; tick++) gasifier.tick();
        return fluid(h, OUTLET, Direction.UP).drain(BATCH_GAS * batches + 1, EXECUTE);
    }

    @GameTest(template = "test_petrochemical")
    public static void formationLooksAndPorts(GameTestHelper h) {
        var be = build(h);
        h.setBlock(TOP, Blocks.AIR);
        h.assertTrue(!be.rebuild() && cell(h, BASE) == 0, "53 blocks do not form a furnace");
        h.setBlock(TOP, CEGasifier.GASIFIER.get().defaultBlockState().setValue(GasifierBlock.FACING, Direction.NORTH));
        GasifierBlockEntity.formAround(h.getLevel(), h.absolutePos(TOP));
        h.assertTrue(be.formed() && be.front() == Direction.NORTH, "Placing the last block forms the furnace with the roof centre's front");
        h.assertTrue(cell(h, BASE) == GasifierBlock.CONTROLLER && cell(h, OUTLET) == GasifierBlock.cell(5, 0, -1)
            && cell(h, BASE.above(2).east()) == GasifierBlock.cell(2, 1, 0) && GasifierBlock.viewport(cell(h, BASE.above(2).east()))
            && !h.getBlockState(BASE.above(2).east()).getValue(GasifierBlock.LIT), "Each block shows its place, the cold sight glasses unlit");
        h.assertTrue(fluid(h, INLET, Direction.SOUTH) == null && fluid(h, BASE.above(2).north(), Direction.NORTH) == null
            && fluid(h, TOP, Direction.UP) == null && fluid(h, BASE.north().east(), Direction.NORTH) == null,
            "Only the base inlets and the outlet have fluid capabilities");
        var gas = fluid(h, OUTLET, Direction.UP);
        h.assertTrue(gas.getTankCapacity(0) == GAS_BUFFER && gas.fill(new FluidStack(CEFluids.OXYGEN_GAS.get(), 250), EXECUTE) == 0,
            "The front of the roof is an output only, 16000 mB of gas and the steam of 26 batches");
        var input = fluid(h, INLET, Direction.NORTH);
        h.assertTrue(input.fill(new FluidStack(Fluids.WATER, 250), EXECUTE) == 0
            && fluid(h, BASE.west(), Direction.WEST).fill(FluidForm.STEAM.stack(250), EXECUTE) == 250,
            "Every base inlet takes steam and rejects liquid water");
        var feed = items(h, TOP.south().west(), Direction.UP);
        h.assertTrue(feed.insertItem(0, new ItemStack(Items.CHARCOAL), true).isEmpty() && feed.insertItem(0, CEItems.CARBON_POWDER.toStack(), true).isEmpty()
            && feed.insertItem(0, new ItemStack(Items.IRON_INGOT), true).getCount() == 1 && items(h, TOP.east(), Direction.EAST) == null,
            "The roof takes coal, charcoal and carbon powder from above only");
        var pipePos = INLET.north();
        h.setBlock(pipePos, AllBlocks.FLUID_PIPE.getDefaultState());
        h.assertTrue(h.getBlockState(pipePos).getValue(FluidPipeBlock.PROPERTY_BY_DIRECTION.get(Direction.SOUTH)), "Create's placed pipe connects toward the inlet");
        h.setBlock(BASE.above(4), Blocks.STONE);
        h.assertTrue(!be.formed() && !be.rebuild() && input.getTankCapacity(0) == 0 && cell(h, BASE) == 0 && cell(h, OUTLET) == 0,
            "A removed block unforms the furnace, revokes old ports and returns the others to loose blocks");
        h.setBlock(BASE.above(4), CEGasifier.GASIFIER.get().defaultBlockState());
        h.assertTrue(be.rebuild() && input.getTankCapacity(0) == 0, "Reformation cannot revive an invalidated handler");
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void retiredPartsLoadAsTheGasifier(GameTestHelper h) {
        var lookup = h.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK);
        for (var name : java.util.List.of("gasifier_casing", "water_cooled_refractory_wall", "entrained_burner_nozzle", "slag_tap_hearth", "quench_sight_glass")) {
            var id = CreateKombinat.location(name);
            var saved = new CompoundTag();
            saved.putString("Name", id.toString());
            var properties = new CompoundTag();
            properties.putString("facing", "east");
            saved.put("Properties", properties);
            var state = net.minecraft.nbt.NbtUtils.readBlockState(lookup, saved);
            h.assertTrue(BuiltInRegistries.BLOCK.get(id) == CEGasifier.GASIFIER.get() && BuiltInRegistries.ITEM.get(id) == CEGasifier.GASIFIER.get().asItem()
                && state.is(CEGasifier.GASIFIER.get()) && state.getValue(GasifierBlock.CELL) == 0 && state.getValue(GasifierBlock.FACING) == Direction.EAST,
                "A saved " + name + " loads as a loose gasifier block");
        }
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void externalHeatAndExactBatch(GameTestHelper h) {
        var be = build(h);
        h.assertTrue(be.rebuild(), "Gasifier forms");
        var inlet = fluid(h, INLET, Direction.NORTH);
        var steam = FluidForm.STEAM.stack(2 * STEAM_BUFFER);
        h.assertTrue(inlet.getTanks() == 1 && inlet.fill(steam, SIMULATE) == (int) Math.floor(STEAM_BUFFER * net.createkombinat.thermal.ThermalFluidTank.gasPerVolume(
                net.createkombinat.thermal.FluidState.ATMOSPHERIC_PA, net.createkombinat.thermal.FluidState.kelvin(steam))) && inlet.getFluidInTank(0).isEmpty(),
            "The steam tank holds the atmospheric ideal-gas quota of its volume and simulation leaves it empty");
        h.assertTrue(inlet.fill(new FluidStack(CEFluids.OXYGEN_GAS.get(), 250), EXECUTE) == 0
                && inlet.fill(FluidForm.COMPRESSED_AIR.stack(250), EXECUTE) == 0,
            "The inlet rejects both former oxidizers");
        charge(h, 2, steam.copyWithAmount(2 * BATCH_STEAM));
        h.assertTrue(inlet.drain(250, SIMULATE).isEmpty() && fluid(h, BASE.west(), Direction.WEST).drain(250, SIMULATE).isEmpty(),
            "A fresh gasifier gives nothing back through its inlets");
        burner(h, BlazeBurnerBlock.HeatLevel.SMOULDERING);
        ticks(be, 75);
        h.assertTrue(be.status().equals("heat_required") && be.temperature() == 20 && be.itemCount(0) == 2,
            "A smouldering burner leaves the cold inventory untouched");
        burner(h, BlazeBurnerBlock.HeatLevel.KINDLED);
        ticks(be, 32);
        h.assertTrue(be.temperature() < 800 && be.status().equals("preheat") && be.progress() == 0,
            "An active burner preheats the empty chamber without committing feed");
        heatUp(h, be);
        ticks(be, 38);
        h.assertTrue(be.fluid(2).isEmpty() && h.getBlockState(BASE.above(3).south()).getValue(GasifierBlock.LIT),
            "Thirty-nine hot ticks are insufficient, and the red-hot bed lights the sight glasses");
        ticks(be, 1);
        var gas = fluid(h, OUTLET, Direction.UP).drain(Integer.MAX_VALUE, EXECUTE);
        var phases=net.createkombinat.thermal.SteamCondensate.separate(gas,293,Integer.MAX_VALUE);
        var made = net.createkombinat.mixture.MixtureHelper.extractContents(phases.gas()).amounts();
        int carbonDioxide = made.getOrDefault(BuiltInRegistries.FLUID.getKey(CEProcessFluids.CARBON_DIOXIDE.get()), 0);
        h.assertTrue(phases.gas().is(CEMixtures.GAS_MIXTURE.get()) && phases.gas().getAmount() - made.getOrDefault(BuiltInRegistries.FLUID.getKey(Fluids.WATER), 0)==503 + carbonDioxide && carbonDioxide >= 35 && carbonDioxide <= 52 && made.getOrDefault(BuiltInRegistries.FLUID.getKey(CEProcessFluids.CARBON_MONOXIDE.get()), 0) == 250 - carbonDioxide
            && made.getOrDefault(BuiltInRegistries.FLUID.getKey(CEProcessFluids.HYDROGEN_SULFIDE.get()), 0) == 3
            && FluidHazards.of(gas).kelvin() >= 373 && FluidHazards.of(gas).kelvin() < 773.15
            && FluidHazards.of(gas).gas() && net.createkombinat.transport.PipeMaterial.STAINLESS.carries(gas) && !net.createkombinat.transport.PipeMaterial.COPPER.carries(gas),
            "The hydrogen sulfide of coal corrodes copper, so the stainless outlet delivers the hot CO / H2 / CO2 / H2S mixture of one coal with its steam: " + made + " water " + phases.water().getAmount());
        h.assertTrue(be.itemCount(0) == 1 && inlet.getFluidInTank(0).getAmount() == BATCH_STEAM
            && items(h, BASE, Direction.DOWN) == null, "Each batch consumes one coal and 375 mB of steam with no slag");
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void lossOfExternalHeatPausesBatch(GameTestHelper h) {
        var be = build(h);
        h.assertTrue(be.rebuild(), "Gasifier forms");
        charge(h, 1, FluidForm.SUPERHEATED_STEAM.stack(BATCH_STEAM));
        burner(h, BlazeBurnerBlock.HeatLevel.KINDLED);
        heatUp(h, be);
        ticks(be, 12);
        double progress = be.progress();
        h.assertTrue(progress == 13 && be.temperature() >= 800, "The burner has formed a partial batch: " + progress + " at " + be.temperature());
        burner(h, BlazeBurnerBlock.HeatLevel.SMOULDERING);
        ticks(be, 30);
        h.assertTrue(be.status().equals("heat_required") && be.progress() == progress
            && be.itemCount(0) == 1 && be.fluid(1).getAmount() == BATCH_STEAM && be.fluid(2).isEmpty(),
            "A hot chamber still pauses immediately when its external heat stops");
        burner(h, BlazeBurnerBlock.HeatLevel.KINDLED);
        heatUp(h, be);
        ticks(be, 26);
        h.assertTrue(be.fluid(2).getAmount() == BATCH_GAS && be.itemCount(0) == 0 && be.fluid(1).isEmpty(),
            "Restoring heat completes the same batch exactly once");
        h.succeed();
    }

    @GameTest(template = "test_petrochemical")
    public static void blockedOutputPreservesFeed(GameTestHelper h) {
        var be = build(h);
        h.assertTrue(be.rebuild(), "Gasifier forms");
        // The steam buffer holds only its atmospheric quota, so the feed is topped up as it is consumed.
        var inlet = fluid(h, INLET, Direction.NORTH);
        charge(h, 33, FluidForm.HIGH_PRESSURE_STEAM.stack(BATCH_STEAM));
        burner(h, BlazeBurnerBlock.HeatLevel.KINDLED);
        for (int tick = 0; tick < 12000 && !be.status().equals("gas_output"); tick++) { inlet.fill(FluidForm.HIGH_PRESSURE_STEAM.stack(STEAM_BUFFER), EXECUTE); be.tick(); }
        inlet.fill(FluidForm.HIGH_PRESSURE_STEAM.stack(STEAM_BUFFER), EXECUTE);
        ticks(be, 40);
        int gasFull = be.fluid(2).getAmount(), coal = be.itemCount(0), steam = be.fluid(1).getAmount();
        h.assertTrue(be.status().equals("gas_output") && gasFull > BATCH_GAS && coal > 0 && steam >= BATCH_STEAM, "A full tank pauses with feed intact");
        fluid(h, OUTLET, Direction.UP).drain(BATCH_GAS, EXECUTE);
        ticks(be, 40);
        h.assertTrue(be.fluid(2).getAmount() == gasFull && be.itemCount(0) == coal - 1 && be.fluid(1).getAmount() == steam - BATCH_STEAM,
            "Freeing one batch of space restarts production");
        h.succeed();
    }


    @GameTest(template = "test_fractionation", timeoutTicks = 6000)
    public static void pipedGasSuperheatsABlazeBurner(GameTestHelper h) {
        var gasifier = build(h);
        h.assertTrue(gasifier.rebuild(), "Gasifier forms");
        // Charcoal has no sulfur, so its gas does not corrode the copper pump.
        charge(h, new ItemStack(Items.CHARCOAL, 2), FluidForm.STEAM.stack(2 * BATCH_STEAM));
        burner(h, BlazeBurnerBlock.HeatLevel.SMOULDERING);
        h.assertTrue(BlazeBurnerBlock.tryInsert(h.getBlockState(BASE.below()), h.getLevel(), h.absolutePos(BASE.below()),
            Items.COAL.getDefaultInstance(), false, false, false).getResult().consumesAction(), "The furnace's own burner lights with coal");
        var elbow = OUTLET.above();
        var pump = elbow.east();
        var fed = pump.east(2);
        h.setBlock(fed, AllBlocks.BLAZE_BURNER.getDefaultState().setValue(BlazeBurnerBlock.HEAT_LEVEL, BlazeBurnerBlock.HeatLevel.SMOULDERING));
        // The gas rides with 100 kg of steam to each 500 mB of fuel, a volume a pump at full speed carries to the burner in time.
        h.setBlock(elbow, CETransport.STAINLESS_PIPE.get().defaultBlockState().setValue(FluidPipeBlock.DOWN, true).setValue(FluidPipeBlock.EAST, true));
        h.setBlock(pump.east(), CETransport.STAINLESS_PIPE.get().defaultBlockState().setValue(FluidPipeBlock.WEST, true).setValue(FluidPipeBlock.EAST, true));
        h.setBlock(pump, AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(PumpBlock.FACING, Direction.EAST));
        var cog = pump.south();
        h.setBlock(cog, AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        h.setBlock(cog.west(), AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
        ((CreativeMotorBlockEntity) h.getBlockEntity(cog.west())).generatedSpeed.setValue(256);
        h.assertTrue(fluid(h, fed, Direction.DOWN) != null && fluid(h, fed, Direction.UP) == null,
            "The burner takes the gas through its sides and its bottom, but not its top");
        h.succeedWhen(() -> {
            h.assertTrue(gasifier.fluid(2).isEmpty() && gasifier.itemCount(0) == 0, "Both batches left the furnace: gas=" + gasifier.fluid(2).getAmount() + " " + gasifier.status());
            h.assertTrue(h.getBlockState(fed).getValue(BlazeBurnerBlock.HEAT_LEVEL) == BlazeBurnerBlock.HeatLevel.SEETHING,
                "1000 mB of fuel gas pumped through a stainless pipe superheats the burner: " + h.getBlockState(fed).getValue(BlazeBurnerBlock.HEAT_LEVEL));
        });
    }

    private static void saveTank(GameTestHelper h, CompoundTag saved, int index, FluidStack contents) {
        var tank = new FluidTank(contents.getAmount());
        tank.setFluid(contents);
        saved.put("Tank" + index, tank.writeToNBT(h.getLevel().registryAccess(), new CompoundTag()));
    }

    @GameTest(template = "test_petrochemical")
    public static void preservedControllerAndLegacyRecovery(GameTestHelper h) {
        var be = build(h);
        h.assertTrue(be.rebuild(), "Gasifier forms");
        charge(h, 1, FluidForm.STEAM.stack(BATCH_STEAM));
        var lookup = h.getLevel().registryAccess();
        var saved = be.saveWithoutMetadata(lookup);
        var data = saved.getCompound("Gasifier");
        saveTank(h, data, 0, new FluidStack(CEFluids.OXYGEN_GAS.get(), 900));
        var legacy = new CompoundTag();
        legacy.putString("id", CreateKombinat.MOD_ID + ":water_gas");
        legacy.putInt("amount", 2000);
        var oldTank = new CompoundTag();
        oldTank.put("Fluid", legacy);
        data.put("Tank2", oldTank);
        saveTank(h, data, 3, new FluidStack(Fluids.WATER, 300));
        saveTank(h, data, 4, FluidForm.WARM_WATER.stack(150));
        saveTank(h, data, 5, new FluidStack(Fluids.WATER, 50));
        be.invalidateStructure(false);
        be.loadWithComponents(saved, lookup);
        h.assertTrue(be.rebuild(), "Saved layout still forms");

        var pos = h.absolutePos(BASE);
        var inlet = fluid(h, INLET, Direction.NORTH);
        h.getLevel().destroyBlock(pos, true);
        var drops = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
            new net.minecraft.world.phys.AABB(pos).inflate(1));
        h.assertTrue(drops.size() == 1 && inlet.getTankCapacity(0) == 0, "Controller removal leaves one inventory carrier");
        var stack = drops.getFirst().getItem().copy();
        drops.getFirst().discard();
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.setItemInHand(hand, stack);
        var use = new net.minecraft.world.item.context.UseOnContext(player, hand,
            new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos), Direction.UP, pos, false));
        h.assertTrue(((net.minecraft.world.item.BlockItem) stack.getItem()).place(new net.minecraft.world.item.context.BlockPlaceContext(use)).consumesAction(),
            "The collected block can be placed normally");
        var restored = (GasifierBlockEntity) h.getBlockEntity(BASE);
        h.assertTrue(restored.rebuild(), "The reassembled bottom centre restores the controller");
        burner(h, BlazeBurnerBlock.HeatLevel.KINDLED);
        h.assertTrue(restored.itemCount(0) == 1 && restored.fluid(1).getAmount() == BATCH_STEAM,
            "Migration preserves the feed before the restored furnace starts");
        var oldGas = fluid(h, OUTLET, Direction.UP).drain(GAS_BUFFER, EXECUTE);
        h.assertTrue(net.createkombinat.mixture.MixtureHelper.isMixture(oldGas) && oldGas.getAmount() == 2000
            && net.createkombinat.mixture.MixtureHelper.extractContents(oldGas).amounts().equals(java.util.Map.of(
                CreateKombinat.location("carbon_monoxide"), 1000, CreateKombinat.location("hydrogen_gas"), 1000)), "Legacy product is recoverable");
        var oldOxidizer = fluid(h, INLET, Direction.NORTH).drain(8000, EXECUTE);
        h.assertTrue(oldOxidizer.is(CEFluids.OXYGEN_GAS.get()) && oldOxidizer.getAmount() == 900
            && fluid(h, INLET, Direction.NORTH).getTanks() == 1, "Emptying the legacy oxidizer exposes just the steam inlet");
        h.assertTrue(fluid(h, BASE.west(), Direction.WEST).drain(8000, EXECUTE).getAmount() == 300
            && fluid(h, BASE.east(), Direction.EAST).drain(8000, EXECUTE).getAmount() == 150
            && fluid(h, BASE.south(), Direction.SOUTH).drain(4000, EXECUTE).getAmount() == 50,
            "Saved coolants are recoverable");
        heatUp(h, restored);
        ticks(restored, 40);
        h.assertTrue(net.createkombinat.thermal.SteamCondensate.vapour(restored.fluid(2)) && restored.fluid(2).getAmount() == BATCH_GAS,
            "The migrated furnace makes the new gas when the old output is cleared");
        h.succeed();
    }
}

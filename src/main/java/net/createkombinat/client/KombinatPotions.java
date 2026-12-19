package net.createkombinat.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.logistics.funnel.FunnelBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import net.createkombinat.chemistry.ReactorModule;
import net.createkombinat.gametest.ReactorGameTests;
import net.createkombinat.registry.CEProcessFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * South area: three potion lines (swiftness, strength, fire resistance) and the stabilization of swiftness. Each line is a heated stirred tank fed
 * nether wart and its key item by hopper and water and ethanol by pump, a fractionating column that splits the extract into ethanol (piped back to the
 * ethanol tank), the potion and the strong potion, a tank per potion and a Create spout over a depot that fills glass bottles into a product chest.
 */
final class KombinatPotions implements KombinatPlaytestWorld.Section {
    private static final int Y = KombinatPlaytestWorld.Y;
    private static final int[] ROW = {45, 62, 78};
    private static final int VESSEL = 14, COLUMN = 34, TANK = 41, STARTER_ETHANOL = 4_000;
    private static final String[] EFFECT = {"swiftness", "strength", "fire_resistance"};
    private static final String[] LABEL = {"俊敏", "力", "耐火"};
    private static final Item[] KEY = {Items.SUGAR, Items.BLAZE_POWDER, Items.MAGMA_CREAM};
    private static final String[] EXTRACT_PROCESS = {"distill_swiftness_extract", "distill_strength_extract", "distill_fire_resistance_extract"};

    private PlaytestPlant plant;
    private ServerLevel level;
    private final List<BlockPos> waterTanks = new ArrayList<>(), ethanolTanks = new ArrayList<>(), vessels = new ArrayList<>(), inlets = new ArrayList<>();
    /** Product tank, product chest and expected potion contents of each bottled product. */
    private final List<Object[]> products = new ArrayList<>();
    private final int[] lastEthanol = new int[3];
    private int[] bottles = new int[7];

    public String name() { return "potions"; }

    public void build(ServerLevel lvl) {
        level = lvl;
        plant = new PlaytestPlant(level, Y);
        plant.straightRuns = true;
        plant.deferPumps = true;
        for (int i = 0; i < 3; i++) line(i);
        plant.driveAll();
        plant.pumpRoutes(List.of());
        plant.requireIsolated();
        plant.sign(new BlockPos(48, Y, 28), "【南区画】ポーション工場");
    }

    private static BlockPos at(int x, int y, int z) { return new BlockPos(x, Y + y, z); }

    private void line(int i) {
        int zc = ROW[i], z0 = zc - 5;
        var base = at(VESSEL, 0, zc - 1);
        vessel(base, true);
        vessels.add(base);
        // Feeds: water from a creative tank to the west ports, the ethanol tank (charged at the start, refilled by the column) beside it.
        var water = at(3, 0, zc - 1);
        plant.put(water, AllBlocks.CREATIVE_FLUID_TANK.getDefaultState());
        waterTanks.add(water);
        plant.route(Direction.EAST, water.east(), List.of(base.west()), Direction.EAST);
        var ethanol = at(3, 0, zc + 1);
        plant.put(ethanol, AllBlocks.FLUID_TANK.getDefaultState());
        plant.put(ethanol.above(), AllBlocks.FLUID_TANK.getDefaultState());
        ethanolTanks.add(ethanol);
        plant.route(Direction.EAST, ethanol.east(), List.of(base.offset(-1, 0, 2)), Direction.EAST);
        plant.sign(water.north(2), "水受入", 0);
        plant.sign(ethanol.south(2), "エタノール槽（受入＋回収）", 0);
        // Nether wart on one side, the key item on the other, each a chest over a hopper into the vessel.
        intake(base.offset(1, 0, -1), Direction.SOUTH, new ItemStack(Items.NETHER_WART, 8));
        intake(base.offset(1, 0, 3), Direction.NORTH, new ItemStack(KEY[i], 8));
        plant.sign(base.offset(-1, 0, -3), "ネザーウォート＋" + LABEL[i] + "の鍵素材");
        plant.sign(base.offset(1, 0, 5), LABEL[i] + "エキス反応槽", 0);

        // Extract to the column's feed.
        var column = plant.column(at(COLUMN, 0, z0), EXTRACT_PROCESS[i]);
        var feed = plant.inlet(column, EXTRACT_PROCESS[i]);
        inlets.add(feed);
        int xe = COLUMN + 4;
        plant.route(Direction.EAST, base.offset(3, 0, 1), List.of(at(xe, 0, zc), at(xe, 0, z0), new BlockPos(xe, feed.getY(), z0), feed), Direction.WEST);
        plant.sign(at(COLUMN + 1, 0, zc + 2), LABEL[i] + "エキス分留塔", 0);
        var cuts = plant.cuts(column, EXTRACT_PROCESS[i]);

        // Ethanol cut: north, west and down, then east into the ethanol tank.
        var e = cuts.get(0).pipe();
        plant.route(Direction.NORTH, e, List.of(e.north(2), new BlockPos(COLUMN - 2, e.getY(), e.getZ() - 2), new BlockPos(COLUMN - 2, Y, e.getZ() - 2), new BlockPos(1, Y, e.getZ() - 2), at(1, 0, zc + 1), at(2, 0, zc + 1)), Direction.EAST);
        plant.sign(at(0, 0, zc - 6), "回収エタノール→エタノール槽", 0);
        // The potion cuts: to a tank each, then through a spout over a depot to a product chest.
        for (int k = 1; k < cuts.size(); k++) {
            var cut = cuts.get(k).pipe();
            int z = k == 1 ? z0 - 3 : z0 - 8;
            // The potion comes down east of the column, the strong potion a few rows north, so the stacked cuts never cross.
            var way = k == 1 ? List.of(cut.north(2), new BlockPos(COLUMN + 5, cut.getY(), z0 - 3), new BlockPos(COLUMN + 5, Y, z), new BlockPos(TANK + 2, Y, z))
                : List.of(cut.north(z0 - 1 - z), new BlockPos(cut.getX(), Y, z), new BlockPos(TANK + 2, Y, z));
            plant.route(Direction.NORTH, cut, way, Direction.EAST);
            var tank = spoutStation(new BlockPos(TANK + 2, Y, z), (k == 1 ? "" : "強化") + LABEL[i] + "ポーション槽", products.size(),
                (k == 1 ? "" : "strong_") + EFFECT[i]);
            if (i == 0 && k == 1) stabilizer(tank, zc);
        }
    }

    /** Tank at the end of a potion line, a pump line to a spout over a depot, and the chest the filled bottles go to. */
    private BlockPos spoutStation(BlockPos last, String label, int index, String potion) {
        plant.store(last, Direction.EAST, label, PlaytestPlant.Kind.LIQUID);
        var tank = last.east();
        int z = last.getZ();
        var spout = new BlockPos(tank.getX() + 8, Y + 4, z);
        plant.route(Direction.EAST, tank.east(), List.of(new BlockPos(tank.getX() + 5, Y, z), new BlockPos(tank.getX() + 5, Y + 4, z), spout.west()), Direction.EAST);
        bottling(spout, index, potion, tank);
        return tank;
    }

    /** The spout, the depot under it fed empty bottles by a hopper from a chest, and a filtered funnel that moves the filled potion to the product chest. */
    private void bottling(BlockPos spout, int index, String potion, BlockPos tank) {
        plant.put(spout, AllBlocks.SPOUT.getDefaultState());
        var depot = spout.below(2);
        plant.support(depot);
        plant.put(depot, AllBlocks.DEPOT.getDefaultState());
        intake(depot.south(), Direction.NORTH, new ItemStack(Items.GLASS_BOTTLE, 2));
        var funnel = depot.east();
        plant.put(funnel, AllBlocks.BRASS_FUNNEL.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST).setValue(FunnelBlock.EXTRACTING, true));
        ((SmartBlockEntity) level.getBlockEntity(funnel)).getBehaviour(FilteringBehaviour.TYPE).setFilter(bottle(potion));
        // The funnel drops what it takes into the hopper under it, which fills the chest on the floor.
        plant.put(funnel.below(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        var chest = funnel.atY(Y);
        plant.put(chest, Blocks.CHEST.defaultBlockState());
        plant.sign(chest.atY(Y).south(), "製品チェスト", 0);
        plant.sign(spout.atY(Y).north(), "ボトル充填", 0);
        products.add(new Object[] {tank, chest, potion, index});
    }

    private void stabilizer(BlockPos potionTank, int zc) {
        var base = at(VESSEL + 46, 0, zc - 1);
        vessel(base, false);
        vessels.add(base);
        // The tank's own sign stood where the stabilizer's line leaves; it moves to the other side.
        level.removeBlock(potionTank.south(), false);
        plant.sign(potionTank.north(), "俊敏ポーション槽（→安定化へ分岐）", 8);
        plant.route(Direction.SOUTH, potionTank.south(), List.of(new BlockPos(potionTank.getX(), Y, zc), new BlockPos(base.getX() - 1, Y, zc)), Direction.EAST);
        intake(base.offset(1, 0, -1), Direction.SOUTH, new ItemStack(Items.REDSTONE, 8));
        plant.sign(base.offset(-1, 0, -3), "レッドストーン安定化槽", 0);
        var out = base.offset(3, 0, 1);
        plant.route(Direction.EAST, out, List.of(out.east(2)), Direction.EAST);
        var last = out.east(2);
        spoutStation(last, "長時間俊敏ポーション槽", products.size(), "long_swiftness");
    }

    /** A 3x3 stirred vessel: a creative motor on the roof turns its stirrer through a cog, and a creative blaze burner under a corner heats it. */
    private void vessel(BlockPos base, boolean heated) {
        ReactorGameTests.assemble(level, base, ReactorModule.STIRRED, 1);
        var owner = ((net.createkombinat.block.entity.StirredTankBlockEntity) level.getBlockEntity(base)).getControllerBE();
        var cog = base.offset(1, owner.getHeight(), 0);
        plant.put(cog, AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        plant.motor(cog.above(), Direction.DOWN, 128);
        if (heated) plant.burner(base.below(), BlazeBurnerBlock.HeatLevel.KINDLED);
    }

    /** The filled bottle of a potion, which the funnel's filter matches with its components. */
    private static ItemStack bottle(String potion) {
        var stack = new ItemStack(Items.POTION);
        stack.set(DataComponents.POTION_CONTENTS, new PotionContents(BuiltInRegistries.POTION.getHolder(ResourceLocation.withDefaultNamespace(potion)).orElseThrow()));
        return stack;
    }

    /** A chest over a hopper that pushes into the block it faces. */
    private void intake(BlockPos hopper, Direction into, ItemStack stack) {
        plant.put(hopper, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, into));
        plant.put(hopper.above(), Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity) level.getBlockEntity(hopper.above())).setItem(0, stack);
    }

    public void tick(ServerLevel lvl, long ticks) {
        if (ticks == 5) {
            var alcohol = BuiltInRegistries.FLUID.get(ResourceLocation.parse("createdieselgenerators:ethanol"));
            for (var tank : waterTanks) plant.supply(tank, new FluidStack(Fluids.WATER, 1_000));
            for (var tank : ethanolTanks) fluidAt(tank, Direction.EAST).fill(new FluidStack(alcohol, STARTER_ETHANOL), IFluidHandler.FluidAction.EXECUTE);
        }
        if (ticks < 10) return;
        for (int i = 0; i < 3; i++) {
            int held = held(ethanolTanks.get(i), null);
            if (held > lastEthanol[i] && lastEthanol[i] > 0) KombinatPlaytestWorld.mark("ethanolRecycled" + EFFECT[i]);
            lastEthanol[i] = held;
            if (holds(inlets.get(i).west(), Direction.EAST, extract(i))) KombinatPlaytestWorld.mark(EFFECT[i] + "Extract");
        }
        for (var product : products) {
            var tank = (BlockPos) product[0];
            String potion = (String) product[2];
            if (potionFluid(tank, potion)) KombinatPlaytestWorld.mark(potion + "Fluid");
        }
        if (done()) plant.requireNoWear();
    }

    private Map<String, Integer> bottleReport() {
        var report = new LinkedHashMap<String, Integer>();
        for (var product : products) report.put((String) product[2], bottles[(int) product[3]]);
        return report;
    }

    private Fluid extract(int i) {
        return switch (i) {
            case 0 -> CEProcessFluids.SWIFTNESS_EXTRACT.get();
            case 1 -> CEProcessFluids.STRENGTH_EXTRACT.get();
            default -> CEProcessFluids.FIRE_RESISTANCE_EXTRACT.get();
        };
    }

    private IFluidHandler fluidAt(BlockPos pos, Direction face) {
        return level.getCapability(Capabilities.FluidHandler.BLOCK, pos, face);
    }

    private int held(BlockPos pos, Direction face) {
        var handler = fluidAt(pos, face);
        int total = 0;
        for (int t = 0; handler != null && t < handler.getTanks(); t++) total += handler.getFluidInTank(t).getAmount();
        return total;
    }

    private boolean holds(BlockPos pos, Direction face, Fluid fluid) {
        var handler = fluidAt(pos, face);
        for (int t = 0; handler != null && t < handler.getTanks(); t++) if (handler.getFluidInTank(t).is(fluid)) return true;
        return false;
    }

    private boolean potionFluid(BlockPos tank, String potion) {
        var handler = fluidAt(tank, Direction.WEST);
        for (int t = 0; handler != null && t < handler.getTanks(); t++) {
            var contents = handler.getFluidInTank(t).get(DataComponents.POTION_CONTENTS);
            if (contents != null && contents.potion().isPresent() && contents.potion().get().is(ResourceLocation.withDefaultNamespace(potion))) return true;
        }
        return false;
    }

    private int count(BlockPos chest, String potion) {
        int total = 0;
        if (level.getBlockEntity(chest) instanceof ChestBlockEntity box)
            for (int slot = 0; slot < box.getContainerSize(); slot++) {
                var stack = box.getItem(slot);
                PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
                if (stack.is(Items.POTION) && contents != null && contents.potion().isPresent() && contents.potion().get().is(ResourceLocation.withDefaultNamespace(potion))) total += stack.getCount();
            }
        return total;
    }

    public boolean done() {
        if (products.isEmpty()) return false;
        boolean all = true;
        for (var product : products) {
            bottles[(int) product[3]] = count((BlockPos) product[1], (String) product[2]);
            if (bottles[(int) product[3]] > 0) KombinatPlaytestWorld.mark(product[2] + "Bottle");
            all &= bottles[(int) product[3]] > 0;
        }
        KombinatPlaytestWorld.REPORT.put("potionBottles", bottleReport());
        return all;
    }

    public double[] view() { return new double[] {36, 26, 95, 36, 0, 55}; }
}

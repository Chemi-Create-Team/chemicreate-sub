package net.createkombinat.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.ElectrodeHeadBlockEntity;
import net.createkombinat.block.entity.ElectrolysisControllerBlockEntity;
import net.createkombinat.registry.CEElectrolysis;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.createkombinat.registry.CEChlorAlkali;
import net.createkombinat.narrow.NarrowBE;
import net.createkombinat.narrow.NarrowBlock;
import net.createkombinat.narrow.NarrowRegistry;
import net.createmod.ponder.api.PonderPalette;
import net.minecraft.world.phys.Vec3;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.ponder.WireConnectionInstructions;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.neoforged.neoforge.fluids.FluidStack;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

public final class ElectrolysisCellPonderScenes {
    private static final String LANG = "ponder." + CreateKombinat.MOD_ID + ".electrolysis_cell.";
    private ElectrolysisCellPonderScenes() { }

    private static final BlockPos CELL = new BlockPos(3, 1, 2);
    private static final BlockPos HEAD = CELL.above(2);
    private static final BlockPos POWER = CELL.south(2).east();
    private static final BlockPos TANK = CELL.west(3);

    public static void cells(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = setup(builder, util, false, false);
        scene.overlay().showControls(util.vector().topOf(HEAD), Pointing.DOWN, 50).rightClick();
        scene.world().modifyBlockEntity(HEAD, ElectrolysisControllerBlockEntity.class, be -> {
            be.ponderVisual(true);
            be.setRunning(false);
        });
        caption(scene, HEAD, "controls");
        scene.markAsFinished();
    }

    static CreateSceneBuilder setup(SceneBuilder builder, SceneBuildingUtil util, boolean compact, boolean copper) {
        var scene = new CreateSceneBuilder(builder);
        if (copper) scene.title("electrowinning", PonderText.title("ponder.create_kombinat.electrowinning.title", "Electrowinning"));
        else scene.title(compact ? "cell_outlets" : "electrolysis_cell",
            PonderText.title(LANG + (compact ? "ports_title" : "title"), "Electrolysis"));
        scene.configureBasePlate(0, 0, 5);
        PonderText.startYaw(scene, 160);
        scene.showBasePlate();
        scene.idle(8);
        scene.world().showSection(util.select().position(CELL), Direction.DOWN);
        scene.idle(12);
        if (!compact) scene.overlay().showControls(util.vector().topOf(CELL), Pointing.DOWN, 30)
            .rightClick().withItem(CEElectrolysis.HEAD.toStack());
        scene.world().showSection(util.select().position(HEAD), Direction.DOWN);
        if (!compact) caption(scene, HEAD, "shape");
        if (!compact) scene.overlay().showControls(util.vector().topOf(HEAD), Pointing.DOWN, 55)
            .rightClick().withItem(CEElectrolysis.ELECTRODE_PLATE.toStack());
        scene.world().modifyBlockEntity(HEAD, ElectrodeHeadBlockEntity.class,
            be -> be.electrodes.insertItem(0, CEElectrolysis.ELECTRODE_PLATE.toStack(copper ? 1 : 4), false));
        if (!compact) caption(scene, HEAD, "plates");
        scene.world().showSection(util.select().position(TANK), Direction.DOWN);
        var feed = copper ? net.createkombinat.registry.CEMetals.COPPER_SULFATE_SOLUTION.get() : CEChlorAlkali.BRINE.get();
        fill(scene, feed, 8000);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(TANK.east(), CELL.west()), Direction.WEST);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(TANK.south(), TANK.south().east()), Direction.DOWN);
        scene.world().setKineticSpeed(util.select().fromTo(TANK.south(), TANK.south().east()), -32);
        scene.world().setKineticSpeed(util.select().position(TANK.east()), 32);
        PonderText.arrow(scene, util.vector().topOf(TANK), util.vector().topOf(CELL), PonderPalette.INPUT);
        for (int i = 1; i <= (copper ? 2 : 8); i++) {
            fill(scene, feed, 8000 - i * 500);
            scene.world().modifyBlockEntity(HEAD, ElectrolysisControllerBlockEntity.class, be -> {
                be.validate();
                be.cells().getFirst().port(Direction.WEST).fill(new FluidStack(feed, 500), EXECUTE);
            });
            scene.idle(3);
        }
        if (copper) PonderText.caption(scene, Vec3.atCenterOf(CELL), "ponder.create_kombinat.electrowinning.feed", 100);
        else if (!compact) caption(scene, CELL, "supply");
        scene.world().showSection(util.select().position(POWER), Direction.DOWN);
        scene.idle(12);
        var wires = new WireConnectionInstructions(scene);
        var spool = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("electroenergetics", "copper_wire_spool"));
        for (int node = 0; node < 2; node++) {
            if (!compact) scene.overlay().showControls(terminal(node), Pointing.DOWN, 20).rightClick().withItem(new ItemStack(spool));
            wires.createConnection(new InWorldNode(node, POWER), new InWorldNode(node, HEAD));
            scene.idle(22);
        }
        if (!compact) caption(scene, HEAD, "connect");
        scene.overlay().showControls(util.vector().centerOf(HEAD), Pointing.DOWN, 36).rightClick();
        scene.world().modifyBlockEntity(HEAD, ElectrolysisControllerBlockEntity.class, be -> {
            be.polarity(400);
            be.setRunning(true);
            be.ponderVisual(false);
        });
        scene.idle(22);
        if (!compact) caption(scene, HEAD, "run");
        return scene;
    }

    private static void fill(CreateSceneBuilder scene, net.minecraft.world.level.material.Fluid feed, int amount) {
        scene.world().modifyBlockEntity(TANK, FluidTankBlockEntity.class,
            be -> be.getTankInventory().setFluid(new FluidStack(feed, amount)));
    }

    private static Vec3 terminal(int node) {
        return Vec3.atLowerCornerOf(HEAD).add((-1 + 18 * node) / 16d, .5, .5);
    }

    public static void outlets(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = setup(builder, util, true, false);
        var front = CELL.north();
        for (int lane : new int[]{2, 3, 0}) {
            if (lane == 2) pipes(scene, util, front, 2);
            else addLane(scene, util, front, lane);
            if (lane == 2) scene.world().showSection(util.select().position(front), Direction.NORTH);
            scene.idle(14);
            if (lane > 0) scene.overlay().chaseBoundingBoxOutline(PonderPalette.INPUT, "terminal",
                new net.minecraft.world.phys.AABB(terminal(lane - 2), terminal(lane - 2)).inflate(.16), 90);
            Vec3 end = Vec3.atLowerCornerOf(front).add(lane == 3 ? .75 : .25, lane == 0 ? .25 : .75, 0);
            PonderText.arrow(scene, end.add(0, 0, 1), end.add(0, 0, -.25), PonderPalette.OUTPUT);
            PonderText.caption(scene, end, LANG + (lane == 2 ? "plus" : lane == 3 ? "minus" : "liquid"), 90, PonderPalette.OUTPUT);
        }
        caption(scene, CELL, "blocked");
        scene.markAsFinished();
    }

    private static void caption(CreateSceneBuilder scene, BlockPos pos, String key) {
        PonderText.caption(scene, Vec3.atCenterOf(pos), LANG + key, 90);
    }

    static void pipes(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos front, int... lanes) {
        scene.world().setBlock(front, NarrowRegistry.BLOCK.get().defaultBlockState().setValue(NarrowBlock.AXIS, Direction.Axis.Z), false);
        for (int lane : lanes) addLane(scene, util, front, lane);
    }

    private static void addLane(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos front, int lane) {
        scene.world().modifyBlockEntityNBT(util.select().position(front), NarrowBE.class, tag -> {
            for (int corner : new int[]{lane, lane + 4})
                tag.put("Lane" + corner, NarrowPonderScenes.lane(corner, Direction.Axis.Z, false));
        });
    }
}

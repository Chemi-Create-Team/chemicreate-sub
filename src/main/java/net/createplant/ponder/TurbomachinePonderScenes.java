package net.createplant.ponder;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Placing, driving and feeding the 3x3x3 centrifugal gas compressor and expansion turbine. */
public final class TurbomachinePonderScenes {
    private static final String COMPRESSOR = "ponder.create_refinery_n_reactors.centrifugal_compressor.";
    private static final String TURBINE = "ponder.create_refinery_n_reactors.expansion_turbine.";

    private TurbomachinePonderScenes() { }

    public static void compressor(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("centrifugal_compressor", PonderText.title(COMPRESSOR + "title", "Centrifugal gas compressor"));
        scene.configureBasePlate(0, 0, 11);
        scene.scaleSceneView(.9f);
        scene.showBasePlate();
        var centre = util.grid().at(5, 2, 5);
        var machine = util.select().fromTo(4, 1, 4, 6, 3, 6);
        var eye = util.grid().at(5, 2, 4);
        var shaftCell = util.grid().at(5, 2, 6);
        var discharge = util.grid().at(6, 3, 4);
        var shaft = util.select().fromTo(5, 2, 7, 5, 2, 8);
        var inlet = util.select().position(5, 2, 3);
        var nozzle = util.grid().at(4, 3, 4);
        var nozzlePump = util.grid().at(4, 4, 4);
        var dischargePump = util.select().position(6, 4, 4);
        scene.idle(10);

        scene.world().showSection(machine, Direction.DOWN);
        scene.overlay().showOutline(PonderPalette.WHITE, "machine", machine, 100);
        text(scene, util, COMPRESSOR, centre, 130, "machine");

        scene.world().showSection(inlet, Direction.SOUTH);
        scene.overlay().showOutline(PonderPalette.INPUT, "eye", util.select().position(eye), 100);
        text(scene, util, COMPRESSOR, eye.north(), 120, "eye");

        scene.world().showSection(shaft, Direction.DOWN);
        scene.overlay().showOutline(PonderPalette.BLUE, "shaft", shaft, 100);
        text(scene, util, COMPRESSOR, shaftCell.south(), 130, "shaft");

        scene.world().setBlock(nozzlePump, AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(DirectionalKineticBlock.FACING, Direction.DOWN), false);
        scene.world().showSection(util.select().position(nozzlePump), Direction.DOWN);
        scene.overlay().showOutline(PonderPalette.INPUT, "nozzle", util.select().position(nozzle), 100);
        text(scene, util, COMPRESSOR, nozzle, 160, "nozzle");

        scene.world().showSection(dischargePump, Direction.DOWN);
        scene.overlay().showOutline(PonderPalette.OUTPUT, "discharge", util.select().position(discharge), 100);
        text(scene, util, COMPRESSOR, discharge, 130, "discharge");

        scene.world().setKineticSpeed(util.select().everywhere(), 64);
        text(scene, util, COMPRESSOR, centre, 100, "ratio");
        scene.world().setKineticSpeed(util.select().everywhere(), 128);
        scene.idle(60);

        scene.overlay().showControls(util.vector().topOf(centre.above()), Pointing.DOWN, 40).withItem(AllItems.GOGGLES.asStack());
        text(scene, util, COMPRESSOR, centre, 130, "setting");
        scene.overlay().showControls(util.vector().topOf(centre.above()), Pointing.DOWN, 40).rightClick().whileSneaking().withItem(AllItems.WRENCH.asStack());
        text(scene, util, COMPRESSOR, centre, 110, "remove");
        scene.markAsFinished();
    }

    public static void turbine(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("expansion_turbine", PonderText.title(TURBINE + "title", "Expansion turbine"));
        scene.configureBasePlate(0, 0, 11);
        scene.scaleSceneView(.9f);
        scene.showBasePlate();
        var centre = util.grid().at(5, 2, 5);
        var machine = util.select().fromTo(4, 1, 4, 6, 3, 6);
        var eye = util.grid().at(5, 2, 4);
        var shaftCell = util.grid().at(5, 2, 6);
        var inlet = util.grid().at(6, 3, 4);
        var shaft = util.select().fromTo(5, 2, 7, 5, 2, 8);
        var exhaustPump = util.select().position(5, 2, 3);
        var inletPump = util.select().position(6, 4, 4);
        scene.idle(10);

        scene.world().showSection(machine, Direction.DOWN);
        scene.overlay().showOutline(PonderPalette.WHITE, "machine", machine, 100);
        text(scene, util, TURBINE, centre, 130, "machine");

        scene.world().showSection(inletPump, Direction.DOWN);
        scene.overlay().showOutline(PonderPalette.INPUT, "inlet", util.select().position(inlet), 100);
        text(scene, util, TURBINE, inlet, 150, "inlet");

        scene.world().showSection(exhaustPump, Direction.SOUTH);
        scene.overlay().showOutline(PonderPalette.OUTPUT, "exhaust", util.select().position(eye), 100);
        text(scene, util, TURBINE, eye.north(), 120, "exhaust");

        scene.world().showSection(shaft, Direction.DOWN);
        scene.overlay().showOutline(PonderPalette.BLUE, "shaft", shaft, 100);
        text(scene, util, TURBINE, shaftCell.south(), 150, "shaft");

        scene.world().setKineticSpeed(util.select().everywhere(), 128);
        text(scene, util, TURBINE, centre, 130, "cooling");
        scene.overlay().showOutline(PonderPalette.BLUE, "power", shaft, 100);
        text(scene, util, TURBINE, shaftCell.south(), 110, "power");

        scene.overlay().showControls(util.vector().topOf(centre.above()), Pointing.DOWN, 40).withItem(AllItems.GOGGLES.asStack());
        text(scene, util, TURBINE, centre, 130, "setting");
        scene.overlay().showControls(util.vector().topOf(centre.above()), Pointing.DOWN, 40).rightClick().whileSneaking().withItem(AllItems.WRENCH.asStack());
        text(scene, util, TURBINE, centre, 110, "remove");
        scene.markAsFinished();
    }

    private static void text(CreateSceneBuilder scene, SceneBuildingUtil util, String lang, BlockPos target, int ticks, String key) {
        PonderText.caption(scene, util.vector().centerOf(target), lang + key, ticks);
    }
}

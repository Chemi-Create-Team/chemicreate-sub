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

/** Placing, driving and feeding the 3x3x3 centrifugal turbomachine, as a compressor or an expansion turbine. */
public final class TurbomachinePonderScenes {
    private static final String LANG = "ponder.create_refinery_n_reactors.centrifugal_turbomachine.";

    private TurbomachinePonderScenes() { }

    public static void compressor(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("centrifugal_turbomachine", PonderText.title(LANG + "title", "Centrifugal turbomachine"));
        scene.configureBasePlate(0, 0, 11);
        scene.scaleSceneView(.9f);
        scene.showBasePlate();
        var centre = util.grid().at(5, 2, 5);
        var machine = util.select().fromTo(4, 1, 4, 6, 3, 6);
        var frontEye = util.grid().at(5, 2, 4);
        var backEye = util.grid().at(5, 2, 6);
        var outlets = util.select().position(6, 3, 4).add(util.select().position(6, 3, 6));
        var shaft = util.select().fromTo(5, 2, 7, 5, 2, 8);
        var inlet = util.select().position(5, 2, 3);
        var nozzle = util.grid().at(4, 3, 4);
        var nozzlePump = util.grid().at(4, 4, 4);
        var pumps = util.select().position(6, 4, 4).add(util.select().position(6, 4, 6));
        scene.idle(10);

        scene.world().showSection(machine, Direction.DOWN);
        scene.overlay().showOutline(PonderPalette.WHITE, "machine", machine, 100);
        text(scene, util, centre, 110, "machine");

        scene.overlay().showOutline(PonderPalette.GREEN, "front_eye", util.select().position(frontEye), 100);
        scene.overlay().showOutline(PonderPalette.GREEN, "back_eye", util.select().position(backEye), 100);
        text(scene, util, frontEye, 120, "eyes");

        scene.world().showSection(shaft, Direction.DOWN);
        scene.overlay().showOutline(PonderPalette.BLUE, "shaft", shaft, 100);
        text(scene, util, backEye.south(), 130, "shaft");

        scene.world().showSection(inlet, Direction.SOUTH);
        scene.overlay().showOutline(PonderPalette.INPUT, "inlet", inlet, 80);
        text(scene, util, frontEye.north(), 120, "inlet");

        scene.world().setBlock(nozzlePump, AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(DirectionalKineticBlock.FACING, Direction.DOWN), false);
        scene.world().showSection(util.select().position(nozzlePump), Direction.DOWN);
        scene.overlay().showOutline(PonderPalette.INPUT, "nozzle", util.select().position(nozzle), 100);
        text(scene, util, nozzle, 160, "nozzle");

        scene.world().showSection(pumps, Direction.DOWN);
        scene.overlay().showOutline(PonderPalette.OUTPUT, "outlets", outlets, 80);
        text(scene, util, centre.east().above().north(), 130, "outlet");

        scene.world().setKineticSpeed(util.select().everywhere(), 64);
        text(scene, util, centre, 130, "running");

        scene.overlay().showOutline(PonderPalette.OUTPUT, "expander", outlets, 100);
        text(scene, util, centre.east().above().north(), 130, "expander");
        scene.overlay().showOutline(PonderPalette.BLUE, "expander_power", shaft, 100);
        text(scene, util, backEye.south(), 130, "expander_power");

        scene.overlay().showControls(util.vector().topOf(centre.above()), Pointing.DOWN, 40).withItem(AllItems.GOGGLES.asStack());
        text(scene, util, centre, 130, "setting");
        scene.overlay().showControls(util.vector().topOf(centre.above()), Pointing.DOWN, 40).rightClick().whileSneaking().withItem(AllItems.WRENCH.asStack());
        text(scene, util, centre, 110, "remove");
        scene.markAsFinished();
    }

    private static void text(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos target, int ticks, String key) {
        PonderText.caption(scene, util.vector().centerOf(target), LANG + key, ticks);
    }
}

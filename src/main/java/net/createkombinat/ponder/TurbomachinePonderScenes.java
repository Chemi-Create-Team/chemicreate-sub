package net.createkombinat.ponder;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Placing, driving and feeding the 3x3x1 centrifugal gas compressor and expansion turbine. */
public final class TurbomachinePonderScenes {
    private static final String COMPRESSOR = "ponder.create_kombinat.centrifugal_compressor.";
    private static final String TURBINE = "ponder.create_kombinat.centrifugal_expansion.";

    private TurbomachinePonderScenes() { }

    public static void compressor(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("centrifugal_compressor", PonderText.title(COMPRESSOR + "title", "Centrifugal gas compressor"));
        scene.configureBasePlate(3, 3, 5);
        scene.scaleSceneView(.78f);
        scene.showBasePlate();
        var centre = util.grid().at(5, 2, 5);
        var machine = util.select().fromTo(4, 1, 5, 6, 3, 5);
        var shaftCell = util.grid().at(5, 2, 6);
        var discharge = util.grid().at(6, 3, 5);
        var shaft = util.select().fromTo(5, 2, 6, 5, 2, 7);
        var inlet = util.select().position(5, 2, 4);
        var dischargePump = util.select().position(6, 4, 5);
        scene.idle(10);

        scene.world().showSection(machine, Direction.DOWN);
        scene.overlay().showOutline(PonderPalette.WHITE, "machine", machine, 100);
        text(scene, util, COMPRESSOR, centre, 130, "machine");

        scene.world().showSection(inlet, Direction.SOUTH);
        PonderText.arrow(scene, util.vector().centerOf(centre.north(2)), util.vector().centerOf(centre), net.createmod.ponder.api.PonderPalette.INPUT);
        scene.overlay().showOutline(PonderPalette.INPUT, "eye", util.select().position(centre), 100);
        text(scene, util, COMPRESSOR, centre.north(), 120, "eye");

        scene.world().showSection(shaft, Direction.DOWN);
        scene.overlay().showOutline(PonderPalette.BLUE, "shaft", shaft, 100);
        text(scene, util, COMPRESSOR, shaftCell.south(), 130, "shaft");

        var tee = util.grid().at(5, 2, 3);
        scene.world().setBlock(tee, pipe(Direction.WEST, Direction.EAST, Direction.SOUTH), false);
        scene.world().setBlock(tee.west(), pipe(Direction.WEST, Direction.EAST), false);
        scene.world().setBlock(tee.east(), pipe(Direction.WEST, Direction.EAST), false);
        scene.world().setBlock(tee.west(2), net.createkombinat.registry.CETransport.MATERIAL_PUMPS.getLast().get().defaultBlockState().setValue(DirectionalKineticBlock.FACING, Direction.EAST), false);
        scene.world().setBlock(tee.east(2), net.createkombinat.registry.CETransport.MATERIAL_PUMPS.getLast().get().defaultBlockState().setValue(DirectionalKineticBlock.FACING, Direction.WEST), false);
        scene.world().showSection(util.select().fromTo(tee.west(2), tee.east(2)), Direction.DOWN);
        scene.overlay().showOutline(PonderPalette.INPUT, "junction", util.select().position(tee), 100);
        text(scene, util, COMPRESSOR, tee, 170, "junction");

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
        scene.idle(16);scene.markAsFinished();
    }

    public static void turbine(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("centrifugal_expansion", PonderText.title(TURBINE + "title", "Centrifugal compressor: expansion and recovery"));
        scene.configureBasePlate(3, 3, 5);
        scene.scaleSceneView(.78f);
        scene.showBasePlate();
        var centre = util.grid().at(5, 2, 5);
        var machine = util.select().fromTo(4, 1, 5, 6, 3, 5);
        var shaftCell = util.grid().at(5, 2, 6);
        var inlet = util.grid().at(6, 3, 5);
        var shaft = util.select().fromTo(5, 2, 6, 5, 2, 7);
        var exhaustPump = util.select().position(5, 2, 4);
        var inletPump = util.select().position(6, 4, 5);
        scene.idle(10);

        scene.world().showSection(machine, Direction.DOWN);
        scene.overlay().showOutline(PonderPalette.WHITE, "machine", machine, 100);
        text(scene, util, TURBINE, centre, 130, "machine");

        scene.world().showSection(inletPump, Direction.DOWN);
        scene.overlay().showOutline(PonderPalette.INPUT, "inlet", util.select().position(inlet), 100);
        text(scene, util, TURBINE, inlet, 150, "inlet");

        scene.world().showSection(exhaustPump, Direction.SOUTH);
        PonderText.arrow(scene, util.vector().centerOf(centre), util.vector().centerOf(centre.north(2)), net.createmod.ponder.api.PonderPalette.OUTPUT);
        scene.overlay().showOutline(PonderPalette.OUTPUT, "exhaust", util.select().position(centre), 100);
        text(scene, util, TURBINE, centre.north(), 120, "exhaust");

        scene.world().showSection(shaft, Direction.DOWN);
        scene.overlay().showOutline(PonderPalette.BLUE, "shaft", shaft, 100);
        scene.world().setKineticSpeed(util.select().everywhere(), 128);
        text(scene, util, TURBINE, shaftCell.south(), 150, "shaft");
        text(scene, util, TURBINE, centre, 130, "cooling");
        scene.overlay().showOutline(PonderPalette.BLUE, "power", shaft, 100);
        text(scene, util, TURBINE, shaftCell.south(), 110, "power");

        scene.overlay().showControls(util.vector().topOf(centre.above()), Pointing.DOWN, 40).withItem(AllItems.GOGGLES.asStack());
        text(scene, util, TURBINE, centre, 130, "setting");
        scene.overlay().showControls(util.vector().topOf(centre.above()), Pointing.DOWN, 40).rightClick().whileSneaking().withItem(AllItems.WRENCH.asStack());
        text(scene, util, TURBINE, centre, 110, "remove");
        scene.idle(16);scene.markAsFinished();
    }

    private static net.minecraft.world.level.block.state.BlockState pipe(Direction... open) {
        var state = net.createkombinat.registry.CETransport.STAINLESS_PIPE.get().defaultBlockState();
        for (Direction side : Direction.values()) state = state.setValue(FluidPipeBlock.PROPERTY_BY_DIRECTION.get(side), java.util.List.of(open).contains(side));
        return state;
    }

    private static void text(CreateSceneBuilder scene, SceneBuildingUtil util, String lang, BlockPos target, int ticks, String key) {
        PonderText.caption(scene, util.vector().centerOf(target), lang + key, ticks);
    }
}

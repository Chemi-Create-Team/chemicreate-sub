package net.createkombinat.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** A four-high stack: warm feed in at the top front, cooled feed out at the bottom front; cold return A (left) and B (right) enter at the bottom and leave warm at the top. */
public final class PlateFinHeatExchangerPonderScenes {
    private static final String LANG = "ponder.create_kombinat.plate_fin_heat_exchanger.";
    private PlateFinHeatExchangerPonderScenes() { }

    public static void exchanger(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("plate_fin_heat_exchanger", PonderText.title(LANG + "title", "Plate-Fin Heat Exchanger"));
        scene.configureBasePlate(0, 0, 7);
        scene.scaleSceneView(.8f);
        scene.showBasePlate();
        Direction facing = Direction.NORTH;
        BlockPos bottom = util.grid().at(3, 1, 3), top = util.grid().at(3, 4, 3);
        scene.world().showSection(util.select().fromTo(bottom, top), Direction.DOWN);
        scene.idle(10);
        text(scene, top, 110, "stack");
        scene.overlay().showOutline(PonderPalette.RED, "feed_in", util.select().position(top), 90);
        text(scene, top.relative(facing), 110, "feed_in");
        scene.overlay().showOutline(PonderPalette.OUTPUT, "feed_out", util.select().position(bottom), 90);
        text(scene, bottom.relative(facing), 110, "feed_out");
        scene.overlay().showOutline(PonderPalette.BLUE, "returns_in", util.select().position(bottom), 90);
        text(scene, bottom.relative(facing.getClockWise()), 110, "returns_in");
        scene.overlay().showOutline(PonderPalette.OUTPUT, "returns_out", util.select().position(top), 90);
        text(scene, top.relative(facing.getCounterClockWise()), 110, "returns_out");
        text(scene, top.above(), 120, "approach");
        scene.overlay().showOutline(PonderPalette.WHITE, "frost", util.select().fromTo(bottom, top), 90);
        text(scene, bottom, 120, "frost");
        scene.idle(60);
        PonderText.lookAround(scene, 90);scene.markAsFinished();
    }

    private static void text(CreateSceneBuilder scene, BlockPos target, int ticks, String key) {
        PonderText.caption(scene, Vec3.atCenterOf(target), LANG + key, ticks);
    }
}

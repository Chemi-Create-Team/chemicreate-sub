package net.createkombinat.ponder;

import com.simibubi.create.AllItems;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createkombinat.registry.CEReactor;
import net.createkombinat.registry.CEChlorAlkali;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** The absorption tower: gas in and liquid out at the bottom storey's flat sides, spent gas out at the top storey's flat sides and water in at the top of its centre. */
public final class AbsorptionTowerPonderScenes {
    private static final String LARGE = "ponder.create_kombinat.large_absorption_tower.";

    private AbsorptionTowerPonderScenes() { }

    public static void ladder(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        String key = "ponder.create_kombinat.industrial_ladder.";
        scene.title("industrial_ladder", PonderText.title(key + "title", "Industrial Ladder"));
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        PonderText.build(scene, util, 2, 1, 2, 2, 3, 2, Direction.DOWN);
        var wall = util.grid().at(2, 1, 2);
        scene.overlay().showControls(util.vector().blockSurface(wall, Direction.NORTH), Pointing.DOWN, 35)
            .rightClick().withItem(CEReactor.INDUSTRIAL_LADDER.asItem().getDefaultInstance());
        scene.idle(20);
        PonderText.build(scene, util, 2, 1, 1, 2, 1, 1, Direction.SOUTH);
        caption(scene, util, key, wall.north(), "place");
        for (int y = 2; y <= 3; y++) {
            PonderText.build(scene, util, 2, y, 1, 2, y, 1, Direction.SOUTH);
            scene.idle(8);
        }
        caption(scene, util, key, wall.north().above(2), "climb");
    }

    /** Four 3 × 3 octagonal storeys, stacked by clicking the deck. */
    public static void large(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("large_absorption_tower", PonderText.title(LARGE + "title", "Large absorption tower"));
        scene.configureBasePlate(0, 0, 11);scene.scaleSceneView(.54f);scene.setSceneOffsetY(-2);scene.showBasePlate();
        PonderText.startYaw(scene, -150);
        BlockPos bottom = util.grid().at(5, 1, 5), top = bottom.above(3);
        PonderText.build(scene, util, 4, 1, 4, 6, 1, 6, Direction.DOWN);
        caption(scene, util, LARGE, bottom, "storey");
        scene.overlay().showControls(util.vector().topOf(bottom.east()), Pointing.DOWN, 40).rightClick().withItem(CEReactor.LARGE_ABSORPTION_TOWER.asItem().getDefaultInstance());
        scene.idle(10);
        PonderText.build(scene, util, 4, 2, 4, 6, 4, 6, Direction.DOWN);
        caption(scene, util, LARGE, bottom.above(2), "same");
        PonderText.build(scene, util, 7, 1, 5, 9, 1, 5, Direction.WEST);
        PonderText.build(scene, util, 7, 2, 5, 9, 2, 5, Direction.WEST);
        PonderText.build(scene, util, 7, 4, 5, 9, 4, 5, Direction.WEST);
        PonderText.build(scene, util, 5, 5, 5, 5, 7, 5, Direction.DOWN);
        caption(scene, util, LARGE, util.grid().at(6, 2, 5), "ring");
        scene.overlay().showControls(util.vector().topOf(top), Pointing.DOWN, 50).withItem(AllItems.GOGGLES.asStack());
        caption(scene, util, LARGE, top, "observe");
        PonderText.arrow(scene, util.vector().centerOf(bottom), util.vector().centerOf(top), net.createmod.ponder.api.PonderPalette.OUTPUT);
        caption(scene, util, LARGE, top, "cooling");
        var wash = new net.neoforged.neoforge.fluids.FluidStack(CEChlorAlkali.CAUSTIC_SODA.get(), 1000);
        scene.overlay().showControls(util.vector().topOf(top), Pointing.DOWN, 50).withItem(wash.getFluidType().getBucket(wash));
        PonderText.arrow(scene, util.vector().centerOf(top), util.vector().centerOf(bottom), net.createmod.ponder.api.PonderPalette.INPUT);
        caption(scene, util, LARGE, top, "wash");
        caption(scene, util, LARGE, bottom, "recover");
        scene.overlay().showControls(util.vector().centerOf(bottom), Pointing.RIGHT, 90)
            .withItem(net.createkombinat.registry.CEProcessFluids.CARBON_MONOXIDE.get().getBucket().getDefaultInstance());
        PonderText.arrow(scene, util.vector().centerOf(bottom), util.vector().centerOf(top), net.createmod.ponder.api.PonderPalette.OUTPUT);
        caption(scene, util, LARGE, top, "syngas");
        caption(scene, util, LARGE, top, "acid_gas");
        scene.idle(16);scene.markAsFinished();
    }

    private static void caption(CreateSceneBuilder scene, SceneBuildingUtil util, String lang, BlockPos target, String key) {
        PonderText.caption(scene, util.vector().centerOf(target), lang + key, 140);
    }
}

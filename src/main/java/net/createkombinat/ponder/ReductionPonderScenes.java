package net.createkombinat.ponder;

import net.createkombinat.block.ReductionFurnaceBlock;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.Direction;

public final class ReductionPonderScenes {
    private static final String LANG = "ponder.create_kombinat.reduction_furnace.";
    private ReductionPonderScenes() { }

    public static void furnace(SceneBuilder scene, SceneBuildingUtil util) {
        scene.title("reduction_furnace", PonderText.title(LANG + "title", "Reduction Furnace"));
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        var front = util.grid().at(2, 2, 1);
        var middle = front.south();
        scene.world().showSection(util.select().fromTo(front, front.south(2)), Direction.DOWN);
        scene.world().showSection(util.select().position(middle.below()), Direction.UP);
        PonderText.caption(scene, util.vector().centerOf(middle.below()), LANG + "place", 100);
        scene.world().showSection(util.select().position(middle.west()), Direction.EAST);
        scene.world().showSection(util.select().position(middle.south().east()), Direction.WEST);
        PonderText.caption(scene, util.vector().centerOf(middle), LANG + "feed", 120);
        scene.idle(40);
        scene.overlay().showControls(util.vector().centerOf(front), Pointing.RIGHT, 40).rightClick();
        scene.world().modifyBlock(front, state -> state.setValue(ReductionFurnaceBlock.OPEN, true), false);
        scene.world().showSection(util.select().position(front.north()), Direction.SOUTH);
        PonderText.caption(scene, util.vector().centerOf(front), LANG + "output", 140);
        scene.markAsFinished();
    }
}

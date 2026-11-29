package net.createplant.ponder;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

public final class PlantSystemsPonderScenes {
    private PlantSystemsPonderScenes() { }
    public static CreateSceneBuilder begin(SceneBuilder builder, String id, int width, float scale) {
        var scene = new CreateSceneBuilder(builder);
        scene.title(id, PonderText.title("ponder.create_refinery_n_reactors." + id + ".title", id));
        scene.configureBasePlate(0, 0, width);scene.scaleSceneView(scale);scene.showBasePlate();scene.idle(10);
        return scene;
    }
    public static void text(CreateSceneBuilder scene, SceneBuildingUtil util, String id, String key, BlockPos at) {
        PonderText.caption(scene, util.vector().centerOf(at), "ponder.create_refinery_n_reactors." + id + "." + key, 130);
    }
    public static void tower(SceneBuilder builder, SceneBuildingUtil util) {
        String id = "natural_draft_tower";var scene = begin(builder, id, 27, .095f);scene.setSceneOffsetY(-14);
        BlockPos controller = new BlockPos(13, 2, 1);
        var tower = util.select().fromTo(1, 1, 1, 25, 36, 25).substract(util.select().position(controller));
        scene.world().setBlocks(tower, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), false);
        scene.world().showSection(util.select().position(controller), Direction.DOWN);scene.idle(10);
        text(scene, util, id, "preview", controller);
        scene.world().restoreBlocks(tower);
        PonderText.build(scene, util, 1, 1, 1, 25, 7, 25, Direction.DOWN);
        text(scene, util, id, "fill", new BlockPos(13, 4, 5));
        PonderText.build(scene, util, 1, 8, 1, 25, 36, 25, Direction.DOWN);
        text(scene, util, id, "size", new BlockPos(13, 27, 6));
        scene.overlay().showOutline(PonderPalette.INPUT, "hot", util.select().fromTo(4, 2, 1, 22, 2, 6), 130);
        text(scene, util, id, "water", new BlockPos(13, 2, 1));
        text(scene, util, id, "climate", new BlockPos(13, 36, 13));
        text(scene, util, id, "stop", new BlockPos(13, 2, 1));scene.markAsFinished();
    }
}

package net.createplant.ponder;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;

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
}

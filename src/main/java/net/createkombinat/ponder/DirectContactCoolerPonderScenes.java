package net.createkombinat.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createkombinat.block.DirectContactCoolerBlock;
import net.createkombinat.block.DirectContactCoolerBlock.Section;
import net.createkombinat.registry.CEProcessBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** A bottom, inlet, middle and top section stacked, with the gas and water ports that make a direct contact aftercooler. */
public final class DirectContactCoolerPonderScenes {
    private static final String LANG = "ponder.create_kombinat.direct_contact_cooler.";
    private DirectContactCoolerPonderScenes() { }

    public static void cooler(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("direct_contact_cooler", PonderText.title(LANG + "title", "Direct Contact Cooler"));
        scene.configureBasePlate(1, 1, 5);
        PonderText.startYaw(scene, 165);
        scene.scaleSceneView(.8f);
        scene.showBasePlate();
        BlockPos base = util.grid().at(3, 1, 3);
        PonderText.build(scene, util, 3, 1, 3, 3, 4, 3, Direction.DOWN);
        scene.idle(10);
        text(scene, base.above(2), 90, "stack");
        scene.overlay().showOutline(PonderPalette.GREEN, "gas_in", util.select().position(base.above(1)), 90);
        PonderText.arrow(scene, util.vector().centerOf(base.above().west()), util.vector().centerOf(base.above()), net.createmod.ponder.api.PonderPalette.INPUT);
        text(scene, base.above(1), 100, "gas_in");
        scene.overlay().showOutline(PonderPalette.BLUE, "water_in", util.select().position(base.above(3)), 90);
        PonderText.arrow(scene, util.vector().centerOf(base.above(3).east()), util.vector().centerOf(base.above(3)), net.createmod.ponder.api.PonderPalette.INPUT);
        text(scene, base.above(3), 100, "water_in");
        scene.overlay().showOutline(PonderPalette.OUTPUT, "gas_out", util.select().position(base.above(3)), 120);
        PonderText.arrow(scene, util.vector().centerOf(base.above()), util.vector().centerOf(base.above(3)), net.createmod.ponder.api.PonderPalette.OUTPUT);
        text(scene, base.above(3), 140, "gas_out");
        scene.overlay().showOutline(PonderPalette.RED, "water_out", util.select().position(base), 90);
        PonderText.arrow(scene, util.vector().centerOf(base.above(3)), util.vector().centerOf(base), net.createmod.ponder.api.PonderPalette.BLUE);
        text(scene, base, 100, "water_out");
        scene.overlay().showControls(util.vector().topOf(base.above(3)), Pointing.DOWN, 80).withItem(com.simibubi.create.AllItems.GOGGLES.asStack());
        scene.idle(80);
        scene.idle(16);scene.markAsFinished();
    }

    private static void text(CreateSceneBuilder scene, BlockPos target, int ticks, String key) {
        PonderText.caption(scene, net.minecraft.world.phys.Vec3.atCenterOf(target), LANG + key, ticks);
    }
}

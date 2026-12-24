package net.createkombinat.ponder;

import com.simibubi.create.AllItems;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createkombinat.block.ReciprocatingCompressorBlock;
import net.createkombinat.block.entity.ReciprocatingCompressorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

/** Assembling and inspecting a horizontal opposed compressor. */
public final class ReciprocatingPonderScenes {
    private static final String LANG = "ponder.create_kombinat.reciprocating_compressor.";

    private ReciprocatingPonderScenes() { }

    public static void compressor(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("reciprocating_compressor", PonderText.title(LANG + "title", "Reciprocating compressor"));
        scene.configureBasePlate(3, 3, 5);
        scene.scaleSceneView(.78f);
        scene.showBasePlate();
        var target = util.grid().at(5, 3, 4);
        var machine = util.select().fromTo(target.west(2), target.east(2));
        var shaft = util.select().fromTo(target.south(), target.south(2));
        var suction = util.select().position(target.west(2).above()).add(util.select().position(target.east(2).above()));
        var discharge = util.select().position(target.west(2).below()).add(util.select().position(target.east(2).below()));
        var series = util.select().fromTo(3, 1, 4, 3, 1, 5)
            .add(util.select().fromTo(4, 1, 5, 7, 1, 5))
            .add(util.select().fromTo(7, 2, 5, 7, 5, 5))
            .add(util.select().position(7, 5, 4));
        scene.idle(10);

        scene.world().showSection(machine, Direction.DOWN);
        showSides(scene, target, 3);
        scene.overlay().showOutline(PonderPalette.GREEN, "machine", machine, 110);
        text(scene, util, target, 110, "engine");
        text(scene, util, target.east(2), 120, "cylinder");

        scene.world().showSection(shaft, Direction.DOWN);
        scene.overlay().showOutline(PonderPalette.BLUE, "shaft", util.select().position(target.south()), 120);
        text(scene, util, target.south(), 120, "shaft");

        scene.world().showSection(suction, Direction.DOWN);
        scene.idle(14);
        scene.world().showSection(discharge, Direction.UP);
        scene.overlay().showOutline(PonderPalette.INPUT, "suction", suction, 100);
        scene.overlay().showOutline(PonderPalette.OUTPUT, "discharge", discharge, 100);
        text(scene, util, target.west(2).above(), 130, "pipes");
        text(scene, util, target, 130, "parallel");

        scene.world().showSection(series, Direction.UP);
        PonderText.arrow(scene, util.vector().centerOf(3, 1, 5), util.vector().centerOf(7, 1, 5), net.createmod.ponder.api.PonderPalette.OUTPUT);
        PonderText.arrow(scene, util.vector().centerOf(7, 1, 5), util.vector().centerOf(7, 5, 5), net.createmod.ponder.api.PonderPalette.INPUT);
        scene.overlay().showOutline(PonderPalette.GREEN, "series", series, 130);
        text(scene, util, target.east(2).above(), 130, "series");

        scene.overlay().showControls(util.vector().topOf(target), Pointing.DOWN, 45).rightClick().withItem(AllItems.WRENCH.asStack());
        scene.idle(14);
        scene.world().modifyBlocks(util.select().position(target), state -> state.setValue(ReciprocatingCompressorBlock.WINDOW, true), false);
        showSides(scene, target, 3);
        scene.world().setKineticSpeed(shaft, 32);
        scene.world().setKineticSpeed(suction.copy().add(discharge), 32);
        text(scene, util, target, 140, "rotate");
        text(scene, util, target, 95, "running_sound");

        scene.overlay().showControls(util.vector().topOf(target), Pointing.DOWN, 40).withItem(AllItems.GOGGLES.asStack());
        text(scene, util, target, 130, "setting");
        scene.idle(16);
        scene.markAsFinished();
    }

    private static void text(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos target, int ticks, String key) {
        PonderText.caption(scene, util.vector().centerOf(target), LANG + key, ticks);
    }

    private static void showSides(CreateSceneBuilder scene, BlockPos pos, int sides) {
        scene.world().modifyBlockEntity(pos, ReciprocatingCompressorBlockEntity.class, drive -> {
            var registry = drive.getLevel().registryAccess();
            var packet = drive.writeClient(new CompoundTag(), registry);
            packet.putInt("ConnectedSides", sides);
            drive.readClient(packet, registry);
        });
    }
}

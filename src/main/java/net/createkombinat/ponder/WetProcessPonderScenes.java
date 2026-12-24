package net.createkombinat.ponder;

import com.simibubi.create.AllItems;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.*;
import net.createkombinat.block.entity.WetProcessBlockEntity;
import net.createkombinat.registry.*;
import net.minecraft.core.*;
import net.neoforged.neoforge.fluids.FluidStack;

public final class WetProcessPonderScenes {
    private static final String LANG = "ponder.create_kombinat.wet_processing.";
    private static final String PONDER = "ponder.create_kombinat.";
    private WetProcessPonderScenes() { }
    public static void processing(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("wet_processing", PonderText.title(LANG + "title", "Wet leaching and clarification"));
        scene.configureBasePlate(0, 0, 27);scene.scaleSceneView(.25f);scene.showBasePlate();
        PonderText.startYaw(scene, -165);
        var leach = new BlockPos(4, 2, 5);var clarifier = new BlockPos(17, 5, 13);
        PonderText.build(scene, util, 4, 1, 5, 6, 3, 7, Direction.DOWN);
        caption(scene, util, leach, "build");
        scene.world().showSection(util.select().fromTo(1, 1, 11, 5, 3, 13), Direction.DOWN);
        scene.world().setKineticSpeed(util.select().position(2, 2, 12), 64);scene.world().setKineticSpeed(util.select().position(4, 2, 12), -64);
        scene.world().showSection(util.select().position(7, 3, 6), Direction.WEST);
        scene.overlay().showControls(util.vector().centerOf(7, 3, 6), Pointing.DOWN, 60).withItem(AllItems.CRUSHED_COPPER.asStack());
        caption(scene, util, leach, "ore");
        scene.world().showSection(util.select().fromTo(5, 2, 8, 5, 2, 11), Direction.NORTH);
        scene.world().showSection(util.select().fromTo(7, 3, 2, 7, 3, 5), Direction.SOUTH);
        caption(scene, util, leach, "inlets");
        scene.world().setKineticSpeed(util.select().fromTo(4, 1, 5, 6, 3, 7), 64);
        scene.world().modifyBlockEntity(leach, net.createkombinat.block.entity.StirredTankBlockEntity.class, be -> {
            be.getTankInventory().fill(new FluidStack(CEWetProcessing.SLURRIES.get("copper_leach_slurry").get(), 6000), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        });
        caption(scene, util, leach, "stir");
        PonderText.build(scene, util, 11, 2, 7, 24, 5, 20, Direction.DOWN);
        scene.world().showSection(util.select().everywhere().substract(util.select().layer(0)), Direction.DOWN);
        scene.world().setKineticSpeed(util.select().position(7, 2, 3), 64);
        scene.world().setKineticSpeed(util.select().position(5, 2, 9), 64);
        scene.world().setKineticSpeed(util.select().position(17, 1, 7), 64);
        scene.world().setKineticSpeed(util.select().position(17, 5, 22), 64);
        caption(scene, util, clarifier.below(), "clarifier");
        scene.overlay().showOutline(net.createmod.ponder.api.PonderPalette.INPUT, "slurry_inlet", util.select().fromTo(24, 3, 13, 25, 3, 13), 150);
        caption(scene, util, new BlockPos(25, 3, 13), "slurry_side");
        scene.overlay().showControls(util.vector().centerOf(9, 3, 13), Pointing.DOWN, 100).withItem(CEWetProcessing.FLOCCULANT.toStack());
        caption(scene, util, new BlockPos(9, 3, 13), "flocculant_side");
        scene.world().setKineticSpeed(util.select().fromTo(17, 5, 13, 17, 7, 13), 2);
        preview(scene, clarifier, "clarifying");
        caption(scene, util, clarifier, "slow");
        preview(scene, clarifier, "overloaded");
        caption(scene, util, clarifier, "overloaded");
        scene.world().setKineticSpeed(util.select().fromTo(17, 5, 13, 17, 7, 13), 12);preview(scene, clarifier, "dirty");
        caption(scene, util, clarifier, "fast");
        scene.world().setKineticSpeed(util.select().fromTo(17, 5, 13, 17, 7, 13), 20);preview(scene, clarifier, "turbulent");scene.idle(80);
        scene.world().setKineticSpeed(util.select().fromTo(17, 5, 13, 17, 7, 13), 0);preview(scene, clarifier, "stagnant");
        caption(scene, util, new BlockPos(17, 2, 7), "stopped");
        scene.world().setKineticSpeed(util.select().fromTo(17, 5, 13, 17, 7, 13), 2);preview(scene, clarifier, "clarifying");
        scene.overlay().showControls(util.vector().centerOf(17, 2, 5), Pointing.DOWN, 60).withItem(CEWetProcessing.TAILINGS.toStack());
        PonderText.caption(scene, util.vector().centerOf(clarifier), PONDER + "clarifier.minerals", 160);
        caption(scene, util, new BlockPos(17, 5, 20), "recycle");scene.idle(16);scene.markAsFinished();
    }
    public static void twoPhase(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("two_phase_separation", PonderText.title(PONDER + "two_phase_separation.title", "Two-phase separation for copper extraction"));
        scene.configureBasePlate(0, 0, 27);scene.scaleSceneView(.25f);scene.showBasePlate();
        PonderText.startYaw(scene, -165);
        var clarifier = new BlockPos(17, 5, 13);
        scene.world().showSection(util.select().everywhere().substract(util.select().layer(0)), Direction.DOWN);
        scene.world().setKineticSpeed(util.select().position(17, 5, 22), 64);scene.world().setKineticSpeed(util.select().position(17, 1, 7), 64);
        scene.overlay().showOutline(net.createmod.ponder.api.PonderPalette.INPUT, "emulsion_inlet", util.select().fromTo(24, 3, 13, 25, 3, 13), 150);
        PonderText.caption(scene, util.vector().centerOf(new BlockPos(25, 3, 13)), PONDER + "two_phase_separation.emulsion", 150);
        scene.world().setKineticSpeed(util.select().fromTo(17, 5, 13, 17, 7, 13), 2);
        PonderText.caption(scene, util.vector().centerOf(clarifier), PONDER + "two_phase_separation.slow", 150);
        scene.rotateCameraY(100);
        scene.idle(32);
        scene.overlay().showOutline(net.createmod.ponder.api.PonderPalette.OUTPUT, "light_out", util.select().fromTo(17, 5, 20, 17, 5, 23), 150);
        PonderText.caption(scene, util.vector().centerOf(new BlockPos(17, 5, 20)), PONDER + "two_phase_separation.light", 150);
        scene.rotateCameraY(-60);
        scene.idle(28);
        scene.overlay().showOutline(net.createmod.ponder.api.PonderPalette.OUTPUT, "heavy_out", util.select().fromTo(17, 1, 3, 17, 1, 7), 150);
        PonderText.caption(scene, util.vector().centerOf(new BlockPos(17, 1, 7)), PONDER + "two_phase_separation.heavy", 150);
        PonderText.caption(scene, util.vector().centerOf(clarifier), PONDER + "two_phase_separation.loop", 150);scene.idle(16);scene.markAsFinished();
    }
    private static void preview(CreateSceneBuilder scene, BlockPos pos, String status) {
        scene.world().modifyBlockEntity(pos, WetProcessBlockEntity.class, be -> {
            var slurry = new FluidStack(CEWetProcessing.SLURRIES.get("copper_leach_slurry").get(), 24000);
            var clear = new FluidStack(CEMetals.COPPER_SULFATE_SOLUTION.get(), 16000);
            if (status.equals("dirty")) clear.set(CEThermal.SUSPENDED_IMPURITY.get(), 615);
            if (status.equals("overloaded")) clear.set(CEThermal.SUSPENDED_IMPURITY.get(), 200);
            be.preview(15, 4, slurry, status.equals("turbulent") ? slurry : clear, status);
        });
    }
    private static void caption(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos pos, String key) { PonderText.caption(scene, util.vector().centerOf(pos), LANG + key, 150); }
}

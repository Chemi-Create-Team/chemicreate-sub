package net.createplant.atomics.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.createplant.atomics.block.entity.SteamTurbineBlockEntity;
import net.createplant.thermal.FluidForm;
import net.createplant.ponder.PlantPonderScenes;
import net.createplant.ponder.PlantTutorialCatalog;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** The turbine tutorials of the core catalogue: each shows the complete thermal turbine plant. */
public final class TurbineTutorialPonder implements PlantPonderScenes.Extension {
    public static void register() {
        for (var id : java.util.List.of("turbine_operation", "turbine_cycle", "turbine_safety")) PlantPonderScenes.register(id, TurbineTutorialPonder::new);
    }

    @Override public boolean ownsReveal() { return true; }
    @Override public boolean buildsWhole() { return true; }

    @Override public void begin(CreateSceneBuilder scene, SceneBuildingUtil util, Selection factory) {
        scene.world().setBlocks(factory, Blocks.AIR.defaultBlockState(), false);
        TurbinePonderScenes.completeThermalTurbine(scene, util);
    }

    @Override public void step(CreateSceneBuilder scene, SceneBuildingUtil util, PlantTutorialCatalog.Tutorial tutorial, PlantTutorialCatalog.Step step, BlockPos target, Selection factory) {
        if (!step.key().equals("step_2")) return;
        scene.world().modifyBlockEntity(new BlockPos(17, 5, 10), SteamTurbineBlockEntity.class, rotor -> {
            rotor.thermodynamics().input().fill(net.createplant.thermal.FluidThermal.at(FluidForm.STEAM.stack(net.createplant.thermal.Steam.mb(1000)), 750), IFluidHandler.FluidAction.EXECUTE);
            rotor.thermodynamics().step(true, 64);
        });
        scene.world().setKineticSpeed(util.select().fromTo(2, 5, 10, 19, 5, 10), 256);
    }
}

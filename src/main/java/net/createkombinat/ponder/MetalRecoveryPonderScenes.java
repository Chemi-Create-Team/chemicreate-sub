package net.createkombinat.ponder;

import com.simibubi.create.AllItems;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.*;
import net.createkombinat.block.entity.*;
import net.createkombinat.registry.*;
import net.minecraft.core.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

public final class MetalRecoveryPonderScenes {
    private static final String LANG = "ponder.create_kombinat.";
    private MetalRecoveryPonderScenes() { }
    public static void preparation(SceneBuilder builder, SceneBuildingUtil util) {
        WetProcessPonderScenes.processing(builder, util);
    }
    public static void electrowinning(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = ElectrolysisCellPonderScenes.setup(builder, util, true, true);
        var panel = new BlockPos(3, 2, 2);
        text(scene, util, panel, "electrowinning", "power", 180);
        scene.world().modifyBlockEntity(panel, ElectrolysisControllerBlockEntity.class, be -> { be.heads().getFirst().products.setStackInSlot(0, net.minecraft.world.item.Items.COPPER_INGOT.getDefaultInstance().copyWithCount(3));be.cells().getFirst().tanks.get(3).fill(new FluidStack(CEMetals.DILUTE_SULFURIC_ACID.get(), 250), EXECUTE);be.setRunning(false);be.ponderVisual(true); });
        scene.overlay().showControls(util.vector().topOf(panel), Pointing.DOWN, 90).withItem(net.minecraft.world.item.Items.COPPER_INGOT.getDefaultInstance());
        text(scene, util, panel, "electrowinning", "metal", 170);
        var outlet = panel.below().north();
        ElectrolysisCellPonderScenes.pipes(scene, util, outlet, 0);
        scene.world().showSection(util.select().position(outlet), Direction.NORTH);
        scene.idle(16);
        text(scene, util, outlet, "electrowinning", "acid", 180);scene.idle(16);scene.markAsFinished();
    }
    private static void text(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos pos, String sceneId, String key, int ticks) { PonderText.caption(scene, util.vector().centerOf(pos), LANG + sceneId + "." + key, ticks); }
}

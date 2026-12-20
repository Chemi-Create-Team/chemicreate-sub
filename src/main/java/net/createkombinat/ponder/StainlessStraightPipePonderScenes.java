package net.createkombinat.ponder;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createkombinat.registry.CETransport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

public final class StainlessStraightPipePonderScenes {
    private static final String LANG = "ponder.create_kombinat.stainless_straight_pipe.";
    private static final BlockPos WRENCHED = new BlockPos(3, 1, 2);

    private StainlessStraightPipePonderScenes() { }

    public static void straight(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("stainless_straight_pipe", PonderText.title(LANG + "title", "Pipes that only join end to end"));
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        line(scene, util, 3, 1, 5, Fluids.WATER);
        line(scene, util, 2, 0, 6, Fluids.LAVA);
        scene.world().showSection(util.select().fromTo(1, 1, 3, 5, 1, 3), Direction.DOWN);
        text(scene, util, new BlockPos(3, 1, 3), "place");
        scene.world().showSection(util.select().fromTo(0, 1, 2, 6, 1, 2), Direction.DOWN);
        text(scene, util, new BlockPos(1, 1, 2), "side");
        text(scene, util, new BlockPos(3, 1, 3), "fluids");
        scene.world().setBlock(WRENCHED.north(), AllBlocks.FLUID_TANK.getDefaultState(), false);
        scene.world().showSection(util.select().position(WRENCHED.north()), Direction.DOWN);
        scene.idle(20);
        scene.overlay().showControls(util.vector().topOf(WRENCHED), Pointing.DOWN, 40).rightClick().withItem(AllItems.WRENCH.asStack());
        scene.idle(10);
        turn(scene, Direction.Axis.Z);
        text(scene, util, WRENCHED, "wrench");
        scene.overlay().showControls(util.vector().topOf(WRENCHED), Pointing.DOWN, 25).rightClick().withItem(AllItems.WRENCH.asStack());
        scene.idle(15);
        turn(scene, Direction.Axis.X);
        scene.idle(30);
        PonderText.lookAround(scene, 90);scene.markAsFinished();
    }

    /** A tank at each end, straight pipes between them along X on row z, filled with {@code fluid}. */
    private static void line(CreateSceneBuilder scene, SceneBuildingUtil util, int z, int from, int to, Fluid fluid) {
        for (int x = from; x <= to; x++)
            scene.world().setBlock(new BlockPos(x, 1, z), x == from || x == to ? AllBlocks.FLUID_TANK.getDefaultState()
                : CETransport.STAINLESS_STRAIGHT_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X), false);
        scene.world().modifyBlockEntity(new BlockPos(from, 1, z), FluidTankBlockEntity.class, be -> be.getTankInventory().setFluid(new FluidStack(fluid, 8000)));
    }

    private static void turn(CreateSceneBuilder scene, Direction.Axis axis) {
        scene.world().modifyBlock(WRENCHED, state -> state.setValue(BlockStateProperties.AXIS, axis), false);
    }

    private static void text(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos pos, String key) {
        PonderText.caption(scene, util.vector().centerOf(pos), LANG + key, 100);
    }
}

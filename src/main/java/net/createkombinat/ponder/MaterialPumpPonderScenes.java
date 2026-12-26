package net.createkombinat.ponder;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.fluids.pump.PumpBlock;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.kinetics.fan.NozzleBlock;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createkombinat.CreateKombinat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;

public final class MaterialPumpPonderScenes {
    private static final String LANG = "ponder.create_kombinat.material_pump.";
    private static final BlockPos PUMP = new BlockPos(3, 1, 3);

    private MaterialPumpPonderScenes() { }

    public static void pump(SceneBuilder builder, SceneBuildingUtil util, String material) { pump(builder, util, material, false); }

    /** {@code intake} ends the scene by drawing air through a Create nozzle on the pump's suction side. */
    public static void pump(SceneBuilder builder, SceneBuildingUtil util, String material, boolean intake) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("material_pump", PonderText.title(LANG + "title", "Pumps matching the pipe material"));
        scene.configureBasePlate(1, 1, 5);
        PonderText.startYaw(scene, -22);
        scene.showBasePlate();
        var pump = BuiltInRegistries.BLOCK.get(CreateKombinat.location(material + "_pump"));
        var pipe = BuiltInRegistries.BLOCK.get(CreateKombinat.location(material.equals("stainless_steel") ? "corrosion_resistant_pipe" : material + "_pipe"));
        scene.world().setBlock(PUMP, pump.defaultBlockState().setValue(PumpBlock.FACING, Direction.EAST), false);
        scene.world().replaceBlocks(util.select().position(2, 1, 3).add(util.select().position(4, 1, 3)), pipe.defaultBlockState(), false);
        scene.world().modifyBlocks(util.select().position(2, 1, 3).add(util.select().position(4, 1, 3)), state ->
            state.setValue(FluidPipeBlock.EAST, true).setValue(FluidPipeBlock.WEST, true)
                .setValue(FluidPipeBlock.NORTH, false).setValue(FluidPipeBlock.SOUTH, false)
                .setValue(FluidPipeBlock.UP, false).setValue(FluidPipeBlock.DOWN, false), false);
        scene.world().showSection(util.select().position(PUMP), Direction.DOWN);
        scene.idle(12);
        scene.world().showSection(util.select().fromTo(PUMP.west(2), PUMP.west()), Direction.EAST);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(PUMP.east(), PUMP.east(2)), Direction.WEST);
        level(scene, PUMP.west(2), 8000);
        caption(scene, util, PUMP, "connect");
        scene.world().showSection(util.select().fromTo(2, 1, 4, 3, 1, 4), Direction.DOWN);
        var drive = util.select().position(PUMP).add(util.select().fromTo(2, 1, 4, 3, 1, 4));
        scene.world().setKineticSpeed(drive, 64);
        scene.world().setKineticSpeed(util.select().position(PUMP), -64);
        transfer(scene, util, 1);
        caption(scene, util, PUMP.south(), "drive");
        scene.overlay().showControls(util.vector().topOf(PUMP), Pointing.DOWN, 60)
            .rightClick().withItem(AllItems.WRENCH.asStack());
        scene.world().modifyBlock(PUMP, state -> state.setValue(PumpBlock.FACING, Direction.WEST), false);
        transfer(scene, util, -1);
        caption(scene, util, PUMP, "reverse");
        scene.world().setKineticSpeed(drive, 0);
        caption(scene, util, PUMP, "stop");
        if (intake) {
            scene.world().setBlock(util.grid().at(1, 1, 3), AllBlocks.NOZZLE.getDefaultState().setValue(NozzleBlock.FACING, Direction.WEST), false);
            scene.world().modifyBlock(PUMP, state -> state.setValue(PumpBlock.FACING, Direction.EAST), false);
            scene.world().setKineticSpeed(drive, 64);
            scene.world().setKineticSpeed(util.select().position(PUMP), -64);
            caption(scene, util, PUMP.west(2), "intake");
        }
        scene.idle(16);scene.markAsFinished();
    }

    private static void level(CreateSceneBuilder scene, BlockPos pos, int amount) {
        scene.world().modifyBlockEntity(pos, com.simibubi.create.content.fluids.tank.FluidTankBlockEntity.class,
            tank -> tank.getTankInventory().setFluid(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, amount)));
    }

    private static void transfer(CreateSceneBuilder scene, SceneBuildingUtil util, int sign) {
        var source = PUMP.west(2 * sign);
        var outlet = PUMP.east(2 * sign);
        PonderText.arrow(scene, util.vector().topOf(source), util.vector().topOf(outlet), net.createmod.ponder.api.PonderPalette.OUTPUT);
        for (int i = 1; i <= 12; i++) {
            level(scene, source, (sign > 0 ? 8000 : 6000) - i * 500);
            level(scene, outlet, (sign > 0 ? 0 : 2000) + i * 500);
            scene.idle(3);
        }
    }

    private static void caption(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos pos, String key) {
        PonderText.caption(scene, util.vector().centerOf(pos), LANG + key, 100);
    }
}

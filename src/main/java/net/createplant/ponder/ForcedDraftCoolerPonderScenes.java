package net.createplant.ponder;

import com.simibubi.create.AllItems;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createplant.block.ForcedDraftCoolerBlock;
import net.createplant.block.ForcedDraftCoolerBlock.Section;
import net.createplant.block.entity.ForcedDraftCoolerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.LeverBlock;

public final class ForcedDraftCoolerPonderScenes {
    private static final String ID = "forced_draft_cooler";

    private ForcedDraftCoolerPonderScenes() { }

    public static void cooler(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = PlantSystemsPonderScenes.begin(builder, ID, 11, .73f);
        var front = new BlockPos(5, 2, 3);
        var motor = front.below();
        var bank = util.select().fromTo(4, 2, 3, 6, 5, 8);
        var lever = new BlockPos(7, 6, 8);

        scene.world().showSection(util.select().fromTo(4, 1, 3, 6, 1, 8).substract(util.select().position(motor)), Direction.UP);
        showSlice(scene, util, 3);
        PlantSystemsPonderScenes.text(scene, util, ID, "slice", front);

        showSlice(scene, util, 4);
        showSlice(scene, util, 5);
        form(scene, util, front, 3);
        PlantSystemsPonderScenes.text(scene, util, ID, "minimum", front.south(2).above(2));

        for (int z = 6; z < 9; z++) showSlice(scene, util, z);
        form(scene, util, front, 6);
        PlantSystemsPonderScenes.text(scene, util, ID, "extend", front.south(5).above(2));

        var inlet = util.select().fromTo(5, 4, 1, 5, 4, 2);
        var outlet = util.select().fromTo(5, 4, 9, 5, 4, 10);
        scene.world().showSection(inlet, Direction.SOUTH);
        scene.overlay().showOutline(PonderPalette.INPUT, "hot_feed", inlet, 120);
        PlantSystemsPonderScenes.text(scene, util, ID, "inlet", front.above(2));
        scene.world().showSection(outlet, Direction.NORTH);
        scene.overlay().showOutline(PonderPalette.OUTPUT, "cold_out", outlet, 120);
        PlantSystemsPonderScenes.text(scene, util, ID, "outlet", front.south(5).above(2));

        scene.world().showSection(util.select().position(motor), Direction.UP);
        scene.world().setKineticSpeed(util.select().position(motor).add(util.select().position(front)), 64);
        scene.world().modifyBlockEntity(front, ForcedDraftCoolerBlockEntity.class, be -> {
            var registry = be.getLevel().registryAccess();
            var tag = be.writeClient(new CompoundTag(), registry);
            tag.putFloat("FanRPM", 64);
            be.readClient(tag, registry);
        });
        scene.effects().rotationSpeedIndicator(front);
        PlantSystemsPonderScenes.text(scene, util, ID, "drive", motor);

        scene.world().showSection(util.select().fromTo(7, 1, 8, 7, 6, 8), Direction.UP);
        scene.overlay().showControls(util.vector().centerOf(lever), Pointing.RIGHT, 35).rightClick();
        scene.idle(15);
        scene.world().modifyBlock(lever, state -> state.setValue(LeverBlock.POWERED, true), false);
        scene.world().modifyBlocks(bank, state -> state.setValue(ForcedDraftCoolerBlock.CLOSED, true), false);
        scene.effects().indicateRedstone(lever);
        PlantSystemsPonderScenes.text(scene, util, ID, "close", lever.west().below());

        scene.world().modifyBlock(lever, state -> state.setValue(LeverBlock.POWERED, false), false);
        scene.world().modifyBlocks(bank, state -> state.setValue(ForcedDraftCoolerBlock.CLOSED, false), false);
        scene.overlay().showControls(util.vector().centerOf(front), Pointing.DOWN, 70).withItem(AllItems.GOGGLES.asStack());
        PlantSystemsPonderScenes.text(scene, util, ID, "check", front);
        scene.markAsFinished();
    }

    private static void showSlice(CreateSceneBuilder scene, SceneBuildingUtil util, int z) {
        scene.world().showSection(util.select().fromTo(4, 2, z, 6, 5, z), Direction.DOWN);
        scene.idle(10);
    }

    private static void form(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos front, int length) {
        for (int index = 0; index < length; index++) {
            var anchor = front.south(index);
            var section = index == 0 ? Section.FRONT : index == length - 1 ? Section.REAR : Section.MIDDLE;
            scene.world().modifyBlocks(util.select().fromTo(anchor.west(), anchor.east().above(3)), state ->
                state.setValue(ForcedDraftCoolerBlock.SECTION, section), false);
            int slice = index;
            scene.world().modifyBlockEntity(anchor, ForcedDraftCoolerBlockEntity.class, be -> {
                var registry = be.getLevel().registryAccess();
                var tag = be.writeClient(new CompoundTag(), registry);
                tag.putInt("Index", slice);
                tag.putInt("Length", length);
                be.readClient(tag, registry);
            });
        }
    }
}

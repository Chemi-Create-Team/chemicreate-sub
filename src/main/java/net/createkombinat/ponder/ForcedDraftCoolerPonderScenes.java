package net.createkombinat.ponder;

import com.simibubi.create.AllItems;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createkombinat.block.ForcedDraftCoolerBlock;
import net.createkombinat.block.ForcedDraftCoolerBlock.Section;
import net.createkombinat.block.entity.ForcedDraftCoolerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.LeverBlock;

public final class ForcedDraftCoolerPonderScenes {
    private static final String ID = "forced_draft_cooler";

    private ForcedDraftCoolerPonderScenes() { }

    public static void cooler(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = PlantSystemsPonderScenes.begin(builder, ID, 11, .54f);
        scene.setSceneOffsetY(-1);
        PonderText.startYaw(scene, -112);
        var front = new BlockPos(5, 2, 3);
        var firstFan = front.south();
        var secondFan = front.south(4);
        var firstShaft = util.select().position(firstFan.below());
        var secondShaft = util.select().position(secondFan.below());
        var bank = util.select().fromTo(4, 2, 3, 6, 5, 8);
        var lever = new BlockPos(7, 6, 8);

        scene.world().showSection(util.select().fromTo(4, 1, 3, 6, 1, 8).substract(firstShaft).substract(secondShaft), Direction.UP);
        showSlice(scene, util, 3);
        PlantSystemsPonderScenes.text(scene, util, ID, "slice", front);

        showSlice(scene, util, 4);
        showSlice(scene, util, 5);
        setBank(scene, util, front, 3);
        PlantSystemsPonderScenes.text(scene, util, ID, "minimum", front.south().above());

        showSlice(scene, util, 6);
        setBank(scene, util, front, 4);
        PlantSystemsPonderScenes.text(scene, util, ID, "unfinished", front.south(3));
        showSlice(scene, util, 7);
        showSlice(scene, util, 8);
        setBank(scene, util, front, 6);
        PlantSystemsPonderScenes.text(scene, util, ID, "extend", front.south(5));

        var inlet = util.select().fromTo(5, 4, 1, 5, 4, 2);
        var outlet = util.select().fromTo(5, 4, 9, 5, 4, 10);
        scene.world().showSection(inlet, Direction.SOUTH);
        scene.overlay().showOutline(PonderPalette.INPUT, "hot_feed", inlet, 120);
        PlantSystemsPonderScenes.text(scene, util, ID, "inlet", front.above(2));
        scene.rotateCameraY(44);
        scene.idle(24);
        scene.world().showSection(outlet, Direction.NORTH);
        scene.overlay().showOutline(PonderPalette.OUTPUT, "cold_out", outlet, 120);
        PlantSystemsPonderScenes.text(scene, util, ID, "outlet", front.south(5).above(2));

        scene.world().showSection(firstShaft, Direction.UP);
        scene.world().setKineticSpeed(util.select().fromTo(firstFan.below(2), firstFan), 64);
        var upperAssembly = util.select().fromTo(4, 3, 3, 6, 5, 8);
        scene.world().hideSection(upperAssembly, Direction.UP);
        scene.idle(20);
        scene.effects().rotationSpeedIndicator(firstFan);
        PlantSystemsPonderScenes.text(scene, util, ID, "drive", firstFan.below());
        scene.world().showSection(secondShaft, Direction.UP);
        scene.world().setKineticSpeed(util.select().fromTo(secondFan.below(2), secondFan), 32);
        scene.effects().rotationSpeedIndicator(secondFan);
        PlantSystemsPonderScenes.text(scene, util, ID, "fans", secondFan);
        scene.world().showSection(upperAssembly, Direction.DOWN);
        scene.idle(20);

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
        scene.idle(16);scene.markAsFinished();
    }

    private static void showSlice(CreateSceneBuilder scene, SceneBuildingUtil util, int z) {
        scene.world().showSection(util.select().fromTo(4, 2, z, 6, 5, z), Direction.DOWN);
        scene.idle(10);
    }

    private static void setBank(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos front, int length) {
        boolean formed = ForcedDraftCoolerBlock.isValidLength(length);
        for (int index = 0; index < length; index++) {
            var anchor = front.south(index);
            var section = !formed ? Section.SINGLE : index == 0 ? Section.FRONT : index == length - 1 ? Section.REAR : Section.MIDDLE;
            boolean hub = formed && index % ForcedDraftCoolerBlock.BAY_LENGTH == ForcedDraftCoolerBlock.BAY_LENGTH / 2;
            scene.world().modifyBlocks(util.select().fromTo(anchor.west(), anchor.east().above(3)), state -> {
                var next = state.setValue(ForcedDraftCoolerBlock.SECTION, section);
                return next.hasProperty(ForcedDraftCoolerBlock.FAN_SHAFT) ? next.setValue(ForcedDraftCoolerBlock.FAN_SHAFT, hub) : next;
            }, false);
            int slice = index;
            scene.world().modifyBlockEntity(anchor, ForcedDraftCoolerBlockEntity.class, be -> {
                var registry = be.getLevel().registryAccess();
                var tag = be.writeClient(new CompoundTag(), registry);
                tag.putInt("Index", formed ? slice : 0);
                tag.putInt("Length", formed ? length : 0);
                be.readClient(tag, registry);
            });
        }
    }
}

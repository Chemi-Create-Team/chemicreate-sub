package net.createkombinat.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class ForgingPonderScenes {
    private ForgingPonderScenes() {}

    public static void fluorite(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        String key = "ponder.create_kombinat.fluorite_sources.";
        scene.title(
                "fluorite_sources",
                PonderText.title(key + "title", "Make fluorite with fans or mixing"));
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(.7f);
        scene.showBasePlate();
        scene.world().showSection(util.select().fromTo(0, 1, 1, 4, 2, 3), Direction.DOWN);
        scene.world().setKineticSpeed(util.select().position(1, 2, 2), 128);
        scene.world()
                .createItemOnBeltLike(
                        new BlockPos(4, 1, 2), Direction.UP, new ItemStack(Items.DIORITE));
        PonderText.caption(scene, util.vector().of(2, 2, 2), key + "haunt", 120);
        scene.world()
                .modifyBlockEntity(
                        new BlockPos(4, 1, 2),
                        com.simibubi.create.content.logistics.depot.DepotBlockEntity.class,
                        depot -> depot.setHeldItem(new ItemStack(Items.CALCITE)));
        scene.world().showSection(util.select().fromTo(5, 2, 5, 8, 5, 7), Direction.DOWN);
        scene.world()
                .setKineticSpeed(
                        util.select().position(5, 4, 6).add(util.select().position(7, 2, 6)), 64);
        scene.idle(10);
        scene.world()
                .modifyBlockEntity(
                        new BlockPos(5, 2, 6),
                        com.simibubi.create.content.processing.basin.BasinBlockEntity.class,
                        basin -> {
                            basin.getInputInventory()
                                    .setStackInSlot(0, new ItemStack(Items.BONE_MEAL));
                            basin.getInputInventory()
                                    .setStackInSlot(1, new ItemStack(Items.GRAVEL));
                            basin.getTanks()
                                    .getFirst()
                                    .getCapability()
                                    .fill(
                                            new net.neoforged.neoforge.fluids.FluidStack(
                                                    net.minecraft.world.level.material.Fluids.WATER,
                                                    250),
                                            net.neoforged.neoforge.fluids.capability.IFluidHandler
                                                    .FluidAction.EXECUTE);
                        });
        scene.world()
                .modifyBlockEntity(
                        new BlockPos(5, 4, 6),
                        com.simibubi.create.content.kinetics.mixer.MechanicalMixerBlockEntity.class,
                        mixer -> mixer.startProcessingBasin());
        scene.overlay()
                .showControls(util.vector().of(5, 3, 6), Pointing.DOWN, 110)
                .withItem(new ItemStack(Items.BONE_MEAL));
        scene.overlay()
                .showControls(util.vector().of(6, 3, 6), Pointing.DOWN, 110)
                .withItem(new ItemStack(Items.GRAVEL));
        PonderText.caption(scene, util.vector().of(5, 2, 6), key + "mix", 120);
        scene.overlay()
                .showControls(util.vector().of(6, 2, 6), Pointing.DOWN, 100)
                .withItem(new ItemStack(Items.WATER_BUCKET));
        PonderText.caption(scene, util.vector().of(7, 2, 6), key + "water", 100);
        PonderText.lookAround(scene, 90);scene.markAsFinished();
    }
}

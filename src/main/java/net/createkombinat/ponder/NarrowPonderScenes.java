package net.createkombinat.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createkombinat.narrow.NarrowBE;
import net.createkombinat.narrow.NarrowBlock;
import net.createkombinat.narrow.NarrowRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class NarrowPonderScenes {
    private static final String LANG = "ponder.create_kombinat.narrow_lanes.";

    private NarrowPonderScenes() { }

    public static void lanes(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("narrow_lanes", PonderText.title(LANG + "title", "Placing and removing narrow lanes"));
        scene.configureBasePlate(1, 1, 5);
        scene.showBasePlate();
        var horizontal = new BlockPos(3, 1, 3);
        var vertical = horizontal.east(2);
        var selection = util.select().position(horizontal);
        var state = NarrowRegistry.BLOCK.get().defaultBlockState().setValue(NarrowBlock.AXIS, Direction.Axis.X);
        scene.world().setBlock(horizontal, state, false);
        scene.world().modifyBlockEntityNBT(selection, NarrowBE.class, tag -> { tag.putBoolean("HalfCells",true); tag.put("Lane0", lane(0, Direction.Axis.Z, false)); });
        scene.world().showSection(selection, Direction.DOWN);
        PonderText.caption(scene, util.vector().centerOf(horizontal), LANG + "horizontal", 90);
        scene.world().setBlock(vertical, state, false);
        scene.world().modifyBlockEntityNBT(util.select().position(vertical), NarrowBE.class, tag -> { tag.putBoolean("HalfCells",true); tag.put("Lane0", lane(0, Direction.Axis.Y, false)); });
        scene.world().showSection(util.select().position(vertical), Direction.DOWN);
        PonderText.caption(scene, util.vector().centerOf(vertical), LANG + "vertical", 90);
        Vec3 end = Vec3.atLowerCornerOf(horizontal).add(.25,.25,.5);
        scene.overlay().showControls(end, Pointing.DOWN, 40).rightClick().withItem(new ItemStack(NarrowRegistry.PIPE.get()));
        scene.idle(20);
        scene.world().modifyBlockEntityNBT(selection, NarrowBE.class, tag -> tag.put("Lane4",lane(4,Direction.Axis.Z,false)));
        PonderText.caption(scene,end,LANG + "extend",100);
        Vec3 side = Vec3.atLowerCornerOf(horizontal).add(.375,.25,.25);
        scene.overlay().showControls(side, Pointing.DOWN, 40).rightClick().withItem(new ItemStack(NarrowRegistry.PIPE.get()));
        scene.idle(20);
        scene.world().modifyBlockEntityNBT(selection, NarrowBE.class, tag -> {
            tag.put("Lane1",lane(1,Direction.Axis.X,false));
            tag.getCompound("Lane0").putInt("Mask",NarrowBE.bit(Direction.SOUTH)|NarrowBE.bit(Direction.EAST));
        });
        PonderText.caption(scene,side,LANG + "elbow",110);
        scene.world().modifyBlockEntityNBT(selection, NarrowBE.class, tag -> {
            tag.remove("Lane1");
            tag.put("Lane0",lane(0,Direction.Axis.Z,false));
        });
        PonderText.caption(scene,side,LANG + "straighten",90);
        scene.world().modifyBlockEntityNBT(selection, NarrowBE.class, tag -> {
            for (int i=0;i<8;i++) tag.put("Lane"+i,lane(i,Direction.Axis.Z,false));
            for (int i=1;i<8;i+=2) tag.getCompound("Lane"+i).putBoolean(i%4==1 ? "GlassLined" : "Nickel",true);
        });
        PonderText.caption(scene,util.vector().centerOf(horizontal),LANG + "cells",100);
        scene.world().modifyBlockEntityNBT(selection, NarrowBE.class, tag -> {
            for (int i=1;i<8;i++) tag.remove("Lane"+i);
        });
        Vec3 pump = Vec3.atLowerCornerOf(horizontal).add(.75, .25, .25);
        scene.overlay().showControls(Vec3.atLowerCornerOf(horizontal).add(.75, 0, .25), Pointing.DOWN, 40).rightClick().withItem(new ItemStack(NarrowRegistry.PUMP.get()));
        scene.idle(20);
        scene.world().modifyBlockEntityNBT(selection, NarrowBE.class, tag -> tag.put("Lane1", lane(1, Direction.Axis.Z, true)));
        PonderText.caption(scene, pump, LANG + "add", 100);
        scene.overlay().showControls(pump, Pointing.DOWN, 40).leftClick();
        scene.idle(20);
        scene.world().modifyBlockEntityNBT(selection, NarrowBE.class, tag -> tag.remove("Lane1"));
        PonderText.caption(scene, pump, LANG + "break", 100);
        scene.world().setBlock(horizontal, Blocks.AIR.defaultBlockState(), false);
        PonderText.caption(scene, util.vector().centerOf(horizontal), LANG + "last", 80);
        scene.markAsFinished();
    }

    public static void drive(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("narrow_drive", PonderText.title(LANG + "drive_title", "Driving narrow pumps"));
        PonderText.startYaw(scene, -18);
        scene.configureBasePlate(1, 1, 5);
        scene.showBasePlate();
        var horizontal = new BlockPos(3, 1, 3);
        var selection = util.select().position(horizontal);
        scene.world().setBlock(horizontal, NarrowRegistry.BLOCK.get().defaultBlockState().setValue(NarrowBlock.AXIS, Direction.Axis.Z), false);
        scene.world().modifyBlockEntityNBT(selection, NarrowBE.class, tag -> {
            tag.putBoolean("HalfCells", true);
            tag.put("Lane1", lane(1, Direction.Axis.Z, true));
        });
        scene.world().showSection(selection, Direction.DOWN);
        scene.idle(15);
        var west = horizontal.west();
        var east = horizontal.east();
        var shaft = com.simibubi.create.AllBlocks.SHAFT.getDefaultState().setValue(NarrowBlock.AXIS, Direction.Axis.Z);
        var motor = com.simibubi.create.AllBlocks.CREATIVE_MOTOR.getDefaultState()
            .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, Direction.SOUTH);
        scene.world().setBlock(west, shaft, false);
        scene.world().setBlock(west.north(), motor, false);
        var westDrive = util.select().fromTo(west, west.north());
        scene.world().showSection(westDrive, Direction.DOWN);
        scene.world().setKineticSpeed(westDrive, 32);
        PonderText.caption(scene, util.vector().centerOf(west), LANG + "drive", 110);
        scene.world().modifyBlockEntityNBT(selection, NarrowBE.class, tag -> {
            tag.put("Lane0", lane(0, Direction.Axis.Z, true));
            tag.put("Lane2", lane(2, Direction.Axis.Z, true));
            tag.put("Lane3", lane(3, Direction.Axis.Z, true));
        });
        PonderText.caption(scene, util.vector().centerOf(horizontal), LANG + "isolation", 110);
        scene.world().setBlock(east, shaft, false);
        scene.world().setBlock(east.north(), motor, false);
        var eastDrive = util.select().fromTo(east, east.north());
        scene.world().showSection(eastDrive, Direction.DOWN);
        scene.world().setKineticSpeed(eastDrive, -64);
        PonderText.caption(scene, util.vector().centerOf(east), LANG + "both", 100);
        scene.world().modifyBlockEntityNBT(selection, NarrowBE.class, tag -> {
            tag.remove("Lane1");
            tag.remove("Lane2");
        });
        scene.world().hideSection(eastDrive, Direction.UP);
        scene.world().setBlock(east, Blocks.AIR.defaultBlockState(), false);
        scene.world().setBlock(east.north(), Blocks.AIR.defaultBlockState(), false);
        PonderText.caption(scene, util.vector().centerOf(horizontal), LANG + "diagonal", 100);
        scene.markAsFinished();
    }

    static CompoundTag lane(int corner, Direction.Axis axis, boolean pump) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Corner", corner);
        tag.putInt("Mask", NarrowBE.straight(axis));
        tag.putBoolean("Pump", pump);
        return tag;
    }
}

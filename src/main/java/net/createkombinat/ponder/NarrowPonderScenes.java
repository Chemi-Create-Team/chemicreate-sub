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
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        var horizontal = new BlockPos(3, 1, 3);
        var vertical = horizontal.east(2);
        var selection = util.select().position(horizontal);
        var state = NarrowRegistry.BLOCK.get().defaultBlockState().setValue(NarrowBlock.AXIS, Direction.Axis.X);
        scene.world().setBlock(horizontal, state, false);
        scene.world().modifyBlockEntityNBT(selection, NarrowBE.class, tag -> tag.put("Lane0", lane(0, Direction.Axis.Z, false)));
        scene.world().showSection(selection, Direction.DOWN);
        PonderText.caption(scene, util.vector().centerOf(horizontal), LANG + "horizontal", 90);
        scene.world().setBlock(vertical, state, false);
        scene.world().modifyBlockEntityNBT(util.select().position(vertical), NarrowBE.class, tag -> tag.put("Lane0", lane(0, Direction.Axis.Y, false)));
        scene.world().showSection(util.select().position(vertical), Direction.DOWN);
        PonderText.caption(scene, util.vector().centerOf(vertical), LANG + "vertical", 90);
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

    private static CompoundTag lane(int corner, Direction.Axis axis, boolean pump) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Corner", corner);
        tag.putInt("Mask", NarrowBE.straight(axis));
        tag.putBoolean("Pump", pump);
        return tag;
    }
}

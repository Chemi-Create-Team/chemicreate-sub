package net.createkombinat.ponder;

import com.simibubi.create.AllItems;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createkombinat.block.entity.InstrumentBoardBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

/** The instrument board; the scene writes the controller's saved layout directly, as a Ponder world runs no scan or refresh. */
public final class GraphicPanelPonderScenes {
    private static final String LANG = "ponder.create_kombinat.instrument_board.";
    private static final BlockPos CONTROLLER = new BlockPos(1, 2, 1), SOURCE = new BlockPos(1, 1, 3), VALVE = new BlockPos(3, 1, 3), SINK = new BlockPos(5, 1, 3);

    private GraphicPanelPonderScenes() { }

    public static void panel(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("instrument_board", PonderText.title(LANG + "title", "instrument_board"));
        scene.configureBasePlate(0, 0, 7);
        scene.scaleSceneView(.65f);scene.setSceneOffsetY(-1);
        PonderText.startYaw(scene, -35);
        scene.showBasePlate();
        var panels = util.select().fromTo(1, 2, 1, 3, 3, 1);
        var plant = util.select().fromTo(1, 1, 3, 5, 1, 4);
        scene.world().showSection(util.select().fromTo(0, 1, 0, 6, 3, 0), Direction.DOWN);
        scene.world().showSection(plant, Direction.DOWN);
        fill(scene, SOURCE, 12000);
        fill(scene, SINK, 3000);
        scene.idle(15);
        scene.world().showSection(panels, Direction.DOWN);
        say(scene, util, CONTROLLER.east(), "place");
        scene.idle(60);
        var first = new ItemStack(Items.COPPER_INGOT);
        var last = new ItemStack(Items.IRON_INGOT);
        say(scene, util, SOURCE, "link");
        for (var at : new BlockPos[] {SOURCE.south(), SINK.south()}) {
            scene.overlay().showControls(util.vector().blockSurface(at, Direction.SOUTH).add(-.2, .15, 0), Pointing.RIGHT, 25).rightClick().withItem(first);
            scene.idle(30);
            scene.overlay().showControls(util.vector().blockSurface(at, Direction.SOUTH).add(.2, .15, 0), Pointing.LEFT, 25).rightClick().withItem(last);
            scene.idle(30);
        }
        scene.idle(10);
        say(scene, util, CONTROLLER, "frequency");
        var edge = util.vector().blockSurface(CONTROLLER, Direction.WEST);
        scene.overlay().showControls(edge.add(0, .156, 0), Pointing.RIGHT, 25).rightClick().withItem(first);
        scene.idle(30);
        scene.overlay().showControls(edge.add(0, -.156, 0), Pointing.RIGHT, 25).rightClick().withItem(last);
        scene.idle(40);
        layout(scene, util, false);
        say(scene, util, CONTROLLER.east(), "layout");
        scene.idle(60);
        say(scene, util, VALVE, "passthrough");
        scene.overlay().chaseBoundingBoxOutline(net.createmod.ponder.api.PonderPalette.INPUT, "valve", new net.minecraft.world.phys.AABB(VALVE).deflate(.05), 90);
        scene.idle(100);
        scene.overlay().showControls(util.vector().centerOf(CONTROLLER.east()).add(0, 0, .5), Pointing.RIGHT, 50).rightClick().withItem(AllItems.GOGGLES.asStack());
        say(scene, util, CONTROLLER.east(), "goggles");
        scene.overlay().showControls(util.vector().centerOf(CONTROLLER.east(2)).add(0, 0, .5), Pointing.RIGHT, 50).rightClick();
        say(scene, util, CONTROLLER.east(2), "settings");
        fill(scene, SINK, 14000);
        layout(scene, util, true);
        scene.idle(40);
        PonderText.lookAround(scene, 90);scene.markAsFinished();
    }

    /** Two gauges on the 6x4 slot grid: the source tank and the sink; the unlinked valve between them is not shown. */
    private static void layout(CreateSceneBuilder scene, SceneBuildingUtil util, boolean satisfied) {
        scene.world().modifyBlockEntityNBT(util.select().position(CONTROLLER), InstrumentBoardBlockEntity.class, nbt -> {
            nbt.putInt("w", 3);nbt.putInt("h", 2);
            var nodes = new ListTag();
            nodes.add(node(SOURCE, "TANK", "TK-101", "create:fluid_tank", 0, 1, InstrumentBoardBlockEntity.GREEN, .75f, 0));
            nodes.add(node(SINK, "TANK", "TK-102", "create:fluid_tank", 5, 1, satisfied ? InstrumentBoardBlockEntity.GREEN : InstrumentBoardBlockEntity.BLUE, satisfied ? .9f : .2f, satisfied ? 2 : 1));
            nbt.put("nodes", nodes);
            var edges = new ListTag();
            edges.add(edge(0, 1, satisfied));
            nbt.put("edges", edges);
        });
    }

    private static CompoundTag node(BlockPos at, String type, String tag, String item, int x, int y, int led, float ring, int state) {
        var n = new CompoundTag();
        n.putLong("root", at.asLong());n.putString("type", type);n.putString("tag", tag);n.putString("item", item);
        n.putInt("x", x);n.putInt("y", y);n.putInt("led", led);n.putBoolean("loaded", true);n.putBoolean("running", true);n.putString("status", "running");
        n.putFloat("ring", ring);n.putFloat("fill", type.equals("TANK") ? ring : Float.NaN);n.putFloat("temp", Float.NaN);n.putFloat("pressure", Float.NaN);n.putFloat("opening", Float.NaN);n.putFloat("flowRate", Float.NaN);
        n.putInt("state", state);n.putBoolean("pull", tag.equals("TK-102"));n.putInt("target", 80);n.putInt("restart", 30);
        return n;
    }

    private static CompoundTag edge(int from, int to, boolean closed) {
        var e = new CompoundTag();
        e.putInt("from", from);e.putInt("to", to);e.putString("fluid", "minecraft:water");e.putInt("flow", 0);e.putBoolean("flowing", !closed);e.putBoolean("directed", true);
        // The unlinked valve half way along the run shows as its icon on the line.
        var fittings = new ListTag();
        var valve = new CompoundTag();valve.putString("item", "create_kombinat:smart_control_pipe");valve.putFloat("at", .5f);
        fittings.add(valve);
        e.put("fittings", fittings);
        return e;
    }

    private static void say(CreateSceneBuilder scene, SceneBuildingUtil util, BlockPos pos, String key) { PonderText.caption(scene, util.vector().centerOf(pos), LANG + key, 110); }

    private static void fill(CreateSceneBuilder scene, BlockPos pos, int amount) {
        scene.world().modifyBlockEntity(pos, FluidTankBlockEntity.class, be -> be.getTankInventory().setFluid(new FluidStack(Fluids.WATER, amount)));
    }
}

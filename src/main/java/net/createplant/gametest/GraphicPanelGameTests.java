package net.createplant.gametest;

import com.simibubi.create.AllBlocks;
import java.util.List;
import net.createplant.CreatePlant;
import net.createplant.block.ProcessGraphicPanelBlock;
import net.createplant.block.entity.ProcessGraphicPanelBlockEntity;
import net.createplant.dcs.DeviceType;
import net.createplant.dcs.GraphicLayout;
import net.createplant.dcs.PlantTopologyScanner;
import net.createplant.registry.CEHeating;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The process graphic panel: joining, the plant scanner and the projection onto the slot grid. */
@GameTestHolder(CreatePlant.MOD_ID)
@PrefixGameTestTemplate(false)
public class GraphicPanelGameTests {
    private static final BlockPos WALL=new BlockPos(1,2,5),CHAIN=new BlockPos(1,2,0);

    private static BlockState panel(Direction facing) { return CEHeating.GRAPHIC_PANEL.get().defaultBlockState().setValue(ProcessGraphicPanelBlock.FACING,facing); }

    private static ProcessGraphicPanelBlockEntity be(GameTestHelper h,BlockPos pos) { return (ProcessGraphicPanelBlockEntity)h.getBlockEntity(pos); }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void panelsOfOneWallJoinIntoOneScreenAndSplitWhenOneIsRemoved(GameTestHelper h) {
        for (int x=0;x<3;x++) for (int y=0;y<2;y++) h.setBlock(WALL.offset(x,y,0),panel(Direction.NORTH));
        h.runAfterDelay(10,()->{
            // Facing north, the viewer's right is west, so the bottom-left block is the one with the largest x.
            var controller=WALL.offset(2,0,0);
            var screen=be(h,controller);
            h.assertTrue(screen.isController() && screen.w==3 && screen.h==2 && screen.cols()==6 && screen.rows()==4,"The controller is bottom-left and the grid is 6x4: "+screen.w+"x"+screen.h);
            for (int x=0;x<3;x++) for (int y=0;y<2;y++) h.assertTrue(be(h,WALL.offset(x,y,0)).controller.equals(h.absolutePos(controller)),"Every block knows the controller: "+x+","+y);
            h.setBlock(WALL.offset(1,0,0),Blocks.AIR);
            h.runAfterDelay(10,()->{
                h.assertTrue(be(h,WALL.offset(2,1,0)).controller.equals(h.absolutePos(controller)) && be(h,controller).h==2 && be(h,controller).w==1,"The right column is its own screen");
                h.assertTrue(be(h,WALL.offset(1,1,0)).isController() && be(h,WALL.offset(1,1,0)).w==1 && be(h,WALL.offset(1,1,0)).h==1,"The orphaned upper block is a 1x1 screen");
                h.succeed();
            });
        });
    }

    private static void chain(GameTestHelper h) {
        h.setBlock(CHAIN,AllBlocks.FLUID_TANK.getDefaultState());
        h.setBlock(CHAIN.south(6),AllBlocks.FLUID_TANK.getDefaultState());
        for (int z:new int[]{1,3,5}) h.setBlock(CHAIN.south(z),AllBlocks.FLUID_PIPE.getDefaultState());
        h.setBlock(CHAIN.south(2),CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z));
        h.setBlock(CHAIN.south(4),AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,Direction.SOUTH));
        for (int z:new int[]{1,3,5}) {
            var abs=h.absolutePos(CHAIN.south(z));
            h.getLevel().setBlock(abs,Block.updateFromNeighbourShapes(h.getLevel().getBlockState(abs),h.getLevel(),abs),3);
        }
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void theScannerFindsTankValvePumpTankWithThePumpDirection(GameTestHelper h) {
        chain(h);
        var graph=PlantTopologyScanner.scan(h.getLevel(),h.absolutePos(CHAIN.south(6)));
        h.assertTrue(graph.nodes().size()==4 && graph.edges().size()==3,"4 nodes and 3 edges: "+graph.nodes().size()+"/"+graph.edges().size());
        h.assertTrue(graph.nodes().stream().map(PlantTopologyScanner.Node::type).toList().containsAll(List.of(DeviceType.TANK,DeviceType.CONTROL_VALVE,DeviceType.PUMP)),"Types: "+graph.nodes());
        // The scan started at the far tank, so it is node 0; the pump faces south, away from the valve and toward that tank.
        int pump=-1,valve=-1;
        for (int i=0;i<4;i++) { if (graph.nodes().get(i).type()==DeviceType.PUMP) pump=i;if (graph.nodes().get(i).type()==DeviceType.CONTROL_VALVE) valve=i; }
        int p=pump,v=valve;
        h.assertTrue(graph.edges().stream().anyMatch(e->e.directed() && e.from()==p && e.to()==0),"The pump feeds the tank at the start: "+graph.edges());
        h.assertTrue(graph.edges().stream().anyMatch(e->e.directed() && e.from()==v && e.to()==p),"The valve feeds the pump: "+graph.edges());
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void theLinkToolLaysThePlantOutOnTheScreen(GameTestHelper h) {
        chain(h);
        var wall=new BlockPos(3,4,3);
        for (int x=0;x<3;x++) for (int y=0;y<2;y++) h.setBlock(wall.offset(x,y,0),panel(Direction.NORTH));
        var player=h.makeMockPlayer(GameType.CREATIVE);
        var stack=new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CreatePlant.MOD_ID,"instrument_link_tool")));
        player.setItemInHand(InteractionHand.MAIN_HAND,stack);
        h.runAfterDelay(10,()->{
            click(h,player,stack,CHAIN,Direction.UP);
            click(h,player,stack,wall.offset(2,0,0),Direction.NORTH);
            var screen=be(h,wall.offset(2,0,0));
            h.assertTrue(screen.nodes.size()==4 && screen.edges.size()==3 && screen.required==0,"Four devices laid out: "+screen.nodes.size()+" required "+screen.required);
            var slots=new java.util.HashSet<String>();
            for (var n:screen.nodes) { slots.add(n.slotX+","+n.slotY);h.assertTrue(n.slotX>=0 && n.slotX<6 && n.slotY>=0 && n.slotY<4,"Slot in the grid: "+n.slotX+","+n.slotY); }
            h.assertTrue(slots.size()==4,"No two share a slot");
            h.succeed();
        });
    }

    private static void click(GameTestHelper h,net.minecraft.world.entity.player.Player player,ItemStack stack,BlockPos pos,Direction face) {
        var abs=h.absolutePos(pos);
        stack.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(abs),face,abs,false)));
    }

    private static PlantTopologyScanner.Graph line(Direction.Axis axis,int... along) {
        var nodes=new java.util.ArrayList<PlantTopologyScanner.Node>();
        for (int i=0;i<along.length;i++) nodes.add(new PlantTopologyScanner.Node(axis==Direction.Axis.X ? new BlockPos(along[i],0,0) : new BlockPos(0,0,along[i]),DeviceType.TANK,"TK-"+(101+i),Items.AIR));
        return new PlantTopologyScanner.Graph(nodes,List.of());
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void projectionKeepsTheWorldsLeftToRightOnEveryFacingAndReportsTooFewSlots(GameTestHelper h) {
        // Facing north the viewer's right is west: growing x runs right to left. Facing east the right is north: growing z runs right to left.
        var north=GraphicLayout.layout(line(Direction.Axis.X,0,5,10),Direction.NORTH,6,4);
        h.assertTrue(north.fits() && north.x()[0]>north.x()[1] && north.x()[1]>north.x()[2],"North: x runs right to left: "+java.util.Arrays.toString(north.x()));
        var south=GraphicLayout.layout(line(Direction.Axis.X,0,5,10),Direction.SOUTH,6,4);
        h.assertTrue(south.x()[0]<south.x()[1] && south.x()[1]<south.x()[2],"South: x runs left to right: "+java.util.Arrays.toString(south.x()));
        var east=GraphicLayout.layout(line(Direction.Axis.Z,0,5,10),Direction.EAST,6,4);
        h.assertTrue(east.x()[0]>east.x()[1] && east.x()[1]>east.x()[2],"East: z runs right to left: "+java.util.Arrays.toString(east.x()));
        var west=GraphicLayout.layout(line(Direction.Axis.Z,0,5,10),Direction.WEST,6,4);
        h.assertTrue(west.x()[0]<west.x()[1] && west.x()[1]<west.x()[2],"West: z runs left to right: "+java.util.Arrays.toString(west.x()));
        var stacked=GraphicLayout.layout(line(Direction.Axis.X,3,3,3,3),Direction.SOUTH,2,2);
        h.assertTrue(stacked.fits() && java.util.stream.IntStream.range(0,4).mapToObj(i->stacked.x()[i]+","+stacked.y()[i]).distinct().count()==4,"Four nodes at one spot fill four distinct slots");
        var small=GraphicLayout.layout(line(Direction.Axis.X,0,1,2,3,4),Direction.SOUTH,2,2);
        h.assertTrue(!small.fits() && small.required()==5,"Too few slots reports the count: "+small.required());
        h.succeed();
    }
}

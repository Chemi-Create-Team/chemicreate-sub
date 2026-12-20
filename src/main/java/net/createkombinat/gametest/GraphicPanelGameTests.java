package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import java.util.List;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.InstrumentBoardBlock;
import net.createkombinat.block.InstrumentLinkBlock;
import net.createkombinat.block.entity.InstrumentLinkBlockEntity;
import net.minecraft.world.item.Item;
import net.createkombinat.block.entity.InstrumentBoardBlockEntity;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import net.createkombinat.block.entity.SmartControlPipeBlockEntity;
import net.createkombinat.dcs.DcsPackets;
import net.createkombinat.dcs.DeviceType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.createkombinat.dcs.GraphicLayout;
import net.createkombinat.dcs.GraphicRoutes;
import net.createkombinat.dcs.NixieText;
import net.createkombinat.dcs.PlantTopologyScanner;
import net.createkombinat.registry.CEHeating;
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

/** The process graphic panel: joining, the plant scanner and the process diagram on the slot grid. */
@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class GraphicPanelGameTests {
    private static final BlockPos WALL=new BlockPos(1,2,5),CHAIN=new BlockPos(1,2,0);

    private static BlockState panel(Direction facing) { return CEHeating.INSTRUMENT_BOARD.get().defaultBlockState().setValue(InstrumentBoardBlock.FACING,facing); }

    private static InstrumentBoardBlockEntity be(GameTestHelper h,BlockPos pos) { return (InstrumentBoardBlockEntity)h.getBlockEntity(pos); }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void aStirredTankAnAbsorberAndAReactionTowerEachGetTheirOwnSymbol(GameTestHelper h) {
        var blocks=java.util.List.of(net.createkombinat.registry.CETransport.STIRRED_TANK.get(),net.createkombinat.registry.CEReactor.LARGE_ABSORPTION_TOWER.get(),net.createkombinat.registry.CETransport.REACTION_TOWER.get());
        var types=new java.util.ArrayList<DeviceType>();
        for (int i=0;i<blocks.size();i++) {
            var pos=new BlockPos(1+i*2,2,1);
            h.setBlock(pos,blocks.get(i).defaultBlockState());
            types.add(DeviceType.classify(h.getBlockEntity(pos)));
        }
        h.assertTrue(types.equals(java.util.List.of(DeviceType.STIRRED_TANK,DeviceType.ABSORBER,DeviceType.REACTION_TOWER)),"Own types: "+types);
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=100)
    public static void panelsOfOneWallJoinIntoOneScreenAndSplitWhenOneIsRemoved(GameTestHelper h) {
        for (int x=0;x<3;x++) for (int y=0;y<2;y++) h.setBlock(WALL.offset(x,y,0),panel(Direction.NORTH));
        h.runAfterDelay(10,()->{
            // Facing north, the viewer's right is west, so the bottom-left block is the one with the largest x.
            var controller=WALL.offset(2,0,0);
            var screen=be(h,controller);
            h.assertTrue(screen.isController() && screen.w==3 && screen.h==2,"The controller is bottom-left on the 3x2 wall: "+screen.controller);
            // An unconfigured board can pick up another test's devices before this tick.
            var empty=frequency(h,"empty-wall");
            screen.frequency(new ItemStack(empty[0]),new ItemStack(empty[1]));
            screen.update(h.getLevel());
            h.assertTrue(screen.nodes.isEmpty() && screen.cols()==6 && screen.rows()==4,"Empty 3x2 wall uses a 6x4 grid");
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

    /** Two items unique to this test in this place (hashed from {@code test} and its position): the plant network of a frequency outlives its test, so a fixed pair meets the links a test of an earlier run left in a saved world. */
    private static Item[] frequency(GameTestHelper h,String test) {
        var items=net.minecraft.core.registries.BuiltInRegistries.ITEM;
        int hash=java.util.Objects.hash(test,h.absolutePos(BlockPos.ZERO).asLong());
        return new Item[]{items.byId(Math.floorMod(hash,items.size()-1)+1),items.byId(Math.floorMod(hash/7919+31*hash,items.size()-1)+1)};
    }

    private static void linkAt(GameTestHelper h,BlockPos device,Item a,Item b) {
        var pos=device.east();
        h.setBlock(pos,CEHeating.INSTRUMENT_LINK.get().defaultBlockState().setValue(InstrumentLinkBlock.FACING,Direction.EAST));
        ((InstrumentLinkBlockEntity)h.getBlockEntity(pos)).frequency(new ItemStack(a),new ItemStack(b));
    }

    /** Places a 3x2 board facing north at {@code wall}; once joined, sets the controller's frequency and calls {@code then} with it after the links registered. */
    private static void boardOf(GameTestHelper h,BlockPos wall,Item a,Item b,java.util.function.Consumer<InstrumentBoardBlockEntity> then) {
        for (int x=0;x<3;x++) for (int y=0;y<2;y++) h.setBlock(wall.offset(x,y,0),panel(Direction.NORTH));
        h.runAfterDelay(5,()->{
            var screen=be(h,wall.offset(2,0,0));
            screen.frequency(new ItemStack(a),new ItemStack(b));
            h.runAfterDelay(40,()->{ screen.update(h.getLevel());then.accept(screen); });
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=120)
    public static void theBoardShowsOnlyItsFrequencysTanksAndTheValveBetweenIsPassThrough(GameTestHelper h) {
        chain(h);
        var own=frequency(h,"board");
        var other=frequency(h,"otherBoard");
        linkAt(h,CHAIN,own[0],own[1]);
        linkAt(h,CHAIN.south(6),own[0],own[1]);
        var third=new BlockPos(5,2,0);
        h.setBlock(third,AllBlocks.FLUID_TANK.getDefaultState());
        linkAt(h,third,other[0],other[1]);
        boardOf(h,new BlockPos(3,4,3),own[0],own[1],screen->{
            h.assertTrue(screen.w==3 && screen.h==2,"The join is 3x2: "+screen.w+"x"+screen.h);
            h.assertTrue(screen.nodes.size()==2 && screen.nodes.stream().allMatch(n->n.info.type()==DeviceType.TANK),"Two tanks only: "+screen.nodes.size());
            h.assertTrue(screen.nodes.stream().noneMatch(n->n.info.root().equals(h.absolutePos(third))),"The other frequency's tank is not on the board");
            h.assertTrue(screen.edges.size()==1,"One edge between the tanks: "+screen.edges.size());
            var e=screen.edges.get(0);
            h.assertTrue(e.directed() && screen.nodes.get(e.from()).info.root().equals(h.absolutePos(CHAIN)) && screen.nodes.get(e.to()).info.root().equals(h.absolutePos(CHAIN.south(6))),"The pump points the line at the far tank: "+e);
            h.assertTrue(e.fittings().stream().anyMatch(f->f.item().equals("create:mechanical_pump") && f.at()>0 && f.at()<1),"The pump shows on the line: "+e.fittings());
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=120)
    public static void aPopulatedBoardScalesItsGraphImmediatelyWhenItShrinks(GameTestHelper h) {
        chain(h);
        var own=frequency(h,"shrink");
        linkAt(h,CHAIN,own[0],own[1]);
        linkAt(h,CHAIN.south(6),own[0],own[1]);
        var wall=new BlockPos(3,4,3);
        boardOf(h,wall,own[0],own[1],screen->{
            h.assertTrue(screen.w==3 && screen.h==2 && screen.nodes.size()==2 && screen.edges.size()==1,"Before regrouping: a populated 3x2 board");
            var roots=screen.nodes.stream().map(n->n.info.root()).toList();
            var oldX=screen.nodes.stream().mapToInt(n->n.slotX).toArray();
            var oldY=screen.nodes.stream().mapToInt(n->n.slotY).toArray();

            var player=h.makeMockPlayer(GameType.CREATIVE);
            player.setPos(Vec3.atCenterOf(h.absolutePos(wall.north(2))));
            var stack=new ItemStack(CEHeating.INSTRUMENT_BOARD.get());
            player.setItemInHand(InteractionHand.MAIN_HAND,stack);
            click(h,player,stack,wall.east(),Direction.DOWN);
            var added=wall.east().below();
            h.assertTrue(h.getBlockState(added).is(CEHeating.INSTRUMENT_BOARD.get()),"The player placed another board under the middle panel");
            InstrumentBoardBlock.regroup(h.getLevel(),h.absolutePos(added));

            h.assertTrue(screen.isController() && screen.w==1 && screen.h==2,"The same controller now owns a 1x2 board");
            h.assertTrue(screen.required==0 && screen.nodes.size()==2 && screen.edges.size()==1 && screen.nodes.stream().map(n->n.info.root()).toList().equals(roots),"Both devices and their connection survive the shrink");
            var graph=new PlantTopologyScanner.Graph(screen.nodes.stream().map(n->n.info).toList(),screen.edges);
            var x=screen.nodes.stream().mapToInt(n->n.slotX).toArray();
            var y=screen.nodes.stream().mapToInt(n->n.slotY).toArray();
            var layout=GraphicLayout.layout(graph,Direction.NORTH,screen.cols(),screen.rows());
            h.assertTrue(layout.fits() && java.util.Arrays.equals(x,layout.x()) && java.util.Arrays.equals(y,layout.y()),"The retained graph keeps its logical layout");
            h.assertTrue(java.util.Arrays.equals(oldX,x) && java.util.Arrays.equals(oldY,y),"Shrinking keeps every slot");
            h.assertTrue(Math.abs(screen.diagramScale()-1f/3)<.0001 && screen.insetY()>0,"The width limits both axes");
            var origin=Vec3.atCenterOf(screen.getBlockPos());
            for (int i=0;i<x.length;i++) {
                double u=screen.insetX()+(x[i]+.5)*screen.diagramScale()/2-.5;
                double v=screen.insetY()+(y[i]+.5)*screen.diagramScale()/2-.5;
                h.assertTrue(screen.nodeAt(origin.add(-u,v,0))==i,"Scaled device is clickable");
            }
            h.assertTrue(screen.nodeAt(origin.add(0,-.49,0))==-1,"Blank margin is not clickable");
            for (int i=0;i<x.length;i++) h.assertTrue(x[i]>=0 && x[i]<screen.cols() && y[i]>=0 && y[i]<screen.rows(),"Device slot is inside the smaller board");
            var route=GraphicRoutes.route(screen.cols(),screen.rows(),x,y,graph).getFirst();
            var edge=graph.edges().getFirst();
            h.assertTrue(route.length>=4 && route[0]==x[edge.to()] && route[1]==y[edge.to()] && route[route.length-2]==x[edge.from()] && route[route.length-1]==y[edge.from()],"The line connects both retained devices");
            for (int i=0;i<route.length;i+=2) h.assertTrue(route[i]>=0 && route[i]<screen.cols() && route[i+1]>=0 && route[i+1]<screen.rows(),"The line stays inside the smaller board");
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=900)
    public static void theBoardRedrawsItselfWhenThePlantIsRebuilt(GameTestHelper h) {
        chain(h);
        var own=frequency(h,"redraw");
        linkAt(h,CHAIN,own[0],own[1]);
        linkAt(h,CHAIN.south(6),own[0],own[1]);
        boardOf(h,new BlockPos(3,4,3),own[0],own[1],screen->{
            h.assertTrue(screen.nodes.size()==2 && screen.edges.size()==1,"Before: two tanks and one line: "+screen.nodes.size()+" "+screen.edges.size());
            // Rebuilt: the line cut and a third tank linked beside the plant. Nobody calls update(): the board's own tick must find both.
            h.setBlock(CHAIN.south(5),Blocks.AIR);
            var third=new BlockPos(5,2,3);
            h.setBlock(third,AllBlocks.FLUID_TANK.getDefaultState());
            linkAt(h,third,own[0],own[1]);
            h.runAfterDelay(240,()->{
                h.assertTrue(screen.nodes.size()==3,"The new tank is on the board: "+screen.nodes.size());
                h.assertTrue(screen.edges.isEmpty(),"The cut line is gone: "+screen.edges);
                // The line laid again: it comes back.
                h.setBlock(CHAIN.south(5),AllBlocks.FLUID_PIPE.getDefaultState());
                var abs=h.absolutePos(CHAIN.south(5));
                h.getLevel().setBlock(abs,Block.updateFromNeighbourShapes(h.getLevel().getBlockState(abs),h.getLevel(),abs),3);
                h.runAfterDelay(240,()->{
                    h.assertTrue(screen.edges.size()==1,"The relaid line is back: "+screen.edges.size());
                    int fittings=screen.edges.get(0).fittings().size();
                    // A pipe of the same line swapped for a second pump: the line has as many pipes as before, but the board must show the new pump.
                    h.setBlock(CHAIN.south(3),AllBlocks.MECHANICAL_PUMP.getDefaultState().setValue(BlockStateProperties.FACING,Direction.SOUTH));
                    h.runAfterDelay(240,()->{
                        h.assertTrue(screen.edges.size()==1 && screen.edges.get(0).fittings().size()==fittings+1,"The new pump shows on the line: "+screen.edges);
                        h.succeed();
                    });
                });
            });
        });
    }

    private static void click(GameTestHelper h,net.minecraft.world.entity.player.Player player,ItemStack stack,BlockPos pos,Direction face) {
        var abs=h.absolutePos(pos);
        stack.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(abs),face,abs,false)));
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void tanksFollowTheirRoleAcrossBranches(GameTestHelper h) {
        var nodes=new java.util.ArrayList<PlantTopologyScanner.Node>();
        for (int i=0;i<7;i++) nodes.add(new PlantTopologyScanner.Node(new BlockPos(i,0,0),
            i==1 || i==3 ? DeviceType.REACTOR : DeviceType.TANK,"N-"+i,Items.AIR));
        var edge=(java.util.function.BiFunction<Integer,Integer,PlantTopologyScanner.Edge>)(a,b)->new PlantTopologyScanner.Edge(a,b,"",0,false,true,List.of());
        var edges=List.of(edge.apply(0,1),edge.apply(1,2),edge.apply(2,3),edge.apply(3,4),edge.apply(5,3),edge.apply(1,6));
        for (var order:List.of(edges,edges.reversed())) {
            var plan=GraphicLayout.layout(new PlantTopologyScanner.Graph(nodes,order),Direction.SOUTH,20,12);
            var x=plan.x();var y=plan.y();
            h.assertTrue(x[5]==x[3]-2 && x[6]==x[1]+2 && x[5]>x[0] && x[6]<x[4],"Branch tanks stay one step from their machines");
            h.assertTrue(x[1]<x[2] && x[2]<x[3] && y[1]==y[2] && y[2]==y[3],"Buffer stays inline");
            for (var e:edges) h.assertTrue(x[e.from()]<x[e.to()],"No reversed branch");
            var shared=new java.util.ArrayList<>(order);
            shared.add(edge.apply(5,2));
            shared.add(edge.apply(2,6));
            var multi=GraphicLayout.layout(new PlantTopologyScanner.Graph(nodes,shared),Direction.SOUTH,20,12);
            h.assertTrue(multi.fits() && multi.x()[5]==multi.x()[2]-2 && multi.x()[6]==multi.x()[2]+2,
                "Shared tanks respect the earliest consumer and latest producer");
        }
        h.succeed();
    }

    private static PlantTopologyScanner.Graph line(Direction.Axis axis,int... along) {
        var nodes=new java.util.ArrayList<PlantTopologyScanner.Node>();
        for (int i=0;i<along.length;i++) nodes.add(new PlantTopologyScanner.Node(axis==Direction.Axis.X ? new BlockPos(along[i],0,0) : new BlockPos(0,0,along[i]),DeviceType.TANK,"TK-"+(101+i),Items.AIR));
        return new PlantTopologyScanner.Graph(nodes,List.of());
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void layoutIgnoresWallFacingAndWorldCoordinatesAndReportsTooFewSlots(GameTestHelper h) {
        var north=GraphicLayout.layout(line(Direction.Axis.X,0,5,10),Direction.NORTH,6,4);
        for (var facing:Direction.Plane.HORIZONTAL) {
            var other=GraphicLayout.layout(line(Direction.Axis.Z,60,-3,15),facing,6,4);
            h.assertTrue(other.fits() && java.util.Arrays.equals(north.x(),other.x()) && java.util.Arrays.equals(north.y(),other.y()),"Stable slots facing "+facing);
        }
        var stacked=GraphicLayout.layout(line(Direction.Axis.X,3,3,3,3),Direction.SOUTH,2,2);
        h.assertTrue(stacked.fits() && java.util.stream.IntStream.range(0,4).mapToObj(i->stacked.x()[i]+","+stacked.y()[i]).distinct().count()==4,"Four nodes at one spot fill four distinct slots");
        // Devices a block apart on a roomy board: no two gauges' symbols or tag plates overlap.
        var roomy=GraphicLayout.layout(line(Direction.Axis.X,0,1,1,2,3,3,4),Direction.SOUTH,12,8);
        for (int a=0;a<7;a++) for (int b=a+1;b<7;b++) h.assertTrue(!GraphicLayout.clash(roomy.x()[a],roomy.y()[a],DeviceType.TANK,roomy.x()[b],roomy.y()[b],DeviceType.TANK),
            "Gauges "+a+" and "+b+" overlap: "+java.util.Arrays.toString(roomy.x())+java.util.Arrays.toString(roomy.y()));
        var small=GraphicLayout.layout(line(Direction.Axis.X,0,1,2,3,4),Direction.SOUTH,2,2);
        h.assertTrue(!small.fits() && small.required()==5,"Too few slots reports the count: "+small.required());
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void undirectedLinesGroupNeighboursWithoutFlow(GameTestHelper h) {
        var nodes=List.of(
            new PlantTopologyScanner.Node(new BlockPos(2,0,-2),DeviceType.TANK,"TK-101",Items.AIR),
            new PlantTopologyScanner.Node(BlockPos.ZERO,DeviceType.TANK,"TK-102",Items.AIR),
            new PlantTopologyScanner.Node(new BlockPos(1,0,-1),DeviceType.TANK,"TK-103",Items.AIR));
        var edges=List.of(new PlantTopologyScanner.Edge(0,2,"",0,false,false,List.of()),new PlantTopologyScanner.Edge(2,1,"",0,false,false,List.of()));
        var linked=GraphicLayout.layout(new PlantTopologyScanner.Graph(nodes,edges),Direction.SOUTH,16,12);
        h.assertTrue(linked.fits() && linked.x()[0]<linked.x()[2] && linked.x()[2]<linked.x()[1],"The middle device stands between its neighbours");
        var moved=GraphicLayout.layout(new PlantTopologyScanner.Graph(line(Direction.Axis.Z,7,9,2).nodes(),edges.reversed()),Direction.NORTH,16,12);
        h.assertTrue(java.util.Arrays.equals(moved.x(),linked.x()) && java.util.Arrays.equals(moved.y(),linked.y()),"Moving the plant keeps the pattern");
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void undirectedLinesDoNotSetFlowSteps(GameTestHelper h) {
        var nodes=line(Direction.Axis.X,10,5,0,15).nodes();
        var directed=List.of(new PlantTopologyScanner.Edge(0,1,"",0,false,true,List.of()),new PlantTopologyScanner.Edge(1,2,"",0,false,true,List.of()));
        var mixed=new java.util.ArrayList<>(directed);
        mixed.add(new PlantTopologyScanner.Edge(2,0,"",0,false,false,List.of()));
        mixed.add(new PlantTopologyScanner.Edge(3,1,"",0,false,false,List.of()));
        var plan=GraphicLayout.layout(new PlantTopologyScanner.Graph(nodes,mixed),Direction.SOUTH,16,8);
        h.assertTrue(plan.fits() && plan.x()[0]<plan.x()[1] && plan.x()[1]<plan.x()[2] && plan.y()[0]==plan.y()[1] && plan.y()[1]==plan.y()[2],"Unconfirmed edges keep the main process order");
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void unknownConnectionBetweenTwoTrainsPreservesOrderWithoutAddingAnArrow(GameTestHelper h) {
        var nodes=line(Direction.Axis.X,15,0,10,5).nodes();
        var edges=List.of(new PlantTopologyScanner.Edge(0,1,"",0,false,true,List.of()),
            new PlantTopologyScanner.Edge(2,1,"",0,false,false,List.of()),
            new PlantTopologyScanner.Edge(2,3,"",0,false,true,List.of()));
        var plan=GraphicLayout.layout(new PlantTopologyScanner.Graph(nodes,edges),Direction.SOUTH,16,8);
        h.assertTrue(plan.x()[0]<plan.x()[1] && plan.x()[1]<plan.x()[2] && plan.x()[2]<plan.x()[3] && !edges.get(1).directed(),"The two runs remain adjacent across an unknown connection");
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void feedTankPrecedesItsAbsorberAndTheAbsorberStaysNearBothReactors(GameTestHelper h) {
        var nodes=List.of(
            new PlantTopologyScanner.Node(new BlockPos(30,0,0),DeviceType.TANK,"TK-101",Items.AIR),
            new PlantTopologyScanner.Node(new BlockPos(24,0,0),DeviceType.REACTOR,"R-101",Items.AIR),
            new PlantTopologyScanner.Node(new BlockPos(18,0,0),DeviceType.COLUMN,"T-101",Items.AIR),
            new PlantTopologyScanner.Node(new BlockPos(12,0,0),DeviceType.REACTOR,"R-102",Items.AIR),
            new PlantTopologyScanner.Node(new BlockPos(6,0,0),DeviceType.REACTOR,"R-103",Items.AIR),
            new PlantTopologyScanner.Node(BlockPos.ZERO,DeviceType.REACTION_TOWER,"R-104",Items.AIR),
            new PlantTopologyScanner.Node(new BlockPos(60,0,20),DeviceType.TANK,"TK-112",Items.AIR),
            new PlantTopologyScanner.Node(new BlockPos(55,0,20),DeviceType.ABSORBER,"T-102",Items.AIR),
            new PlantTopologyScanner.Node(new BlockPos(2,0,-6),DeviceType.STIRRED_TANK,"R-105",Items.AIR));
        var edge=(java.util.function.BiFunction<Integer,Integer,PlantTopologyScanner.Edge>)(a,b)->new PlantTopologyScanner.Edge(a,b,"",0,false,true,List.of());
        var edges=List.of(edge.apply(0,1),edge.apply(1,2),edge.apply(2,3),edge.apply(3,4),edge.apply(4,5),
            edge.apply(6,7),edge.apply(7,5),edge.apply(7,8),edge.apply(3,8));
        for (var order:List.of(edges,edges.reversed())) {
            var plan=GraphicLayout.layout(new PlantTopologyScanner.Graph(nodes,order),Direction.SOUTH,24,16);
            h.assertTrue(plan.fits(),"The main process and feed train fit on a roomy board");
            var x=plan.x();var y=plan.y();
            var slots=java.util.Arrays.toString(x)+java.util.Arrays.toString(y);
            // Process columns are two slots apart.
            h.assertTrue(Math.abs(x[7]-x[5])<=4 && Math.abs(x[7]-x[8])<=4,"T-102 is within two process steps of both R-104 and R-105: "+slots);
            h.assertTrue(x[6]==x[7]-2 && x[6]>x[0] && Math.abs(y[6]-y[7])<=3,"TK-112 sits immediately before T-102: "+slots);
            for (int i=1;i<=5;i++) h.assertTrue(x[i]>x[i-1] && y[i]==y[0],"The main process remains in order on one row: "+slots);
            for (int a=0;a<nodes.size();a++) for (int b=a+1;b<nodes.size();b++) h.assertTrue(!GraphicLayout.clash(x[a],y[a],nodes.get(a).type(),x[b],y[b],nodes.get(b).type()),
                nodes.get(a).tag()+" and "+nodes.get(b).tag()+" overlap: "+slots);
        }
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void layoutTiesUseTagsAndAnEmptyBoardFits(GameTestHelper h) {
        var nodes=List.of(
            new PlantTopologyScanner.Node(new BlockPos(0,0,0),DeviceType.TANK,"TK-101",Items.AIR),
            new PlantTopologyScanner.Node(new BlockPos(0,1,0),DeviceType.TANK,"TK-102",Items.AIR),
            new PlantTopologyScanner.Node(new BlockPos(0,2,0),DeviceType.TANK,"TK-103",Items.AIR));
        var first=GraphicLayout.layout(new PlantTopologyScanner.Graph(nodes,List.of()),Direction.SOUTH,8,6);
        var reversed=GraphicLayout.layout(new PlantTopologyScanner.Graph(nodes.reversed(),List.of()),Direction.SOUTH,8,6);
        for (int i=0;i<nodes.size();i++) h.assertTrue(first.x()[i]==reversed.x()[nodes.size()-1-i] && first.y()[i]==reversed.y()[nodes.size()-1-i],"A tag keeps its slot when scan indices change");
        var empty=GraphicLayout.layout(new PlantTopologyScanner.Graph(List.of(),List.of()),Direction.SOUTH,2,2);
        h.assertTrue(empty.fits() && empty.required()==0 && empty.x().length==0 && empty.y().length==0,"An empty 2x2 grid fits");
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void layoutPacksWideAndTallGaugesBeforeCrowding(GameTestHelper h) {
        var nodes=List.of(
            new PlantTopologyScanner.Node(new BlockPos(0,0,0),DeviceType.HEAT_EXCHANGER,"HX-101",Items.AIR),
            new PlantTopologyScanner.Node(new BlockPos(0,1,0),DeviceType.REACTION_TOWER,"RT-101",Items.AIR),
            new PlantTopologyScanner.Node(new BlockPos(0,2,0),DeviceType.REACTION_TOWER,"RT-102",Items.AIR));
        var plan=GraphicLayout.layout(new PlantTopologyScanner.Graph(nodes,List.of()),Direction.SOUTH,8,6);
        h.assertTrue(plan.fits(),"All three gauges fit on the board");
        for (int a=0;a<nodes.size();a++) {
            h.assertTrue(plan.x()[a]>=1 && plan.x()[a]<7 && plan.y()[a]>=1 && plan.y()[a]+(nodes.get(a).type().tall() ? 3 : 1)<6,"Gauge stays inside the board");
            for (int b=a+1;b<nodes.size();b++) h.assertTrue(!GraphicLayout.clash(plan.x()[a],plan.y()[a],nodes.get(a).type(),plan.x()[b],plan.y()[b],nodes.get(b).type()),
                "Wide and tall gauges have room to stand clear: "+java.util.Arrays.toString(plan.x())+java.util.Arrays.toString(plan.y()));
        }
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void nixieTubesSpellTagsCodesAndGoggleValues(GameTestHelper h) {
        var tank=new InstrumentBoardBlockEntity.GraphNode(new PlantTopologyScanner.Node(BlockPos.ZERO,DeviceType.TANK,"TK-101",Items.AIR));
        tank.loaded=true;tank.fill=.425f;tank.led=InstrumentBoardBlockEntity.RED;tank.status="feed";
        h.assertTrue(NixieText.text(tank,0).equals("TK-101") && NixieText.text(tank,10).equals("LOW") && NixieText.value(tank).equals("43%"),
            "A red tank blinks its tag with LOW; its level is 43%: "+NixieText.text(tank,10)+" "+NixieText.value(tank));
        var valve=new InstrumentBoardBlockEntity.GraphNode(new PlantTopologyScanner.Node(BlockPos.ZERO,DeviceType.CONTROL_VALVE,"FCV-1001",Items.AIR));
        valve.loaded=true;valve.opening=.6f;
        var reactor=new InstrumentBoardBlockEntity.GraphNode(new PlantTopologyScanner.Node(BlockPos.ZERO,DeviceType.REACTOR,"R-101",Items.AIR));
        reactor.loaded=true;reactor.tempC=452.4f;reactor.tripped=true;
        h.assertTrue(NixieText.text(valve,0).length()<=NixieText.MAX && NixieText.value(valve).equals("60%") && NixieText.value(reactor).equals("452C") && NixieText.code("",true).equals("ERR")
            && NixieText.code("gas_full",false).equals("HIGH") && String.join("/",NixieText.rows("TK-101")).equals("TK/101") && NixieText.rows("100%").length==1 && String.join("/",NixieText.rows("-214C")).equals("-214/C")
            && NixieText.rows("HIGH").length==1 && NixieText.rows("25C").length==1,"Values and codes fit six characters: "+NixieText.value(valve)+" "+NixieText.value(reactor));
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void boardKeepsTheProcessOrderWithRoomForLinesAndLinesNeitherOverlapNorCrossGauges(GameTestHelper h) {
        // Three tanks in a row along x and a fourth further away (north): facing south, x runs left to right and north is up.
        var nodes=new java.util.ArrayList<PlantTopologyScanner.Node>();
        for (int i=0;i<3;i++) nodes.add(new PlantTopologyScanner.Node(new BlockPos(10-i*5,0,0),DeviceType.TANK,"TK-"+(101+i),Items.AIR));
        nodes.add(new PlantTopologyScanner.Node(new BlockPos(5,0,-8),DeviceType.TANK,"TK-104",Items.AIR));
        var edge=(java.util.function.BiFunction<Integer,Integer,PlantTopologyScanner.Edge>)(a,b)->new PlantTopologyScanner.Edge(a,b,"",0,false,true,List.of());
        var plan=GraphicLayout.layout(new PlantTopologyScanner.Graph(nodes,List.of(edge.apply(0,1),edge.apply(1,2))),Direction.SOUTH,16,8);
        h.assertTrue(plan.fits() && plan.x()[1]-plan.x()[0]>=2 && plan.x()[2]-plan.x()[1]>=2 && plan.y()[0]==plan.y()[1] && plan.y()[1]==plan.y()[2],
            "The line runs left to right in its flow's order, whatever the world's, with a free slot between gauges: "+java.util.Arrays.toString(plan.x())+java.util.Arrays.toString(plan.y()));
        h.assertTrue(plan.x()[3]>plan.x()[2],"A tank on no line stands after the flow: "+java.util.Arrays.toString(plan.x())+java.util.Arrays.toString(plan.y()));
        // A feed tank and a utility tank on the middle unit of a three-step line: both stand clear of the line, the feed just before what it feeds.
        var more=new java.util.ArrayList<>(nodes);
        more.add(new PlantTopologyScanner.Node(new BlockPos(0,0,9),DeviceType.TANK,"TK-105",Items.AIR));
        var fed=GraphicLayout.layout(new PlantTopologyScanner.Graph(more,List.of(edge.apply(0,1),edge.apply(1,2),edge.apply(4,1))),Direction.SOUTH,16,8);
        h.assertTrue(fed.fits() && fed.x()[4]==fed.x()[0] && fed.y()[4]!=fed.y()[0],"The feed stands in the column before what it feeds, off the main line: "+java.util.Arrays.toString(fed.x())+java.util.Arrays.toString(fed.y()));
        for (int a=0;a<5;a++) for (int b=a+1;b<5;b++) h.assertTrue(!GraphicLayout.clash(fed.x()[a],fed.y()[a],DeviceType.TANK,fed.x()[b],fed.y()[b],DeviceType.TANK),"Gauges "+a+" and "+b+" overlap");
        // A cooled exchanger on the main line: its cooling water comes in at the right below and leaves at the left above (counterflow), meeting the shell from below and leaving it upward.
        var hx=new java.util.ArrayList<PlantTopologyScanner.Node>();
        for (int i=0;i<3;i++) hx.add(new PlantTopologyScanner.Node(new BlockPos(i*4,0,0),i==1 ? DeviceType.HEAT_EXCHANGER : DeviceType.TANK,"N-"+i,i==1 ? net.createkombinat.registry.CEHeating.FLUID_EXCHANGER.get().asItem() : Items.AIR));
        hx.add(new PlantTopologyScanner.Node(new BlockPos(4,0,5),DeviceType.TANK,"CW-IN",Items.AIR));
        hx.add(new PlantTopologyScanner.Node(new BlockPos(4,0,-5),DeviceType.TANK,"CW-OUT",Items.AIR));
        var shell=List.of(new BlockPos(4,1,3),new BlockPos(4,1,1));
        var water=(java.util.function.BiFunction<Integer,Integer,PlantTopologyScanner.Edge>)(a,b)->new PlantTopologyScanner.Edge(a,b,"minecraft:water",0,false,true,a==3 ? shell : shell.reversed());
        var cooled=new PlantTopologyScanner.Graph(hx,List.of(edge.apply(0,1),edge.apply(1,2),water.apply(3,1),water.apply(1,4)));
        var c=GraphicLayout.layout(cooled,Direction.SOUTH,16,10);
        h.assertTrue(c.fits() && c.x()[1]-c.x()[0]>=3 && c.x()[2]-c.x()[1]>=3 && c.x()[3]==c.x()[0] && c.y()[3]<c.y()[1] && c.x()[4]==c.x()[2] && c.y()[4]>c.y()[1],"Cooling tanks share the feed and product columns below and above the process, the long exchanger a slot further from its neighbours: "+java.util.Arrays.toString(c.x())+java.util.Arrays.toString(c.y()));
        var loop=new java.util.ArrayList<>(cooled.edges());
        loop.add(edge.apply(2,0));
        loop.add(edge.apply(5,0));
        var train=new java.util.ArrayList<>(hx);
        train.set(0,new PlantTopologyScanner.Node(BlockPos.ZERO,DeviceType.REACTOR,"R-101",Items.AIR));
        train.add(new PlantTopologyScanner.Node(new BlockPos(10,0,0),DeviceType.TANK,"TK-101",Items.AIR));
        var recycled=GraphicLayout.layout(new PlantTopologyScanner.Graph(train,loop),Direction.WEST,20,12);
        h.assertTrue(recycled.x()[5]<recycled.x()[0] && recycled.x()[0]<recycled.x()[1] && recycled.x()[1]<recycled.x()[2],"A return to the reactor keeps the exchanger between reactor and separator");
        var steam=cooled.edges().stream().map(e->e.live("create_kombinat:steam",100,true)).toList();
        var running=GraphicLayout.layout(new PlantTopologyScanner.Graph(hx,steam),Direction.NORTH,16,10);
        h.assertTrue(java.util.Arrays.equals(c.x(),running.x()) && java.util.Arrays.equals(c.y(),running.y()),"Exchanger pattern ignores current fluid and activity");
        var routes=GraphicLayout.route(6,4,new int[]{0,4,2,0,4},new int[]{1,1,1,2,2},new int[][]{{0,1},{3,4}});
        var seen=new java.util.HashSet<Long>();
        for (int i=0;i<routes.get(0).length;i+=2) {
            h.assertTrue(routes.get(0)[i]!=2 || routes.get(0)[i+1]!=1,"The line goes round the gauge between");
            seen.add((long)routes.get(0)[i]<<32|routes.get(0)[i+1]);
        }
        for (int i=0;i<routes.get(1).length;i+=2) h.assertTrue(!seen.contains((long)routes.get(1)[i]<<32|routes.get(1)[i+1]),"The two lines share no slot");
        // A feed and a return between two gauges on the top row: the return goes round below, clear of the tag plates hanging under the gauges.
        var back=GraphicLayout.route(5,4,new int[]{1,3},new int[]{3,3},new int[][]{{0,1},{1,0}},new int[2][],null,new boolean[2]).get(1);
        for (int i=0;i+3<back.length;i+=2) h.assertTrue(back[i+1]!=2 || back[i+3]!=2,"The return runs under the plates: "+java.util.Arrays.toString(back));
        var recycle=GraphicLayout.loops(8,plan.x(),plan.y(),new boolean[4],new int[][]{{2,0}});
        h.assertTrue(recycle[0]!=null && recycle[0].length>0,"Return path uses the diagram loop lane");
        h.succeed();
    }

    // ---- Pull control ----

    private static final BlockPos PULL=new BlockPos(1,2,0),SCREEN=new BlockPos(3,4,3);

    private static void fillPercent(GameTestHelper h,BlockPos pos,int percent) {
        var inventory=((FluidTankBlockEntity)h.getBlockEntity(pos)).getTankInventory();
        inventory.setFluid(percent==0 ? FluidStack.EMPTY : new FluidStack(Fluids.WATER,inventory.getCapacity()*percent/100));
    }

    /** Source tank, valve (UNLINKED), pipe, sink tank in a row along z, and a 3x2 screen linked from the source. Calls {@code then} with the screen once the panels have joined. */
    private static void pullPlant(GameTestHelper h,java.util.function.Consumer<InstrumentBoardBlockEntity> then) {
        h.setBlock(PULL,AllBlocks.FLUID_TANK.getDefaultState());
        h.setBlock(PULL.south(4),AllBlocks.FLUID_TANK.getDefaultState());
        for (int z:new int[]{1,3}) h.setBlock(PULL.south(z),AllBlocks.FLUID_PIPE.getDefaultState());
        h.setBlock(PULL.south(2),CEHeating.SMART_PIPE.get().defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z));
        for (int z:new int[]{1,3}) {
            var abs=h.absolutePos(PULL.south(z));
            h.getLevel().setBlock(abs,Block.updateFromNeighbourShapes(h.getLevel().getBlockState(abs),h.getLevel(),abs),3);
        }
        // Three tests build this plant in parallel: each hashes its own position into a frequency.
        var own=frequency(h,"pull");
        for (int z:new int[]{0,2,4}) linkAt(h,PULL.south(z),own[0],own[1]);
        boardOf(h,SCREEN,own[0],own[1],screen->{
            h.assertTrue(screen.nodes.size()==3,"Three devices: "+screen.nodes.size());
            then.accept(screen);
        });
    }

    private static int node(GameTestHelper h,InstrumentBoardBlockEntity screen,BlockPos at) {
        for (int i=0;i<screen.nodes.size();i++) if (screen.nodes.get(i).info.root().equals(h.absolutePos(at))) return i;
        throw new AssertionError("No node at "+at);
    }

    private static SmartControlPipeBlockEntity valve(GameTestHelper h) { return (SmartControlPipeBlockEntity)h.getBlockEntity(PULL.south(2)); }

    @GameTest(template="test_petrochemical",timeoutTicks=120)
    public static void pullModeOpensTheUpstreamValveWithHysteresis(GameTestHelper h) {
        pullPlant(h,screen->{
            var valve=valve(h);valve.setSetting(0);
            int sink=node(h,screen,PULL.south(4));
            h.assertTrue(screen.apply(sink,80,30,true,false),"Settings accepted");
            int[][] steps={{10,100},{90,0},{50,0},{20,100}};
            for (int[] step:steps) {
                fillPercent(h,PULL.south(4),step[0]);
                screen.refresh(h.getLevel());
                h.assertTrue(valve.setting()==step[1],"Sink at "+step[0]+"% sets the valve to "+step[1]+", it is "+valve.setting());
            }
            fillPercent(h,PULL.south(4),10);screen.refresh(h.getLevel());
            h.assertTrue(screen.nodes.get(sink).led==InstrumentBoardBlockEntity.BLUE,"A requesting sink shows the blue LED");
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=120)
    public static void emergencyStopHoldsTheValveClosedWhileRequesting(GameTestHelper h) {
        pullPlant(h,screen->{
            var valve=valve(h);valve.setSetting(0);
            int sink=node(h,screen,PULL.south(4));
            fillPercent(h,PULL.south(4),10);
            h.assertTrue(screen.apply(sink,80,30,true,true),"Settings accepted");
            screen.refresh(h.getLevel());
            h.assertTrue(valve.setting()==0,"The estop keeps the valve shut though the sink is requesting: "+valve.setting());
            h.assertTrue(screen.apply(sink,80,30,true,false),"Settings accepted");
            h.assertTrue(valve.setting()==100,"Released, the request opens it: "+valve.setting());
            h.assertTrue(screen.apply(node(h,screen,PULL.south(2)),80,30,false,true) && valve.setting()==0,"An estop on the valve itself closes it: "+valve.setting());
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=120)
    public static void settingsAreValidatedOnTheServer(GameTestHelper h) {
        pullPlant(h,screen->{
            int sink=node(h,screen,PULL.south(4));
            h.assertTrue(!screen.apply(sink,50,50,true,false) && !screen.apply(sink,30,50,true,false),"A restart threshold at or above the target is refused");
            h.assertTrue(!screen.apply(sink,101,30,true,false) && !screen.apply(sink,80,-1,true,false) && !screen.apply(9,80,30,true,false),"Out-of-range values and nodes are refused");
            h.assertTrue(screen.nodes.get(sink).target==80 && !screen.nodes.get(sink).pull,"A refused update changes nothing");
            var player=h.makeMockPlayer(GameType.CREATIVE);
            var packet=new DcsPackets.GraphicNodeSettings(screen.getBlockPos(),sink,90,20,true,false);
            player.setPos(Vec3.atCenterOf(screen.getBlockPos().offset(40,0,0)));
            h.assertTrue(!DcsPackets.applyGraphic(player,packet) && !screen.nodes.get(sink).pull,"A player 40 blocks away is refused");
            player.setPos(Vec3.atCenterOf(screen.getBlockPos().relative(Direction.NORTH,2)));
            h.assertTrue(DcsPackets.applyGraphic(player,packet) && screen.nodes.get(sink).target==90 && screen.nodes.get(sink).restart==20 && screen.nodes.get(sink).pull,"A player in reach is accepted");
            h.succeed();
        });
    }
}

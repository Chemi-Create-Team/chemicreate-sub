package net.createkombinat.gametest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.createkombinat.CreateKombinat;
import net.createkombinat.chemistry.DistillationProfile;
import net.createkombinat.dcs.ColumnDiagram;
import net.createkombinat.dcs.DeviceType;
import net.createkombinat.dcs.GraphicLayout;
import net.createkombinat.dcs.GraphicRoutes;
import net.createkombinat.dcs.PlantTopologyScanner;
import net.createkombinat.registry.CEHeating;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class GraphicRoutesGameTests {
    private static PlantTopologyScanner.Graph exchanger(boolean directed,String utility) {
        var nodes=List.of(
            new PlantTopologyScanner.Node(new BlockPos(-5,0,0),DeviceType.REACTOR,"R-101",Items.AIR),
            new PlantTopologyScanner.Node(BlockPos.ZERO,DeviceType.HEAT_EXCHANGER,"E-102",CEHeating.FLUID_EXCHANGER.get().asItem()),
            new PlantTopologyScanner.Node(new BlockPos(8,0,0),DeviceType.SEPARATOR,"V-101",Items.AIR),
            new PlantTopologyScanner.Node(new BlockPos(0,4,0),DeviceType.TANK,"TK-108",Items.AIR),
            new PlantTopologyScanner.Node(new BlockPos(3,4,0),DeviceType.TANK,"TK-107",Items.AIR));
        var edges=List.of(
            new PlantTopologyScanner.Edge(0,1,"process",0,false,directed,List.of(new BlockPos(-1,0,0))),
            new PlantTopologyScanner.Edge(1,2,"process",0,false,directed,List.of(new BlockPos(4,0,0))),
            new PlantTopologyScanner.Edge(3,1,utility,0,false,directed,List.of(new BlockPos(0,1,0))),
            new PlantTopologyScanner.Edge(1,4,utility,0,false,directed,List.of(new BlockPos(3,1,0))));
        return new PlantTopologyScanner.Graph(nodes,edges);
    }

    /** The two points nearest the exchanger, in order from the symbol outward. */
    private static int[] nozzle(int[] path,boolean receiving) {
        if (path.length<4) return path;
        int k=path.length-2;
        return receiving ? Arrays.copyOf(path,4) : new int[]{path[k],path[k+1],path[k-2],path[k-1]};
    }

    private static void expectNozzle(GameTestHelper h,int[] path,boolean receiving,int... expected) {
        h.assertTrue(Arrays.equals(nozzle(path,receiving),expected),"Expected nozzle "+Arrays.toString(expected)+", route "+Arrays.toString(path));
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void e102KeepsItsTubeAndShellPortsEvenWithReversedNeighboursAndLiveFluidChanges(GameTestHelper h) {
        // R-101 is on the right and V-101 on the left: simply routing across to the nearest side would swap E-102's tube ports.
        int[] x={12,7,2,12,2},y={6,6,6,2,10};
        var routes=GraphicRoutes.route(16,14,x,y,exchanger(true,"minecraft:water"));
        expectNozzle(h,routes.get(0),true,7,6,6,6);
        expectNozzle(h,routes.get(1),false,7,6,8,6);
        expectNozzle(h,routes.get(2),true,7,6,7,5);
        expectNozzle(h,routes.get(3),false,7,6,7,7);
        for (String fluid:List.of("","create_kombinat:steam")) {
            var changed=GraphicRoutes.route(16,14,x,y,exchanger(true,fluid));
            for (int i=0;i<routes.size();i++) h.assertTrue(Arrays.equals(routes.get(i),changed.get(i)),"A live fluid change moved E-102's route "+i);
        }
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void undirectedExchangerLinesUseSeparatePortsOfEachCircuit(GameTestHelper h) {
        // Both neighbouring devices on a circuit favour the same port. The second line must take the remaining port.
        int[] x={2,7,2,12,12},y={4,6,8,2,10};
        var routes=GraphicRoutes.route(16,14,x,y,exchanger(false,""));
        expectNozzle(h,routes.get(0),true,7,6,6,6);
        expectNozzle(h,routes.get(1),false,7,6,8,6);
        expectNozzle(h,routes.get(2),true,7,6,7,5);
        expectNozzle(h,routes.get(3),false,7,6,7,7);
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void separateRunsChooseDifferentSidesOfTheSameTank(GameTestHelper h) {
        var nodes=new ArrayList<PlantTopologyScanner.Node>();
        for (int i=0;i<3;i++) nodes.add(new PlantTopologyScanner.Node(new BlockPos(i,0,0),DeviceType.TANK,"TK-"+i,Items.AIR));
        var graph=new PlantTopologyScanner.Graph(nodes,List.of(
            new PlantTopologyScanner.Edge(0,1,"",0,false,true,List.of(new BlockPos(0,1,0))),
            new PlantTopologyScanner.Edge(0,2,"",0,false,true,List.of(new BlockPos(0,2,0)))));
        var paths=GraphicRoutes.route(12,8,new int[]{2,5,9},new int[]{3,3,3},graph);
        expectNozzle(h,paths.getFirst(),false,2,3,3,3);
        expectNozzle(h,paths.getLast(),false,2,3,2,4);
        var run=paths.getLast();
        for (int i=2;i<run.length-2;i+=2)
            h.assertTrue(run[i+1]!=3 || run[i]>5,"The long run clears the nearer tank and pipe");
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void exchangerBanksKeepTheirUtilityRunsVertical(GameTestHelper h) {
        var nodes=new ArrayList<PlantTopologyScanner.Node>();
        var edges=new ArrayList<PlantTopologyScanner.Edge>();
        var item=CEHeating.FLUID_EXCHANGER.get().asItem();
        for (int i=0;i<3;i++) {
            var root=new BlockPos(i*8,0,0);
            int index=nodes.size();
            nodes.add(new PlantTopologyScanner.Node(root,DeviceType.HEAT_EXCHANGER,"E-"+i,item));
            nodes.add(new PlantTopologyScanner.Node(root.below(3),DeviceType.TANK,"IN-"+i,Items.AIR));
            nodes.add(new PlantTopologyScanner.Node(root.above(3),DeviceType.TANK,"OUT-"+i,Items.AIR));
            var valve=new PlantTopologyScanner.Fitting("valve",.5f,root.below(),null);
            edges.add(new PlantTopologyScanner.Edge(index+1,index,"",0,false,true,List.of(root.below()),List.of(valve)));
            edges.add(new PlantTopologyScanner.Edge(index,index+2,"",0,false,true,List.of(root.above())));
            if (i>0) edges.add(new PlantTopologyScanner.Edge(index-3,index,"",0,false,true,List.of(root.west(4),root.west())));
        }
        for (var order:List.of(edges,edges.reversed())) {
            var graph=new PlantTopologyScanner.Graph(nodes,order);
            var plan=GraphicLayout.layout(graph,Direction.SOUTH,18,12);
            h.assertTrue(plan.fits(),"The exchanger bank fits");
            var x=plan.x();var y=plan.y();
            var routes=GraphicRoutes.route(18,12,x,y,graph);
            for (int i=0;i<9;i+=3) {
                h.assertTrue(x[i]==x[i+1] && x[i]==x[i+2] && y[i+1]==y[i]-2 && y[i+2]==y[i]+2,"Utility tanks stay on the exchanger axis");
                h.assertTrue(y[i]==y[0] && (i==0 || x[i]==x[i-3]+2),"The process remains straight");
            }
            for (int i=0;i<order.size();i++) {
                var edge=order.get(i);
                int a=edge.from(),b=edge.to();
                var path=routes.get(i);
                h.assertTrue(path.length==2*(1+Math.abs(x[a]-x[b])+Math.abs(y[a]-y[b])),"No detour on line "+i);
                for (int j=0;j<path.length;j+=2)
                    h.assertTrue(x[a]==x[b] ? path[j]==x[a] : path[j+1]==y[a],"Line stays on its axis");
            }
        }
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void aRecycleCannotReverseTheDownstreamProcess(GameTestHelper h) {
        var nodes=new ArrayList<PlantTopologyScanner.Node>();
        for (String tag:List.of("R-101","R-102","R-103","R-104","R-105"))
            nodes.add(new PlantTopologyScanner.Node(new BlockPos(nodes.size(),0,0),DeviceType.STIRRED_TANK,tag,Items.AIR));
        var edges=new ArrayList<PlantTopologyScanner.Edge>();
        for (int[] pair:new int[][]{{4,0},{4,2},{2,3},{3,2},{3,0},{0,1}})
            edges.add(new PlantTopologyScanner.Edge(pair[0],pair[1],"",0,false,true,List.of()));
        var graph=new PlantTopologyScanner.Graph(nodes,edges);
        var plan=GraphicLayout.layout(graph,Direction.SOUTH,16,10);
        var x=plan.x();
        h.assertTrue(plan.fits() && x[4]<x[2] && x[2]<x[3] && x[3]<x[0] && x[0]<x[1],"Only the recycle goes back");
        h.succeed();
    }

    private static void checkColumnRoutes(GameTestHelper h,int height,int cols,int rows) {
        var root=new BlockPos(10,20,30);
        var tower=new PlantTopologyScanner.Node(root,DeviceType.COLUMN,"T-101",Items.AIR,height);
        int feedLayer=DistillationProfile.feedLayer(height);
        var nodes=new ArrayList<PlantTopologyScanner.Node>();
        var edges=new ArrayList<PlantTopologyScanner.Edge>();
        nodes.add(tower);
        nodes.add(new PlantTopologyScanner.Node(root.offset(-2,feedLayer,0),DeviceType.TANK,"TK-100",Items.AIR));
        edges.add(new PlantTopologyScanner.Edge(1,0,"",0,false,true,List.of(root.offset(-1,feedLayer,0))));

        int[] outlets=new int[6];
        for (int cut:new int[]{3,5,1,4,2}) {
            int layer=DistillationProfile.fractionLayer(cut,height,5);
            int tank=nodes.size();
            outlets[cut]=tank;
            int distance=3*(6-cut);
            nodes.add(new PlantTopologyScanner.Node(root.offset(2,0,distance),DeviceType.TANK,"TK-"+(100+tank),Items.AIR));
            var pipes=new ArrayList<BlockPos>();
            for (int z=0;z<=distance;z++) pipes.add(root.offset(1,layer,z));
            for (int y=layer-1;y>=0;y--) pipes.add(root.offset(1,y,distance));
            edges.add(new PlantTopologyScanner.Edge(0,tank,"",0,false,true,pipes));
        }
        var graph=new PlantTopologyScanner.Graph(nodes,edges);
        var plan=GraphicLayout.layout(graph,Direction.SOUTH,cols,rows);
        h.assertTrue(plan.fits(),"Column and tanks must fit on "+cols+"x"+rows);
        var x=plan.x();var y=plan.y();
        h.assertTrue(x[1]<x[0],"Feed tank must be left of the column");
        for (int cut=1;cut<=5;cut++) {
            int tank=outlets[cut];
            h.assertTrue(x[tank]>x[0],"Outlet tank "+cut+" must be right of the column");
            if (cut>1) h.assertTrue(y[outlets[cut-1]]>y[tank],"Outlet tanks must follow the actual tap heights");
        }

        int radius=ColumnDiagram.radius(tower,y[0],rows);
        h.assertTrue(y[0]-radius>=0 && y[0]+radius<rows,"Column symbol extends outside the board");
        var dividers=ColumnDiagram.dividers(tower,0,edges,radius);
        h.assertTrue(dividers.length==height-1 && radius>=2,"Tower and internal trays must be visible");
        var routes=GraphicRoutes.route(cols,rows,x,y,graph);
        h.assertTrue(routes.size()==edges.size(),"Expected a route for every column connection");
        for (int i=0;i<edges.size();i++) {
            var edge=edges.get(i);
            boolean feed=edge.to()==0;
            int layer=(feed ? edge.pipes().getLast() : edge.pipes().getFirst()).getY()-root.getY();
            var path=routes.get(i);
            h.assertTrue(path.length>=4 && path.length%2==0,"Missing or incomplete column route "+i);
            int end=feed ? 0 : path.length-2;
            int tapY=y[0]+Math.round(2f*radius*layer/(height-1))-radius;
            if (rows>=14) h.assertTrue((layer==0 || dividers[layer-1]<tapY-y[0]) && (layer==height-1 || dividers[layer]>tapY-y[0]),"Nozzle is inside its actual tray");
            h.assertTrue(path[end]==x[0] && path[end+1]==tapY,"Column route "+i+" must meet its actual tap at "+x[0]+","+tapY);
            for (int k=0;k<path.length;k+=2)
                h.assertTrue(path[k]>=0 && path[k]<cols && path[k+1]>=0 && path[k+1]<rows,"Column route "+i+" extends outside the board");
        }
        for (int i=0;i<nodes.size();i++)
            h.assertTrue(x[i]>=0 && x[i]<cols && y[i]>=0 && y[i]<rows,"Device "+i+" extends outside the board");
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void referenceColumnRoutesFollowActualTapHeights(GameTestHelper h) {
        checkColumnRoutes(h,25,16,14);
        checkColumnRoutes(h,25,10,8);
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void maximumHeightColumnRoutesFollowScaledTapHeights(GameTestHelper h) {
        checkColumnRoutes(h,30,16,14);
        checkColumnRoutes(h,30,10,8);
        h.succeed();
    }
}

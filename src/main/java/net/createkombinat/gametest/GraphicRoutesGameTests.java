package net.createkombinat.gametest;

import java.util.Arrays;
import java.util.List;
import net.createkombinat.CreateKombinat;
import net.createkombinat.dcs.DeviceType;
import net.createkombinat.dcs.GraphicRoutes;
import net.createkombinat.dcs.PlantTopologyScanner;
import net.createkombinat.registry.CEHeating;
import net.minecraft.core.BlockPos;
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
        expectNozzle(h,routes.get(0),true,6,6,5,6);
        expectNozzle(h,routes.get(1),false,8,6,9,6);
        expectNozzle(h,routes.get(2),true,8,6,8,5);
        expectNozzle(h,routes.get(3),false,6,6,6,7);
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
        expectNozzle(h,routes.get(0),true,6,6,5,6);
        expectNozzle(h,routes.get(1),false,8,6,9,6);
        expectNozzle(h,routes.get(2),true,8,6,8,5);
        expectNozzle(h,routes.get(3),false,6,6,6,7);
        h.succeed();
    }
}

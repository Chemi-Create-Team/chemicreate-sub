package net.createkombinat.gametest;

import net.createkombinat.CreateKombinat;
import net.createkombinat.block.entity.InstrumentBoardBlockEntity;
import net.createkombinat.dcs.DeviceType;
import net.createkombinat.dcs.NixieText;
import net.createkombinat.dcs.PidSnapshot;
import net.createkombinat.dcs.PlantTopologyScanner;
import net.createkombinat.registry.CEHeating;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateKombinat.MOD_ID)
@PrefixGameTestTemplate(false)
public class InstrumentBoardWaitGameTests {
    private static InstrumentBoardBlockEntity.GraphNode node(DeviceType type) {
        return new InstrumentBoardBlockEntity.GraphNode(new PlantTopologyScanner.Node(BlockPos.ZERO,type,"E-101",CEHeating.FLUID_EXCHANGER.get().asItem()));
    }

    private static PidSnapshot.NodeView view(InstrumentBoardBlockEntity.GraphNode node,boolean loaded,boolean running,boolean alarm,String status,boolean tripped) {
        float nan=Float.NaN;
        return new PidSnapshot.NodeView(node.info.tag(),node.info.type().name(),node.info.root(),0,0,true,loaded,nan,nan,nan,running,alarm,status,nan,"",nan,0,0,"","",1,false,tripped);
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void intermittentExchangerWaitsShowStandby(GameTestHelper h) {
        var n=node(DeviceType.HEAT_EXCHANGER);
        n.update(view(n,true,true,false,"x_exchange",false),100,95);
        h.assertTrue(n.led==InstrumentBoardBlockEntity.GREEN,"Running exchanger is green");
        for (String status:new String[]{"x_two_streams","x_materials","x_temperature_delta","output"}) {
            n.update(view(n,true,false,false,status,false),120,115);
            h.assertTrue(n.led==InstrumentBoardBlockEntity.GREEN && n.status.equals("standby"),"Intermittent "+status+" is standby");
            h.assertTrue(!n.running && n.ring==0 && NixieText.text(n,10).equals("E-101"),"Standby keeps real run state and does not flash an alarm");
        }
        n.update(view(n,true,false,false,"x_two_streams",false),159,100);
        h.assertTrue(n.led==InstrumentBoardBlockEntity.GREEN,"Grace lasts until 60 ticks after running");
        n.update(view(n,true,false,false,"x_two_streams",false),160,100);
        h.assertTrue(n.led==InstrumentBoardBlockEntity.YELLOW,"Extended feed wait becomes visible");
        n.update(view(n,true,false,false,"output",false),399,100);
        h.assertTrue(n.led==InstrumentBoardBlockEntity.GREEN && !n.running,"Batch outlet waits keep the tag lit for up to 15 s");
        n.update(view(n,true,false,false,"output",false),400,100);
        h.assertTrue(n.led==InstrumentBoardBlockEntity.RED && n.status.equals("output") && NixieText.text(n,10).equals("HIGH"),"Prolonged outlet block raises HIGH");
        n.update(view(n,true,true,false,"x_exchange",false),420,415);
        n.update(view(n,true,false,false,"output",false),440,435);
        h.assertTrue(n.led==InstrumentBoardBlockEntity.GREEN,"An exchange between board samples keeps the tag lit");
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=20)
    public static void exchangerGracePreservesRealAlarms(GameTestHelper h) {
        var n=node(DeviceType.HEAT_EXCHANGER);
        n.update(view(n,true,false,false,"output",false),100,-1);
        h.assertTrue(n.led==InstrumentBoardBlockEntity.RED,"Never-running blocked exchanger alarms immediately");
        for (String status:new String[]{"frozen","fouled","blocked"}) {
            n.update(view(n,true,true,false,"x_exchange",false),110,105);
            n.update(view(n,true,false,true,status,false),120,115);
            h.assertTrue(n.led==InstrumentBoardBlockEntity.RED && n.status.equals(status),"Explicit "+status+" alarm bypasses grace");
        }
        n.update(view(n,true,true,false,"x_exchange",false),130,125);
        n.update(view(n,true,false,false,"output",true),140,135);
        h.assertTrue(n.led==InstrumentBoardBlockEntity.RED && NixieText.text(n,10).equals("ERR"),"Trip bypasses grace");
        n.update(view(n,true,true,false,"x_exchange",false),150,145);
        n.estop=true;
        n.update(view(n,true,false,false,"output",false),160,145);
        h.assertTrue(n.led==InstrumentBoardBlockEntity.RED,"Emergency stop bypasses grace");
        n.estop=false;
        n.update(view(n,true,true,false,"x_exchange",false),170,165);
        n.update(view(n,false,false,false,"",false),180,175);
        h.assertTrue(n.led==InstrumentBoardBlockEntity.GREY,"Unloaded exchanger is grey");
        n.update(view(n,true,false,false,"output",false),190,-1);
        h.assertTrue(n.led==InstrumentBoardBlockEntity.RED,"No recent exchange after load");
        var other=node(DeviceType.REACTOR);
        other.update(view(other,true,true,false,"running",false),200,195);
        other.update(view(other,true,false,false,"output",false),210,205);
        h.assertTrue(other.led==InstrumentBoardBlockEntity.RED,"Other devices retain the existing alarm policy");
        h.succeed();
    }
}

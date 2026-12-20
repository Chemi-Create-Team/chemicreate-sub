package net.createkombinat.block.entity;

import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.*;
import net.createkombinat.block.InstrumentBoardBlock;
import net.createkombinat.dcs.GraphicLayout;
import net.createkombinat.dcs.ColumnDiagram;
import net.createkombinat.dcs.PidSnapshot;
import net.createkombinat.dcs.PlantNetworkSavedData;
import net.createkombinat.dcs.PlantTopologyScanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.createkombinat.dcs.DeviceType;
import net.createkombinat.registry.CEHeating;

/**
 * One block of a process graphic panel. Joined panels share one screen: the bottom-left block (seen from the front) is the controller and alone holds the plant graph,
 * its slot layout and the live values; every block stores where its controller is. The controller refreshes the live values once a second and syncs when they change.
 */
public class InstrumentBoardBlockEntity extends SmartBlockEntity implements com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation {
    public static final int GREY=0,GREEN=1,BLUE=2,YELLOW=3,RED=4,SLOTS_PER_BLOCK=2;
    private static final int EXCHANGER_WAIT_GRACE=60,EXCHANGER_OUTPUT_GRACE=300;

    /** A placed device: the scanned data, its slot (y counted from the bottom) and the values the screen draws. NaN means "none". */
    public static class GraphNode {
        public final PlantTopologyScanner.Node info;
        public int slotX,slotY,led=GREY;
        public boolean loaded,running,tripped;
        public float ring=Float.NaN,fill=Float.NaN,tempC=Float.NaN,pressureMPa=Float.NaN,opening=Float.NaN,flowRate=Float.NaN;
        public String status="";
        /** Pull control (spec 5.2), kept per node: target and restart fill in percent, pull mode, emergency stop, and the hysteresis state (0 none yet, 1 requesting, 2 satisfied). */
        public int target=80,restart=30,state;
        public boolean pull,estop;
        public GraphNode(PlantTopologyScanner.Node info) { this.info=info; }

        /** Vessels can pull: a request is raised by their fill level. */
        public boolean vessel() { return switch (info.type()) { case TANK,SEPARATOR,COLUMN,ABSORBER,REACTOR,STIRRED_TANK,REACTION_TOWER -> true; default -> false; }; }

        /** Takes the new values; true when any differs. */
        public boolean update(PidSnapshot.NodeView v,long tick,long lastExchange) {
            int oldState=state;
            if (!pull || !vessel()) state=0;
            else if (v.loaded() && !Float.isNaN(v.level())) { float percent=v.level()*100;if (percent<=restart) state=1;else if (percent>=target) state=2; }
            boolean standby=exchangerStandby(v,tick,lastExchange);
            String newStatus=standby ? "standby" : v.status();
            int newLed=estop ? RED : state==1 && v.loaded() && !v.tripped() ? BLUE : standby ? GREEN : led(v);
            float newRing=v.type().equals(DeviceType.CONTROL_VALVE.name()) ? v.opening() : Float.isNaN(v.level()) ? (v.loaded() && v.running() ? 1 : 0) : v.level();
            boolean same=oldState==state && led==newLed && loaded==v.loaded() && running==v.running() && tripped==v.tripped() && status.equals(newStatus)
                && Float.compare(ring,newRing)==0 && Float.compare(fill,v.level())==0 && Float.compare(tempC,v.temperatureC())==0 && Float.compare(pressureMPa,v.pressureMPa())==0
                && Float.compare(opening,v.opening())==0 && Float.compare(flowRate,v.flowRate())==0;
            led=newLed;loaded=v.loaded();running=v.running();tripped=v.tripped();status=newStatus;ring=newRing;fill=v.level();tempC=v.temperatureC();pressureMPa=v.pressureMPa();opening=v.opening();flowRate=v.flowRate();
            return !same;
        }

        private boolean exchangerStandby(PidSnapshot.NodeView v,long tick,long lastExchange) {
            if (info.type()!=DeviceType.HEAT_EXCHANGER || !v.loaded() || v.running() || estop || v.tripped() || v.alarm()) return false;
            int grace=v.status().equals("output") ? EXCHANGER_OUTPUT_GRACE : EXCHANGER_WAIT_GRACE;
            if (lastExchange<0 || tick<lastExchange || tick-lastExchange>=grace) return false;
            return normalExchangeWait(v.status());
        }

        public static boolean normalExchangeWait(String status) {
            return switch (status) {
                case "output","x_two_streams","x_materials","x_temperature_delta" -> true;
                default -> false;
            };
        }
    }

    /** The LED colour of a node. Hook for the pull control: BLUE (requesting) is chosen here before the checks below. */
    static int led(PidSnapshot.NodeView v) {
        if (!v.loaded()) return GREY;
        if (v.tripped() || v.alarm()) return RED;
        if (v.running()) return GREEN;
        // GoggleSpec's reasons: maintenance, hatch, full outlet and missing feed are alarms; heat, pressure, power, recipe and any other wait are condition holds.
        return switch (v.status()) {
            case "fouled","blocked","frozen","hatch","lid","output","gas_output","gas_full","products_full","feed","no_feed","idle","input" -> RED;
            default -> YELLOW;
        };
    }

    /** The controller of this screen; this block's own position until the panels have grouped. */
    public BlockPos controller;
    /** Screen size in blocks (controller only). */
    public int w=1,h=1;
    /** The slot count still missing when the screen is too small (0 = fits). */
    public int required;
    public final List<GraphNode> nodes=new ArrayList<>();
    public List<PlantTopologyScanner.Edge> edges=new ArrayList<>();

    public InstrumentBoardBlockEntity(BlockPos pos,BlockState state) { super(CEHeating.INSTRUMENT_BOARD_ENTITY.get(),pos,state);controller=pos; }

    /** The frequency, set like a redstone link's on the left edge of the controller; the received redstone signal is ignored. */
    public LinkBehaviour link;

    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        link=LinkBehaviour.receiver(this,ValueBoxTransform.Dual.makeSlots(net.createkombinat.block.InstrumentBoardBlock.FrequencySlot::new),signal->{});
        behaviours.add(link);
    }

    public boolean isController() { return worldPosition.equals(controller); }

    // The graph owns its grid. Regrouping a wall only changes the viewport.
    private int diagramCols,diagramRows;

    private void sizeDiagram(List<PlantTopologyScanner.Node> devices) {
        int n=devices.size();
        boolean column=devices.stream().anyMatch(node->node.columnHeight()>0);
        diagramCols=Math.min(2*InstrumentBoardBlock.MAX_W,Math.max(column ? 16 : 6,2*n));
        diagramRows=Math.min(2*InstrumentBoardBlock.MAX_H,Math.max(column ? 14 : devices.stream().anyMatch(node->node.type()==DeviceType.HEAT_EXCHANGER) ? 8 : 4,2*(int)Math.ceil(Math.sqrt(n))+2));
    }

    public int cols() { return nodes.isEmpty() ? w*SLOTS_PER_BLOCK : diagramCols; }

    public int rows() { return nodes.isEmpty() ? h*SLOTS_PER_BLOCK : diagramRows; }

    public float diagramScale() { return Math.min(1f,Math.min((float)w*SLOTS_PER_BLOCK/cols(),(float)h*SLOTS_PER_BLOCK/rows())); }

    public float insetX() { return (w-cols()*diagramScale()/SLOTS_PER_BLOCK)/2; }

    public float insetY() { return (h-rows()*diagramScale()/SLOTS_PER_BLOCK)/2; }

    /** The controller's entity, or null when it is not loaded. */
    public InstrumentBoardBlockEntity controllerBE() { return level!=null && level.getBlockEntity(controller) instanceof InstrumentBoardBlockEntity be ? be : null; }

    /** Joins this block to a screen. A new controller takes over the frequency of the one before; the controller lays its plant out again on the next update, keeping each device's settings. */
    public void setGroup(BlockPos controller,int w,int h) {
        if (!controller.equals(this.controller) && controller.equals(worldPosition) && level!=null && level.getBlockEntity(this.controller) instanceof InstrumentBoardBlockEntity old && old.link!=null) link.copyItemsFrom(old.link);
        this.controller=controller;this.w=w;this.h=h;
        if (!isController()) { nodes.clear();edges=new ArrayList<>();required=0; }
        signature="";
        setChanged();sendData();
    }

    /** Rebuild slots saved by older versions before publishing them to the router. */
    private void fitToScreen() {
        var graph=new PlantTopologyScanner.Graph(nodes.stream().map(n->n.info).toList(),edges);
        var layout=GraphicLayout.layout(graph,getBlockState().getValue(InstrumentBoardBlock.FACING),diagramCols,diagramRows);
        if (!layout.fits()) {
            required=layout.required();
            nodes.clear();edges=new ArrayList<>();
            return;
        }
        for (int i=0;i<nodes.size();i++) {
            nodes.get(i).slotX=layout.x()[i];nodes.get(i).slotY=layout.y()[i];
        }
    }

    /** Sets the two frequency items, as clicking them into the slots does. */
    public void frequency(net.minecraft.world.item.ItemStack first,net.minecraft.world.item.ItemStack last) { link.setFrequency(true,first);link.setFrequency(false,last); }

    /** What the last layout was made from: the devices, and the connections with every pipe and fitting along them, so a line laid again another way is redrawn. */
    private String signature="";

    /** Lays out the plant of this board's frequency when its devices or connections changed. Returns the number of devices placed, or -N when the screen needs N slots. */
    public int update(ServerLevel server) {
        var data=PlantNetworkSavedData.get(server.getServer());
        var network=data.network(InstrumentLinkBlockEntity.networkOf(link.getNetworkKey()));
        var graph=network==null ? new PlantTopologyScanner.Graph(List.of(),List.of()) : PlantTopologyScanner.of(server,network);
        var sign=graph.nodes().stream().map(n->n.root().asLong()+n.type().name()+n.tag()+n.item()+"/"+n.columnHeight()).toList()+"|"+graph.edges().stream().map(e->e.from()+">"+e.to()+e.directed()+e.fluid()+e.pipes()+e.fittings()).toList();
        if (sign.equals(signature)) return required>0 ? -required : nodes.size();
        signature=sign;
        sizeDiagram(graph.nodes());
        var layout=GraphicLayout.layout(graph,getBlockState().getValue(InstrumentBoardBlock.FACING),diagramCols,diagramRows);
        var kept=new HashMap<BlockPos,GraphNode>();
        for (var old:nodes) kept.put(old.info.root(),old);
        nodes.clear();edges=new ArrayList<>();
        required=layout.fits() ? 0 : layout.required();
        if (layout.fits()) {
            for (int i=0;i<graph.nodes().size();i++) {
                var node=new GraphNode(graph.nodes().get(i));
                node.slotX=layout.x()[i];node.slotY=layout.y()[i];
                var old=kept.get(node.info.root());
                if (old!=null) { node.target=old.target;node.restart=old.restart;node.pull=old.pull;node.estop=old.estop;node.state=old.state; }
                nodes.add(node);
            }
            edges.addAll(graph.edges());
        }
        refresh(server);
        setChanged();sendData();
        return layout.fits() ? nodes.size() : -layout.required();
    }

    @Override public void tick() {
        super.tick();
        if (!isController() || !(level instanceof ServerLevel server)) return;
        long time=level.getGameTime();
        // Pipes built or changed after the links were placed are found by rescanning the network every 5 s.
        if (time%100==0) {
            var data=PlantNetworkSavedData.get(server.getServer());
            var network=data.network(InstrumentLinkBlockEntity.networkOf(link.getNetworkKey()));
            if (network!=null) data.rescan(server,network);
        }
        if (time%20==0) { update(server);if (!nodes.isEmpty()) refresh(server); }
    }

    /** Reads every device and pipe again; syncs only when something changed. */
    public void refresh(ServerLevel server) {
        boolean changed=false;
        var probe=new PlantNetworkSavedData.Node();
        long tick=server.getGameTime();
        for (var node:nodes) {
            probe.device=GlobalPos.of(server.dimension(),node.info.root());probe.type=node.info.type().name();probe.tag=node.info.tag();
            var view=PidSnapshot.view(server,probe);
            // The board samples every 20 ticks. A short exchange between samples still counts.
            long lastExchange=view.loaded() && node.info.type()==DeviceType.HEAT_EXCHANGER
                && server.getBlockEntity(node.info.root()) instanceof ReactorMachineBlockEntity machine
                ? machine.thermal().lastExchangeTick() : -1;
            changed|=node.update(view,tick,lastExchange);
        }
        changed|=control(server);
        for (int i=0;i<edges.size();i++) {
            var edge=edges.get(i);
            // The network's edges carry no pipe list, only the fluid found moving in their pipes at the last rescan (every 5 s): that is the flow then.
            boolean flowing=edge.pipes().isEmpty() ? !edge.fluid().isEmpty() : PlantTopologyScanner.flowing(server,edge.pipes());
            int flow=edge.flow();
            for (int end:new int[]{edge.from(),edge.to()}) if (nodes.get(end).info.type()==DeviceType.CONTROL_VALVE && nodes.get(end).loaded) flow=Math.round(nodes.get(end).flowRate*SmartControlPipeBlockEntity.BASE_FLOW);
            var fluid=edge.fluid().isEmpty() ? PlantTopologyScanner.fluid(server,edge.pipes()) : edge.fluid();
            if (flowing!=edge.flowing() || flow!=edge.flow() || !fluid.equals(edge.fluid())) { edges.set(i,edge.live(fluid,flow,flowing));changed=true; }
        }
        if (changed) { setChanged();sendData(); }
    }

    /** The control valves upstream of a node (edges followed backwards; an undirected edge counts both ways), not looking past another vessel, which is a buffer with its own supply. */
    private Set<Integer> upstreamValves(int start) {
        var seen=new HashSet<>(List.of(start));var out=new LinkedHashSet<Integer>();var queue=new ArrayDeque<>(List.of(start));
        while (!queue.isEmpty()) {
            int cur=queue.poll();
            for (var e:edges) {
                int from=e.to()==cur ? e.from() : !e.directed() && e.from()==cur ? e.to() : -1;
                if (from<0 || !seen.add(from)) continue;
                var n=nodes.get(from);
                if (n.info.type()==DeviceType.CONTROL_VALVE) out.add(from);
                if (!n.vessel()) queue.add(from);
            }
        }
        return out;
    }

    /**
     * The pull control. A requesting vessel opens every UNLINKED control valve upstream to 100 %, a satisfied one closes them (a valve any vessel requests through stays open), and an emergency stop holds the valve itself,
     * or the valves directly upstream of a vessel, at 0 %. LOCAL and REMOTE valves keep their own set value. The mod has no generic run-permit flag on machines, so valves are all this drives; the interlocks' trip is not used.
     * Returns true when a valve was written.
     */
    boolean control(ServerLevel server) {
        var open=new HashSet<Integer>();var close=new HashSet<Integer>();var hold=new HashSet<Integer>();
        for (int i=0;i<nodes.size();i++) {
            var n=nodes.get(i);
            if (n.pull && n.vessel() && n.state!=0) (n.state==1 ? open : close).addAll(upstreamValves(i));
            if (!n.estop) continue;
            if (n.info.type()==DeviceType.CONTROL_VALVE) hold.add(i);
            else for (var e:edges) {
                int other=e.to()==i ? e.from() : !e.directed() && e.from()==i ? e.to() : -1;
                if (other>=0 && nodes.get(other).info.type()==DeviceType.CONTROL_VALVE) hold.add(other);
            }
        }
        close.removeAll(open);
        var all=new HashSet<>(open);all.addAll(close);all.addAll(hold);
        boolean wrote=false;
        for (int i:all) {
            var root=nodes.get(i).info.root();
            if (!server.hasChunkAt(root) || !(server.getBlockEntity(root) instanceof SmartControlPipeBlockEntity valve) || valve.link()!=SmartControlPipeBlockEntity.Link.UNLINKED) continue;
            int want=!hold.contains(i) && open.contains(i) ? 100 : 0;
            if (valve.setting()!=want) wrote|=net.createkombinat.dcs.ValveCommands.write(valve,want)==null;
        }
        return wrote;
    }

    /** A node's settings from the screen, checked here whatever the sender: a vessel index, 0..100 and a restart threshold below the target. */
    public boolean apply(int index,int target,int restart,boolean pull,boolean estop) {
        if (!isController() || index<0 || index>=nodes.size() || target<0 || target>100 || restart<0 || restart>=target) return false;
        var n=nodes.get(index);
        n.target=target;n.restart=restart;n.pull=pull && n.vessel();n.estop=estop;
        if (level instanceof ServerLevel server) refresh(server);
        setChanged();sendData();
        return true;
    }

    public int columnRadius(GraphNode node) {
        int r=ColumnDiagram.radius(node.info,node.slotY,rows());
        if (r>0) for (var other:nodes) if (other!=node)
            r=ColumnDiagram.clearance(r,node.slotX,node.slotY,other.slotX,other.slotY,other.info.type());
        return r;
    }

    /** The node whose slot a point on the screen's face lies in, or -1. Controller only. */
    public int nodeAt(net.minecraft.world.phys.Vec3 hit) {
        var right=getBlockState().getValue(InstrumentBoardBlock.FACING).getCounterClockWise();
        double u=(hit.x-worldPosition.getX()-.5)*right.getStepX()+(hit.z-worldPosition.getZ()-.5)*right.getStepZ(),v=hit.y-worldPosition.getY()-.5;
        int sx=(int)Math.floor((u+.5-insetX())*SLOTS_PER_BLOCK/diagramScale()),sy=(int)Math.floor((v+.5-insetY())*SLOTS_PER_BLOCK/diagramScale());
        for (int i=0;i<nodes.size();i++) if (nodes.get(i).slotX==sx && Math.abs(nodes.get(i).slotY-sy)<=columnRadius(nodes.get(i))) return i;
        return -1;
    }

    @Override public boolean addToGoggleTooltip(List<Component> tooltip,boolean sneaking) { return net.createkombinat.client.GraphicPanelHover.tooltip(this,tooltip,sneaking); }

    /** The whole screen's bounds, so it keeps drawing while its controller block is out of view. */
    public AABB screenBounds() {
        var right=getBlockState().getValue(InstrumentBoardBlock.FACING).getCounterClockWise();
        return new AABB(worldPosition).minmax(new AABB(worldPosition.relative(right,w-1).above(h-1))).inflate(1);
    }

    @Override protected void write(CompoundTag nbt,HolderLookup.Provider lookup,boolean packet) {
        super.write(nbt,lookup,packet);
        nbt.putBoolean("diagramGrid",true);
        nbt.putLong("controller",controller.asLong());
        nbt.putInt("w",w);nbt.putInt("h",h);nbt.putInt("required",required);
        var list=new ListTag();
        for (var n:nodes) {
            var tag=new CompoundTag();
            if (n.info.columnHeight()>0) tag.putInt("columnHeight",n.info.columnHeight());
            tag.putLong("root",n.info.root().asLong());tag.putString("type",n.info.type().name());tag.putString("tag",n.info.tag());tag.putString("item",BuiltInRegistries.ITEM.getKey(n.info.item()).toString());
            tag.putInt("x",n.slotX);tag.putInt("y",n.slotY);tag.putInt("led",n.led);tag.putBoolean("loaded",n.loaded);tag.putBoolean("running",n.running);tag.putBoolean("tripped",n.tripped);tag.putString("status",n.status);
            tag.putFloat("ring",n.ring);tag.putFloat("fill",n.fill);tag.putFloat("temp",n.tempC);tag.putFloat("pressure",n.pressureMPa);tag.putFloat("opening",n.opening);tag.putFloat("flowRate",n.flowRate);
            tag.putInt("target",n.target);tag.putInt("restart",n.restart);tag.putInt("state",n.state);tag.putBoolean("pull",n.pull);tag.putBoolean("estop",n.estop);
            list.add(tag);
        }
        nbt.put("nodes",list);
        var lines=new ListTag();
        for (var e:edges) {
            var tag=new CompoundTag();
            tag.putInt("from",e.from());tag.putInt("to",e.to());tag.putString("fluid",e.fluid());tag.putInt("flow",e.flow());tag.putBoolean("flowing",e.flowing());tag.putBoolean("directed",e.directed());
            // The server refreshes `flowing` from the pipe list; the client lays each line along it.
            tag.putLongArray("pipes",e.pipes().stream().mapToLong(BlockPos::asLong).toArray());
            var fittings=new ListTag();
            for (var f:e.fittings()) { var ft=new CompoundTag();ft.putString("item",f.item());ft.putFloat("at",f.at());ft.putLong("pos",f.pos().asLong());if (f.leader()!=null) ft.putLong("leader",f.leader().asLong());fittings.add(ft); }
            tag.put("fittings",fittings);
            lines.add(tag);
        }
        nbt.put("edges",lines);
    }

    @Override protected void read(CompoundTag nbt,HolderLookup.Provider lookup,boolean packet) {
        super.read(nbt,lookup,packet);
        controller=nbt.contains("controller") ? BlockPos.of(nbt.getLong("controller")) : worldPosition;
        w=Math.max(1,nbt.getInt("w"));h=Math.max(1,nbt.getInt("h"));required=nbt.getInt("required");
        nodes.clear();
        for (var t:nbt.getList("nodes",10)) {
            var tag=(CompoundTag)t;
            var type=DeviceType.valueOf(tag.getString("type"));
            var n=new GraphNode(new PlantTopologyScanner.Node(BlockPos.of(tag.getLong("root")),type,tag.getString("tag"),BuiltInRegistries.ITEM.get(ResourceLocation.parse(tag.getString("item"))),Math.clamp(tag.getInt("columnHeight"),0,net.createkombinat.chemistry.DistillationProfile.MAX_HEIGHT)));
            n.slotX=tag.getInt("x");n.slotY=tag.getInt("y");n.led=tag.getInt("led");n.loaded=tag.getBoolean("loaded");n.running=tag.getBoolean("running");n.tripped=tag.getBoolean("tripped");n.status=tag.getString("status");
            n.ring=tag.getFloat("ring");n.fill=tag.getFloat("fill");n.tempC=tag.getFloat("temp");n.pressureMPa=tag.getFloat("pressure");n.opening=tag.getFloat("opening");n.flowRate=tag.getFloat("flowRate");
            if (tag.contains("target")) { n.target=tag.getInt("target");n.restart=tag.getInt("restart");n.state=tag.getInt("state");n.pull=tag.getBoolean("pull");n.estop=tag.getBoolean("estop"); }
            nodes.add(n);
        }
        edges=new ArrayList<>();
        for (var t:nbt.getList("edges",10)) {
            var tag=(CompoundTag)t;
            var pipes=new ArrayList<BlockPos>();
            for (long p:tag.getLongArray("pipes")) pipes.add(BlockPos.of(p));
            var fittings=new ArrayList<PlantTopologyScanner.Fitting>();
            for (var f:tag.getList("fittings",10)) { var ft=(CompoundTag)f;
                fittings.add(new PlantTopologyScanner.Fitting(ft.getString("item"),ft.getFloat("at"),BlockPos.of(ft.getLong("pos")),ft.contains("leader") ? BlockPos.of(ft.getLong("leader")) : null)); }
            edges.add(new PlantTopologyScanner.Edge(tag.getInt("from"),tag.getInt("to"),tag.getString("fluid"),tag.getInt("flow"),tag.getBoolean("flowing"),tag.getBoolean("directed"),pipes,fittings));
        }
        sizeDiagram(nodes.stream().map(n->n.info).toList());
        if (!nbt.getBoolean("diagramGrid") || nodes.stream().anyMatch(n->n.slotX<0 || n.slotY<0 || n.slotX>=cols() || n.slotY>=rows())) fitToScreen();
    }
}

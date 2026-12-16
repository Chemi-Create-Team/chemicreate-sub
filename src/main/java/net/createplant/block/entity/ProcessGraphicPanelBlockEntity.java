package net.createplant.block.entity;

import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import java.util.ArrayList;
import java.util.List;
import net.createplant.block.ProcessGraphicPanelBlock;
import net.createplant.dcs.GraphicLayout;
import net.createplant.dcs.PidSnapshot;
import net.createplant.dcs.PlantNetworkSavedData;
import net.createplant.dcs.PlantTopologyScanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.createplant.dcs.DeviceType;
import net.createplant.registry.CEHeating;

/**
 * One block of a process graphic panel. Joined panels share one screen: the bottom-left block (seen from the front) is the controller and alone holds the plant graph,
 * its slot layout and the live values; every block stores where its controller is. The controller refreshes the live values once a second and syncs when they change.
 */
public class ProcessGraphicPanelBlockEntity extends SmartBlockEntity {
    public static final int GREY=0,GREEN=1,BLUE=2,YELLOW=3,RED=4,SLOTS_PER_BLOCK=2;

    /** A placed device: the scanned data, its slot (y counted from the bottom) and the values the screen draws. NaN means "none". */
    public static class GraphNode {
        public final PlantTopologyScanner.Node info;
        public int slotX,slotY,led=GREY;
        public boolean loaded,running,tripped;
        public float ring=Float.NaN,fill=Float.NaN,tempC=Float.NaN,pressureMPa=Float.NaN,opening=Float.NaN,flowRate=Float.NaN;
        public String status="";
        GraphNode(PlantTopologyScanner.Node info) { this.info=info; }

        /** Takes the new values; true when any differs. */
        boolean update(PidSnapshot.NodeView v) {
            int newLed=led(v);
            float newRing=v.type().equals(DeviceType.CONTROL_VALVE.name()) ? v.opening() : Float.isNaN(v.level()) ? (v.loaded() && v.running() ? 1 : 0) : v.level();
            boolean same=led==newLed && loaded==v.loaded() && running==v.running() && tripped==v.tripped() && status.equals(v.status())
                && Float.compare(ring,newRing)==0 && Float.compare(fill,v.level())==0 && Float.compare(tempC,v.temperatureC())==0 && Float.compare(pressureMPa,v.pressureMPa())==0
                && Float.compare(opening,v.opening())==0 && Float.compare(flowRate,v.flowRate())==0;
            led=newLed;loaded=v.loaded();running=v.running();tripped=v.tripped();status=v.status();ring=newRing;fill=v.level();tempC=v.temperatureC();pressureMPa=v.pressureMPa();opening=v.opening();flowRate=v.flowRate();
            return !same;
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
    /** The device the plant was scanned from, and the slot count still missing when the screen is too small (0 = fits). */
    public GlobalPos start;
    public int required;
    public final List<GraphNode> nodes=new ArrayList<>();
    public List<PlantTopologyScanner.Edge> edges=new ArrayList<>();

    public ProcessGraphicPanelBlockEntity(BlockPos pos,BlockState state) { super(CEHeating.GRAPHIC_PANEL_ENTITY.get(),pos,state);controller=pos; }

    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) { }

    public boolean isController() { return worldPosition.equals(controller); }

    public int cols() { return w*SLOTS_PER_BLOCK; }

    public int rows() { return h*SLOTS_PER_BLOCK; }

    /** The controller's entity, or null when it is not loaded. */
    public ProcessGraphicPanelBlockEntity controllerBE() { return level!=null && level.getBlockEntity(controller) instanceof ProcessGraphicPanelBlockEntity be ? be : null; }

    /** Joins this block to a screen. A controller whose size changed lays its plant out again for the new grid; a block that stops being one forgets its plant. */
    public void setGroup(BlockPos controller,int w,int h) {
        boolean resized=this.w!=w || this.h!=h;
        this.controller=controller;this.w=w;this.h=h;
        if (!isController()) clear();
        else if (resized && level instanceof ServerLevel server) { if (start!=null) link(server,start);else clear(); }
        setChanged();sendData();
    }

    private void clear() { nodes.clear();edges=new ArrayList<>();start=null;required=0; }

    /** Scans the plant from {@code from} and lays it out on this screen. Returns the number of devices placed, or -N when the screen needs N slots. */
    public int link(ServerLevel server,GlobalPos from) {
        var graph=PlantTopologyScanner.scan(server,from.pos());
        var layout=GraphicLayout.layout(graph,getBlockState().getValue(ProcessGraphicPanelBlock.FACING),cols(),rows());
        start=from;
        nodes.clear();edges=new ArrayList<>();
        required=layout.fits() ? 0 : layout.required();
        if (layout.fits()) {
            for (int i=0;i<graph.nodes().size();i++) {
                var node=new GraphNode(graph.nodes().get(i));
                node.slotX=layout.x()[i];node.slotY=layout.y()[i];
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
        if (isController() && level instanceof ServerLevel server && level.getGameTime()%20==0 && !nodes.isEmpty()) refresh(server);
    }

    /** Reads every device and pipe again; syncs only when something changed. */
    public void refresh(ServerLevel server) {
        boolean changed=false;
        var probe=new PlantNetworkSavedData.Node();
        for (var node:nodes) {
            probe.device=GlobalPos.of(server.dimension(),node.info.root());probe.type=node.info.type().name();probe.tag=node.info.tag();
            changed|=node.update(PidSnapshot.view(server,probe));
        }
        for (int i=0;i<edges.size();i++) {
            var edge=edges.get(i);
            boolean flowing=PlantTopologyScanner.flowing(server,edge.pipes());
            int flow=edge.flow();
            for (int end:new int[]{edge.from(),edge.to()}) if (nodes.get(end).info.type()==DeviceType.CONTROL_VALVE && nodes.get(end).loaded) flow=Math.round(nodes.get(end).flowRate*SmartControlPipeBlockEntity.BASE_FLOW);
            var fluid=edge.fluid().isEmpty() ? PlantTopologyScanner.fluid(server,edge.pipes()) : edge.fluid();
            if (flowing!=edge.flowing() || flow!=edge.flow() || !fluid.equals(edge.fluid())) { edges.set(i,edge.live(fluid,flow,flowing));changed=true; }
        }
        if (changed) { setChanged();sendData(); }
    }

    /** The whole screen's bounds, so it keeps drawing while its controller block is out of view. */
    public AABB screenBounds() {
        var right=getBlockState().getValue(ProcessGraphicPanelBlock.FACING).getCounterClockWise();
        return new AABB(worldPosition).minmax(new AABB(worldPosition.relative(right,w-1).above(h-1))).inflate(1);
    }

    @Override protected void write(CompoundTag nbt,HolderLookup.Provider lookup,boolean packet) {
        super.write(nbt,lookup,packet);
        nbt.putLong("controller",controller.asLong());
        nbt.putInt("w",w);nbt.putInt("h",h);nbt.putInt("required",required);
        if (start!=null) GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE,start).result().ifPresent(tag->nbt.put("start",tag));
        var list=new ListTag();
        for (var n:nodes) {
            var tag=new CompoundTag();
            tag.putLong("root",n.info.root().asLong());tag.putString("type",n.info.type().name());tag.putString("tag",n.info.tag());tag.putString("item",BuiltInRegistries.ITEM.getKey(n.info.item()).toString());
            tag.putInt("x",n.slotX);tag.putInt("y",n.slotY);tag.putInt("led",n.led);tag.putBoolean("loaded",n.loaded);tag.putBoolean("running",n.running);tag.putBoolean("tripped",n.tripped);tag.putString("status",n.status);
            tag.putFloat("ring",n.ring);tag.putFloat("fill",n.fill);tag.putFloat("temp",n.tempC);tag.putFloat("pressure",n.pressureMPa);tag.putFloat("opening",n.opening);tag.putFloat("flowRate",n.flowRate);
            list.add(tag);
        }
        nbt.put("nodes",list);
        var lines=new ListTag();
        for (var e:edges) {
            var tag=new CompoundTag();
            tag.putInt("from",e.from());tag.putInt("to",e.to());tag.putString("fluid",e.fluid());tag.putInt("flow",e.flow());tag.putBoolean("flowing",e.flowing());tag.putBoolean("directed",e.directed());
            // The client draws from the nodes alone; the pipe list only refreshes `flowing` on the server.
            if (!packet) tag.putLongArray("pipes",e.pipes().stream().mapToLong(BlockPos::asLong).toArray());
            lines.add(tag);
        }
        nbt.put("edges",lines);
    }

    @Override protected void read(CompoundTag nbt,HolderLookup.Provider lookup,boolean packet) {
        super.read(nbt,lookup,packet);
        controller=nbt.contains("controller") ? BlockPos.of(nbt.getLong("controller")) : worldPosition;
        w=Math.max(1,nbt.getInt("w"));h=Math.max(1,nbt.getInt("h"));required=nbt.getInt("required");
        start=nbt.contains("start") ? GlobalPos.CODEC.parse(NbtOps.INSTANCE,nbt.get("start")).result().orElse(null) : null;
        nodes.clear();
        for (var t:nbt.getList("nodes",10)) {
            var tag=(CompoundTag)t;
            var type=DeviceType.valueOf(tag.getString("type"));
            var n=new GraphNode(new PlantTopologyScanner.Node(BlockPos.of(tag.getLong("root")),type,tag.getString("tag"),BuiltInRegistries.ITEM.get(ResourceLocation.parse(tag.getString("item")))));
            n.slotX=tag.getInt("x");n.slotY=tag.getInt("y");n.led=tag.getInt("led");n.loaded=tag.getBoolean("loaded");n.running=tag.getBoolean("running");n.tripped=tag.getBoolean("tripped");n.status=tag.getString("status");
            n.ring=tag.getFloat("ring");n.fill=tag.getFloat("fill");n.tempC=tag.getFloat("temp");n.pressureMPa=tag.getFloat("pressure");n.opening=tag.getFloat("opening");n.flowRate=tag.getFloat("flowRate");
            nodes.add(n);
        }
        edges=new ArrayList<>();
        for (var t:nbt.getList("edges",10)) {
            var tag=(CompoundTag)t;
            var pipes=new ArrayList<BlockPos>();
            for (long p:tag.getLongArray("pipes")) pipes.add(BlockPos.of(p));
            edges.add(new PlantTopologyScanner.Edge(tag.getInt("from"),tag.getInt("to"),tag.getString("fluid"),tag.getInt("flow"),tag.getBoolean("flowing"),tag.getBoolean("directed"),pipes));
        }
    }
}

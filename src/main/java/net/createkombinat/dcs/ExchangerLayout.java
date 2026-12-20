package net.createkombinat.dcs;

import java.util.*;
import net.minecraft.core.Direction;

/** Collapse dedicated utility tanks before ranking the process, then reserve their rows in the parent's column. */
final class ExchangerLayout {
    private ExchangerLayout() { }

    static GraphicLayout.Result layout(PlantTopologyScanner.Graph graph,Direction facing,int cols,int rows) {
        var nodes=graph.nodes();
        int n=nodes.size();
        int[] degree=new int[n],parent=new int[n],delta=new int[n],below=new int[n],above=new int[n];
        Arrays.fill(parent,-1);
        for (var e:graph.edges()) { degree[e.from()]++;degree[e.to()]++; }
        int count=0;
        for (var e:graph.edges()) {
            if (!e.directed() || e.pipes().isEmpty()) continue;
            boolean supply=nodes.get(e.from()).type()==DeviceType.TANK;
            int tank=supply ? e.from() : e.to(),hx=supply ? e.to() : e.from();
            if (degree[tank]!=1 || nodes.get(tank).type()!=DeviceType.TANK ||
                GraphicLayout.side(nodes.get(hx),supply ? e.pipes().getLast() : e.pipes().getFirst())!=1) continue;
            parent[tank]=hx;
            delta[tank]=supply ? -(below[hx]+=2) : (above[hx]+=2);
            count++;
        }
        if (count==0) return null;
        var core=new ArrayList<PlantTopologyScanner.Node>();
        int[] index=new int[n];
        for (int i=0;i<n;i++) if (parent[i]<0) { index[i]=core.size();core.add(nodes.get(i)); }
        var edges=new ArrayList<PlantTopologyScanner.Edge>();
        for (var e:graph.edges()) if (parent[e.from()]<0 && parent[e.to()]<0)
            edges.add(new PlantTopologyScanner.Edge(index[e.from()],index[e.to()],e.fluid(),e.flow(),e.flowing(),e.directed(),e.pipes(),e.fittings()));
        var plan=GraphicLayout.layout(new PlantTopologyScanner.Graph(core,edges),facing,cols,rows);
        if (!plan.fits()) return new GraphicLayout.Result(n,null,null);
        int[] x=new int[n],y=new int[n];
        var columns=new TreeMap<Integer,List<Integer>>();
        for (int i=0;i<n;i++) if (parent[i]<0) {
            x[i]=plan.x()[index[i]];y[i]=plan.y()[index[i]];
            if (nodes.get(i).type().tall()) above[i]=2;
            columns.computeIfAbsent(x[i],k->new ArrayList<>()).add(i);
        }
        // Constrain each centre by the space needed by all the groups above it, then sweep upwards.
        for (var column:columns.values()) {
            if (column.stream().noneMatch(i->below[i]>0 || nodes.get(i).type()==DeviceType.HEAT_EXCHANGER && above[i]>0)) continue;
            column.sort(Comparator.comparingInt(i->y[i]));
            int ceiling=rows-2;
            for (int i:column.reversed()) {
                ceiling-=above[i];
                y[i]=Math.min(y[i],ceiling);
                ceiling-=below[i]+2;
            }
            int floor=1;
            for (int i:column) {
                y[i]=Math.max(y[i],floor+below[i]);
                floor=y[i]+above[i]+2;
                if (floor>rows) return new GraphicLayout.Result(n,null,null);
            }
        }
        for (int i=0;i<n;i++) if (parent[i]>=0) {
            x[i]=x[parent[i]];y[i]=y[parent[i]]+delta[i];
        }
        return new GraphicLayout.Result(n,x,y);
    }
}

package net.createkombinat.dcs;

import java.util.Collections;
import java.util.List;

/** Assigns the panel symbols' ports before routing the pipe runs. */
public final class GraphicRoutes {
    private GraphicRoutes() { }

    private enum Port {
        TUBE_IN(-1,0,11),TUBE_OUT(1,0,10),
        SHELL_IN(1,-1,13),SHELL_OUT(-1,1,12);

        final int dx,dy,step;
        Port(int dx,int dy,int step) { this.dx=dx;this.dy=dy;this.step=step; }
    }

    /** Routes are in receiving-to-sending order, even for a line whose flow is unknown. */
    public static List<int[]> route(int cols,int rows,int[] x,int[] y,PlantTopologyScanner.Graph graph) {
        var nodes=graph.nodes();
        var connections=graph.edges();
        int n=nodes.size(),m=connections.size();
        var tall=new boolean[n];var wide=new boolean[n];
        for (int i=0;i<n;i++) { tall[i]=nodes.get(i).type().tall();wide[i]=nodes.get(i).type().wide(); }
        var edges=new int[m][];var directedEdges=new int[m][];
        for (int e=0;e<m;e++) {
            var edge=connections.get(e);
            edges[e]=new int[]{edge.from(),edge.to()};
            directedEdges[e]=edge.directed() ? edges[e] : new int[]{edge.from(),edge.from()};
        }
        var radii=new int[n];
        for (int i=0;i<n;i++) {
            radii[i]=ColumnDiagram.radius(nodes.get(i),y[i],rows);
            for (int j=0;j<n && radii[i]>0;j++) if (i!=j)
                radii[i]=ColumnDiagram.clearance(radii[i],x[i],y[i],x[j],y[j],nodes.get(j).type());
        }
        var guides=GraphicLayout.loops(rows,x,y,tall,directedEdges);
        var axes=new int[m][];var ends=new int[m][];
        var occupied=new boolean[n][Port.values().length];

        // Reserve the known inlet and outlet first. An undirected run takes the remaining nozzle of its circuit.
        for (boolean directed:new boolean[]{true,false}) for (int e=0;e<m;e++) {
            var edge=connections.get(e);
            if (edge.directed()!=directed) continue;
            if (edge.pipes().isEmpty()) continue;
            int to=edge.to(),from=edge.from();
            int toSide=GraphicLayout.side(nodes.get(to),edge.pipes().getLast());
            int fromSide=GraphicLayout.side(nodes.get(from),edge.pipes().getFirst());
            axes[e]=new int[]{-1,-1};
            ends[e]=new int[]{x[to],y[to],x[from],y[from]};
            if (toSide>=0) {
                var port=port(toSide,directed,true,occupied[to],x[from]-x[to],y[from]-y[to]);
                occupied[to][port.ordinal()]=true;
                endpoint(cols,x[to],port,true,axes[e],ends[e]);
            }
            if (fromSide>=0) {
                var port=port(fromSide,directed,false,occupied[from],x[to]-x[from],y[to]-y[from]);
                occupied[from][port.ordinal()]=true;
                endpoint(cols,x[from],port,false,axes[e],ends[e]);
            }
            if (radii[to]>0) {
                ends[e][1]+=ColumnDiagram.offset(nodes.get(to),edge.pipes().getLast(),radii[to]);
                axes[e][0]=directed || x[from]<x[to] ? 11 : 10;
            }
            if (radii[from]>0) {
                ends[e][3]+=ColumnDiagram.offset(nodes.get(from),edge.pipes().getFirst(),radii[from]);
                axes[e][1]=directed || x[to]>x[from] ? 11 : 10;
            }
            // On a cramped board the extended symbol ends may coincide; let the router try from the gauge slots.
            if (ends[e][0]==ends[e][2] && ends[e][1]==ends[e][3]) ends[e]=null;
        }

        var joined=new boolean[m][m];
        for (int a=0;a<m;a++) for (int b=0;b<m;b++)
            joined[a][b]=a==b || !Collections.disjoint(connections.get(a).pipes(),connections.get(b).pipes());
        return GraphicLayout.route(cols,rows,x,y,edges,guides,axes,tall,joined,wide,ends,radii);
    }

    private static Port port(int side,boolean directed,boolean receiving,boolean[] occupied,int dx,int dy) {
        var in=side==0 ? Port.TUBE_IN : Port.SHELL_IN;
        var out=side==0 ? Port.TUBE_OUT : Port.SHELL_OUT;
        if (directed) return receiving ? in : out;
        if (occupied[in.ordinal()]!=occupied[out.ordinal()]) return occupied[in.ordinal()] ? out : in;
        int inDistance=Math.abs(dx-in.dx)+Math.abs(dy-in.dy);
        int outDistance=Math.abs(dx-out.dx)+Math.abs(dy-out.dy);
        return inDistance<=outDistance ? in : out;
    }

    private static void endpoint(int cols,int x,Port port,boolean receiving,int[] axes,int[] ends) {
        int k=receiving ? 0 : 1;
        // The router ends at the side of the symbol. Its last step is reversed relative to a step out of the symbol.
        axes[k]=receiving ? port.step : 10+((port.step-10)^1);
        int nozzle=x+port.dx;
        if (nozzle>=0 && nozzle<cols) ends[2*k]=nozzle;
    }
}

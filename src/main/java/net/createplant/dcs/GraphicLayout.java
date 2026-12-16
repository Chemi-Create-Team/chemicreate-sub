package net.createplant.dcs;

import java.util.*;
import net.minecraft.core.Direction;

/** Projects a scanned plant onto the slot grid of a graphic panel, so the diagram matches the plant's real arrangement. */
public final class GraphicLayout {
    private GraphicLayout() { }

    /** The slot of every node (x from the viewer's left, y from the bottom), or {@code x==null} when the grid is too small: {@code required} is then the slot count needed. */
    public record Result(int required,int[] x,int[] y) {
        public boolean fits() { return x!=null; }
    }

    /** Lays the graph out for a panel facing {@code facing} with {@code cols}x{@code rows} slots. */
    public static Result layout(PlantTopologyScanner.Graph graph,Direction facing,int cols,int rows) {
        var nodes=graph.nodes();
        int n=nodes.size();
        if (n>cols*rows) return new Result(n,null,null);
        var right=facing.getCounterClockWise();
        var s=new double[n];var t=new double[n];
        double sMin=Double.MAX_VALUE,sMax=-Double.MAX_VALUE,tMin=Double.MAX_VALUE,tMax=-Double.MAX_VALUE;
        for (int i=0;i<n;i++) {
            var p=nodes.get(i).root();
            s[i]=p.getX()*right.getStepX()+p.getZ()*right.getStepZ();
            // An oblique view from the panel: height, plus half the distance away from the viewer, so a flat plant spreads up the screen
            // the way it looks from a raised control room instead of collapsing onto one row.
            t[i]=p.getY()-.5*(p.getX()*facing.getStepX()+p.getZ()*facing.getStepZ());
            sMin=Math.min(sMin,s[i]);sMax=Math.max(sMax,s[i]);tMin=Math.min(tMin,t[i]);tMax=Math.max(tMax,t[i]);
        }
        var wanted=new int[n][2];
        for (int i=0;i<n;i++) {
            wanted[i][0]=sMax-sMin<1e-9 ? (cols-1)/2 : (int)Math.round((s[i]-sMin)/(sMax-sMin)*(cols-1));
            wanted[i][1]=tMax-tMin<1e-9 ? (rows-1)/2 : (int)Math.round((t[i]-tMin)/(tMax-tMin)*(rows-1));
        }
        var x=new int[n];var y=new int[n];
        var taken=new boolean[cols][rows];
        for (int i:topological(graph)) {
            int bx=wanted[i][0],by=wanted[i][1];
            if (taken[bx][by]) {
                int bestX=-1,bestY=-1,best=Integer.MAX_VALUE;
                for (int r=1;r<=Math.max(cols,rows) && bestX<0;r++) for (int dx=-r;dx<=r;dx++) for (int dy=-r;dy<=r;dy++) {
                    if (Math.max(Math.abs(dx),Math.abs(dy))!=r) continue;
                    int cx=wanted[i][0]+dx,cy=wanted[i][1]+dy;
                    if (cx<0 || cy<0 || cx>=cols || cy>=rows || taken[cx][cy] || dx*dx+dy*dy>=best) continue;
                    best=dx*dx+dy*dy;bestX=cx;bestY=cy;
                }
                bx=bestX;by=bestY;
            }
            taken[bx][by]=true;x[i]=bx;y[i]=by;
        }
        return new Result(n,x,y);
    }

    /** Kahn's algorithm, upstream first; a cycle falls back to the lowest remaining scan index. */
    private static List<Integer> topological(PlantTopologyScanner.Graph graph) {
        int n=graph.nodes().size();
        var in=new int[n];
        for (var e:graph.edges()) in[e.to()]++;
        var order=new ArrayList<Integer>();
        var done=new boolean[n];
        while (order.size()<n) {
            int next=-1;
            for (int i=0;i<n && next<0;i++) if (!done[i] && in[i]==0) next=i;
            for (int i=0;i<n && next<0;i++) if (!done[i]) next=i;
            done[next]=true;order.add(next);
            for (var e:graph.edges()) if (e.from()==next) in[e.to()]--;
        }
        return order;
    }
}

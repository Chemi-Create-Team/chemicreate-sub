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
        for (int i=0;i<n;i++) {
            var p=nodes.get(i).root();
            s[i]=p.getX()*right.getStepX()+p.getZ()*right.getStepZ();
            // An oblique view from the panel: height, plus half the distance away from the viewer, so a flat plant spreads up the screen
            // the way it looks from a raised control room instead of collapsing onto one row.
            t[i]=p.getY()-.5*(p.getX()*facing.getStepX()+p.getZ()*facing.getStepZ());
        }
        var flow=layered(graph,s,t,cols,rows);
        return flow!=null ? flow : projected(graph,s,t,cols,rows);
    }

    /** The plant as it stands, squeezed onto the grid: the fallback when the process-flow layout does not fit. */
    private static Result projected(PlantTopologyScanner.Graph graph,double[] s,double[] t,int cols,int rows) {
        int n=s.length;
        double sMin=Double.MAX_VALUE,sMax=-Double.MAX_VALUE,tMin=Double.MAX_VALUE,tMax=-Double.MAX_VALUE;
        for (int i=0;i<n;i++) { sMin=Math.min(sMin,s[i]);sMax=Math.max(sMax,s[i]);tMin=Math.min(tMin,t[i]);tMax=Math.max(tMax,t[i]); }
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

    /**
     * A process-flow layout: each connected part of the plant runs left to right in flow order, one column per stage, with the parts side by side in
     * the world's left-to-right order. Stages are spread over the board with empty slots between the gauges for the lines; null when even
     * gauge-to-gauge spacing does not fit.
     */
    private static Result layered(PlantTopologyScanner.Graph graph,double[] s,double[] t,int cols,int rows) {
        int n=s.length;
        if (graph.edges().isEmpty()) return null;
        var succ=new ArrayList<List<Integer>>();var pred=new ArrayList<List<Integer>>();
        for (int i=0;i<n;i++) { succ.add(new ArrayList<>());pred.add(new ArrayList<>()); }
        var parent=new int[n];
        for (int i=0;i<n;i++) parent[i]=i;
        for (var e:graph.edges()) if (e.from()!=e.to()) {
            if (!succ.get(e.from()).contains(e.to())) { succ.get(e.from()).add(e.to());pred.get(e.to()).add(e.from()); }
            parent[find(parent,e.from())]=find(parent,e.to());
        }
        var order=topological(graph);
        var rank=new int[n];
        for (int i=0;i<n;i++) rank[order.get(i)]=i;
        // Longest path from the sources; an edge against the order closes a cycle and is left out.
        var layer=new int[n];
        for (int i:order) for (int j:succ.get(i)) if (rank[j]>rank[i]) layer[j]=Math.max(layer[j],layer[i]+1);
        // A feed stands just before the first stage it feeds rather than far left of it.
        for (int k=n-1;k>=0;k--) {
            int i=order.get(k);
            if (!pred.get(i).isEmpty() || succ.get(i).isEmpty()) continue;
            int m=Integer.MAX_VALUE;
            for (int j:succ.get(i)) m=Math.min(m,layer[j]-1);
            layer[i]=Math.max(layer[i],m);
        }
        // Parts side by side, ordered by where they stand, one empty column between them.
        var parts=new TreeMap<Integer,List<Integer>>();
        for (int i=0;i<n;i++) parts.computeIfAbsent(find(parent,i),k->new ArrayList<>()).add(i);
        var partList=new ArrayList<>(parts.values());
        partList.sort(Comparator.comparingDouble(p->p.stream().mapToDouble(i->s[i]).average().orElse(0)));
        var col=new int[n];int width=0;
        var loose=new ArrayList<Integer>();
        for (var part:partList) {
            if (part.size()==1) { loose.add(part.get(0));continue; }
            int min=part.stream().mapToInt(i->layer[i]).min().orElse(0),max=0;
            for (int i:part) { col[i]=width+layer[i]-min;max=Math.max(max,col[i]); }
            width=max+2;
        }
        // Devices with no line to anything stand together in one last column.
        for (int i:loose) col[i]=Math.max(0,width-1);
        int columns=Math.max(1,width-1+(loose.isEmpty() || width==0 ? 0 : 1));
        var column=new ArrayList<List<Integer>>();
        for (int c=0;c<columns;c++) column.add(new ArrayList<>());
        for (int i=0;i<n;i++) column.get(col[i]).add(i);
        int tallest=0;
        for (var c:column) { c.sort(Comparator.comparingDouble(i->t[i]));tallest=Math.max(tallest,c.size()); }
        // Spacing: up to three slots between gauges with a one-slot border, else tighter, else none.
        int margin=-1,sx=0,sy=0;
        for (int m=1;m>=0 && margin<0;m--) {
            int fx=columns==1 ? 1 : Math.min(4,(cols-1-2*m)/(columns-1)),fy=tallest==1 ? 1 : Math.min(4,(rows-1-2*m)/(tallest-1));
            if (fx>=1 && fy>=1 && (m==0 || fx>=2 && fy>=2) && 1+2*m<=cols && 1+2*m<=rows) { margin=m;sx=fx;sy=fy; }
        }
        if (margin<0) return null;
        // Crossing reduction: sort each column by the mean place of its neighbours in the column before (then after).
        var idx=new double[n];
        for (var c:column) for (int k=0;k<c.size();k++) idx[c.get(k)]=k-(c.size()-1)/2.0;
        for (int sweep=0;sweep<4;sweep++) {
            boolean forward=sweep%2==0;
            for (int ci=forward ? 1 : columns-2;forward ? ci<columns : ci>=0;ci+=forward ? 1 : -1) {
                var c=column.get(ci);
                var bc=new HashMap<Integer,Double>();
                for (int i:c) {
                    double sum=0;int cnt=0;
                    for (int j:forward ? pred.get(i) : succ.get(i)) if (forward ? col[j]<ci : col[j]>ci) { sum+=idx[j];cnt++; }
                    bc.put(i,cnt>0 ? sum/cnt : idx[i]);
                }
                c.sort(Comparator.comparingDouble(bc::get));
                for (int k=0;k<c.size();k++) idx[c.get(k)]=k-(c.size()-1)/2.0;
            }
        }
        // Rows on a lattice of sy slots: a gauge lines up with what feeds it, so most lines run straight.
        int lattice=(rows-1-2*margin)/sy+1;
        var row=new int[n];
        for (int ci=0;ci<columns;ci++) {
            var c=column.get(ci);
            var want=new double[c.size()];
            for (int k=0;k<c.size();k++) {
                int i=c.get(k);double sum=0;int cnt=0;
                for (int j:pred.get(i)) if (col[j]<ci) { sum+=row[j];cnt++; }
                want[k]=cnt>0 ? sum/cnt : (lattice-1)/2.0+idx[i];
            }
            place(c,want,row,lattice);
        }
        for (int ci=columns-1;ci>=0;ci--) {
            var c=column.get(ci);
            var want=new double[c.size()];boolean moved=false;
            for (int k=0;k<c.size();k++) {
                int i=c.get(k);want[k]=row[i];
                if (pred.get(i).isEmpty() && !succ.get(i).isEmpty()) {
                    double sum=0;int cnt=0;
                    for (int j:succ.get(i)) if (col[j]>ci) { sum+=row[j];cnt++; }
                    if (cnt>0) { want[k]=sum/cnt;moved=true; }
                }
            }
            if (moved) place(c,want,row,lattice);
        }
        int x0=(cols-((columns-1)*sx+1))/2,y0=(rows-((lattice-1)*sy+1))/2;
        var x=new int[n];var y=new int[n];
        for (int i=0;i<n;i++) { x[i]=x0+col[i]*sx;y[i]=y0+row[i]*sy; }
        return new Result(n,x,y);
    }

    /** Puts a column's gauges as near their wanted lattice rows as their order and the lattice allow. */
    private static void place(List<Integer> c,double[] want,int[] row,int lattice) {
        int size=c.size();var r=new int[size];
        for (int k=0;k<size;k++) r[k]=Math.max((int)Math.round(want[k]),k==0 ? 0 : r[k-1]+1);
        for (int k=size-1;k>=0;k--) r[k]=Math.min(r[k],k==size-1 ? lattice-1 : r[k+1]-1);
        for (int k=0;k<size;k++) row[c.get(k)]=r[k];
    }

    private static int find(int[] parent,int i) { while (parent[i]!=i) i=parent[i]=parent[parent[i]]; return i; }

    /**
     * Routes every edge {from, to} over the slot grid, from the receiving gauge's slot to the sending one's, avoiding other gauges and the lines
     * already drawn: running along another line or turning on it costs much, crossing it a little. Lines from the same gauge or into the same
     * gauge may share a run, which reads as a branch. Returns per edge the slots as x, y pairs.
     */
    public static List<int[]> route(int cols,int rows,int[] x,int[] y,int[][] edges) {
        var gauge=new int[cols][rows];
        for (var g:gauge) Arrays.fill(g,-1);
        for (int i=0;i<x.length;i++) if (x[i]>=0 && y[i]>=0 && x[i]<cols && y[i]<rows) gauge[x[i]][y[i]]=i;
        @SuppressWarnings("unchecked") List<Integer>[][][] use=new List[cols][rows][2];
        var result=new ArrayList<int[]>(Collections.nCopies(edges.length,new int[0]));
        var byLength=new ArrayList<Integer>();
        for (int k=0;k<edges.length;k++) byLength.add(k);
        byLength.sort(Comparator.comparingInt(k->Math.abs(x[edges[k][0]]-x[edges[k][1]])+Math.abs(y[edges[k][0]]-y[edges[k][1]])));
        int[] dx={1,-1,0,0},dy={0,0,1,-1};
        for (int k:byLength) {
            int sx=x[edges[k][1]],sy=y[edges[k][1]],gx=x[edges[k][0]],gy=y[edges[k][0]];
            if (sx==gx && sy==gy) { result.set(k,new int[]{sx,sy});continue; }
            int states=cols*rows*4;
            var cost=new int[states];Arrays.fill(cost,Integer.MAX_VALUE);
            var prev=new int[states];Arrays.fill(prev,-1);
            var queue=new PriorityQueue<int[]>(Comparator.comparingInt(a->a[0]));
            int end=-1;
            for (int d=0;d<4;d++) relax(-1,sx,sy,d,0,k,gx,gy,cols,rows,gauge,use,edges,cost,prev,queue,dx,dy);
            while (!queue.isEmpty()) {
                var top=queue.poll();int st=top[1];
                if (top[0]>cost[st]) continue;
                int cell=st/4,d=st%4,cx=cell/rows,cy=cell%rows;
                if (cx==gx && cy==gy) { end=st;break; }
                for (int nd=0;nd<4;nd++) if (nd!=(d^1)) relax(st,cx,cy,nd,top[0],k,gx,gy,cols,rows,gauge,use,edges,cost,prev,queue,dx,dy);
            }
            var path=new ArrayList<Integer>();
            for (int st=end;st>=0;st=prev[st]) path.add(st/4);
            path.add(sx*rows+sy);
            Collections.reverse(path);
            var cells=new int[path.size()*2];
            for (int i=0;i<path.size();i++) {
                int cx=path.get(i)/rows,cy=path.get(i)%rows;cells[i*2]=cx;cells[i*2+1]=cy;
                for (int a=0;a<2;a++) {
                    boolean along=i>0 && (a==0)==(path.get(i-1)/rows!=cx) || i<path.size()-1 && (a==0)==(path.get(i+1)/rows!=cx);
                    if (along) { if (use[cx][cy][a]==null) use[cx][cy][a]=new ArrayList<>();use[cx][cy][a].add(k); }
                }
            }
            result.set(k,cells);
        }
        return result;
    }

    /** One step from {@code st} (the slot cx, cy, or the start when st is -1) in direction d. */
    private static void relax(int st,int cx,int cy,int d,int base,int k,int gx,int gy,int cols,int rows,int[][] gauge,List<Integer>[][][] use,int[][] edges,
                              int[] cost,int[] prev,PriorityQueue<int[]> queue,int[] dx,int[] dy) {
        int bx=cx+dx[d],by=cy+dy[d];
        if (bx<0 || by<0 || bx>=cols || by>=rows) return;
        int axis=d<2 ? 0 : 1,c=base+2;
        if (st>=0 && st%4!=d) c+=3+(foreign(use[cx][cy][0],k,edges) || foreign(use[cx][cy][1],k,edges) ? 40 : 0);
        if (bx!=gx || by!=gy) {
            if (gauge[bx][by]>=0) c+=80;
            if (foreign(use[bx][by][axis],k,edges)) c+=40;
            if (foreign(use[bx][by][1-axis],k,edges)) c+=5;
        }
        int ns=(bx*rows+by)*4+d;
        if (c<cost[ns]) { cost[ns]=c;prev[ns]=st;queue.add(new int[]{c,ns}); }
    }

    /** Whether a slot carries a line that is not a branch of edge k (one sharing its sending or its receiving gauge). */
    private static boolean foreign(List<Integer> lines,int k,int[][] edges) {
        if (lines==null) return false;
        for (int e:lines) if (edges[e][0]!=edges[k][0] && edges[e][1]!=edges[k][1]) return true;
        return false;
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

    /**
     * For each route (x,y pairs as from {@link #route}), the cells where it runs straight up or down through a cell that another route runs straight across:
     * there the vertical line hops over the other one. Returned as x,y pairs per route.
     */
    public static List<int[]> crossings(List<int[]> routes) {
        var across=new java.util.HashMap<Long,java.util.Set<Integer>>();
        for (int r=0;r<routes.size();r++) {
            var c=routes.get(r);
            for (int i=2;i+3<c.length;i+=2) if (c[i-1]==c[i+1] && c[i+1]==c[i+3]) across.computeIfAbsent((long)c[i]<<32|c[i+1]&0xffffffffL,k->new java.util.HashSet<>()).add(r);
        }
        var out=new java.util.ArrayList<int[]>();
        for (int r=0;r<routes.size();r++) {
            var c=routes.get(r);
            var hops=new java.util.ArrayList<Integer>();
            for (int i=2;i+3<c.length;i+=2) {
                if (c[i-2]!=c[i] || c[i]!=c[i+2]) continue;
                var others=across.get((long)c[i]<<32|c[i+1]&0xffffffffL);
                if (others!=null && (others.size()>1 || !others.contains(r))) { hops.add(c[i]);hops.add(c[i+1]); }
            }
            out.add(hops.stream().mapToInt(Integer::intValue).toArray());
        }
        return out;
    }
}

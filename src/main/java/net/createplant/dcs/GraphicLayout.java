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

    /**
     * Lays the graph out for a panel facing {@code facing} with {@code cols}x{@code rows} slots: the plant seen from above the way the viewer stands at the
     * board, the viewer's right to the right and away from the viewer up. Devices keep their left/right and near/far order; devices within a block or so
     * of each other share a column (row), and the columns and rows are spread evenly with a free slot between them for the lines when the grid has room.
     */
    public static Result layout(PlantTopologyScanner.Graph graph,Direction facing,int cols,int rows) {
        var nodes=graph.nodes();
        int n=nodes.size();
        if (n>cols*rows) return new Result(n,null,null);
        var right=facing.getCounterClockWise();
        var s=new double[n];var t=new double[n];
        for (int i=0;i<n;i++) {
            var p=nodes.get(i).root();
            s[i]=p.getX()*right.getStepX()+p.getZ()*right.getStepZ();
            t[i]=-(p.getX()*facing.getStepX()+p.getZ()*facing.getStepZ());
        }
        // Each gauge's symbol and tag plate are wider and taller than its slot: when the board has room, lay the plant out on a grid of two by two
        // slots, a slot in from the edges, so neighbouring gauges stand clear of each other; else gauges share slots edge to edge.
        int wide=(cols-2)/2,high=(rows-1)/2;
        if (wide*high>=n) {
            var y=spread(t,high);var x=columns(s,y,wide);
            var wanted=new int[n][];
            for (int i=0;i<n;i++) wanted[i]=new int[]{1+2*x[i],1+2*y[i]};
            var apart=settle(graph,wanted,cols,rows,true);
            if (apart!=null) return apart;
        }
        var y=spread(t,rows);var x=columns(s,y,cols);
        var wanted=new int[n][];
        for (int i=0;i<n;i++) wanted[i]=new int[]{x[i],y[i]};
        return settle(graph,wanted,cols,rows,false);
    }

    /** Rows a gauge's symbol reaches above its slot: a gauge's 11 px symbol sits on its 4.4 px tag plate over two 8 px slots; a reaction tower stands 24 px tall. */
    private static int above(DeviceType type) { return type.tall() ? 3 : 1; }

    /** Whether two gauges' symbols or tag plates would overlap: plates are almost two slots wide, a gauge with its plate two slots tall. */
    public static boolean clash(int ax,int ay,DeviceType at,int bx,int by,DeviceType bt) {
        if (Math.abs(ax-bx)>=2) return false;
        return by>=ay ? by-ay<1+above(at) : ay-by<1+above(bt);
    }

    /** Ranks the values into lines (values closer than CLUSTER blocks share one) and spaces the lines over {@code size} slots, two apart when they fit. */
    static int[] spread(double[] v,int size) {
        int n=v.length;
        var order=new Integer[n];
        for (int i=0;i<n;i++) order[i]=i;
        Arrays.sort(order,Comparator.comparingDouble(i->v[i]));
        var rank=new int[n];
        int k=0;
        for (int j=0;j<n;j++) { if (j>0 && v[order[j]]-v[order[j-1]]>CLUSTER) k++; rank[order[j]]=k; }
        k++;
        var at=new int[n];
        if (k>size) {
            // ponytail: more lines than slots squeezes them proportionally to their position; neighbours then share slots and settle() moves them apart.
            double min=v[order[0]],max=v[order[n-1]];
            for (int i=0;i<n;i++) at[i]=max-min<1e-9 ? (size-1)/2 : (int)Math.round((v[i]-min)/(max-min)*(size-1));
            return at;
        }
        int step=2*k-1<=size ? 2 : 1,offset=(size-((k-1)*step+1))/2;
        for (int i=0;i<n;i++) at[i]=offset+rank[i]*step;
        return at;
    }

    /**
     * The columns, knowing the rows: a column is two slots after the one before it when they hold gauges on a common row (the line between them needs a slot),
     * else one. When that does not fit, every column is spread evenly as {@link #spread} does.
     */
    static int[] columns(double[] v,int[] row,int size) {
        int n=v.length;
        var order=new Integer[n];
        for (int i=0;i<n;i++) order[i]=i;
        Arrays.sort(order,Comparator.comparingDouble(i->v[i]));
        var clusters=new ArrayList<List<Integer>>();
        for (int j=0;j<n;j++) {
            if (j==0 || v[order[j]]-v[order[j-1]]>CLUSTER) clusters.add(new ArrayList<>());
            clusters.getLast().add(order[j]);
        }
        var at=new int[n];
        int col=0;
        Set<Integer> before=Set.of();
        for (int c=0;c<clusters.size();c++) {
            var rows=new HashSet<Integer>();
            for (int i:clusters.get(c)) rows.add(row[i]);
            if (c>0) col+=rows.stream().anyMatch(before::contains) ? 2 : 1;
            for (int i:clusters.get(c)) at[i]=col;
            before=rows;
        }
        if (col+1>size) return spread(v,size);
        int offset=(size-(col+1))/2;
        for (int i=0;i<n;i++) at[i]+=offset;
        return at;
    }

    /** Devices this close (in blocks) along an axis line up in one column or row. */
    private static final double CLUSTER=1.5;

    /** Puts every node on its wanted slot, or the nearest free one when that is taken, upstream nodes first. */
    private static Result settle(PlantTopologyScanner.Graph graph,int[][] wanted,int cols,int rows,boolean apart) {
        int n=wanted.length;
        var x=new int[n];var y=new int[n];
        var taken=new boolean[cols][rows];
        var placed=new ArrayList<Integer>();
        var nodes=graph.nodes();
        for (int i:topological(graph)) {
            int bx=wanted[i][0],by=wanted[i][1];
            if (apart) {
                // The nearest slot whose gauge stays on the board and clear of every gauge placed so far.
                var type=nodes.get(i).type();
                int bestX=-1,bestY=-1,best=Integer.MAX_VALUE;
                for (int cx=1;cx<cols-1;cx++) for (int cy=1;cy+above(type)<rows;cy++) {
                    int d=(cx-bx)*(cx-bx)+(cy-by)*(cy-by);
                    if (d>=best) continue;
                    boolean free=true;
                    for (int j:placed) if (clash(cx,cy,type,x[j],y[j],nodes.get(j).type())) { free=false;break; }
                    if (free) { best=d;bestX=cx;bestY=cy; }
                }
                if (bestX<0) return null;
                x[i]=bestX;y[i]=bestY;placed.add(i);
                continue;
            }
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
     * Routes every edge {from, to} over the slot grid, from the receiving gauge's slot to the sending one's, avoiding other gauges and the lines
     * already drawn: running along another line or turning on it costs much, crossing it a little. Lines from the same gauge or into the same
     * gauge may share a run, which reads as a branch. Returns per edge the slots as x, y pairs.
     */
    public static List<int[]> route(int cols,int rows,int[] x,int[] y,int[][] edges) { return route(cols,rows,x,y,edges,new int[edges.length][]); }

    /**
     * Maps a pipe run onto the slot grid the way {@link #layout} placed the devices (piecewise linear between the devices' positions along each
     * axis), so a line can follow the real pipe. Returns the slots as x, y pairs, gaps between neighbouring pipes filled in straight.
     */
    public static int[] guide(Direction facing,List<net.minecraft.core.BlockPos> roots,int[] x,int[] y,int cols,int rows,List<net.minecraft.core.BlockPos> pipes) {
        var right=facing.getCounterClockWise();
        int n=roots.size();
        var s=new double[n];var t=new double[n];
        for (int i=0;i<n;i++) { s[i]=along(roots.get(i),right);t[i]=-along(roots.get(i),facing); }
        var cells=new ArrayList<Integer>();
        for (var p:pipes) {
            int cx=Math.clamp(Math.round(map(s,x,along(p,right))),0,cols-1),cy=Math.clamp(Math.round(map(t,y,-along(p,facing))),0,rows-1);
            if (!cells.isEmpty()) {
                int px=cells.get(cells.size()-2),py=cells.get(cells.size()-1);
                if (px==cx && py==cy) continue;
                // Neighbouring pipes differ along one axis, which maps to one slot axis: fill the gap straight.
                while (px!=cx || py!=cy) {
                    if (px!=cx) px+=Integer.signum(cx-px); else py+=Integer.signum(cy-py);
                    cells.add(px);cells.add(py);
                }
            } else { cells.add(cx);cells.add(cy); }
        }
        return cells.stream().mapToInt(Integer::intValue).toArray();
    }

    private static double along(net.minecraft.core.BlockPos p,Direction d) { return p.getX()*d.getStepX()+p.getZ()*d.getStepZ(); }

    /** The slot at world coordinate v: linear between the nearest devices on either side (their mean slot where several share a coordinate), half a slot per block beyond them. */
    private static float map(double[] v,int[] slot,double at) {
        var by=new TreeMap<Double,double[]>();
        for (int i=0;i<v.length;i++) { var a=by.computeIfAbsent(v[i],k->new double[2]);a[0]+=slot[i];a[1]++; }
        if (by.isEmpty()) return 0;
        var lo=by.floorEntry(at);var hi=by.ceilingEntry(at);
        if (lo==null) return (float)(hi.getValue()[0]/hi.getValue()[1]-(hi.getKey()-at)*.5);
        if (hi==null) return (float)(lo.getValue()[0]/lo.getValue()[1]+(at-lo.getKey())*.5);
        double a=lo.getValue()[0]/lo.getValue()[1],b=hi.getValue()[0]/hi.getValue()[1];
        return (float)(hi.getKey().equals(lo.getKey()) ? a : a+(b-a)*(at-lo.getKey())/(hi.getKey()-lo.getKey()));
    }

    /** As {@link #route(int,int,int[],int[],int[][])}, each line kept to its guide's slots (from {@link #guide}) where it can: leaving them costs. */
    public static List<int[]> route(int cols,int rows,int[] x,int[] y,int[][] edges,int[][] guides) { return route(cols,rows,x,y,edges,guides,null); }

    /**
     * As above, each line leaving its receiving gauge and reaching its sending one along the axis {@code axes[k]} asks for ({to, from}; 0 across the
     * board, 1 up or down, -1 any): an exchanger's process lines pass through it from the sides, its utility lines meet it from above or below.
     * A line that cannot keep to them is routed freely.
     */
    public static List<int[]> route(int cols,int rows,int[] x,int[] y,int[][] edges,int[][] guides,int[][] axes) { return route(cols,rows,x,y,edges,guides,axes,null); }

    /**
     * As above, with each gauge's symbol and plate kept clear: its tag plate hangs over the slot below it, and a tall gauge's symbol ({@code tall[i]})
     * reaches two slots up. A line running across the slot under a plate, or through another gauge's plate or tall symbol, would be hidden behind them.
     */
    public static List<int[]> route(int cols,int rows,int[] x,int[] y,int[][] edges,int[][] guides,int[][] axes,boolean[] tall) { return route(cols,rows,x,y,edges,guides,axes,tall,null); }

    /**
     * As above; when {@code joined} is given, two lines may share a slot only where their pipes join ({@code joined[a][b]}, a tee in the plant),
     * not merely because they leave or reach the same gauge: separate nozzles get separate lines.
     */
    public static List<int[]> route(int cols,int rows,int[] x,int[] y,int[][] edges,int[][] guides,int[][] axes,boolean[] tall,boolean[][] joined) {
        var gauge=new int[cols][rows];
        for (var g:gauge) Arrays.fill(g,-1);
        for (int i=0;i<x.length;i++) if (x[i]>=0 && y[i]>=0 && x[i]<cols && y[i]<rows) gauge[x[i]][y[i]]=i;
        var plate=new int[cols][rows];var symbol=new int[cols][rows];
        for (var g:plate) Arrays.fill(g,-1);
        for (var g:symbol) Arrays.fill(g,-1);
        for (int i=0;i<x.length;i++) if (x[i]>=0 && y[i]>=0 && x[i]<cols && y[i]<rows) {
            if (y[i]>0 && gauge[x[i]][y[i]-1]<0) plate[x[i]][y[i]-1]=i;
            if (tall!=null && tall[i]) for (int u=1;u<=2 && y[i]+u<rows;u++) if (gauge[x[i]][y[i]+u]<0) symbol[x[i]][y[i]+u]=i;
        }
        @SuppressWarnings("unchecked") List<Integer>[][][] use=new List[cols][rows][2];
        var result=new ArrayList<int[]>(Collections.nCopies(edges.length,new int[0]));
        var byLength=new ArrayList<Integer>();
        for (int k=0;k<edges.length;k++) byLength.add(k);
        byLength.sort(Comparator.comparingInt(k->Math.abs(x[edges[k][0]]-x[edges[k][1]])+Math.abs(y[edges[k][0]]-y[edges[k][1]])));
        int[] dx={1,-1,0,0},dy={0,0,1,-1};
        for (int k:byLength) {
            int sx=x[edges[k][1]],sy=y[edges[k][1]],gx=x[edges[k][0]],gy=y[edges[k][0]];
            if (sx==gx && sy==gy) { result.set(k,new int[]{sx,sy});continue; }
            var guide=new boolean[cols][rows];
            boolean guided=guides[k]!=null && guides[k].length>0;
            if (guided) for (int i=0;i+1<guides[k].length;i+=2) guide[guides[k][i]][guides[k][i+1]]=true;
            int states=cols*rows*4;
            var cost=new int[states];Arrays.fill(cost,Integer.MAX_VALUE);
            var prev=new int[states];Arrays.fill(prev,-1);
            var queue=new PriorityQueue<int[]>(Comparator.comparingInt(a->a[0]));
            int end=-1;
            int atTo=axes==null || axes[k]==null ? -1 : axes[k][0],atFrom=axes==null || axes[k]==null ? -1 : axes[k][1];
            for (int pass=0;pass<2 && end<0;pass++) {
            if (pass==1) { if (atTo<0 && atFrom<0) break;atTo=atFrom=-1;Arrays.fill(cost,Integer.MAX_VALUE);Arrays.fill(prev,-1);queue.clear(); }
            for (int d=0;d<4;d++) if (atTo<0 || d/2==atTo) relax(-1,sx,sy,d,0,k,gx,gy,cols,rows,gauge,plate,symbol,use,edges,joined,cost,prev,queue,dx,dy,guided ? guide : null);
            while (!queue.isEmpty()) {
                var top=queue.poll();int st=top[1];
                if (top[0]>cost[st]) continue;
                int cell=st/4,d=st%4,cx=cell/rows,cy=cell%rows;
                if (cx==gx && cy==gy) { if (atFrom<0 || d/2==atFrom) { end=st;break; } continue; }
                for (int nd=0;nd<4;nd++) if (nd!=(d^1)) relax(st,cx,cy,nd,top[0],k,gx,gy,cols,rows,gauge,plate,symbol,use,edges,joined,cost,prev,queue,dx,dy,guided ? guide : null);
            }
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
    private static void relax(int st,int cx,int cy,int d,int base,int k,int gx,int gy,int cols,int rows,int[][] gauge,int[][] plate,int[][] symbol,List<Integer>[][][] use,int[][] edges,boolean[][] joined,
                              int[] cost,int[] prev,PriorityQueue<int[]> queue,int[] dx,int[] dy,boolean[][] guide) {
        int bx=cx+dx[d],by=cy+dy[d];
        if (bx<0 || by<0 || bx>=cols || by>=rows) return;
        int axis=d<2 ? 0 : 1,c=base+2;
        if (st>=0 && st%4!=d) c+=3+(foreign(use[cx][cy][0],k,edges,joined) || foreign(use[cx][cy][1],k,edges,joined) ? 40 : 0);
        if (bx!=gx || by!=gy) {
            if (gauge[bx][by]>=0) c+=80;
            boolean own=symbol[bx][by]==edges[k][0] || symbol[bx][by]==edges[k][1];
            if (symbol[bx][by]>=0 && !own) c+=80;
            // Under a plate a line may only leave or reach that plate's own gauge, straight up or down.
            own=plate[bx][by]==edges[k][0] || plate[bx][by]==edges[k][1];
            if (plate[bx][by]>=0 && (axis==0 || !own)) c+=80;
            if (foreign(use[bx][by][axis],k,edges,joined)) c+=40;
            if (foreign(use[bx][by][1-axis],k,edges,joined)) c+=5;
            if (guide!=null && !guide[bx][by]) c+=6;
        }
        if (st>=0 && axis==0 && plate[cx][cy]>=0) c+=80;
        int ns=(bx*rows+by)*4+d;
        if (c<cost[ns]) { cost[ns]=c;prev[ns]=st;queue.add(new int[]{c,ns}); }
    }

    /** Whether a slot carries a line that is not a branch of edge k (one sharing its sending or its receiving gauge). */
    private static boolean foreign(List<Integer> lines,int k,int[][] edges,boolean[][] joined) {
        if (lines==null) return false;
        for (int e:lines) if (joined!=null ? !joined[e][k] : edges[e][0]!=edges[k][0] && edges[e][1]!=edges[k][1]) return true;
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
}
